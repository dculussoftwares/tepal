package com.dculus.tepal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/**
 * Stops these view models and waits until nothing of theirs runs any more. Needed before `Dispatchers.resetMain()` when
 * their work happens on other threads: Main must not be in use while it is changed.
 */
fun Iterable<ViewModel>.finish() = runBlocking {
    withTimeout(10_000) { forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }
}
