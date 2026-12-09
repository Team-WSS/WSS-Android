package com.into.websoso.data.library

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import java.io.IOException

/** A detail result includes confirmed writes from child screens, including background feed edits. */
object LibraryChanges {
    private var sequence = 0L
    private var lastChange = 0L
    private var lastUncertainWrite = 0L
    private val pending = mutableMapOf<Deferred<*>, Long>()

    @Synchronized
    fun checkpoint(): Long = sequence

    suspend fun changedSince(checkpoint: Long): Boolean? {
        while (true) {
            val writes = synchronized(this) {
                val inFlight = pending.filterValues { it > checkpoint }.keys.toList()
                if (inFlight.isEmpty()) {
                    return when {
                        lastChange > checkpoint -> true
                        lastUncertainWrite > checkpoint -> null
                        else -> false
                    }
                }
                inFlight
            }
            writes.joinAll()
        }
    }

    suspend fun <T> write(
        affectsLibrary: Boolean = true,
        block: suspend () -> T,
    ): T = if (affectsLibrary) coroutineScope { asyncWrite(this, block).await() } else block()

    fun <T> asyncWrite(
        scope: CoroutineScope,
        block: suspend () -> T,
    ): Deferred<T> {
        val write = scope.async(start = CoroutineStart.LAZY) {
            try {
                block().also { synchronized(this@LibraryChanges) { lastChange = ++sequence } }
            } catch (error: Exception) {
                // Cancellation or a lost response can occur after the server commits the write.
                if (error is CancellationException || error is IOException) {
                    synchronized(this@LibraryChanges) { lastUncertainWrite = ++sequence }
                }
                throw error
            }
        }
        synchronized(this) { pending[write] = ++sequence }
        write.invokeOnCompletion { synchronized(this) { pending.remove(write) } }
        write.start()
        return write
    }
}
