package com.dculus.tepal.feature.recap

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.faces.FaceRepository
import com.dculus.tepal.core.faces.Person
import com.dculus.tepal.core.media.MediaChanges
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.media.SaveResult
import com.dculus.tepal.core.media.isWhatsApp
import com.dculus.tepal.core.media.withoutWhatsApp
import com.dculus.tepal.core.places.PlaceName
import com.dculus.tepal.core.places.PlaceRepository
import com.dculus.tepal.core.stats.Feature
import com.dculus.tepal.core.stats.Stats
import com.dculus.tepal.core.stats.StatsEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val KEEP_MILLIS = 5_000L

internal sealed interface RecapState {
    data object Loading : RecapState

    data object NoAccess : RecapState

    data object Failed : RecapState

    /** No year has enough photos. */
    data object Empty : RecapState

    data class Content(
        val recap: Recap,
        /** The years and the months of the shown year that can be chosen, newest first. */
        val years: List<Int>,
        val months: List<Int>,
        val soFar: Boolean,
        val partial: Boolean,
        /** There are WhatsApp photos, and the setting leaves them out. */
        val whatsAppLeftOut: Boolean,
    ) : RecapState
}

internal sealed interface RecapMessage {
    data object Saved : RecapMessage

    data object NotSaved : RecapMessage

    data object NotShared : RecapMessage

    data class Share(val file: File) : RecapMessage
}

/** The library as the recap counts it: by date, without WhatsApp's when Photos leaves them out. */
internal data class Counted(
    val all: List<Dated>,
    val years: List<Int>,
    val today: LocalDate,
    val whatsAppLeftOut: Boolean,
)

internal fun count(
    library: MediaState.Ready,
    showWhatsApp: Boolean,
    zone: ZoneId,
    nowMillis: Long,
): Counted {
    val items = if (showWhatsApp) library.items else library.items.withoutWhatsApp()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val all = dated(items, zone, today)
    val leftOut = items.size < library.items.size && library.items.any { isWhatsApp(it.album.relativePath) }
    return Counted(all, yearsWithEnough(all), today, leftOut)
}

