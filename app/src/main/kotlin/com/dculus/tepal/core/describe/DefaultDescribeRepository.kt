package com.dculus.tepal.core.describe

import android.app.Activity
import com.dculus.tepal.core.data.MeaningVersion
import com.dculus.tepal.core.data.PhotoMeaningDao
import com.dculus.tepal.core.data.Settings
import com.dculus.tepal.core.data.SettingsStore
import com.dculus.tepal.core.describe.DescribeState.On.Activity as Doing
import com.dculus.tepal.core.faces.FaceStorage
import com.dculus.tepal.core.faces.PowerState
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import com.dculus.tepal.core.models.ModelPack
import com.dculus.tepal.core.models.PackState
import com.dculus.tepal.core.models.ScanTurn
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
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
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Works as `DefaultFaceRepository` does, with one thing to know about each photo instead of people. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DefaultDescribeRepository(
    private val settings: SettingsStore,
    private val media: MediaRepository,
    private val visible: StateFlow<Boolean>,
    private val dao: PhotoMeaningDao,
    /** Overwrites what was deleted in the database's files. False if something is left. */
    private val scrub: suspend () -> Boolean,
    private val pack: ModelPack,
    private val work: DescribeWork,
    private val storage: FaceStorage,
    /** Listened to only while the app is on screen and this is on. */
    private val power: Flow<PowerState>,
    openPhotos: () -> PhotoReader?,
    private val openWords: () -> WordReader?,
    cool: suspend () -> Unit,
    private val scope: CoroutineScope,
    private val compute: CoroutineDispatcher,
    scan: CoroutineDispatcher,
    now: () -> Long,
    private val turn: ScanTurn,
    private val settleMillis: Long = 2_000,
    private val againMillis: Long = 1_000,
) : DescribeRepository {
    private data class Progress(val total: Int, val left: Int)

    private val on = settings.settings.map { it?.describe == true }.distinctUntilChanged()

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

    private val scanner = PhotoScanner(
        photos = { photos.value.orEmpty() },
        allowed = { settings.settings.value?.describe == true && pack.state.value == PackState.Ready },
        known = { dao.versions().first() },
        open = openPhotos,
        save = dao::save,
        cool = cool,
        work = scan,
        now = now,
        turn = turn,
    )

    private val progress: StateFlow<Progress?> = on.flatMapLatest { on ->
        if (!on) flowOf(null) else combine(photos, versions(), scanner.unreadable) { photos, versions, unreadable ->
            val known = versions.associateByTo(HashMap(versions.size * 2), MeaningVersion::id)
            photos?.let { Progress(it.size, it.count { item -> !PhotoScanner.isChecked(item, known[item.id], unreadable) }) }
        }.conflate()
    }.distinctUntilChanged().flowOn(compute).stateIn(scope, SharingStarted.Eagerly, null)

    /** A database that cannot be read means nothing is known, not a crash. */
    private fun versions(): Flow<List<MeaningVersion>> = dao.versions().catch { emit(emptyList()) }

    /** The app is on screen and the battery allows it. */
    private val openAndPowered: Flow<Boolean> = combine(
        visible,
        settings.settings.map { it?.takeIf(Settings::describe)?.describeOnlyWhileCharging }.distinctUntilChanged(),
    ) { visible, onlyWhileCharging -> onlyWhileCharging.takeIf { visible } }
        .flatMapLatest { only -> if (only == null) flowOf(false) else power.map { it.allows(only) } }
        .distinctUntilChanged()

    override val state: StateFlow<DescribeState> = combine(
        settings.settings,
        pack.state,
        progress,
        scanner.running,
        turn.wanted,
    ) { settings, pack, progress, running, facesFirst ->
        when {
            settings == null -> DescribeState.Unknown
            !settings.describe -> DescribeState.Off
            pack != PackState.Ready -> DescribeState.Getting(pack)
            progress == null -> DescribeState.Unknown
            else -> DescribeState.On(
                checked = progress.total - progress.left,
                total = progress.total,
                activity = when {
                    progress.left == 0 -> Doing.Done
                    running -> Doing.Running
                    facesFirst -> Doing.WaitingForFaces
                    settings.describeOnlyWhileCharging -> Doing.WaitingForCharger
                    else -> Doing.WaitingForBattery
                },
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, DescribeState.Unknown)

    private val searchable = combine(on, pack.state) { on, pack -> on && pack == PackState.Ready }.distinctUntilChanged()

    /** In memory only while somebody searches, and a few seconds more. Null while this is off. */
    private val table: Flow<Table?> = searchable.flatMapLatest { ready ->
        if (!ready) flowOf<Table?>(null) else flow {
            var table = Table.Empty
            versions().conflate().collect { rows ->
                val known = rows.filter { it.known && it.model == PhotoScanner.MODEL }.map { FileVersion(it.id, it.modifiedAtSeconds) }
                table = table.becoming(known, ::meanings)
                emit(table)
                // While photos are being checked there is more to add every few seconds.
                delay(againMillis)
            }
        }
    }.distinctUntilChanged().flowOn(compute).shareIn(scope, whileSearching(), replay = 1)

    private val words: Flow<WordReader?> = searchable.flatMapLatest { ready ->
        if (!ready) flowOf<WordReader?>(null) else flow {
            val reader = try {
                openWords()?.let(::OneAtATime)
            } catch (_: Exception) {
                null
            }
            try {
                emit(reader)
                awaitCancellation()
            } finally {
                reader?.close()
            }
        }
    }.flowOn(compute).shareIn(scope, whileSearching(), replay = 1)

    private fun whileSearching() = SharingStarted.WhileSubscribed(KEEP_MILLIS, replayExpirationMillis = 0)

    private suspend fun meanings(of: List<FileVersion>): Map<FileVersion, ByteArray> = try {
        dao.some(of.map { it.id }, PhotoScanner.MODEL).mapNotNull { row ->
            row.meaning?.let { FileVersion(row.id, row.modifiedAtSeconds) to it }
        }.toMap()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyMap()
    }

    override fun find(words: String): Flow<Described?> = asked(listOf(words)) { table, wanted, photos ->
        wanted.single()?.let { table.find(it, photos) }
    }

    override fun finding(examples: List<String>): Flow<List<String>> = asked(examples) { table, wanted, photos ->
        examples.filterIndexed { i, _ ->
            val found = wanted[i]?.let { table.find(it, photos) }
            // For wide words such as "food" even good photos are seldom the best ones, but there are several.
            found != null && (found.best.isNotEmpty() || found.maybe.size >= ENOUGH_MAYBES)
        }
    }.map { it.orEmpty() }

    /** Reads [texts] once, then answers again with every change. Null while this is off. */
    private fun <T : Any> asked(
        texts: List<String>,
        answer: (Table, List<Wanted?>, List<MediaItem>) -> T?,
    ): Flow<T?> {
        val wanted = words.map { reader -> reader?.let { texts.map { text -> it.tryRead(text) } } }
        return combine(table, wanted, photos) { table, wanted, photos ->
            if (table == null || wanted == null || photos == null) null else answer(table, wanted, photos)
        }.conflate().distinctUntilChanged().flowOn(compute)
    }

    private fun WordReader.tryRead(text: String): Wanted? = try {
        read(text)
    } catch (_: Exception) {
        null
    }

    /** Turning on and off do not overlap. */
    private val switch = Mutex()

    init {
        scope.launch {
            val saved = settings.settings.filterNotNull().first()
            when {
                saved.describe -> pack.get()
                // Turning it off did not finish last time.
                saved.describeToClear -> clear()
            }
        }
        scope.launch { askForWork() }
        scope.launch { checkWhileOpen() }
        scope.launch { tidyUp() }
    }

    private sealed interface Plan {
        data object None : Plan

        /** [waiting] is here so that new photos lead to asking again. */
        data class Ask(val onlyWhileCharging: Boolean, val waiting: Boolean) : Plan
    }

    private suspend fun askForWork() {
        var asked: Boolean? = null
        combine(settings.settings, pack.state, progress) { settings, pack, progress ->
            when {
                settings == null -> null
                !settings.describe -> Plan.None
                pack != PackState.Ready || progress == null -> null
                else -> Plan.Ask(settings.describeOnlyWhileCharging, progress.left > 0)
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

    private suspend fun checkWhileOpen() {
        combine(openAndPowered, searchable) { powered, ready -> powered && ready }.distinctUntilChanged().collectLatest { wanted ->
            if (!wanted) return@collectLatest
            try {
                while (true) {
                    progress.first { it != null && it.left > 0 }
                    val end = scanner.run()
                    // After a full pass the count needs a moment to follow. A failure is not tried again in a hurry.
                    delay(if (end == PhotoScanner.End.Failed) againMillis * AFTER_FAILURE else againMillis)
                }
            } finally {
                carryOnLater()
            }
        }
    }

    /** Work in the background that found this busy has ended, so it is asked for again if none is waiting. */
    private suspend fun carryOnLater() {
        val saved = settings.settings.value ?: return
        if (!saved.describe || pack.state.value != PackState.Ready) return
        if ((progress.value?.left ?: 0) > 0) quietly { work.ask(saved.describeOnlyWhileCharging, anew = false) }
    }

    /** Called by [DescribeWorker]. False when it should be tried again. */
    suspend fun checkInBackground(millis: Long): Boolean {
        val saved = settings.settings.filterNotNull().first()
        if (!saved.describe) return true
        val ready = withTimeoutOrNull(READY_MILLIS) {
            pack.state.first { it == PackState.Ready }
            photos.first { it != null }
        }
        // Once the model has arrived, or the app is opened, new work is asked for.
        if (ready == null) return true
        return when (scanner.run(millis, wait = false)) {
            PhotoScanner.End.TimeUp, PhotoScanner.End.GaveWay -> {
                quietly { work.askForMore(saved.describeOnlyWhileCharging) }
                true
            }
            PhotoScanner.End.Failed -> false
            PhotoScanner.End.AllChecked, PhotoScanner.End.NotAllowed, PhotoScanner.End.Busy -> true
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
            quietly { forgetGone(seen.first + seen.second) }
        }
    }

    private suspend fun forgetGone(present: List<MediaItem>) {
        val ids = present.mapTo(HashSet(present.size * 2)) { it.id }
        val mounted = storage.mounted()
        val away = dao.versions().first().filter { it.id !in ids && it.volume in mounted }
        if (away.isEmpty()) return
        // The two lists were not read at the same moment, so MediaStore is asked about each photo again.
        val still = storage.stillThere(away.map { it.id }) ?: return
        val mountedStill = storage.mounted()
        if (media.access.value != PhotoAccess.All) return
        away.filter { it.id !in still && it.volume in mountedStill }.map { it.id }.chunked(AT_ONCE).forEach { dao.remove(it) }
    }

    override fun turnOn() {
        settings.setDescribe(true)
        scope.launch {
            switch.withLock { if (settings.settings.value?.describe == true) pack.get() }
        }
    }

    // In the app's own scope: leaving the page must not leave half of it behind.
    override suspend fun turnOff(): Boolean = scope.async {
        settings.setDescribe(false)
        clear()
    }.await()

    private suspend fun clear(): Boolean = switch.withLock {
        val stopped = quietly { work.cancel() }
        scanner.running.first { !it }
        var wiped = false
        quietly {
            dao.clear()
            wiped = scrub()
        }
        val removed = pack.remove()
        val done = stopped && wiped && removed
        if (settings.settings.value?.describe == false) {
            settings.setDescribeOnlyWhileCharging(true)
            if (done) settings.setDescribeCleared()
        }
        done
    }

    override fun confirmDownload(activity: Activity) = pack.confirm(activity)

    override fun setOnlyWhileCharging(only: Boolean) = settings.setDescribeOnlyWhileCharging(only)

    override suspend fun spaceUsed(): Long {
        var bytes = 0L
        quietly { bytes = dao.bytes() + pack.bytes() }
        return bytes
    }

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
        const val ENOUGH_MAYBES = 4
        const val AT_ONCE = 500
    }
}

/** Two searches may overlap for a moment, and one may still be reading when the last page that searches closes. */
private class OneAtATime(private val reader: WordReader) : WordReader {
    private var closed = false

    @Synchronized
    override fun read(words: String): Wanted {
        check(!closed) { "Closed" }
        return reader.read(words)
    }

    @Synchronized
    override fun close() {
        closed = true
        reader.close()
    }
}
