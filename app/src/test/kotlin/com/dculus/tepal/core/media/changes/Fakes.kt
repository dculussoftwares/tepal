package com.dculus.tepal.core.media.changes

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.core.data.EntryState
import com.dculus.tepal.core.data.JournalDao
import com.dculus.tepal.core.data.JournalEntry
import com.dculus.tepal.core.data.JournalTransfer
import com.dculus.tepal.core.data.TepalDatabase
import com.dculus.tepal.core.media.AlbumKey
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.media.TransferResult
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

/** The process died. Nothing after this point reaches the disk or the journal. */
class Killed : Error("killed")

/** Counts every step, and can fail one of them or kill the process there. */
class Steps {
    var count = 0
        private set
    val names = mutableListOf<String>()
    var failAt = -1
    var killAfter = -1
    var dead = false
        private set
    var failure: () -> Throwable = { IOException("injected") }

    /** Runs when the step with this name is first reached, before it happens. */
    val hooks = mutableMapOf<String, () -> Unit>()

    @Synchronized
    fun <T> run(name: String, block: () -> T): T {
        enter(name)
        val result = block()
        leave()
        return result
    }

    fun enter(name: String) {
        if (dead) throw Killed()
        hooks.remove(name)?.invoke()
        count++
        names += name
        if (count == failAt) throw failure()
    }

    fun leave() {
        if (count == killAfter) {
            dead = true
            throw Killed()
        }
    }

    fun revive() {
        dead = false
        killAfter = -1
        failAt = -1
    }
}

class FakeFile(
    var name: String,
    var volume: String,
    var relativePath: String,
    var mimeType: String,
    var bytes: ByteArray,
    var modifiedSeconds: Long = 1_000,
    var takenAtMillis: Long? = 500_000,
    var isPending: Boolean = false,
    var isTrashed: Boolean = false,
    var isFavourite: Boolean = false,
    var isOwn: Boolean = false,
    var decodable: Boolean = true,
    var hasLocation: Boolean = false,
)

class FakeGateway(val steps: Steps = Steps()) : MediaGateway {
    val files = linkedMapOf<Uri, FakeFile>()
    val volumes = mutableSetOf(PRIMARY, SD)
    val free = mutableMapOf<String, Long>()
    var readOriginal = true
    var hidesCleanly = true
    var originalUnavailable = false
    var allowFavourite = true
    var manageMedia = false
    var failTrashRequests = false
    var onOpenSource: ((Uri) -> Unit)? = null

    /** Flips a byte of everything written. */
    var corruptWrites = false

    /** Writing fails with a full disk after this many bytes. */
    var diskFullAfter = Long.MAX_VALUE
    val trashed = mutableListOf<List<Uri>>()
    val deleted = mutableListOf<List<Uri>>()
    val favourited = mutableListOf<List<Uri>>()
    var favouriteRestored = mutableListOf<List<Uri>>()
    private var nextId = 100L

    fun add(
        name: String,
        bytes: ByteArray = "bytes of $name".toByteArray(),
        volume: String = PRIMARY,
        path: String = "DCIM/Camera/",
        mimeType: String = if (name.endsWith(".mp4")) "video/mp4" else "image/jpeg",
        configure: FakeFile.() -> Unit = {},
    ): MediaItem {
        val id = nextId++
        val isVideo = mimeType.startsWith("video")
        val uri = uriOf(volume, isVideo, id)
        files[uri] = FakeFile(name, volume, path, mimeType, bytes).apply(configure)
        return MediaItem(
            id = id,
            uri = uri,
            isVideo = isVideo,
            name = name,
            mimeType = mimeType,
            album = AlbumKey(volume, path),
            albumName = path,
            takenAtMillis = 500_000,
            modifiedAtSeconds = 1_000,
            sizeBytes = bytes.size.toLong(),
            width = 1,
            height = 1,
            durationMillis = 0,
            isFavourite = files.getValue(uri).isFavourite,
        )
    }

    fun pendingFiles() = files.filterValues { it.isPending && it.isOwn }

    fun publishedCopies() = files.filterValues { !it.isPending && it.isOwn }

    private fun uriOf(volume: String, isVideo: Boolean, id: Long): Uri =
        Uri.parse("content://media/$volume/${if (isVideo) "video" else "images"}/media/$id")

