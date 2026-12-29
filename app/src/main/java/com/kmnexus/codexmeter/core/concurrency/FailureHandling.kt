package com.kmnexus.codexmeter.core.concurrency

import kotlinx.coroutines.CancellationException

/** Optional work may fail independently, but cancellation must still stop its caller. */
internal inline fun runBestEffort(block: () -> Unit) {
    runCatching(block).getOrElse { failure ->
        if (failure !is Exception || failure is CancellationException) throw failure
    }
}

/** Keep the original error and let the remaining rollback steps run even if one fails. */
internal inline fun Throwable.rollbackStep(block: () -> Unit) {
    runCatching(block).exceptionOrNull()?.let { secondary ->
        if (secondary !== this) addSuppressed(secondary)
    }
}
