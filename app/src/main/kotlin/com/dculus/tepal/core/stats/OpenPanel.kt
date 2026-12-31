package com.dculus.tepal.core.stats

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Usage statistics to Dculus's own OpenPanel, through the first-party route on tepal.dculus.com. No ID is made or
 * sent, and nothing is stored: an event that cannot be sent now is lost.
 */
internal class OpenPanel(
    private val appVersion: String,
    private val send: (String) -> Unit,
    private val executor: Executor = background(),
    private val now: () -> Instant = Instant::now,
) {
    /** On only while usage statistics are chosen. An event still waiting when it goes off is dropped. */
    @Volatile
    var enabled = false

    fun log(event: StatsEvent) {
        if (!enabled) return
        val body = body(event.payload(), now())
        executor.execute {
            if (!enabled) return@execute
            try {
                send(body)
            } catch (_: IOException) {
                // Offline or refused. Statistics are not worth keeping the phone awake for.
            }
        }
    }

    /** Every value is one of our own constants or the app's version, so none needs escaping. */
    private fun body(payload: Payload, at: Instant): String {
        val properties = mapOf("platform" to "android", "app_version" to appVersion) +
            payload.params +
            ("__timestamp" to at.truncatedTo(ChronoUnit.MILLIS).toString())
        val json = properties.entries.joinToString(",") { (key, value) -> "\"$key\":\"$value\"" }
        return """{"type":"track","payload":{"name":"${payload.name}","properties":{$json}}}"""
    }

    private companion object {
        /** More than this waiting means the network is stuck: the oldest go. */
        const val WAITING = 100
        const val IDLE_SECONDS = 30L

        fun background(): Executor = ThreadPoolExecutor(
            1,
            1,
            IDLE_SECONDS,
            TimeUnit.SECONDS,
            LinkedBlockingQueue(WAITING),
            ThreadPoolExecutor.DiscardOldestPolicy(),
        ).apply { allowCoreThreadTimeOut(true) }
    }
}

private const val ORIGIN = "https://tepal.dculus.com"

/** The `tepal` project's client, shared with the website. Public: it can only write events. */
private const val CLIENT_ID = "40210523-757d-49f1-9906-7d3c13b0e0ad"
private const val TIMEOUT_MILLIS = 10_000

internal fun postToOpenPanel(body: String, userAgent: String) {
    val connection = URL("$ORIGIN/_e/track").openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "POST"
        connection.instanceFollowRedirects = false
        connection.connectTimeout = TIMEOUT_MILLIS
        connection.readTimeout = TIMEOUT_MILLIS
        connection.doOutput = true
        connection.setRequestProperty("content-type", "application/json")
        connection.setRequestProperty("openpanel-client-id", CLIENT_ID)
        connection.setRequestProperty("origin", ORIGIN)
        connection.setRequestProperty("user-agent", userAgent)
        connection.outputStream.use { it.write(body.toByteArray()) }
        connection.responseCode
    } finally {
        connection.disconnect()
    }
}

/** Sends usage statistics to OpenPanel too. Everything else is [firebase]'s. */
internal class WithOpenPanel(
    private val firebase: StatsBackend,
    private val openPanel: OpenPanel,
) : StatsBackend by firebase {
    override fun apply(choices: ConsentChoices) {
        openPanel.enabled = choices.usageStatistics
        firebase.apply(choices)
    }

    override fun forgetAnalytics() {
        openPanel.enabled = false
        firebase.forgetAnalytics()
    }

    override fun log(event: StatsEvent) {
        firebase.log(event)
        openPanel.log(event)
    }
}