    private fun requireVolume(volume: String) {
        if (volume !in volumes) throw IllegalArgumentException("Volume $volume not found")
    }

    private fun info(uri: Uri, f: FakeFile) = FileInfo(
        uri, f.name, f.volume, f.relativePath, f.mimeType, f.bytes.size.toLong(), f.modifiedSeconds,
        f.takenAtMillis, f.isPending, f.isTrashed, f.isFavourite,
    )

    override fun canManageMedia() = manageMedia

    override fun canReadOriginal() = steps.run("canReadOriginal") { readOriginal }

    override fun hidesLocationCleanly() = hidesCleanly

    override fun isVolumeAvailable(volume: String) = steps.run("isVolumeAvailable") { volume in volumes }

    override fun freeBytes(volume: String) = steps.run("freeBytes") { free[volume] }

    override fun find(uri: Uri): FileInfo? = steps.run("find") {
        requireVolume(uri.pathSegments[0])
        files[uri]?.let { info(uri, it) }
    }

    override fun findAll(uris: Collection<Uri>) = steps.run("findAll") {
        uris.filter { it.pathSegments[0] in volumes }
            .mapNotNull { uri -> files[uri]?.let { uri to info(uri, it) } }.toMap()
    }

    override fun findOwnPending(volume: String, relativePath: String) = steps.run("findOwnPending") {
        requireVolume(volume)
        pendingFiles().filterValues { it.volume == volume && it.relativePath == relativePath }
            .map { (uri, f) -> info(uri, f) }
    }

    override fun nameExists(volume: String, relativePath: String, name: String) = steps.run("nameExists") {
        files.values.any { it.volume == volume && it.relativePath == relativePath && it.name.equals(name, true) }
    }

    override fun insertPending(file: NewFile): Uri = steps.run("insertPending") {
        requireVolume(file.volume)
        val uri = uriOf(file.volume, file.isVideo, nextId++)
        files[uri] = FakeFile(
            unique(file.volume, file.relativePath, file.name), file.volume, file.relativePath, file.mimeType,
            ByteArray(0), modifiedSeconds = 9_999, takenAtMillis = file.takenAtMillis, isPending = true, isOwn = true,
        )
        uri
    }

    private fun unique(volume: String, path: String, name: String): String {
        fun taken(n: String) = files.values.any { it.volume == volume && it.relativePath == path && it.name == n }
        if (!taken(name)) return name
        val stem = name.substringBeforeLast('.')
        val extension = name.substring(stem.length)
        return generateSequence(1) { it + 1 }.map { "$stem ($it)$extension" }.first { !taken(it) }
    }

    override fun openSource(uri: Uri, original: Boolean): InputStream = steps.run("openSource") {
        onOpenSource?.invoke(uri)
        requireVolume(uri.pathSegments[0])
        if (original && originalUnavailable) throw UnsupportedOperationException("no original")
        val file = files[uri] ?: throw FileNotFoundException(uri.toString())
        // Without the original, Android blanks part of a file that is not ours.
        val content = file.bytes.clone().also { if (!original && !file.isOwn && file.hasLocation) it[0] = 0 }
        val bytes = ByteArrayInputStream(content)
        object : InputStream() {
            override fun read(): Int = throw UnsupportedOperationException()

            override fun read(b: ByteArray, off: Int, len: Int): Int = steps.run("read") {
                requireVolume(uri.pathSegments[0])
                bytes.read(b, off, minOf(len, CHUNK))
            }

            override fun close() = steps.run("closeSource") {}
        }
    }

    override fun openDestination(uri: Uri): DurableOutput = steps.run("openDestination") {
        val file = files[uri] ?: throw FileNotFoundException(uri.toString())
        file.bytes = ByteArray(0)
        object : DurableOutput() {
            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

            override fun write(b: ByteArray, off: Int, len: Int) = steps.run("write") {
                requireVolume(file.volume)
                if (file.bytes.size + len > diskFullAfter) throw IOException("write failed: ENOSPC (No space left)")
                val part = b.copyOfRange(off, off + len)
                if (corruptWrites && len > 0) part[0] = (part[0] + 1).toByte()
                file.bytes += part
            }

            override fun sync() = steps.run("sync") {}

            override fun close() = steps.run("closeDestination") {}
        }
    }

