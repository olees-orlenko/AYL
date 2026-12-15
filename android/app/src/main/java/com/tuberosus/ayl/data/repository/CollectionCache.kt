package com.tuberosus.ayl.data.repository

import android.os.SystemClock
import com.tuberosus.ayl.domain.util.Result
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class CollectionCache<T>(private val fetch: suspend () -> Result<List<T>>) {
    private val revision = MutableStateFlow(0)
    private val lock = Mutex()
    private var cached: List<T>? = null
    private var loadedAt = 0L

    fun observe() = revision.map { get() }

    suspend fun get(): Result<List<T>> = lock.withLock {
        val data = cached
        if (data != null && isFresh()) return@withLock Result.Success(data)
        fetch().also { result ->
            if (result is Result.Success) {
                cached = result.data
                loadedAt = SystemClock.elapsedRealtime()
            }
        }
    }

    suspend fun find(predicate: (T) -> Boolean): T? = lock.withLock {
        cached?.takeIf { isFresh() }?.firstOrNull(predicate)
    }

    suspend fun refreshIfStale(): Unit = lock.withLock {
        if (cached != null && !isFresh()) revision.value++
    }

    suspend fun invalidate() = lock.withLock {
        cached = null
        revision.value++
    }

    private fun isFresh() = SystemClock.elapsedRealtime() - loadedAt < 120_000L
}
