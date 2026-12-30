package com.dculus.tepal.core.media

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow

/** Whether the app is on screen, so that background reading can stop when it is not. */
@Singleton
class AppVisibility @Inject constructor() {
    val visible = MutableStateFlow(false)
}
