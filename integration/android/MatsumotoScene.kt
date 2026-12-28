package app.vivy.android

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// A quiet shore. The canvas stays transparent beyond the stepped silhouette.
@Composable
internal fun MatsumotoScene() {
    Canvas(Modifier.size(210.dp, 128.dp)) {
        // Snap shared edges rather than rounding each rectangle's width independently.
        val scale = minOf(size.width / 105f, size.height / 64f)
        val left = (size.width - 105 * scale) / 2
        val top = (size.height - 64 * scale) / 2
        fun rect(x: Int, y: Int, w: Int, h: Int, color: Color) {
            val x0 = kotlin.math.round(left + x * scale)
            val y0 = kotlin.math.round(top + y * scale)
            val x1 = kotlin.math.round(left + (x + w) * scale)
            val y1 = kotlin.math.round(top + (y + h) * scale)
            drawRect(color, Offset(x0, y0), Size(x1 - x0, y1 - y0))
        }
        val peach = Color(0xFFFFE6CE)
        val light = Color(0xFFFFF4D8)
        val amber = Color(0xFFFFBC76)
        val mist = Color(0xFFD6E1CD)
        val hill = Color(0xFF9FBEB1)
        val fir = Color(0xFF518776)
        val pine = Color(0xFF245E54)
        val ink = Color(0xFF173F3C)
        val water = Color(0xFF82BCB0)
        val moss = Color(0xFF86AC72)
        val clay = Color(0xFFC66C45)
        fun tree(x: Int, base: Int, n: Int, color: Color) {
            rect(x, base - n * 3 - 1, 1, n * 3 + 1, color)
            for (i in 1..n) {
                val spread = (i + 1) / 2
                rect(x - spread, base - (n - i + 1) * 3, spread * 2 + 1, if (i < n) 3 else 2, color)
                rect(x - spread - 1, base - (n - i + 1) * 3 + 1, spread * 2 + 3, 1, color)
            }
        }

        // Dawn, a clear patch of sky and two distant birds.
        rect(40, 5, 24, 2, Color(0xFFFFF4E9))
        rect(32, 7, 40, 3, Color(0xFFFFF0E2))
        rect(26, 10, 52, 4, peach)
        rect(21, 14, 63, 5, peach)
        rect(15, 19, 74, 6, Color(0xFFFFD7B4))
        rect(12, 25, 80, 8, light)
        rect(47, 11, 6, 14, amber)
        rect(45, 12, 10, 12, amber)
        rect(44, 13, 12, 10, amber)
        rect(43, 15, 14, 6, amber)
        rect(29, 16, 10, 1, light)
        rect(34, 17, 12, 1, light)
        rect(52, 21, 15, 1, light)
        rect(60, 19, 10, 1, light)
        for (x in listOf(62, 69)) {
            val y = if (x == 62) 13 else 10
            rect(x, y, 2, 1, pine)
            rect(x + 2, y + 1, 1, 1, pine)
            rect(x + 3, y, 2, 1, pine)
        }

        // Broken ridges recede into the light behind the trees.
        val ridge = intArrayOf(26,24,22,20,18,20,21,23,25,27,28,26,24,22,20,19,17,19,22,24,25)
        ridge.forEachIndexed { i, y -> rect(11 + 4 * i, y, 4, 34 - y, mist) }
        val slope = intArrayOf(22,23,25,26,28,29,31,32,31,30,29,27,25,23,21,22,24)
        slope.forEachIndexed { i, y -> rect(10 + 5 * i, y, 5, 35 - y, hill) }
        rect(32, 28, 16, 1, light)
        rect(40, 30, 20, 1, mist)
        for (x in 9..93 step 3) {
            if (x < 36 || x > 56) tree(x, 35, 1 + (x / 3) % 3, fir)
        }
        rect(9, 33, 87, 3, fir)
        rect(40, 33, 17, 2, hill)
        tree(87, 35, 6, pine)
        tree(93, 36, 4, pine)

        // A lantern in the far cabin.
        rect(67, 28, 14, 8, clay)
        rect(76, 28, 5, 8, Color(0xFF945339))
        rect(78, 21, 2, 5, ink)
        rect(79, 19, 2, 1, light)
        rect(81, 17, 3, 1, light)
        for (i in 0..6) rect(71 - i, 22 + i, 6 + i * 2, 1, ink)
        for (i in 0..4) rect(71 - i, 23 + i, 1 + i * 2, 1, clay)
        rect(69, 30, 4, 4, light)
        rect(70, 30, 1, 4, amber)
        rect(69, 31, 4, 1, amber)
        rect(77, 30, 2, 3, amber)
        rect(62, 35, 35, 2, pine)
        tree(64, 37, 3, pine)

        // Water, sunlight and the short reflection beneath the cabin.
        rect(10, 37, 86, 6, Color(0xFFADD1BC))
        rect(14, 43, 77, 5, water)
        rect(18, 48, 67, 4, water)
        rect(24, 52, 54, 3, water)
        rect(35, 55, 34, 2, hill)
        rect(60, 37, 30, 1, fir)
        rect(78, 39, 15, 1, fir)
        rect(68, 38, 6, 1, amber)
        rect(70, 40, 3, 1, light)
        intArrayOf(14,8,12,5,10,3,7,2).forEachIndexed { i, width ->
            rect(50 - width / 2 + i % 3, 37 + 2 * i, width, 1, if (i < 3) light else peach)
        }
        rect(57, 46, 8, 1, mist)
        rect(72, 49, 6, 1, light)
        rect(63, 52, 5, 1, fir)
        rect(38, 42, 6, 1, light)
        rect(84, 44, 9, 1, hill)

        // Near bank and a seated bear in a vermilion scarf.
        tree(22, 43, 10, pine)
        tree(13, 44, 7, ink)
        tree(8, 42, 4, pine)
        rect(8, 41, 20, 4, pine)
        rect(12, 45, 19, 4, fir)
        rect(16, 49, 26, 4, moss)
        rect(21, 52, 28, 4, pine)
        rect(28, 56, 28, 2, pine)
        rect(36, 58, 11, 1, fir)
        rect(42, 52, 6, 1, amber)
        rect(51, 54, 8, 1, moss)
        for (x in listOf(16, 19, 23, 46)) {
            val y = if (x == 46) 51 else 47 + x % 3
            rect(x, y, 1, 4, moss)
            rect(x - 1, y - 1, 2, 2, amber)
        }
        val coat = Color(0xFFA85E3E)
        val fur = Color(0xFFE59A59)
        val scarf = Color(0xFFCE4935)
        rect(26, 51, 17, 2, ink)
        rect(28, 42, 10, 10, coat)
        rect(27, 46, 13, 5, coat)
        rect(25, 48, 4, 3, fur)
        rect(35, 45, 4, 6, fur)
        rect(38, 49, 4, 3, coat)
        rect(40, 49, 2, 2, light)
        rect(27, 32, 5, 5, coat)
        rect(28, 33, 3, 3, peach)
        rect(36, 32, 4, 5, coat)
        rect(29, 34, 10, 9, fur)
        rect(27, 36, 14, 5, fur)
        rect(27, 36, 3, 6, coat)
        rect(28, 40, 6, 3, coat)
        rect(36, 37, 2, 2, ink)
        rect(38, 39, 5, 3, light)
        rect(41, 39, 2, 2, ink)
        rect(28, 43, 12, 2, scarf)
        rect(25, 44, 5, 2, scarf)
        rect(22, 43, 4, 2, scarf)
        rect(37, 43, 2, 2, amber)
    }
}