    override fun decodes(uri: Uri, isVideo: Boolean) = steps.run("decodes") { files[uri]?.decodable == true }

    override fun setModified(uri: Uri, seconds: Long) = steps.run("setModified") {
        files[uri]?.modifiedSeconds = seconds
    }

    override fun publish(uri: Uri) = steps.run("publish") {
        val file = files[uri] ?: throw FileNotFoundException(uri.toString())
        requireVolume(file.volume)
        file.isPending = false
    }

    override fun setFavourite(uri: Uri) = steps.run("setFavourite") {
        if (!allowFavourite) throw SecurityException("not allowed")
        files[uri]?.isFavourite = true
    }

    override fun deleteOwnPending(uri: Uri) = steps.run("deleteOwnPending") {
        requireVolume(uri.pathSegments[0])
        val file = files[uri]
        // As Android does: nothing matching means no access.
        if (file == null || !file.isPending || !file.isOwn) throw SecurityException("no access to $uri")
        files.remove(uri)
        Unit
    }

    private fun sender(): IntentSender = PendingIntent.getActivity(
        ApplicationProvider.getApplicationContext<Context>(), 0, Intent("test"), PendingIntent.FLAG_IMMUTABLE,
    ).intentSender

    /** What Android makes of a requested name. */
    var nameGiven: (String) -> String = { it }

    override fun rename(uri: Uri, name: String) = steps.run("rename") {
        files.getValue(uri).name = nameGiven(name)
    }

    override fun writeRequest(uri: Uri): IntentSender = sender()

    override fun trashRequest(uris: List<Uri>, trashed: Boolean): IntentSender {
        if (failTrashRequests) throw IllegalStateException("no request")
        if (trashed) this.trashed += uris else favouriteRestored += uris
        return sender()
    }

    override fun favouriteRequest(uris: List<Uri>, favourite: Boolean): IntentSender {
        favourited += uris
        return sender()
    }

    override fun deleteRequest(uris: List<Uri>): IntentSender {
        deleted += uris
        return sender()
    }

    companion object {
        const val PRIMARY = "external_primary"
        const val SD = "1a2b-3c4d"
        const val CHUNK = 4
    }
}

/** Counts journal writes as steps too, so they can fail or be the last thing that happened. */
class SteppedJournal(private val dao: JournalDao, private val steps: Steps) : JournalDao by dao {
    private suspend fun <T> write(name: String, block: suspend () -> T): T {
        steps.enter(name)
        val result = block()
        steps.leave()
        return result
    }

    override suspend fun plan(transfer: JournalTransfer, entries: List<JournalEntry>) =
        write("journal:plan") { dao.plan(transfer, entries) }

    override suspend fun update(entry: JournalEntry) =
        write("journal:${entry.state}") { dao.update(entry) }

    override suspend fun deleteEntry(id: Long) = write("journal:deleteEntry") { dao.deleteEntry(id) }

    override suspend fun deleteEntries(transferId: Long, states: List<EntryState>) =
        write("journal:deleteEntries") { dao.deleteEntries(transferId, states) }

    override suspend fun deleteTransfer(id: Long) = write("journal:deleteTransfer") { dao.deleteTransfer(id) }
}

// A simulated death ends the transfer's coroutine; that is not a crash of the test.
private val ignoreKill = CoroutineExceptionHandler { _, error -> if (error !is Killed) throw error }

class Harness(val gateway: FakeGateway = FakeGateway()) {
    val database: TepalDatabase = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        TepalDatabase::class.java,
    ).build()
    val dao = database.journal()
    val journal = SteppedJournal(dao, gateway.steps)
    val steps get() = gateway.steps
    var now = 0L

    /** A new one is what a restarted app has. */
    fun changes(requestLimit: Int = 2_000) = DefaultMediaChanges(
        gateway,
        journal,
        CoroutineScope(SupervisorJob() + Dispatchers.Default + ignoreKill),
        Dispatchers.Default,
        clock = { now += 30; now },
        requestLimit = requestLimit,
    )

    internal fun recovery() = Recovery(gateway, journal)

    suspend fun entries(): List<JournalEntry> = dao.transfers().flatMap { dao.entries(it.id) }
}

suspend fun DefaultMediaChanges.result(): TransferResult = withTimeout(10_000) { results.first() }
