package com.dculus.tepal.core.stats

import java.util.IdentityHashMap

/**
 * Stands in for an uncaught exception. Messages often hold paths, file names or URIs, so this carries the class
 * name in their place, with the same stack trace and causes.
 */
internal class StrippedThrowable(
    private val originalClass: String,
    stack: Array<StackTraceElement>,
    cause: Throwable?,
) : Throwable(originalClass, cause, false, true) {
    init {
        stackTrace = stack
    }

    override fun toString(): String = originalClass
}

private const val MAX_CAUSES = 16

/** Suppressed exceptions are left out altogether; Crashlytics does not read them. */
internal fun Throwable.withoutMessages(): Throwable {
    // A cause chain can loop back on itself.
    val seen = IdentityHashMap<Throwable, Unit>()
    val chain = generateSequence(this) { it.cause }
        .takeWhile { seen.put(it, Unit) == null }
        .take(MAX_CAUSES)
        .toList()
    return checkNotNull(
        chain.foldRight(null as Throwable?) { original, cause ->
            StrippedThrowable(original.javaClass.name, original.stackTrace, cause)
        },
    )
}

/**
 * Sits in front of Crashlytics. It only ever hands [reporter] a stripped copy, and only while [allowed]; otherwise
 * the crash goes straight to Android's own handler.
 */
internal class CrashHandler(
    private val reporter: Thread.UncaughtExceptionHandler,
    private val system: Thread.UncaughtExceptionHandler?,
    private val allowed: () -> Boolean,
) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(thread: Thread, error: Throwable) {
        // Should stripping fail, for instance out of memory, the report is lost rather than sent whole.
        val safe = if (allowed()) runCatching { error.withoutMessages() }.getOrNull() else null
        if (safe != null) reporter.uncaughtException(thread, safe) else system?.uncaughtException(thread, error)
    }
}
