package com.streamhub.pocket.downloads.engine

import com.streamhub.pocket.downloads.api.DownloadEngine
import com.streamhub.pocket.downloads.api.DownloadJob
import com.streamhub.pocket.downloads.api.DownloadJobRepository
import com.streamhub.pocket.downloads.api.DownloadJobState
import com.streamhub.pocket.downloads.api.DownloadMediaKind
import com.streamhub.pocket.downloads.api.DownloadProgress
import com.streamhub.pocket.downloads.api.DownloadRequest
import com.streamhub.pocket.downloads.api.DownloadResult
import com.streamhub.pocket.downloads.api.EngineSupport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap

/** Resolves an app-owned destination directory. Implementations must not return arbitrary paths. */
fun interface DownloadDestinationResolver {
    fun resolve(destinationId: String): File?
}

/**
 * Progressive HTTP(S) transfer engine.
 *
 * Resumes only when the partial file has a strong validator (ETag or Last-Modified), uses
 * If-Range, validates 206 Content-Range, and restarts from byte zero when the server cannot
 * prove that the representation is unchanged. Adaptive HLS/DASH remains Media3's responsibility.
 */
class DirectHttpEngine(
    private val destinations: DownloadDestinationResolver,
    private val repository: DownloadJobRepository,
    private val connectTimeoutMillis: Int = 15_000,
    private val readTimeoutMillis: Int = 30_000,
    private val maxRedirects: Int = 5,
    private val connectionFactory: (URL) -> HttpURLConnection = {
        it.openConnection() as HttpURLConnection
    }
) : DownloadEngine {
    override val id: String = "direct-http"
    override val priority: Int = 50

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val workers = ConcurrentHashMap<String, Job>()
    private val requests = ConcurrentHashMap<String, DownloadRequest>()
    private val paused = ConcurrentHashMap.newKeySet<String>()
    private val cancelled = ConcurrentHashMap.newKeySet<String>()

    override fun supportFor(request: DownloadRequest): EngineSupport {
        if (request.mediaKind != DownloadMediaKind.PROGRESSIVE &&
            request.mediaKind != DownloadMediaKind.AUDIO
        ) return EngineSupport.Unsupported("Direct HTTP supports progressive files and audio only.")
        val uri = runCatching { URI(request.sourceUri) }.getOrNull()
            ?: return EngineSupport.Unsupported("The source URL is invalid.")
        if (uri.userInfo != null) {
            return EngineSupport.Unsupported("Credentials must not be embedded in the source URL.")
        }
        val scheme = uri.scheme?.lowercase()
        if (uri.host.isNullOrBlank()) {
            return EngineSupport.Unsupported("The source URL must include a valid host.")
        }
        if (scheme != "https" && scheme != "http") {
            return EngineSupport.Unsupported("Only HTTP and HTTPS URLs are supported.")
        }
        if (scheme == "http" && !request.allowInsecureHttp) {
            return EngineSupport.Unsupported("HTTP has not been explicitly allowed.")
        }
        if (request.credentialReference != null) {
            return EngineSupport.Unsupported("Credential references need a trusted credential adapter.")
        }
        return EngineSupport.Supported(score = 20)
    }

    override suspend fun enqueue(request: DownloadRequest): DownloadResult {
        when (val support = supportFor(request)) {
            is EngineSupport.Unsupported -> return DownloadResult.Rejected("unsupported_request", support.reason)
            is EngineSupport.Supported -> Unit
        }
        val destination = destinations.resolve(request.destinationId)
            ?: return DownloadResult.Rejected("destination_unavailable", "The selected download destination is unavailable.")
        if (!destination.exists() && !destination.mkdirs()) {
            return DownloadResult.Rejected("destination_unavailable", "The download destination could not be created.")
        }
        if (!destination.isDirectory || !destination.canWrite()) {
            return DownloadResult.Rejected("destination_unwritable", "The download destination is not writable.")
        }
        if (repository.get(request.jobId) != null || workers.containsKey(request.jobId)) {
            return DownloadResult.Rejected("duplicate_job", "A download with this job id already exists.")
        }
        requests[request.jobId] = request
        val job = DownloadJob(request, id, DownloadJobState.QUEUED)
        repository.upsert(job)
        startWorker(request)
        return DownloadResult.Accepted(job)
    }

    override suspend fun pause(jobId: String): Boolean {
        val request = requests[jobId] ?: return false
        if (!workers.containsKey(jobId)) return false
        paused.add(jobId)
        workers[jobId]?.cancelAndJoin()
        repository.upsert(DownloadJob(request, id, DownloadJobState.PAUSED, currentProgress(request)))
        return true
    }

    override suspend fun resume(jobId: String): Boolean {
        val request = requests[jobId] ?: return false
        if (workers.containsKey(jobId)) return false
        paused.remove(jobId)
        cancelled.remove(jobId)
        repository.upsert(DownloadJob(request, id, DownloadJobState.QUEUED, currentProgress(request)))
        startWorker(request)
        return true
    }

    override suspend fun cancel(jobId: String): Boolean {
        val request = requests[jobId] ?: return false
        cancelled.add(jobId)
        paused.remove(jobId)
        workers[jobId]?.cancelAndJoin()
        val files = filesFor(request)
        if (files != null) {
            withContext(Dispatchers.IO) {
                files.part.delete()
                files.metadata.delete()
            }
        }
        workers.remove(jobId)
        requests.remove(jobId)
        repository.upsert(DownloadJob(request, id, DownloadJobState.CANCELLED))
        return true
    }

    override suspend fun retry(jobId: String): DownloadResult {
        val request = requests[jobId]
            ?: return DownloadResult.Rejected("job_not_found", "The download job is not available to retry.")
        if (workers.containsKey(jobId)) {
            return DownloadResult.Rejected("job_running", "The download is already running.")
        }
        cancelled.remove(jobId)
        paused.remove(jobId)
        repository.upsert(DownloadJob(request, id, DownloadJobState.QUEUED, currentProgress(request)))
        startWorker(request)
        return DownloadResult.Accepted(DownloadJob(request, id, DownloadJobState.QUEUED))
    }

    private fun startWorker(request: DownloadRequest) {
        val worker = scope.launch(start = CoroutineStart.LAZY) {
            val running = DownloadJob(request, id, DownloadJobState.RUNNING, currentProgress(request))
            repository.upsert(running)
            try {
                transferWithRetry(request)
            } catch (cancel: CancellationException) {
                if (cancelled.contains(request.jobId)) {
                    repository.upsert(DownloadJob(request, id, DownloadJobState.CANCELLED))
                } else if (paused.contains(request.jobId)) {
                    repository.upsert(DownloadJob(request, id, DownloadJobState.PAUSED, currentProgress(request)))
                } else {
                    repository.upsert(DownloadJob(request, id, DownloadJobState.FAILED,
                        currentProgress(request), "interrupted", "The transfer was interrupted."))
                }
                throw cancel
            } catch (error: Exception) {
                repository.upsert(DownloadJob(request, id, DownloadJobState.FAILED,
                    currentProgress(request), "transfer_failed", error.message ?: "The transfer failed."))
            } finally {
                workers.remove(request.jobId)
            }
        }
        workers[request.jobId] = worker
        worker.start()
    }

    private suspend fun transferWithRetry(request: DownloadRequest) {
        var lastError: IOException? = null
        repeat(MAX_AUTOMATIC_ATTEMPTS) { attempt ->
            try {
                transfer(request)
                return
            } catch (error: IOException) {
                if (error is DownloadHttpException && !error.retryable) throw error
                lastError = error
                if (attempt < MAX_AUTOMATIC_ATTEMPTS - 1) delay(RETRY_BASE_DELAY_MILLIS * (1L shl attempt))
            }
        }
        throw lastError ?: IOException("The transfer failed after automatic retries.")
    }

    private suspend fun transfer(request: DownloadRequest) = withContext(Dispatchers.IO) {
        val files = filesFor(request) ?: throw IOException("The download destination is unavailable.")
        val metadata = loadMetadata(files.metadata)
        var offset = if (files.part.isFile) files.part.length() else 0L
        var validator = metadata.getProperty("validator").orEmpty()
        if (offset > 0 && validator.isBlank()) {
            files.part.delete()
            offset = 0
        }

        var current = URL(request.sourceUri)
        var redirects = 0
        var connection: HttpURLConnection
        while (true) {
            connection = connectionFactory(current)
            connection.instanceFollowRedirects = false
            connection.connectTimeout = connectTimeoutMillis
            connection.readTimeout = readTimeoutMillis
            connection.setRequestProperty("Accept-Encoding", "identity")
            if (offset > 0 && validator.isNotBlank()) {
                connection.setRequestProperty("Range", "bytes=$offset-")
                connection.setRequestProperty("If-Range", validator)
            }
            val status = connection.responseCode
            if (status in REDIRECT_CODES) {
                val location = connection.getHeaderField("Location")
                    ?: run { connection.disconnect(); throw IOException("Redirect response did not include a location.") }
                if (++redirects > maxRedirects) {
                    connection.disconnect()
                    throw IOException("The source exceeded the redirect limit.")
                }
                val next = URL(current, location)
                if (current.protocol == "https" && next.protocol != "https") {
                    connection.disconnect()
                    throw IOException("HTTPS redirects cannot downgrade to HTTP.")
                }
                if (next.protocol != "https" && next.protocol != "http") {
                    connection.disconnect()
                    throw IOException("The source redirected to an unsupported protocol.")
                }
                connection.disconnect()
                current = next
                continue
            }
            break
        }

        connection.useConnection {
            val status = it.responseCode
            val responseEtag = it.getHeaderField("ETag").orEmpty()
            val responseModified = it.getHeaderField("Last-Modified").orEmpty()
            val responseValidator = responseEtag.takeIf { value -> value.isNotBlank() && !value.startsWith("W/") }
                ?: responseModified

            val append = offset > 0 && status == HttpURLConnection.HTTP_PARTIAL &&
                responseValidator.isNotBlank() && responseValidator == validator &&
                DirectHttpProtocol.contentRangeStartsAt(it.getHeaderField("Content-Range"), offset)

            if (offset > 0 && !append) {
                files.part.delete()
                offset = 0
            }
            if (status != HttpURLConnection.HTTP_OK && status != HttpURLConnection.HTTP_PARTIAL) {
                val retryable = status == 408 || status == 429 || status in 500..599
                throw DownloadHttpException("The server returned HTTP $status.", retryable)
            }
            if (status == HttpURLConnection.HTTP_PARTIAL && !append) {
                throw DownloadHttpException("The server returned an invalid partial response.", false)
            }
            val contentType = it.contentType.orEmpty().lowercase()
            if (contentType.startsWith("text/html")) {
                throw DownloadHttpException("The URL returned a web page, not a downloadable media file.", false)
            }
            if (status == HttpURLConnection.HTTP_OK && offset == 0L && it.getHeaderField("Content-Range") != null) {
                throw IOException("The server returned an unexpected partial range.")
            }

            val expected = it.getHeaderFieldLong("Content-Length", -1L)
            val total = if (append && expected >= 0) offset + expected else expected
            saveMetadata(files.metadata, responseValidator)
            var downloaded = offset
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            it.inputStream.use { input ->
                FileOutputStream(files.part, append).buffered().use { output ->
                    var lastPersisted = downloaded
                    while (true) {
                        ensureActiveTransfer(request.jobId)
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        if (request.maxBytes != null && downloaded > request.maxBytes) {
                            throw IOException("The download exceeded its configured size limit.")
                        }
                        if (downloaded - lastPersisted >= PROGRESS_WRITE_INTERVAL) {
                            lastPersisted = downloaded
                            val percent = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else null
                            repository.upsert(DownloadJob(request, id, DownloadJobState.RUNNING,
                                DownloadProgress(downloaded, total.takeIf { value -> value >= 0 }, percent)))
                        }
                    }
                    output.flush()
                }
            }
            if (total >= 0 && downloaded - (if (append) offset else 0L) != expected) {
                throw IOException("The server closed the connection before the file was complete.")
            }
            if (!files.part.renameTo(files.complete)) {
                files.part.copyTo(files.complete, overwrite = true)
                files.part.delete()
            }
            files.metadata.delete()
            repository.upsert(DownloadJob(request, id, DownloadJobState.COMPLETED,
                DownloadProgress(downloaded, downloaded, 100)))
        }
    }

    private fun ensureActiveTransfer(jobId: String) {
        if (paused.contains(jobId) || cancelled.contains(jobId)) throw CancellationException("Transfer stopped.")
    }

    private suspend fun currentProgress(request: DownloadRequest): DownloadProgress {
        val files = filesFor(request) ?: return DownloadProgress(0)
        val bytes = withContext(Dispatchers.IO) { files.part.takeIf { it.exists() }?.length() ?: 0L }
        return DownloadProgress(bytes)
    }

    private fun filesFor(request: DownloadRequest): TransferFiles? {
        val root = destinations.resolve(request.destinationId) ?: return null
        val safeId = MessageDigest.getInstance("SHA-256")
            .digest(request.jobId.toByteArray()).joinToString("") { "%02x".format(it) }
        val title = request.title.replace(Regex("[^A-Za-z0-9._ -]"), "_")
            .trim().take(64).ifBlank { "download" }
        if (!root.exists() && !root.mkdirs()) return null
        if (!root.isDirectory || !root.canWrite()) return null
        return TransferFiles(root, File(root, "$title-$safeId.part"),
            File(root, "$title-$safeId.resume"), File(root, "$title-$safeId"))
    }

    private fun loadMetadata(file: File): Properties = Properties().also { properties ->
        if (file.isFile) runCatching { file.inputStream().use(properties::load) }
    }

    private fun saveMetadata(file: File, validator: String) {
        val properties = Properties().apply { setProperty("validator", validator) }
        file.outputStream().use { properties.store(it, "StreamHub Pocket resume metadata") }
    }

    private data class TransferFiles(
        val root: File, val part: File, val metadata: File, val complete: File
    )

    private inline fun HttpURLConnection.useConnection(block: (HttpURLConnection) -> Unit) {
        try { block(this) } finally { disconnect() }
    }

    companion object {
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private const val PROGRESS_WRITE_INTERVAL = 512 * 1024L
        private const val MAX_AUTOMATIC_ATTEMPTS = 3
        private const val RETRY_BASE_DELAY_MILLIS = 500L
    }
}

private class DownloadHttpException(message: String, val retryable: Boolean) : IOException(message)

/** Small pure helpers kept visible to JVM unit tests. */
internal object DirectHttpProtocol {
    fun contentRangeStartsAt(value: String?, offset: Long): Boolean {
        if (value.isNullOrBlank()) return false
        val match = Regex("^bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)$", RegexOption.IGNORE_CASE)
            .matchEntire(value.trim()) ?: return false
        val start = match.groupValues[1].toLongOrNull() ?: return false
        val end = match.groupValues[2].toLongOrNull() ?: return false
        return start == offset && end >= start
    }
}
