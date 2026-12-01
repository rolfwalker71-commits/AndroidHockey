package ch.rolfwalker.hockey.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.KSerializer
import java.time.Instant

/** One API resource with last-known-good fallback (`{data: T}` envelope) – port of Resource.swift. */
class Resource<T>(val path: String, val query: Map<String, String> = emptyMap(), private val serializer: KSerializer<T>) {
    var value by mutableStateOf<T?>(null)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    /** True when [value] came from the disk cache because the network failed. */
    var isOffline by mutableStateOf(false)
        private set
    var fetchedAt by mutableStateOf<String?>(null)
        private set

    private val cacheKey = path + "?" + query.toSortedMap().entries.joinToString("&") { "${it.key}=${it.value}" }

    init {
        DiskCache.read(cacheKey)?.let { (text, date) ->
            runCatching { Api.unwrap(text, serializer) }.getOrNull()?.let {
                value = it
                fetchedAt = Api.fetchedAt(text) ?: Instant.ofEpochMilli(date).toString()
                isOffline = true
            }
        }
    }

    suspend fun load() {
        isLoading = true
        try {
            val text = Api.get(path, query)
            val v = Api.unwrap(text, serializer)
            DiskCache.write(cacheKey, text)
            value = v
            fetchedAt = Api.fetchedAt(text) ?: Instant.now().toString()
            errorMessage = null
            isOffline = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMessage = e.message ?: e.toString()
            if (value != null) isOffline = true
        } finally {
            isLoading = false
        }
    }
}

@Composable
fun <T> rememberResource(path: String, serializer: KSerializer<T>, query: Map<String, String> = emptyMap()): Resource<T> =
    remember(path, query) { Resource(path, query, serializer) }

/** Re-runs [action] periodically while the screen is resumed; also once on every resume (like autoRefresh on iOS). */
@Composable
fun AutoRefresh(key: Any?, intervalSeconds: () -> Long, action: suspend () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val current by rememberUpdatedState(action)
    val interval by rememberUpdatedState(intervalSeconds)
    LaunchedEffect(owner, key) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                current()
                delay(interval() * 1000)
            }
        }
    }
}
