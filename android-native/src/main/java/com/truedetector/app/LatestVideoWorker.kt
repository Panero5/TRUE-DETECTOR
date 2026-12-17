package com.truedetector.app

import java.util.concurrent.FutureTask
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** One active analysis, at most one pending request. Call submit/close from UI. */
internal class LatestVideoWorker {
    private val executor = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue<Runnable>())
    private var current: FutureTask<Unit>? = null
    private var closed = false
    fun submit(work: () -> Unit) {
        check(!closed)
        current?.cancel(true)
        executor.queue.clear()
        val task = FutureTask<Unit> { work() }
        current = task
        executor.execute(task)
    }
    fun close() {
        closed = true
        current?.cancel(true)
        executor.shutdownNow()
    }
}
