package com.dculus.tepal.core.stats

import java.io.FileNotFoundException
import java.io.PrintWriter
import java.io.StringWriter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class CrashSanitizerTest {
    private val secret = "/storage/emulated/0/DCIM/Holiday with Sam/IMG_1.jpg"

    private fun Throwable.everythingPrinted() = StringWriter().also { printStackTrace(PrintWriter(it)) }.toString()

    private fun Throwable.chain() = generateSequence(this) { it.cause }.toList()

    private fun assertNothingPersonal(error: Throwable) {
        val text = error.everythingPrinted() + error.chain().joinToString { "${it.message} ${it.localizedMessage} $it" }
        listOf("Holiday", "IMG_1", "/storage", "content://").forEach { assertFalse(text, it in text) }
    }

    @Test
    fun `keeps class names and stack traces, and drops every message down the chain`() {
        val root = FileNotFoundException(secret)
        val middle = SecurityException("content://media/external/images/media/12", root)
        val top = RuntimeException("Unable to open $secret", middle)

        val safe = top.withoutMessages()

        assertNothingPersonal(safe)
        assertEquals(
            listOf("java.lang.RuntimeException", "java.lang.SecurityException", "java.io.FileNotFoundException"),
            safe.chain().map { it.message },
        )
        top.chain().zip(safe.chain()).forEach { (before, after) -> assertArrayEquals(before.stackTrace, after.stackTrace) }
    }

    @Test
    fun `drops suppressed exceptions, wherever they hang`() {
        val cause = IllegalStateException(secret).apply { addSuppressed(FileNotFoundException(secret)) }
        val top = RuntimeException(cause).apply { addSuppressed(FileNotFoundException(secret)) }

        val safe = top.withoutMessages()

        assertNothingPersonal(safe)
        assertEquals(0, safe.suppressed.size)
    }

    @Test
    fun `a message made up by getMessage is dropped too`() {
        val sneaky = object : RuntimeException() {
            override val message: String get() = secret
            override fun toString() = secret
        }

        assertNothingPersonal(sneaky.withoutMessages())
    }

    @Test
    fun `ends a cause chain that loops`() {
        val first = RuntimeException(secret)
        val second = IllegalStateException(secret, first)
        first.initCause(second)

        val safe = first.withoutMessages()

        assertEquals(2, safe.chain().take(10).size)
        assertNothingPersonal(safe)
    }

    @Test
    fun `ends a very long chain`() {
        val long = (1..1000).fold(RuntimeException(secret)) { cause, _ -> RuntimeException(secret, cause) }

        assertEquals(16, long.withoutMessages().chain().size)
    }

    private val reported = mutableListOf<Throwable>()
    private val system = mutableListOf<Throwable>()

    private fun handler(allowed: Boolean) =
        CrashHandler({ _, e -> reported += e }, { _, e -> system += e }, { allowed })

    @Test
    fun `Crashlytics only ever gets the stripped copy`() {
        handler(allowed = true).uncaughtException(Thread.currentThread(), FileNotFoundException(secret))

        assertNothingPersonal(reported.single())
        assertNull(system.firstOrNull())
    }

    @Test
    fun `without consent the crash goes to Android alone`() {
        val error = FileNotFoundException(secret)

        handler(allowed = false).uncaughtException(Thread.currentThread(), error)

        assertSame(error, system.single())
        assertEquals(emptyList<Throwable>(), reported)
    }

    @Test
    fun `an exception that cannot be stripped is not reported`() {
        val broken = object : RuntimeException(secret) {
            override val cause: Throwable get() = error("no")
        }

        handler(allowed = true).uncaughtException(Thread.currentThread(), broken)

        assertSame(broken, system.single())
        assertEquals(emptyList<Throwable>(), reported)
    }
}
