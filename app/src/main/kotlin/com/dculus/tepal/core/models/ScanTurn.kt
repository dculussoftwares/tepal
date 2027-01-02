package com.dculus.tepal.core.models

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Only one model goes through the photos at a time, because each needs much memory and makes the phone warm. Face groups
 * go first: search by description waits for them, and stops between two photos when they want to start.
 */
@Singleton
class ScanTurn @Inject constructor() {
    private val lock = Mutex()
    private val goingFirst = MutableStateFlow(0)

    /** Whoever goes first is at work or about to start. The one who goes after must then end its work soon. */
    val isWanted: Boolean get() = goingFirst.value > 0

    val wanted: Flow<Boolean> = goingFirst.map { it > 0 }.distinctUntilChanged()

    suspend fun <T> first(work: suspend () -> T): T {
        goingFirst.update { it + 1 }
        return try {
            lock.withLock { work() }
        } finally {
            goingFirst.update { it - 1 }
        }
    }

    suspend fun <T> after(work: suspend () -> T): T {
        goingFirst.first { it == 0 }
        return lock.withLock { work() }
    }
}