@HiltViewModel
internal class RecapViewModel(
    private val repository: MediaRepository,
    places: PlaceRepository,
    faces: FaceRepository,
    private val settings: SettingsStore,
    private val export: CardExport,
    private val pictures: CardPictures,
    private val saved: SavedStateHandle,
    private val dispatcher: CoroutineDispatcher,
    private val now: () -> Long,
    private val zone: () -> ZoneId,
) : ViewModel() {
    @Inject constructor(
        @ApplicationContext context: Context,
        repository: MediaRepository,
        places: PlaceRepository,
        faces: FaceRepository,
        settings: SettingsStore,
        changes: MediaChanges,
        pictures: AndroidCardPictures,
        saved: SavedStateHandle,
    ) : this(
        repository, places, faces, settings, CardExport(context.cacheDir, changes, Dispatchers.IO), pictures, saved,
        Dispatchers.Default, System::currentTimeMillis, ZoneId::systemDefault,
    )

    private val counted: Flow<Pair<MediaState, Counted?>> = combine(
        repository.library,
        settings.settings.filterNotNull().map { it.whatsAppInPhotos }.distinctUntilChanged(),
    ) { library, showWhatsApp ->
        library to (library as? MediaState.Ready)?.let { count(it, showWhatsApp, zone(), now()) }
    }

    /** The named people, without hidden ones; none at all while face groups are off. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val people: Flow<List<Person>> = settings.settings.filterNotNull().map { it.faceGroups }
        .distinctUntilChanged()
        .flatMapLatest { on -> if (on) faces.index.map { it.named } else flowOf(emptyList()) }

    /** Year and month as chosen; 0 for what is offered, and for the whole year. */
    private val chosen = combine(saved.getStateFlow(YEAR, 0), saved.getStateFlow(MONTH, 0), ::Pair)

    val state: StateFlow<RecapState> = combine(
        repository.access,
        counted,
        places.index.map { it.names }.distinctUntilChanged(),
        people,
        chosen,
    ) { access, (library, counted), names, people, (year, month) ->
        when {
            access == PhotoAccess.None -> RecapState.NoAccess
            library == MediaState.Failed -> RecapState.Failed
            counted == null -> RecapState.Loading
            else -> content(counted, access == PhotoAccess.Partial, year, month, names, people)
        }
    }
        .flowOn(dispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MILLIS), RecapState.Loading)

    private fun content(
        counted: Counted,
        partial: Boolean,
        year: Int,
        month: Int,
        names: Map<Long, PlaceName>,
        people: List<Person>,
    ): RecapState {
        val shownYear = year.takeIf { it in counted.years } ?: offeredYear(counted.years, counted.today)
            ?: return RecapState.Empty
        val months = monthsWithEnough(counted.all, shownYear)
        val period = Period(shownYear, month.takeIf { it in months })
        val soFar = shownYear == counted.today.year &&
            (period.month == null || period.month == counted.today.monthValue)
        return RecapState.Content(
            recap(counted.all, period, names, people),
            counted.years,
            months,
            soFar,
            partial,
            counted.whatsAppLeftOut,
        )
    }

    val madeWith: Flow<Boolean> = settings.settings.filterNotNull().map { it.recapMadeWith }

    /** For this visit only: a share starts with people shown again. */
    val showPeople: StateFlow<Boolean> = saved.getStateFlow(PEOPLE, true)

    private val messageChannel = Channel<RecapMessage>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    private val working = MutableStateFlow(false)
    val busy = working.asStateFlow()

    /** Shared by the card on screen and its buttons, so that each file is read once. */
    private val loaded = ConcurrentHashMap<Picture, Deferred<Bitmap?>>()

    fun chooseYear(year: Int) {
        loaded.clear()
        saved[YEAR] = year
        saved[MONTH] = 0
    }

    fun chooseMonth(month: Int?) {
        loaded.clear()
        saved[MONTH] = month ?: 0
    }

    fun setShowPeople(show: Boolean) {
        saved[PEOPLE] = show
    }

    fun setMadeWith(shown: Boolean) = settings.setRecapMadeWith(shown)

    fun retry() = repository.refresh()

    /** The pictures of [card]; one that cannot be read is missing. */
    suspend fun pictures(card: Card): Map<Picture, Bitmap> = card.pictures.mapNotNull { picture ->
        val loading = loaded.computeIfAbsent(picture) { viewModelScope.async { pictures.load(picture) } }
        val bitmap = loading.await()
        // Tried again the next time the card is shown.
        if (bitmap == null) loaded.remove(picture, loading)
        bitmap?.let { picture to it }
    }.toMap()

    fun save(card: Card, bitmaps: Map<Picture, Bitmap>, period: Period, painter: CardPainter) = work {
        val picture = withContext(dispatcher) { painter.render(card, bitmaps) }
        val result = export.save(picture, period, now())
        messageChannel.send(if (result is SaveResult.Saved) RecapMessage.Saved else RecapMessage.NotSaved)
    }

    fun share(card: Card, bitmaps: Map<Picture, Bitmap>, period: Period, painter: CardPainter) = work {
        val message = try {
            val picture = withContext(dispatcher) { painter.render(card, bitmaps) }
            RecapMessage.Share(export.shareFile(picture, period)).also {
                Stats.log(StatsEvent.FeatureUsed(Feature.RecapShared))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Recap", "Could not share: ${e.javaClass.simpleName}")
            RecapMessage.NotShared
        }
        messageChannel.send(message)
    }

    private fun work(block: suspend () -> Unit) {
        if (working.value) return
        working.value = true
        viewModelScope.launch {
            try {
                block()
            } finally {
                working.value = false
            }
        }
    }

    private companion object {
        const val YEAR = "year"
        const val MONTH = "month"
        const val PEOPLE = "people"
    }
}
