package com.lgblack.translate.core

import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Suspends until a Google Play Services [Task] completes (used for ML Kit). */
suspend fun <T> Task<T>.await(): T {
    if (isComplete) {
        exception?.let { throw it }
        if (isCanceled) throw java.util.concurrent.CancellationException("Task cancelled")
        @Suppress("UNCHECKED_CAST") return result as T
    }
    return suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
        addOnCanceledListener { cont.cancel() }
    }
}
