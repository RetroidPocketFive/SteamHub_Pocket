package com.streamhub.pocket.downloads.api

/** Deterministic engine selection: highest score, then priority, then stable engine id. */
class DownloadEngineRegistry(engines: Collection<DownloadEngine>) {
    private val registered = engines
        .distinctBy { it.id }
        .sortedWith(compareByDescending<DownloadEngine> { it.priority }.thenBy { it.id })

    fun select(request: DownloadRequest): EngineSelection {
        val candidates = registered.mapNotNull { engine ->
            when (val support = engine.supportFor(request)) {
                is EngineSupport.Supported -> Candidate(engine, support.score)
                is EngineSupport.Unsupported -> null
            }
        }
        val selected = candidates.maxWithOrNull(
            compareBy<Candidate> { it.score }
                .thenBy { it.engine.priority }
                .thenByDescending { it.engine.id }
        )?.engine
        return selected?.let { EngineSelection.Selected(it) }
            ?: EngineSelection.NoneAvailable(registered.map { it.id })
    }

    data class Candidate(val engine: DownloadEngine, val score: Int)

    sealed interface EngineSelection {
        data class Selected(val engine: DownloadEngine) : EngineSelection
        data class NoneAvailable(val consideredEngineIds: List<String>) : EngineSelection
    }
}
