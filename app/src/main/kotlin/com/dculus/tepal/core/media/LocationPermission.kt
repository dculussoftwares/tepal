package com.dculus.tepal.core.media

import android.Manifest.permission.ACCESS_MEDIA_LOCATION
import android.content.Context
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether Android lets Tepal see where photos were taken. */
@Singleton
class LocationPermission @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val state = MutableStateFlow(read())
    val granted: StateFlow<Boolean> = state.asStateFlow()

    /** Call when the app returns to the front: a dialog or Android's settings may have changed it. */
    fun refresh() {
        state.value = read()
    }

    private fun read() = context.checkSelfPermission(ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED
}
