package com.melaik.badboda.feature.player.clip

import android.graphics.Bitmap
import java.io.OutputStream

/**
 * Small animated-GIF writer: fixed 252-colour palette with ordered dithering,
 * LZW compression, loops forever.
 */
class GifWriter(
    private val out: OutputStream,
    private val width: Int,
    private val height: Int,
    private val delayCs: Int,
) {
    private var started = false

    private fun u16(v: Int) {
        out.write(v and 0xFF)
        out.write((v shr 8) and 0xFF)
    }

    private fun header() {
        out.write("GIF89a".toByteArray())
        u16(width)
        u16(height)
        out.write(0xF7) // global colour table, 256 entries
        out.write(0)
        out.write(0)
        for (i in 0 until 256) {
            if (i < 252) {
                val r = i / 42
                val g = (i / 6) % 7
                val b = i % 6
                out.write(r * 255 / 5)
                out.write(g * 255 / 6)
                out.write(b * 255 / 5)
            } else {
                out.write(0); out.write(0); out.write(0)
            }
        }
        // loop forever
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B))
        out.write("NETSCAPE2.0".toByteArray())
        out.write(byteArrayOf(3, 1, 0, 0, 0))
        started = true
    }

    fun addFrame(source: Bitmap) {
        if (!started) header()
        val bmp = if (source.width != width || source.height != height) {
            Bitmap.createScaledBitmap(source, width, height, true)
        } else {
            source
        }
        val pixels = IntArray(width * height)
        bmp.getPixels(pixels, 0, width, 0, 0, width, height)
        val indexed = ByteArray(pixels.size)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val p = pixels[y * width + x]
                val d = BAYER[(y and 3) * 4 + (x and 3)] // 0..15
                val bias = (d + 0.5f) / 16f
                val r = quant(((p shr 16) and 0xFF), 5, bias)
                val g = quant(((p shr 8) and 0xFF), 6, bias)
                val b = quant((p and 0xFF), 5, bias)
                indexed[y * width + x] = (r * 42 + g * 6 + b).toByte()
            }
        }
        // graphic control extension (frame delay)
        out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0))
        u16(delayCs)
        out.write(0)
        out.write(0)
        // image descriptor
        out.write(0x2C)
        u16(0); u16(0); u16(width); u16(height)
        out.write(0)
        lzw(indexed)
    }

    fun finish() {
        if (!started) header()
        out.write(0x3B)
        out.flush()
    }

    private fun quant(value: Int, levels: Int, bias: Float): Int {
        val v = value / 255f * levels + bias
        return v.toInt().let { if (v < 0) 0 else it }.coerceIn(0, levels)
    }

    private fun lzw(data: ByteArray) {
        val minCodeSize = 8
        out.write(minCodeSize)
        val clear = 1 shl minCodeSize
        val eoi = clear + 1
        var codeSize = minCodeSize + 1
        var next = eoi + 1
        val table = HashMap<Int, Int>(8192)

        val block = ByteArray(255)
        var blockLen = 0
        var bitBuf = 0
        var bitCount = 0
        fun flushBlock() {
            if (blockLen > 0) {
                out.write(blockLen)
                out.write(block, 0, blockLen)
                blockLen = 0
            }
        }
        fun emit(code: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                block[blockLen++] = (bitBuf and 0xFF).toByte()
                if (blockLen == 255) flushBlock()
                bitBuf = bitBuf ushr 8
                bitCount -= 8
            }
        }

        emit(clear)
        var cur = data[0].toInt() and 0xFF
        for (i in 1 until data.size) {
            val k = data[i].toInt() and 0xFF
            val key = (cur shl 8) or k
            val found = table[key]
            if (found != null) {
                cur = found
                continue
            }
            emit(cur)
            if (next == 4096) {
                emit(clear)
                codeSize = minCodeSize + 1
                next = eoi + 1
                table.clear()
            } else {
                if (next >= (1 shl codeSize)) codeSize++
                table[key] = next++
            }
            cur = k
        }
        emit(cur)
        emit(eoi)
        if (bitCount > 0) {
            block[blockLen++] = (bitBuf and 0xFF).toByte()
            if (blockLen == 255) flushBlock()
        }
        flushBlock()
        out.write(0)
    }

    private companion object {
        val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
    }
}
