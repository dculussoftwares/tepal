package com.dculus.tepal.core.text

import com.dculus.tepal.core.models.ModelPack
import com.dculus.tepal.core.models.PackState
import com.dculus.tepal.feature.phototext.FakeModels
import com.dculus.tepal.feature.phototext.photo
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TextInPhotosTest {
    private val pack = File("../textmodel/src/main/assets")
    private var open = 0
    private var mostOpen = 0
    private var closed = 0

    private fun text(models: ModelPack = FakeModels(), read: (check: () -> Unit) -> PhotoText?) =
        DefaultTextInPhotos(
            models,
            open = {
                mostOpen = maxOf(mostOpen, ++open)
                object : OpenReader {
                    override fun read(item: com.dculus.tepal.core.media.MediaItem, check: () -> Unit) = read(check)
                    override fun close() {
                        open--
                        closed++
                    }
                }
            },
            compute = Dispatchers.Default,
        )

    private val empty = PhotoText(emptyList())

    @Test
    fun `the models are let go after every photo, also when it goes wrong`() = runBlocking {
        assertEquals(TextResult.Read(empty), text { empty }.read(photo()))
        assertEquals(TextResult.Unreadable, text { null }.read(photo()))
        assertEquals(TextResult.NoMemory, text { throw OutOfMemoryError() }.read(photo()))
        assertEquals(3, closed)
        assertEquals(0, open)
    }

    @Test
    fun `without the files nothing is opened`() = runBlocking {
        val none = object : ModelPack by FakeModels() {
            override fun open(file: String): ByteBuffer? = null
        }
        assertEquals(TextResult.NoModel, text(none) { empty }.read(photo()))
        assertEquals(0, closed)
    }

    @Test
    fun `two photos are never read at the same time`() = runBlocking {
        val text = text {
            Thread.sleep(50)
            empty
        }
        List(3) { async { text.read(photo()) } }.forEach { it.await() }
        assertEquals(1, mostOpen)
        assertEquals(3, closed)
    }

    @Test
    fun `cancelling ends the reading and makes way for the next`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        var ended: Throwable? = null
        val endless = text { check ->
            started.complete(Unit)
            try {
                while (true) check()
            } catch (e: CancellationException) {
                ended = e
                throw e
            }
            @Suppress("UNREACHABLE_CODE")
            null
        }
        val job = launch(Dispatchers.Default) { endless.read(photo()) }
        started.await()
        job.cancelAndJoin()
        assertTrue(ended is CancellationException)
        assertEquals(0, open)
    }

    @Test
    fun `the size that is asked about is the size of the files`() {
        val files = pack.resolve("text").listFiles().orEmpty().filter { it.isFile && !it.name.startsWith(".") }
        assertEquals(9, files.size)
        assertEquals(TEXT_MODELS_BYTES, files.sumOf { it.length() })
    }

    @Test
    fun `each reader's list has its own letters and the rupee sign`() {
        for ((script, word) in mapOf(Script.Latin to "é", Script.Devanagari to "क", Script.Tamil to "க", Script.Telugu to "క")) {
            val letters = lettersIn(ByteBuffer.wrap(pack.resolve("text/${script.file}.letters").readBytes()))
            assertEquals("", letters.first())
            assertEquals(" ", letters.last())
            assertTrue("$script", word in letters && "7" in letters && "₹" in letters)
        }
    }

    @Test
    fun `what was read does not show when it is written to a log by mistake`() {
        val secret = PhotoText(listOf(listOf(TextLine("PIN 1234", box(0, 0, 1, 1), 1f))))
        assertEquals("PhotoText(1 lines)", secret.toString())
        assertEquals("text", "text".takeIf { "1234" !in TextResult.Read(secret).toString() })
        assertEquals(PackState.Ready, FakeModels().state.value)
    }
}
