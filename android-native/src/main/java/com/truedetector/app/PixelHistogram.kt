package com.truedetector.app

internal class PixelHistogram {
    val bins = IntArray(256)
    var samples = 0
        private set
    fun addRow(row: IntArray, stride: Int) {
        for (x in row.indices step stride) {
            val p = row[x]
            if ((p ushr 24) != 255) continue
            val luma = (77 * ((p ushr 16) and 255) + 150 * ((p ushr 8) and 255) + 29 * (p and 255)) shr 8
            bins[luma]++
            samples++
        }
    }
}
