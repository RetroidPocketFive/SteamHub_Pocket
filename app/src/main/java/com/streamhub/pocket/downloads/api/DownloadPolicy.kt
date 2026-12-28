package com.streamhub.pocket.downloads.api

import java.net.URI

/** Fail-closed validation shared by every download engine. */
object DownloadPolicy {
    fun validate(
        request: DownloadRequest,
        capability: DownloadCapability
    ): DownloadResult.Rejected? {
        val uri = try {
            URI(request.sourceUri)
        } catch (_: Exception) {
            return rejected("invalid_uri", "The source address is not a valid URI.")
        }

        val scheme = uri.scheme?.lowercase()
        if (scheme != "https" && scheme != "http") {
            return rejected("unsupported_scheme", "Only HTTP and HTTPS sources are supported.")
        }
        if (uri.host.isNullOrBlank() || uri.userInfo != null) {
            return rejected("unsafe_uri", "The source address must have a host and must not embed credentials.")
        }
        if (scheme == "http") {
            if (!request.allowInsecureHttp) {
                return rejected("insecure_transport", "HTTP is disabled. Confirm the insecure connection before downloading.")
            }
            if (request.credentialReference != null || capability.authenticationRequired) {
                return rejected("credentials_over_http", "Credentials and authenticated downloads are never sent over HTTP.")
            }
        }
        if (!capability.downloadable) {
            return rejected("not_downloadable", "The source has not declared this media as downloadable.")
        }
        if (!capability.sourceAuthorized) {
            return rejected("not_authorized", "The source or user has not authorized this download.")
        }
        if (capability.drmProtected) {
            return rejected("drm_protected", "DRM-protected media cannot be downloaded by StreamHub Pocket.")
        }
        if (capability.authenticationRequired && request.credentialReference == null) {
            return rejected("credentials_required", "This source requires an approved sign-in credential.")
        }
        if (capability.restrictions.isNotEmpty()) {
            return rejected("source_restricted", "The source reports restrictions that prohibit this download.")
        }
        if (capability.live || request.mediaKind == DownloadMediaKind.LIVE_HLS ||
            request.mediaKind == DownloadMediaKind.LIVE_DASH
        ) {
            if (request.maxDurationMillis == null && request.maxBytes == null) {
                return rejected("live_limit_required", "Live capture requires a maximum duration or file-size limit.")
            }
            if (request.maxDurationMillis != null && request.maxDurationMillis <= 0) {
                return rejected("invalid_live_limit", "The live-capture duration limit must be positive.")
            }
            if (request.maxBytes != null && request.maxBytes <= 0) {
                return rejected("invalid_live_limit", "The live-capture size limit must be positive.")
            }
        }
        return null
    }

    private fun rejected(code: String, reason: String) =
        DownloadResult.Rejected(code, reason)
}
