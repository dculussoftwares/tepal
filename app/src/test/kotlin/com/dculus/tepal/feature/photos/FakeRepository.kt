package com.dculus.tepal.feature.photos

import com.dculus.tepal.core.media.Album
import com.dculus.tepal.core.media.MediaRepository
import com.dculus.tepal.core.media.MediaState
import com.dculus.tepal.core.media.PhotoAccess
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow

class FakeRepository(access: PhotoAccess = PhotoAccess.All) : MediaRepository {
    override val access = MutableStateFlow(access)
    override val library = MutableStateFlow<MediaState>(MediaState.Loading)
    override val bin = MutableStateFlow<MediaState>(MediaState.Loading)
    override val albums: Flow<List<Album>> = emptyFlow()

    override fun onAccessMayHaveChanged() = Unit

    override fun refresh() = Unit
}
