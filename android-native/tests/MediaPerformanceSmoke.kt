package com.truedetector.app

import java.util.Random
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

private fun CountDownLatch.awaitTest() = check(await(5, TimeUnit.SECONDS))

private fun histogramsMatchOriginal() {
    val random = Random(82)
    repeat(400) { case ->
        val width = if (case % 2 == 0) 1 + random.nextInt(807) else 1 + random.nextInt(91)
        val height = 1 + random.nextInt(95)
        val stride = maxOf(1, maxOf(width, height) / 256)
        val histogram = PixelHistogram()
        val expected = IntArray(256)
        var samples = 0
        repeat(height) rowLoop@{ y ->
            val row = IntArray(width) {
                val p = random.nextInt()
                if (case % 5 == 0) p and 0x00ffffff else if (p % 3 == 0) p else p or -0x1000000
            }
            if (y % stride != 0) return@rowLoop
            histogram.addRow(row, stride)
            for (x in row.indices step stride) {
                val pixel = row[x]
                if (pixel.ushr(24) != 255) continue
                val red = pixel.ushr(16) and 255
                val green = pixel.ushr(8) and 255
                val blue = pixel and 255
                val luma = (77 * red + 150 * green + 29 * blue) / 256
                expected[luma]++
                samples++
            }
        }
        check(histogram.samples == samples && histogram.bins.contentEquals(expected))
    }
}

private fun replacesQueuedAnalysis() {
    repeat(100) {
        val worker = LatestVideoWorker()
        val running = CountDownLatch(1)
        val cancelled = CountDownLatch(1)
        val release = CountDownLatch(1)
        val latest = CountDownLatch(1)
        val stale = AtomicInteger()
        try {
            worker.submit {
                running.countDown()
                try {
                    release.awaitTest()
                } catch (_: InterruptedException) {
                    cancelled.countDown()
                    release.awaitTest()
                }
            }
            running.awaitTest()
            worker.submit { stale.incrementAndGet() }
            cancelled.awaitTest()
            worker.submit { latest.countDown() }
            release.countDown()
            latest.awaitTest()
            check(stale.get() == 0)
        } finally {
            release.countDown()
            worker.close()
        }
    }
}

private fun closeStopsNewWork() {
    val worker = LatestVideoWorker()
    val started = CountDownLatch(1)
    val interrupted = CountDownLatch(1)
    val released = CountDownLatch(1)
    val pending = AtomicInteger()
    try {
        worker.submit {
            started.countDown()
            try { released.awaitTest() }
            catch (_: InterruptedException) {
                interrupted.countDown()
                released.awaitTest()
            }
        }
        started.awaitTest()
        worker.submit { pending.incrementAndGet() }
        interrupted.awaitTest()
        worker.close()
        released.countDown()
        check(runCatching { worker.submit {} }.exceptionOrNull() is IllegalStateException)
        check(pending.get() == 0)
    } finally {
        worker.close()
        released.countDown()
    }
}

fun main() {
    histogramsMatchOriginal()
    replacesQueuedAnalysis()
    closeStopsNewWork()
    println("PASS: 400 histogram fixtures, 100 queued replacements and worker close")
}
