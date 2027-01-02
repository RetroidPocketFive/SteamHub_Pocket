package com.streamhub.pocket

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import java.util.LinkedHashMap

/** Keeps recent stream lookup results while the player or browser replaces the screen. */
object LookupCache {
    private const val MAX_ENTRIES = 120
    private val states = object : LinkedHashMap<String, MutableState<*>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MutableState<*>>?): Boolean =
            size > MAX_ENTRIES
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> state(key: String, initial: T): MutableState<T> =
        synchronized(states) { states.getOrPut(key) { mutableStateOf(initial) } as MutableState<T> }

    fun clear() = synchronized(states) { states.clear() }
}
