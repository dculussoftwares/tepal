package com.dculus.tepal.core.faces

import android.app.Activity
import com.dculus.tepal.core.data.FaceDao
import com.dculus.tepal.core.data.FaceVersion
import com.dculus.tepal.core.data.Settings
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.faces.FacesState.On.Activity as Doing
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.models.ScanTurn
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** What the phone's battery allows right now. */
internal data class PowerState(val charging: Boolean, val batteryLow: Boolean) {
    /** The same rules as for work in the background. */
    fun allows(onlyWhileCharging: Boolean) = if (onlyWhileCharging) charging else !batteryLow
}

/** What the repository asks Android about storage. */
internal interface FaceStorage {
    /** Storage that is plugged in now. */
    fun mounted(): Set<String>

    /** Which of these photos MediaStore still has, in the bin or out of it. Null when it cannot say. */
    fun stillThere(ids: List<Long>): Set<Long>?
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class DefaultFaceRepository(
    private val settings: SettingsStore,
    private val media: MediaRepository,
    private val visible: StateFlow<Boolean>,
    private val dao: FaceDao,
    private val store: FaceStore,
    private val models: FaceModels,
    private val work: FaceWork,
    private val storage: FaceStorage,
    /** Listened to only while the app is on screen and there may be something to check. */
    private val power: Flow<PowerState>,
    open: (ModelFiles) -> FaceReader,
    cool: suspend () -> Unit,
    private val scope: CoroutineScope,
    private val compute: CoroutineDispatcher,
    scan: CoroutineDispatcher,
    now: () -> Long,
    /** Changes to the library often come several at a time. */
    private val settleMillis: Long = 2_000,
    private val againMillis: Long = 1_000,
    turn: ScanTurn = ScanTurn(),
) : FaceRepository {
    /** [left] of [total] photos have not been looked at. */
    private data class Progress(val total: Int, val left: Int)

    private val watched = MutableStateFlow(false)

    private val on = settings.settings.map { it?.faceGroups == true }.distinctUntilChanged()

    /** Null until the library has been read. One list as long as nothing changes, which the scanner relies on. */
    private val photos: StateFlow<List<MediaItem>?> = on.flatMapLatest { on ->
        if (!on) flowOf<List<MediaItem>?>(null) else media.library.map { state ->
            when (state) {
                is MediaState.Ready -> state.items.filter { !it.isVideo }
                MediaState.Failed -> emptyList()
                MediaState.Loading -> null
            }
        }
    }.flowOn(compute).stateIn(scope, SharingStarted.Eagerly, null)

    private val scanner = FaceScanner(
        photos = { photos.value.orEmpty() },
        allowed = { settings.settings.value?.wantsScan == true && models.state.value == ModelState.Ready },
        known = { dao.versions().first() },
        open = { models.open()?.let(open) },
        save = store::save,
        rest = store::rest,
        cool = cool,
        work = scan,
        now = now,
        turn = turn,
    )

    private val progress: StateFlow<Progress?> = on.flatMapLatest { on ->
        if (!on) flowOf(null) else combine(
            photos,
            dao.versions().orEmpty(),
            scanner.unreadable,
        ) { photos, versions, unreadable ->
            val known = versions.associateByTo(HashMap(versions.size * 2), FaceVersion::id)
            photos?.let { Progress(it.size, it.count { item -> !FaceScanner.isChecked(item, known[item.id], unreadable) }) }
        }.conflate()
    }.distinctUntilChanged().flowOn(compute).stateIn(scope, SharingStarted.Eagerly, null)

    /** Someone is looking at the scanning page. */
    private val inFront = combine(watched, visible) { watched, visible -> watched && visible }.distinctUntilChanged()

    /** The app is on screen and the battery allows it, whichever page is showing. */
    private val openAndPowered: Flow<Boolean> = combine(
        visible,
        settings.settings.map { it?.takeIf { saved -> saved.wantsScan }?.facesOnlyWhileCharging }.distinctUntilChanged(),
    ) { visible, onlyWhileCharging -> onlyWhileCharging.takeIf { visible } }
        .flatMapLatest { only -> if (only == null) flowOf(false) else power.map { it.allows(only) } }
        .distinctUntilChanged()

    override val state: StateFlow<FacesState> = combine(
        settings.settings,
        models.state,
        progress,
        scanner.running,
        inFront,
    ) { settings, model, progress, running, inFront ->
        when {
            settings == null -> FacesState.Unknown
            !settings.faceGroups -> FacesState.Off
            else -> when (model) {
                ModelState.Missing -> FacesState.Getting(0, 0)
                is ModelState.Getting -> FacesState.Getting(model.downloadedBytes, model.totalBytes, model.wait)
                is ModelState.Failed -> FacesState.GetFailed(model.reason)
                ModelState.Ready ->
                    if (progress == null) FacesState.Unknown
                    else FacesState.On(progress.total - progress.left, progress.total, doing(settings, progress, running || inFront))
            }
        }
    }.stateIn(scope, SharingStarted.Eagerly, FacesState.Unknown)

    private fun doing(settings: Settings, progress: Progress, running: Boolean): Doing = when {
        progress.left == 0 -> Doing.Done
        settings.facesPaused -> Doing.Paused
        running -> Doing.Running
        settings.facesOnlyWhileCharging -> Doing.WaitingForCharger
        else -> Doing.WaitingForBattery
    }

    override val index: StateFlow<FaceIndex> = on.flatMapLatest { on ->
        if (!on) flowOf(if (settings.settings.value == null) FaceIndex() else FaceIndex(ready = true)) else combine(
            media.library,
            dao.spots().orEmpty(),
            dao.peopleNow().orEmpty(),
            dao.linksNow().orEmpty(),
            dao.notSameNow().orEmpty(),
        ) { library, spots, people, links, notSame ->
            when (library) {
                is MediaState.Ready -> indexOf(library.items, spots, people, links, notSame)
                MediaState.Failed -> FaceIndex(ready = true)
                MediaState.Loading -> FaceIndex()
            }
        }.conflate()
    }.distinctUntilChanged().flowOn(compute).stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MILLIS), FaceIndex())

    /** Turning on and off do not overlap. */
    private val switch = Mutex()

    init {
        scope.launch {
            val saved = settings.settings.filterNotNull().first()
            when {
                saved.faceGroups -> models.get()
                // Turning it off did not finish last time.
                saved.facesToClear -> clear()
            }
        }
        scope.launch { askForWork() }
        scope.launch { checkWhileOpen() }
        scope.launch { tidyUp() }
    }

    /** A database that cannot be read means nobody is known, not a crash. */
    private fun <T> Flow<List<T>>.orEmpty(): Flow<List<T>> = catch { emit(emptyList()) }

    private val Settings.wantsScan get() = faceGroups && !facesPaused

    private suspend fun askForWork() {
        var asked: Boolean? = null
        combine(settings.settings, models.state, progress) { settings, model, progress ->
            when {
                settings == null -> null
                !settings.wantsScan -> Plan.None
                model != ModelState.Ready || progress == null -> null
                else -> Plan.Ask(settings.facesOnlyWhileCharging, progress.left > 0)
            }
        }.filterNotNull().distinctUntilChanged().collect { plan ->
            quietly {
                when (plan) {
                    // Not asked for in the first place: then WorkManager is not even started.
                    Plan.None -> if (asked != null) work.cancel()
                    is Plan.Ask -> work.ask(plan.onlyWhileCharging, anew = asked != null && asked != plan.onlyWhileCharging)
                }
            }
            asked = (plan as? Plan.Ask)?.onlyWhileCharging
        }
    }

    private sealed interface Plan {
        data object None : Plan

        /** [waiting] is here so that new photos lead to asking again. */
        data class Ask(val onlyWhileCharging: Boolean, val waiting: Boolean) : Plan
    }

    /** Checks while its page is watched, and on any other page if the battery allows. */
    private suspend fun checkWhileOpen() {
        combine(inFront, openAndPowered, settings.settings, models.state) { inFront, powered, settings, model ->
            (inFront || powered) && settings?.wantsScan == true && model == ModelState.Ready
        }.distinctUntilChanged().collectLatest { wanted ->
            if (!wanted) return@collectLatest
            try {
                while (true) {
                    progress.first { it != null && it.left > 0 }
                    val end = scanner.run()
                    // After a full pass the count needs a moment to follow. A failure is not tried again in a hurry
                    // unless someone is waiting for it.
                    val failedUnseen = end == FaceScanner.End.Failed && !watched.value
                    delay(if (failedUnseen) againMillis * AFTER_FAILURE else againMillis)
                }
            } finally {
                carryOnLater()
            }
        }
    }

    /** Work in the background that found this busy has ended, so it is asked for again if none is waiting. */
    private suspend fun carryOnLater() {
        val saved = settings.settings.value ?: return
        if (!saved.wantsScan || models.state.value != ModelState.Ready) return
        if ((progress.value?.left ?: 0) > 0) quietly { work.ask(saved.facesOnlyWhileCharging, anew = false) }
    }

    /** Called by [FaceWorker]. False when it should be tried again. */
    suspend fun checkInBackground(millis: Long): Boolean {
        val saved = settings.settings.filterNotNull().first()
        if (!saved.wantsScan) return true
        val ready = withTimeoutOrNull(READY_MILLIS) {
            models.state.first { it == ModelState.Ready }
            photos.first { it != null }
        }
        // Once the model has arrived, or the app is opened, new work is asked for.
        if (ready == null) return true
        // Waiting for the app's own run would use up the time Android allows.
        return when (scanner.run(millis, wait = false)) {
            FaceScanner.End.TimeUp -> {
                quietly { work.askForMore(saved.facesOnlyWhileCharging) }
                true
            }
            FaceScanner.End.Failed -> false
            FaceScanner.End.AllChecked, FaceScanner.End.NotAllowed, FaceScanner.End.Busy -> true
        }
    }

    /** Forgets photos that are gone, soon after they are, without waiting for a charger. */
    private suspend fun tidyUp() {
        val allChecked = progress.map { it?.left == 0 }.distinctUntilChanged()
        combine(on, media.library, media.bin, media.access, allChecked) { on, library, bin, access, _ ->
            if (on && access == PhotoAccess.All && library is MediaState.Ready && bin is MediaState.Ready) {
                library.items to bin.items
            } else {
                null
            }
        }.collectLatest { seen ->
            if (seen == null) return@collectLatest
            delay(settleMillis)
            quietly { forgetGone(seen.first, seen.second) }
        }
    }

    private suspend fun forgetGone(library: List<MediaItem>, bin: List<MediaItem>) {
        val present = HashSet<Long>((library.size + bin.size) * 2)
        library.forEach { present += it.id }
        bin.forEach { present += it.id }
        val known = store.photos()
        val mounted = storage.mounted()
        val away = known.filter { it.id !in present && it.volume in mounted }
        if (away.isEmpty()) return
        // A new photo of the same size may be the lost one, moved. Once it has been read, what was said about the old
        // one has been handed on.
        val versions = known.associateBy({ it.id }, { FaceVersion(it.id, it.modifiedAtSeconds, it.model) })
        val unreadable = scanner.unreadable.value
        val unread = library.filter { !it.isVideo && !FaceScanner.isChecked(it, versions[it.id], unreadable) }
            .mapTo(HashSet()) { it.sizeBytes }
        val gone = away.filter { it.sizeBytes !in unread }
        // The two lists were not read at the same moment, so MediaStore is asked about each photo again.
        val still = storage.stillThere(gone.map { it.id }) ?: return
        val mountedStill = storage.mounted()
        if (media.access.value != PhotoAccess.All) return
        val forget = gone.filter { it.id !in still && it.volume in mountedStill }.map { it.id }
        if (forget.isNotEmpty()) store.forget(forget)
    }

    override fun turnOn() {
        settings.setFaceGroups(true)
        scope.launch {
            switch.withLock { if (settings.settings.value?.faceGroups == true) models.get() }
        }
    }

    // In the app's own scope: leaving the page must not leave half of it behind.
    override suspend fun turnOff(): Boolean = scope.async {
        settings.setFaceGroups(false)
        clear()
    }.await()

    private suspend fun clear(): Boolean = switch.withLock {
        val stopped = quietly { work.cancel() }
        scanner.running.first { !it }
        val wiped = store.wipe()
        val removed = models.remove()
        val done = stopped && wiped && removed
        if (settings.settings.value?.faceGroups == false) {
            settings.setFacesPaused(false)
            settings.setFacesOnlyWhileCharging(true)
            if (done) settings.setFacesCleared()
        }
        done
    }

    override fun confirmDownload(activity: Activity) = models.confirm(activity)

    override fun setPaused(paused: Boolean) = settings.setFacesPaused(paused)

    override fun setOnlyWhileCharging(only: Boolean) = settings.setFacesOnlyWhileCharging(only)

    override fun setWatched(watched: Boolean) {
        this.watched.value = watched
    }

    override suspend fun spaceUsed(): Long {
        var bytes = 0L
        quietly { bytes = store.bytes() + models.bytes() }
        return bytes
    }

    override suspend fun rename(personId: Long, name: String) = store.rename(personId, name)

    override suspend fun setMainPhoto(personId: Long, itemId: Long) = store.setMainPhoto(personId, itemId)

    override suspend fun join(from: Long, into: Long) = store.join(from, into)

    override suspend fun notSame(first: Long, second: Long) = store.notSame(first, second)

    override suspend fun setHidden(personId: Long, hidden: Boolean) = store.setHidden(personId, hidden)

    override suspend fun takeOut(personId: Long, itemIds: Set<Long>): FaceUndo? {
        val undo = store.takeOut(personId, itemIds)
        // These faces may belong to somebody else who is known.
        if (undo != null) scope.launch { quietly { store.placeWaiting() } }
        return undo
    }

    override suspend fun undo(change: FaceUndo) = store.undo(change)

    /** A full disk or a failing database must not end the app. True when all went well. */
    private suspend fun quietly(action: suspend () -> Unit): Boolean = try {
        action()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private companion object {
        const val KEEP_MILLIS = 5_000L
        const val READY_MILLIS = 60_000L
        const val AFTER_FAILURE = 60
    }
}
