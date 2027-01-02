package com.dculus.tepal.core.describe

import android.app.Activity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart

/** Finds what it is told to, while it is on. */
class FakeDescribeRepository(state: DescribeState = DescribeState.Off) : DescribeRepository {
    override val state = MutableStateFlow(state)

    /** What fits which words. */
    val found = MutableStateFlow(emptyMap<String, Described>())
    val calls = mutableListOf<String>()
    var turnsOff = true

    override fun turnOn() {
        calls += "turnOn"
    }

    override suspend fun turnOff(): Boolean {
        calls += "turnOff"
        state.value = DescribeState.Off
        return turnsOff
    }

    override fun confirmDownload(activity: Activity) {
        calls += "confirmDownload"
    }

    override fun setOnlyWhileCharging(only: Boolean) {
        calls += "setOnlyWhileCharging $only"
    }

    override suspend fun spaceUsed() = 90_000_000L

    override fun find(words: String): Flow<Described?> = combine(state, found) { state, found ->
        if (state is DescribeState.On) found[words] ?: Described() else null
    }.onStart { calls += "find $words" }

    override fun finding(examples: List<String>): Flow<List<String>> = combine(state, found) { state, found ->
        if (state is DescribeState.On) examples.filter { found[it]?.best?.isNotEmpty() == true } else emptyList()
    }
}
