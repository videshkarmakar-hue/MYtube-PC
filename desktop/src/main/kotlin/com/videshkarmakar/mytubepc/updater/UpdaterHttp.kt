package com.videshkarmakar.mytubepc.updater

import kotlinx.coroutines.CancellationException
import okhttp3.Call
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * DNS for the updater.
 *
 * GitHub serves its release files from a handful of CDN addresses
 * (`release-assets.githubusercontent.com`). On some networks one of those addresses silently drops
 * connections while the others answer at once, and the first address DNS hands out can be the dead
 * one — which is what produced "HTTP connect timed out" even though GitHub was reachable.
 *
 * This resolver looks up every address of a host and TCP-probes them in parallel (port 443),
 * returning the reachable ones first, fastest first. Addresses that did not answer follow as a last
 * resort (in case a probe is blocked but HTTPS is allowed). Results are cached briefly; [invalidate]
 * forces a fresh probe for the next attempt.
 */
internal object ReachableDns : Dns {
    private data class Cached(val at: Long, val addresses: List<InetAddress>)

    private val cache = ConcurrentHashMap<String, Cached>()
    private const val TTL_MS = 5 * 60_000L
    private const val PROBE_TIMEOUT_MS = 2_500

    override fun lookup(hostname: String): List<InetAddress> {
        val now = System.currentTimeMillis()
        cache[hostname]?.takeIf { now - it.at < TTL_MS }?.let { return it.addresses }

        val all = try {
            InetAddress.getAllByName(hostname).toList()
        } catch (e: UnknownHostException) {
            emptyList()
        }
        if (all.isEmpty()) throw UnknownHostException("Unable to resolve host \"$hostname\"")

        val ordered = if (all.size == 1) all else orderByReachability(all)
        cache[hostname] = Cached(now, ordered)
        return ordered
    }

    fun invalidate() {
        cache.clear()
    }

    private fun orderByReachability(all: List<InetAddress>): List<InetAddress> {
        val pool = Executors.newFixedThreadPool(all.size) { runnable ->
            Thread(runnable, "mytube-dns-probe").apply { isDaemon = true }
        }
        return try {
            val started = System.nanoTime()
            val futures = all.mapIndexed { index, address ->
                pool.submit<Pair<Int, Long>?> {
                    try {
                        Socket().use { socket ->
                            socket.tcpNoDelay = true
                            socket.connect(InetSocketAddress(address, 443), PROBE_TIMEOUT_MS)
                        }
                        index to (System.nanoTime() - started)
                    } catch (_: Exception) {
                        null
                    }
                }
            }
            val deadline = started + TimeUnit.MILLISECONDS.toNanos(PROBE_TIMEOUT_MS.toLong() + 200L)
            val reachable = mutableListOf<Pair<Int, Long>>()
            futures.forEach { future ->
                val left = deadline - System.nanoTime()
                if (left > 0) {
                    try {
                        future.get(left, TimeUnit.NANOSECONDS)?.let { reachable += it }
                    } catch (_: Exception) {
                        future.cancel(true)
                    }
                } else {
                    future.cancel(true)
                }
            }
            val answered = reachable.map { it.first }.toSet()
            val live = reachable.sortedBy { it.second }.map { all[it.first] }
            val silent = all.filterIndexed { index, _ -> index !in answered }
            live + silent
        } finally {
            pool.shutdownNow()
        }
    }
}

/** Shared HTTP setup for the in-app updater. */
internal object UpdaterHttp {
    const val USER_AGENT = "MYtube-PC-Updater"

    val client: OkHttpClient = OkHttpClient.Builder()
        .dns(ReachableDns)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        // No whole-call limit: a ~100 MB installer on a slow line may take many minutes.
        // A stalled connection is caught by the per-read timeout instead.
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /** Forget old pooled connections and probe hosts again on the next try. */
    fun resetConnections() {
        ReachableDns.invalidate()
        client.connectionPool.evictAll()
    }

    /** A short, non-technical reason for a failed update request, shown in the updater screen. */
    fun friendlyMessage(error: Throwable): String {
        val chain = generateSequence(error) { it.cause }.toList()
        val raw = chain.mapNotNull { it.message }.firstOrNull { it.isNotBlank() }
        return when {
            chain.any { it is UnknownHostException } ->
                "Couldn't find GitHub. Check your internet connection and try again."
            chain.any { it is SSLException } ->
                "Couldn't make a secure connection to GitHub. Check your network or VPN and try again."
            chain.any {
                it is SocketTimeoutException || it is ConnectException || it is NoRouteToHostException ||
                    (it is IOException && it.message?.contains("timeout", ignoreCase = true) == true)
            } ->
                "Couldn't connect to GitHub's download server. Check your internet connection and try again."
            else -> raw ?: "Couldn't download the update. Check your internet connection and try again."
        }
    }
}

/** The download can never succeed as-is (for example the release has no installer asset). */
internal class FatalDownloadException(message: String) : Exception(message)

/** A transient failure: connection dropped, stalled, bad partial file, failed verification… retry. */
internal class RetryableDownloadException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * The download engine behind both update screens.
 *
 * - Reuses the `.part` file across attempts and app runs: resumes with an HTTP Range request.
 * - Retries transient failures (dead CDN address, dropped or stalled connection, bad checksum) up to
 *   [maxAttempts] times with a short backoff, probing DNS and dropping pooled connections each time.
 * - Verifies the finished file against the release's SHA-256 when GitHub provides one.
 * - Honours coroutine cancellation (`Thread.interrupt`): the active call is cancelled immediately so
 *   Pause / Resume responds at once.
 */
