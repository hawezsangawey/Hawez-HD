package com.hawez.iptv

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

// A QR code made here, without any library: versions 1 to 5, the lowest error correction (L), the text as
// bytes, mask 0. That holds up to 106 bytes, more than a WhatsApp, Telegram or Viber link needs.
// The answer is the square of modules (true = dark), or null when the text is too long.
object Qr {
    private val DATA = intArrayOf(19, 34, 55, 80, 108)   // data codewords of versions 1-5, level L
    private val ECC = intArrayOf(7, 10, 15, 20, 26)      // error correction codewords

    fun make(text: String): Array<BooleanArray>? {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val v = (0 until 5).firstOrNull { bytes.size <= DATA[it] - 2 } ?: return null
        val data = codewords(bytes, DATA[v])
        val all = data + ecc(data, ECC[v])
        return matrix(v + 1, all)
    }

    // Mode (byte), length, the bytes, an end and the padding bytes.
    private fun codewords(bytes: ByteArray, count: Int): IntArray {
        val bits = ArrayList<Boolean>()
        fun put(value: Int, n: Int) { for (i in n - 1 downTo 0) bits.add((value shr i) and 1 == 1) }
        put(4, 4)
        put(bytes.size, 8)
        for (b in bytes) put(b.toInt() and 0xFF, 8)
        repeat(minOf(4, count * 8 - bits.size)) { bits.add(false) }
        while (bits.size % 8 != 0) bits.add(false)
        val out = IntArray(count)
        var i = 0
        while (i * 8 < bits.size) {
            var x = 0
            for (k in 0 until 8) x = (x shl 1) or (if (bits[i * 8 + k]) 1 else 0)
            out[i++] = x
        }
        var pad = 0
        while (i < count) out[i++] = if (pad++ % 2 == 0) 0xEC else 0x11
        return out
    }

    private fun mul(a: Int, b: Int): Int {
        var x = a
        var y = b
        var r = 0
        while (y > 0) {
            if (y and 1 == 1) r = r xor x
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
            y = y shr 1
        }
        return r
    }

    // Reed-Solomon error correction codewords.
    private fun ecc(data: IntArray, n: Int): IntArray {
        var gen = intArrayOf(1)
        var root = 1
        repeat(n) {
            val next = IntArray(gen.size + 1)
            for (i in gen.indices) {
                next[i] = next[i] xor gen[i]
                next[i + 1] = next[i + 1] xor mul(gen[i], root)
            }
            gen = next
            root = mul(root, 2)
        }
        val rem = IntArray(n)
        for (d in data) {
            val f = d xor rem[0]
            for (i in 0 until n - 1) rem[i] = rem[i + 1] xor mul(gen[i + 1], f)
            rem[n - 1] = mul(gen[n], f)
        }
        return rem
    }

    private fun matrix(version: Int, words: IntArray): Array<BooleanArray> {
        val n = 17 + 4 * version
        val dark = Array(n) { BooleanArray(n) }
        val fixed = Array(n) { BooleanArray(n) }
        fun set(r: Int, c: Int, on: Boolean) {
            if (r in 0 until n && c in 0 until n) { dark[r][c] = on; fixed[r][c] = true }
        }
        // The three finder squares, with their white edges.
        for ((r0, c0) in listOf(Pair(0, 0), Pair(0, n - 7), Pair(n - 7, 0))) {
            for (r in -1..7) for (c in -1..7) {
                val ring = r in 0..6 && c in 0..6 && (r == 0 || r == 6 || c == 0 || c == 6)
                val core = r in 2..4 && c in 2..4
                set(r0 + r, c0 + c, ring || core)
            }
        }
        // The timing lines.
        for (i in 8 until n - 8) {
            set(6, i, i % 2 == 0)
            set(i, 6, i % 2 == 0)
        }
        // The alignment square (versions 2 and up), centred 7 modules in from the bottom right.
        if (version >= 2) {
            val p = n - 7
            for (r in -2..2) for (c in -2..2) set(p + r, p + c, maxOf(Math.abs(r), Math.abs(c)) != 1)
        }
        // The dark module, and the places of the format bits (written last).
        set(n - 8, 8, true)
        for (i in 0..8) { if (!fixed[8][i]) set(8, i, false); if (!fixed[i][8]) set(i, 8, false) }
        for (i in 0..7) { set(8, n - 1 - i, false); set(n - 1 - i, 8, false) }
        set(n - 8, 8, true)

        // The codewords, two columns at a time from the bottom right, up and down in turn; mask 0.
        var bit = 0
        val total = words.size * 8
        var col = n - 1
        var up = true
        while (col > 0) {
            if (col == 6) col--
            for (k in 0 until n) {
                val r = if (up) n - 1 - k else k
                for (c in intArrayOf(col, col - 1)) {
                    if (fixed[r][c]) continue
                    val on = bit < total && (words[bit / 8] shr (7 - bit % 8)) and 1 == 1
                    bit++
                    dark[r][c] = on xor ((r + c) % 2 == 0)
                }
            }
            up = !up
            col -= 2
        }

        // The format: level L (01) and mask 0, with its BCH check bits, twice.
        var f = 0b01000 shl 10
        var g = f
        for (i in 14 downTo 10) if ((g shr i) and 1 == 1) g = g xor (0x537 shl (i - 10))
        f = (f or g) xor 0x5412
        for (i in 0 until 15) {
            val on = (f shr i) and 1 == 1
            // Around the top left finder.
            when {
                i < 6 -> dark[i][8] = on
                i < 8 -> dark[i + 1][8] = on
                else -> dark[8][14 - i + (if (i < 9) 1 else 0)] = on
            }
            // Beside the other two finders.
            if (i < 8) dark[8][n - 1 - i] = on else dark[n - 15 + i][8] = on
        }
        dark[n - 8][8] = true
        return dark
    }
}

// Draws a QR code: dark modules on white, with a white margin of two modules.
class QrDrawable(private val m: Array<BooleanArray>) : Drawable() {
    private val paint = Paint()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val cells = m.size + 4
        val u = minOf(b.width(), b.height()) / cells.toFloat()
        paint.color = Color.WHITE
        canvas.drawRect(b.left.toFloat(), b.top.toFloat(), b.left + u * cells, b.top + u * cells, paint)
        paint.color = Color.parseColor("#0A1A44")
        for (r in m.indices) for (c in m.indices) {
            if (!m[r][c]) continue
            val x = b.left + (c + 2) * u
            val y = b.top + (r + 2) * u
            canvas.drawRect(x, y, x + u, y + u, paint)
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}
