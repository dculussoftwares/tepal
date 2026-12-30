package com.dculus.tepal

import android.app.Application
import com.dculus.tepal.core.media.changes.startFileRecovery
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class TepalApp : Application() {
    override fun onCreate() {
        super.onCreate()
        startFileRecovery(this)
    }
}
