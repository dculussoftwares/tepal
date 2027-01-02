package com.dculus.tepal.feature.swipe

import android.content.Context
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The storage that is there right now: the phone, and an SD card while it is in. */
class Volumes internal constructor(val mounted: () -> Set<String>) {
    @Inject constructor(@ApplicationContext context: Context) : this({ MediaStore.getExternalVolumeNames(context) })
}
