package com.streamhub.pocket.downloads.api

/** Applies policy before asking the registry to select an engine. */
class DownloadCoordinator(
    private val registry: DownloadEngineRegistry,
    private val repository: DownloadJobRepository? = null
) {
    suspend fun enqueue(
        request: DownloadRequest,
        capability: DownloadCapability
    ): DownloadResult {
        DownloadPolicy.validate(request, capability)?.let { return it }

        val engine = when (val selection = registry.select(request)) {
            is DownloadEngineRegistry.EngineSelection.Selected -> selection.engine
            is DownloadEngineRegistry.EngineSelection.NoneAvailable ->
                return DownloadResult.Rejected(
                    "no_compatible_engine",
                    "No installed download engine supports this media format."
                )
        }

        return when (val result = engine.enqueue(request)) {
            is DownloadResult.Accepted -> {
                repository?.upsert(result.job)
                result
            }
            is DownloadResult.Rejected -> result
        }
    }
}
