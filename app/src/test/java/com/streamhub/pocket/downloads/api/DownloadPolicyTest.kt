package com.streamhub.pocket.downloads.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadPolicyTest {
    private val permitted = DownloadCapability(downloadable = true, sourceAuthorized = true)
    private fun request(
        url: String = "https://media.example/video.mp4",
        allowHttp: Boolean = false,
        credential: CredentialReference? = null,
        kind: DownloadMediaKind = DownloadMediaKind.PROGRESSIVE,
        maxDuration: Long? = null
    ) = DownloadRequest(
        jobId = "job-1",
        sourceId = "source-1",
        sourceUri = url,
        title = "Sample",
        mediaKind = kind,
        destinationId = "internal",
        credentialReference = credential,
        allowInsecureHttp = allowHttp,
        maxDurationMillis = maxDuration
    )

    @Test fun permitsAuthorizedHttps() {
        assertNull(DownloadPolicy.validate(request(), permitted))
    }

    @Test fun rejectsHttpWithoutExplicitOptIn() {
        assertEquals(
            "insecure_transport",
            DownloadPolicy.validate(request("http://media.example/video.mp4"), permitted)?.code
        )
    }

    @Test fun neverSendsCredentialsOverHttp() {
        assertEquals(
            "credentials_over_http",
            DownloadPolicy.validate(
                request("http://media.example/video.mp4", allowHttp = true,
                    credential = CredentialReference("vault-key")),
                permitted
            )?.code
        )
    }

    @Test fun rejectsDrmEvenWhenSourceClaimsDownloadable() {
        assertEquals(
            "drm_protected",
            DownloadPolicy.validate(request(), permitted.copy(drmProtected = true))?.code
        )
    }

    @Test fun rejectsUnauthorizedSource() {
        assertEquals(
            "not_authorized",
            DownloadPolicy.validate(request(), permitted.copy(sourceAuthorized = false))?.code
        )
    }

    @Test fun requiresLimitsForLiveCapture() {
        assertEquals(
            "live_limit_required",
            DownloadPolicy.validate(
                request(kind = DownloadMediaKind.LIVE_HLS),
                permitted.copy(live = true)
            )?.code
        )
    }

    @Test fun acceptsBoundedLiveCapture() {
        assertNull(
            DownloadPolicy.validate(
                request(kind = DownloadMediaKind.LIVE_HLS, maxDuration = 60_000),
                permitted.copy(live = true)
            )
        )
    }
}
