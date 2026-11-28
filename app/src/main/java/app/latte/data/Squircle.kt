package app.latte.data

import android.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * Superellipse ("squircle") outline approximating the iOS continuous-corner icon mask.
 * Points are normalised to the unit square [0,1]x[0,1].
 */
object Squircle {
    private const val EXPONENT = 5.0
    private const val SEGMENTS = 160

    val unitPoints: FloatArray by lazy {
        val pts = FloatArray(SEGMENTS * 2)
        for (i in 0 until SEGMENTS) {
            val t = 2 * PI * i / SEGMENTS
            val c = cos(t)
            val s = sin(t)
            val x = sign(c) * abs(c).pow(2.0 / EXPONENT)
            val y = sign(s) * abs(s).pow(2.0 / EXPONENT)
            pts[i * 2] = (0.5 + 0.5 * x).toFloat()
            pts[i * 2 + 1] = (0.5 + 0.5 * y).toFloat()
        }
        pts
    }

    fun androidPath(left: Float, top: Float, width: Float, height: Float): Path {
        val p = unitPoints
        return Path().apply {
            moveTo(left + p[0] * width, top + p[1] * height)
            var i = 2
            while (i < p.size) {
                lineTo(left + p[i] * width, top + p[i + 1] * height)
                i += 2
            }
            close()
        }
    }
}
