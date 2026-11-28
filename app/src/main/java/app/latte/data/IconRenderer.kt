package app.latte.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.core.graphics.createBitmap

/** Renders any Android icon into an iOS-style squircle tile. */
object IconRenderer {

    fun render(drawable: Drawable, px: Int): Bitmap {
        val out = createBitmap(px, px)
        val canvas = Canvas(out)
        canvas.clipPath(Squircle.androidPath(0f, 0f, px.toFloat(), px.toFloat()))

        if (drawable is AdaptiveIconDrawable) {
            // Adaptive layers are 108dp with the visible area being the central 72dp,
            // i.e. layers extend 25% beyond the visible bounds on each side.
            val extra = px / 4
            val l = -extra
            val r = px + extra
            val bg = drawable.background
            if (bg != null) {
                bg.setBounds(l, l, r, r)
                bg.draw(canvas)
            } else {
                canvas.drawColor(Color.WHITE)
            }
            drawable.foreground?.let {
                it.setBounds(l, l, r, r)
                it.draw(canvas)
            }
        } else if (isFullBleed(drawable)) {
            drawable.setBounds(0, 0, px, px)
            drawable.draw(canvas)
        } else {
            // Legacy transparent icon: place it on a white tile, like iOS does for odd shapes.
            canvas.drawColor(Color.WHITE)
            val pad = (px * 0.15f).toInt()
            drawable.setBounds(pad, pad, px - pad, px - pad)
            drawable.draw(canvas)
        }
        return out
    }

    /** True when the legacy icon is an opaque square that should fill the whole tile. */
    private fun isFullBleed(drawable: Drawable): Boolean {
        val probe = 48
        val bmp = createBitmap(probe, probe)
        val c = Canvas(bmp)
        drawable.setBounds(0, 0, probe, probe)
        drawable.draw(c)
        val i = 6
        val samples = listOf(i to i, probe - 1 - i to i, i to probe - 1 - i, probe - 1 - i to probe - 1 - i, probe / 2 to 1, 1 to probe / 2)
        val opaque = samples.all { (x, y) -> Color.alpha(bmp.getPixel(x, y)) > 240 }
        bmp.recycle()
        return opaque
    }
}
