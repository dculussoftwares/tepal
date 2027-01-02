package com.dculus.tepal.core.text

import android.content.Context
import com.dculus.tepal.core.models.ModelPack
import com.dculus.tepal.core.models.PlayModelPack
import com.dculus.tepal.core.media.MediaItem
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.nio.ByteBuffer
import javax.inject.Singleton
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val PACK = "textmodel"
private const val FINDER = "text/text_finder.tflite"

private val files = listOf(FINDER) + Script.entries.flatMap { listOf("text/${it.file}.tflite", "text/${it.file}.letters") }

@Module
@InstallIn(SingletonComponent::class)
internal object TextModule {
    @Provides
    @Singleton
    fun text(@ApplicationContext context: Context): TextInPhotos = DefaultTextInPhotos(
        models = PlayModelPack(context, PACK, files),
        open = { models -> photoReader(context, models) },
        compute = Dispatchers.Default,
    )

    private fun photoReader(context: Context, models: TextModels): OpenReader {
        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)
        val reader = PhotoTextReader(context.contentResolver, models, threads)
        return object : OpenReader, AutoCloseable by reader {
            override fun read(item: MediaItem, check: () -> Unit) = reader.read(item, check)
        }
    }
}

/** A reader with its models loaded. Null from [read] means that the photo cannot be opened. */
internal interface OpenReader : AutoCloseable {
    fun read(item: MediaItem, check: () -> Unit): PhotoText?
}

internal class DefaultTextInPhotos(
    override val models: ModelPack,
    private val open: (TextModels) -> OpenReader,
    private val compute: CoroutineContext,
) : TextInPhotos {
    private val one = Mutex()

    override suspend fun read(item: MediaItem): TextResult = one.withLock {
        withContext(compute) {
            val files = files() ?: return@withContext TextResult.NoModel
            try {
                // Loaded for one photo and then let go: the models and their working memory are not for idle moments.
                open(files).use { reader -> reader.read(item) { ensureActive() } }
                    ?.let(TextResult::Read) ?: TextResult.Unreadable
            } catch (_: OutOfMemoryError) {
                TextResult.NoMemory
            }
        }
    }

    private fun files(): TextModels? {
        fun file(name: String): ByteBuffer? = models.open(name)
        val finder = file(FINDER) ?: return null
        return TextModels(
            finder,
            Script.entries.associateWith { script ->
                val model = file("text/${script.file}.tflite") ?: return null
                val letters = file("text/${script.file}.letters") ?: return null
                model to lettersIn(letters)
            },
        )
    }
}
