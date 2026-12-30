package com.dculus.tepal.core.stats

/** Where screens and features report what happened. It does nothing until the person has agreed. */
object Stats {
    @Volatile
    internal var sink: (StatsEvent) -> Unit = {}

    fun log(event: StatsEvent) = sink(event)
}
