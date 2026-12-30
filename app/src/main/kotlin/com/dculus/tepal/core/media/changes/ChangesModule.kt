package com.dculus.tepal.core.media.changes

import android.content.Context
import com.dculus.tepal.core.data.JournalDao
import com.dculus.tepal.core.media.MediaChanges
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ChangesModule {
    @Provides
    @Singleton
    fun defaultChanges(@ApplicationContext context: Context, journal: JournalDao): DefaultMediaChanges =
        DefaultMediaChanges(
            gateway = AndroidMediaGateway(context),
            journal = journal,
            // Lives as long as the process, so a transfer outlives its screen.
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            io = Dispatchers.IO,
            clock = System::currentTimeMillis,
        )

    @Provides
    fun mediaChanges(changes: DefaultMediaChanges): MediaChanges = changes
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface RecoveryEntryPoint {
    fun changes(): DefaultMediaChanges
}

/** Call once when the app starts. Returns at once; the work happens off the main thread. */
fun startFileRecovery(context: Context) {
    EntryPointAccessors.fromApplication(context, RecoveryEntryPoint::class.java).changes().startRecovery()
}
