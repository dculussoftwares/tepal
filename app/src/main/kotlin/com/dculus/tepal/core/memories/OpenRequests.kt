package com.dculus.tepal.core.memories

import com.dculus.tepal.core.media.AlbumKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow

/** A page a widget asked the app to open. */
sealed interface OpenRequest {
    data class Memory(val yearsAgo: Int) : OpenRequest

    data class Photo(val id: Long, val album: AlbumKey) : OpenRequest
}

/** Kept until the app's navigation is on screen and takes it. */
@Singleton
class OpenRequests @Inject constructor() {
    val pending = MutableStateFlow<OpenRequest?>(null)
}
