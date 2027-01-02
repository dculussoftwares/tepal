package com.dculus.tepal.core.models

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import com.dculus.tepal.core.models.PackState.Failed.Reason
import com.dculus.tepal.core.models.PackState.Getting.Wait
import com.google.android.gms.tasks.Tasks
import com.google.android.play.core.assetpacks.AssetPackLocation
import com.google.android.play.core.assetpacks.AssetPackManager
import com.google.android.play.core.assetpacks.AssetPackState
import com.google.android.play.core.assetpacks.AssetPackStateUpdateListener
import com.google.android.play.core.assetpacks.AssetPackStates
import com.google.android.play.core.assetpacks.model.AssetPackErrorCode
import com.google.android.play.core.assetpacks.model.AssetPackStatus
import java.io.File
import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PlayModelPackTest {
    @get:Rule val folder = TemporaryFolder()

    private val app = ApplicationProvider.getApplicationContext<Context>()

    /** An app from Google Play, which does not have the models inside. */
    private val fromPlay = object : ContextWrapper(app) {
        override fun getAssets() = Resources.getSystem().assets
    }
    private val calls = mutableListOf<String>()
    private var listener: AssetPackStateUpdateListener? = null
    private var first: AssetPackState = pack(AssetPackStatus.PENDING)
    private var delivered = false

    private fun pack(status: Int, bytes: Long = 0, error: Int = 0) = object : AssetPackState() {
        override fun errorCode() = error
        override fun status() = status
        override fun transferProgressPercentage() = 0
        override fun updateAvailability() = 0
        override fun bytesDownloaded() = bytes
        override fun totalBytesToDownload() = 100L
        override fun availableVersionTag() = ""
        override fun installedVersionTag() = ""
        override fun name() = PACK
    }

    private val play = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AssetPackManager::class.java)) { _, method, args ->
        calls += method.name
        when (method.name) {
            "getPackLocation" -> if (!delivered) null else object : AssetPackLocation() {
                override fun packStorageMethod() = 0
                override fun assetsPath() = folder.root.path
                override fun path() = folder.root.path
            }
            "registerListener" -> null.also { listener = args[0] as AssetPackStateUpdateListener }
            "unregisterListener" -> null.also { listener = null }
            "fetch" -> Tasks.forResult(
                object : AssetPackStates() {
                    override fun totalBytes() = 100L
                    override fun packStates() = mutableMapOf(PACK to first)
                },
            )
            "showConfirmationDialog" -> Tasks.forResult(Activity.RESULT_OK)
            "removePack" -> Tasks.forResult(null).also { delivered = false }
            else -> null
        }
    } as AssetPackManager

    private val models = PlayModelPack(fromPlay, PACK, FILES) { play }

    private fun get() {
        models.get()
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    private fun tell(state: AssetPackState) = checkNotNull(listener).onStateUpdate(state)

    private fun deliver() {
        File(folder.root, "faces").mkdirs()
        File(folder.root, "faces/face_finder.tflite").writeBytes(ByteArray(3))
        File(folder.root, "faces/face_print.tflite").writeBytes(ByteArray(5))
        delivered = true
    }

    @Test
    fun `models inside the app need no Google Play`() = runBlocking {
        val inside = PlayModelPack(app, PACK, FILES) { error("Play was asked") }
        assertEquals(PackState.Missing, inside.state.value)

        inside.get()

        assertEquals(PackState.Ready, inside.state.value)
        assertTrue(checkNotNull(inside.open(FILES[1])).capacity() > 60_000_000)
        assertEquals(0L, inside.bytes())
        assertTrue(inside.remove())
        assertEquals(PackState.Missing, inside.state.value)
    }

    @Test
    fun `Play is not touched before somebody asks for the models`() = runBlocking {
        assertEquals(PackState.Missing, models.state.value)
        assertEquals(0L, models.bytes())
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun `a download is followed until the files are there`() = runBlocking {
        get()
        assertEquals(PackState.Getting(0, 100), models.state.value)
        tell(pack(AssetPackStatus.DOWNLOADING, bytes = 40))
        assertEquals(PackState.Getting(40, 100), models.state.value)
        tell(pack(AssetPackStatus.WAITING_FOR_WIFI, bytes = 40))
        assertEquals(PackState.Getting(40, 100, Wait.Wifi), models.state.value)
        tell(pack(AssetPackStatus.REQUIRES_USER_CONFIRMATION, bytes = 40))
        assertEquals(PackState.Getting(40, 100, Wait.Confirmation), models.state.value)
        deliver()
        tell(pack(AssetPackStatus.COMPLETED, bytes = 100))

        assertEquals(PackState.Ready, models.state.value)
        assertNull(listener)
        assertNotNull(models.open(FILES[0]))
        assertEquals(8L, models.bytes())
    }

    @Test
    fun `a failure says why, and asking again starts over`() {
        get()
        tell(pack(AssetPackStatus.FAILED, error = AssetPackErrorCode.INSUFFICIENT_STORAGE))
        assertEquals(PackState.Failed(Reason.NoSpace), models.state.value)

        get()
        assertEquals(PackState.Getting(0, 100), models.state.value)
    }

    @Test
    fun `removing gives up a download and ignores what Play still says`() = runBlocking {
        get()
        val late = checkNotNull(listener)

        assertTrue(models.remove())
        late.onStateUpdate(pack(AssetPackStatus.DOWNLOADING, bytes = 50))
        late.onStateUpdate(pack(AssetPackStatus.CANCELED))

        assertEquals(PackState.Missing, models.state.value)
        assertTrue("cancel" in calls && "removePack" in calls)
    }

    @Test
    fun `Play's errors become something a person can act on`() {
        assertEquals(Reason.NoNetwork, reasonFor(AssetPackErrorCode.NETWORK_ERROR))
        assertEquals(Reason.NotFromPlay, reasonFor(AssetPackErrorCode.APP_NOT_OWNED))
        assertEquals(Reason.NotFromPlay, reasonFor(AssetPackErrorCode.APP_UNAVAILABLE))
        assertEquals(Reason.Other, reasonFor(AssetPackErrorCode.INTERNAL_ERROR))
        assertEquals(Reason.Other, reasonFor(null))
    }

    private companion object {
        const val PACK = "facemodel"
        val FILES = listOf("faces/face_finder.tflite", "faces/face_print.tflite")
    }
}
