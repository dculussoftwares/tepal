package com.dculus.tepal.feature.privateshare

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import com.dculus.tepal.core.media.MediaItem
import com.dculus.tepal.core.places.Coordinates
import java.io.File
import kotlinx.coroutines.CompletableDeferred

/** Stands in for the cleaner: a copy is a small file, and any photo can be made to fail. */
internal class FakePictures : SharePictures {
    var sees = true
    val fail = mutableMapOf<Long, Throwable>()
    val facts = mutableMapOf<Long, PhotoFacts>()
    val cleaned = mutableListOf<Long>()
    val blurred = mutableMapOf<Long, List<Oval>>()

    /** When set, cleaning waits for it. */
    var hold: CompletableDeferred<Unit>? = null

    override fun seesPlace() = sees

    override suspend fun facts(item: MediaItem): PhotoFacts =
        facts[item.id] ?: PhotoFacts.Still(Coordinates(10.0, 77.0), "TestPhone", read = true)

    override suspend fun picture(item: MediaItem, longest: Int): Bitmap = createBitmap(8, 8)

    override suspend fun clean(
        item: MediaItem,
        options: ShareOptions,
        ovals: (width: Int, height: Int) -> List<Oval>,
        folder: File,
        name: (extension: String) -> String,
    ): CleanCopy {
        hold?.await()
        fail[item.id]?.let { throw it }
        cleaned += item.id
        blurred[item.id] = ovals(100, 100)
        return CleanCopy(File(folder, name("jpg")).apply { writeText("clean") }, smaller = false)
    }
}
