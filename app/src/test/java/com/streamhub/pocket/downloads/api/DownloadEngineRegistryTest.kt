package com.streamhub.pocket.downloads.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadEngineRegistryTest {
    private class FakeEngine(
        override val id: String,
        override val priority: Int,
        private val score: Int?
    ) : DownloadEngine {
        override fun supportFor(request: DownloadRequest): EngineSupport =
            score?.let { EngineSupport.Supported(it) }
                ?: EngineSupport.Unsupported("not supported")

        override suspend fun enqueue(request: DownloadRequest) =
            DownloadResult.Rejected("test", "not used")
        override suspend fun pause(jobId: String) = false
        override suspend fun resume(jobId: String) = false
        override suspend fun cancel(jobId: String) = false
        override suspend fun retry(jobId: String) = DownloadResult.Rejected("test", "not used")
    }

    private val request = DownloadRequest(
        jobId = "job",
        sourceId = "source",
        sourceUri = "https://example.test/video.mp4",
        title = "Sample",
        mediaKind = DownloadMediaKind.PROGRESSIVE,
        destinationId = "internal"
    )

    @Test fun prefersHighestSupportScoreThenPriority() {
        val registry = DownloadEngineRegistry(
            listOf(
                FakeEngine("low", priority = 100, score = 1),
                FakeEngine("high", priority = 1, score = 10),
                FakeEngine("middle", priority = 5, score = 10)
            )
        )
        val selected = registry.select(request)
        assertTrue(selected is DownloadEngineRegistry.EngineSelection.Selected)
        assertEquals(
            "middle",
            (selected as DownloadEngineRegistry.EngineSelection.Selected).engine.id
        )
    }

    @Test fun returnsNoEngineWhenNothingSupportsRequest() {
        val registry = DownloadEngineRegistry(listOf(FakeEngine("unsupported", 1, null)))
        assertTrue(registry.select(request) is DownloadEngineRegistry.EngineSelection.NoneAvailable)
    }
}