internal object UpdateDownloader {
    private val SHA256 = Regex("^[0-9a-fA-F]{64}$")
    private const val MAX_ATTEMPTS = 5

    /** Accepts a bare hex digest or GitHub's `sha256:<hex>` form; returns lowercase hex or null. */
    fun validSha256(value: String?): String? =
        value?.trim()?.removePrefix("sha256:")?.trim()?.lowercase()?.takeIf { SHA256.matches(it) }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun download(
        url: String,
        temporary: File,
        expectedSha256: String?,
        onProgress: (done: Long, total: Long) -> Unit,
    ) {
        temporary.parentFile?.mkdirs()
        val expected = validSha256(expectedSha256)
        var lastError: Throwable? = null

        for (attempt in 1..MAX_ATTEMPTS) {
            if (Thread.currentThread().isInterrupted) throw CancellationException("Download paused")
            if (attempt > 1) {
                try {
                    Thread.sleep(700L * (attempt - 1))
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw CancellationException("Download paused", e)
                }
                if (Thread.currentThread().isInterrupted) throw CancellationException("Download paused")
            }
            UpdaterHttp.resetConnections()
            try {
                downloadOnce(url, temporary, expected, onProgress)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: FatalDownloadException) {
                throw e
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw CancellationException("Download paused", e)
            } catch (e: Exception) {
                if (Thread.currentThread().isInterrupted) throw CancellationException("Download paused", e)
                lastError = e
            }
        }
        val error = lastError ?: IOException("Download failed.")
        throw IOException(UpdaterHttp.friendlyMessage(error), error)
    }

    private fun downloadOnce(
        url: String,
        temporary: File,
        expectedSha256: String?,
        onProgress: (done: Long, total: Long) -> Unit,
    ) {
        val already = if (temporary.isFile) temporary.length().coerceAtLeast(0L) else 0L
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", UpdaterHttp.USER_AGENT)
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
            .get()
        if (already > 0) builder.header("Range", "bytes=$already-")

        val call = UpdaterHttp.client.newCall(builder.build())
        val watcher = CancelWatcher(call).also { it.start() }
        try {
            call.execute().use { response ->
                val code = response.code
                if (code == 416 && already > 0) {
                    // The partial file no longer matches the release: start it over on the next attempt.
                    temporary.delete()
                    throw RetryableDownloadException("The partial download was out of date; starting again.")
                }
                if (code != 200 && code != 206) {
                    val message = "GitHub's download server returned an error (HTTP $code). Please try again in a moment."
                    if (code == 403 || code == 408 || code == 425 || code == 429 || code in 500..599) {
                        throw RetryableDownloadException(message)
                    }
                    throw FatalDownloadException(message)
                }

                val append = code == 206 && already > 0
                val start = if (append) already else 0L
                val contentLength = response.body.contentLength()
                val rangeTotal = response.header("Content-Range")
                    ?.let { Regex("/\\s*(\\d+)\\s*$").find(it)?.groupValues?.get(1)?.toLongOrNull() }
                val total = when {
                    rangeTotal != null && rangeTotal > 0 -> rangeTotal
                    contentLength > 0 -> start + contentLength
                    else -> -1L
                }

                response.body.byteStream().use { input ->
                    FileOutputStream(temporary, append).buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var downloaded = start
                        var reported = Long.MIN_VALUE
                        fun report() {
                            if (downloaded != reported) {
                                reported = downloaded
                                onProgress(downloaded, total)
                            }
                        }
                        report()

                        while (true) {
                            if (Thread.currentThread().isInterrupted) throw CancellationException("Download paused")
                            val count = try {
                                input.read(buffer)
                            } catch (e: IOException) {
                                if (Thread.currentThread().isInterrupted) {
                                    throw CancellationException("Download paused", e)
                                }
                                throw RetryableDownloadException("The connection was interrupted. Resuming…", e)
                            }
                            if (count < 0) break

                            output.write(buffer, 0, count)
                            downloaded += count
                            if (downloaded - reported >= 128 * 1024 || (total > 0 && downloaded >= total)) {
                                report()
                            }
                        }
                        output.flush()
                        report()

                        if (total > 0 && downloaded < total) {
                            throw RetryableDownloadException("The connection closed early. Resuming…")
                        }
                        if (total > 0 && downloaded > total) {
                            temporary.delete()
                            throw RetryableDownloadException("The download was larger than expected. Starting again.")
                        }
                    }
                }
            }
        } finally {
            watcher.finish()
        }

        if (!temporary.isFile || temporary.length() == 0L) {
            temporary.delete()
            throw RetryableDownloadException("The downloaded installer was empty.")
        }
        if (expectedSha256 != null) {
            val actual = sha256(temporary)
            if (!actual.equals(expectedSha256, ignoreCase = true)) {
                temporary.delete()
                throw RetryableDownloadException("The downloaded installer did not pass its integrity check. Downloading it again.")
            }
        }
    }

    /** Cancels the HTTP call as soon as the download's worker thread is interrupted (Pause). */
    private class CancelWatcher(private val call: Call) {
        private val worker = Thread.currentThread()
        @Volatile private var finished = false
        private val thread = Thread {
            while (!finished && !worker.isInterrupted) {
                try {
                    Thread.sleep(40)
                } catch (_: InterruptedException) {
                    break
                }
            }
            if (!finished) call.cancel()
        }.apply {
            isDaemon = true
            name = "mytube-update-cancel"
        }

        fun start() = thread.start()

        fun finish() {
            finished = true
            thread.interrupt()
        }
    }
}
