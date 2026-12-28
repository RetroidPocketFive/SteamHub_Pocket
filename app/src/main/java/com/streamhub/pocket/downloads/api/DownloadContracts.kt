package com.streamhub.pocket.downloads.api

/**
 * Engine-neutral download contracts. These types intentionally contain no Android or Media3
 * classes so routing and policy can be unit-tested independently.
 */
enum class DownloadMediaKind {
    PROGRESSIVE,
    HLS_VOD,
    DASH_VOD,
    LIVE_HLS,
    LIVE_DASH,
    AUDIO
}

data class CredentialReference(val id: String) {
    init { require(id.isNotBlank()) { "Credential reference must not be blank." } }
}

data class DownloadFormat(
    val id: String,
    val mimeType: String? = null,
    val container: String? = null,
    val qualityLabel: String? = null,
    val audioOnly: Boolean = false
) {
    init { require(id.isNotBlank()) { "Format id must not be blank." } }
}

data class DownloadRequest(
    val jobId: String,
    val sourceId: String,
    val sourceUri: String,
    val title: String,
    val mediaKind: DownloadMediaKind,
    val destinationId: String,
    val format: DownloadFormat? = null,
    val credentialReference: CredentialReference? = null,
    val allowInsecureHttp: Boolean = false,
    val maxDurationMillis: Long? = null,
    val maxBytes: Long? = null
) {
    init {
        require(jobId.isNotBlank()) { "Job id must not be blank." }
        require(sourceId.isNotBlank()) { "Source id must not be blank." }
        require(sourceUri.isNotBlank()) { "Source URI must not be blank." }
        require(title.isNotBlank()) { "Title must not be blank." }
        require(destinationId.isNotBlank()) { "Destination id must not be blank." }
    }
}

/** Facts supplied by a trusted source adapter or confirmed by the user. */
data class DownloadCapability(
    val downloadable: Boolean,
    val sourceAuthorized: Boolean,
    val drmProtected: Boolean = false,
    val authenticationRequired: Boolean = false,
    val rangeSupported: Boolean? = null,
    val live: Boolean = false,
    val restrictions: Set<String> = emptySet()
)

enum class DownloadJobState {
    QUEUED, RUNNING, PAUSED, COMPLETED, FAILED, CANCELLED
}

data class DownloadProgress(
    val bytesDownloaded: Long,
    val totalBytes: Long? = null,
    val percent: Int? = null,
    val bytesPerSecond: Long? = null
) {
    init {
        require(bytesDownloaded >= 0) { "Downloaded bytes cannot be negative." }
        require(totalBytes == null || totalBytes >= 0) { "Total bytes cannot be negative." }
        require(percent == null || percent in 0..100) { "Percent must be between 0 and 100." }
        require(bytesPerSecond == null || bytesPerSecond >= 0) { "Transfer rate cannot be negative." }
    }
}

data class DownloadJob(
    val request: DownloadRequest,
    val engineId: String,
    val state: DownloadJobState,
    val progress: DownloadProgress = DownloadProgress(0),
    val errorCode: String? = null,
    val errorMessage: String? = null
)

sealed interface DownloadResult {
    data class Accepted(val job: DownloadJob) : DownloadResult
    data class Rejected(val code: String, val reason: String) : DownloadResult
}

sealed interface EngineSupport {
    data class Supported(val score: Int = 0) : EngineSupport
    data class Unsupported(val reason: String) : EngineSupport
}

/** Implementations own transfer mechanics; the coordinator owns policy and routing. */
interface DownloadEngine {
    val id: String
    val priority: Int

    fun supportFor(request: DownloadRequest): EngineSupport
    suspend fun enqueue(request: DownloadRequest): DownloadResult
    suspend fun pause(jobId: String): Boolean
    suspend fun resume(jobId: String): Boolean
    suspend fun cancel(jobId: String): Boolean
    suspend fun retry(jobId: String): DownloadResult
}

/** Persistence is abstracted so the current Media3 index can be migrated deliberately. */
interface DownloadJobRepository {
    suspend fun upsert(job: DownloadJob)
    suspend fun get(jobId: String): DownloadJob?
    suspend fun observeAll(): List<DownloadJob>
    suspend fun remove(jobId: String)
}
