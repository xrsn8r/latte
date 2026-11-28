package app.latte.shots

import android.content.ComponentName
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import app.latte.LatteApp
import app.latte.data.AppEntry
import app.latte.data.AppRepository
import app.latte.data.Categorizer

/** A [LatteApp] with a fixed, fake set of installed apps, for Robolectric screenshots. */
class FakeLatteApp : LatteApp() {
    override fun createAppRepository(): AppRepository = FakeApps(this, scope)
}

private data class Fake(val label: String, val pkg: String, val color: Long, val glyph: String)

private val fakes = listOf(
    Fake("Phone", "com.android.dialer", 0xFF34C759, "☏"),
    Fake("Messages", "com.google.android.apps.messaging", 0xFF30D158, "✉"),
    Fake("Chrome", "com.android.chrome", 0xFFF2F2F2, "◎"),
    Fake("Camera", "com.android.camera", 0xFF3A3A3C, "◉"),
    Fake("Calendar", "com.google.android.calendar", 0xFFFFFFFF, "28"),
    Fake("Photos", "com.google.android.apps.photos", 0xFFFFFFFF, "✿"),
    Fake("Maps", "com.google.android.apps.maps", 0xFF5AC8FA, "➤"),
    Fake("Weather", "com.example.weather", 0xFF0A84FF, "☀"),
    Fake("Clock", "com.google.android.deskclock", 0xFF1C1C1E, "◷"),
    Fake("Gmail", "com.google.android.gm", 0xFFFFFFFF, "M"),
    Fake("Keep Notes", "com.google.android.keep", 0xFFFFCC00, "✎"),
    Fake("YouTube", "com.google.android.youtube", 0xFFFF3B30, "▶"),
    Fake("Spotify", "com.spotify.music", 0xFF1DB954, "≋"),
    Fake("Play Store", "com.android.vending", 0xFFFFFFFF, "▷"),
    Fake("Contacts", "com.android.contacts", 0xFF8E8E93, "☺"),
    Fake("Files", "com.google.android.documentsui", 0xFF0A84FF, "▤"),
    Fake("Wallet", "com.google.android.apps.walletnfcrel", 0xFF1C1C1E, "▭"),
    Fake("Latte Settings", "app.latte.settings", 0xFF8E8E93, "⚙"),
    Fake("Settings", "com.android.settings", 0xFF8E8E93, "⚙"),
    Fake("Calculator", "com.google.android.calculator", 0xFFFF9F0A, "±"),
    Fake("Recorder", "com.google.android.apps.recorder", 0xFFFF375F, "●"),
    Fake("Instagram", "com.instagram.android", 0xFFE1306C, "◐"),
    Fake("WhatsApp", "com.whatsapp", 0xFF25D366, "✆"),
    Fake("Discord", "com.discord", 0xFF5865F2, "◕"),
    Fake("Reddit", "com.reddit.frontpage", 0xFFFF4500, "◔"),
    Fake("Netflix", "com.netflix.mediaclient", 0xFF141414, "N"),
    Fake("Strava", "com.strava", 0xFFFC4C02, "▲"),
    Fake("Duolingo", "com.duolingo", 0xFF58CC02, "◍"),
    Fake("Amazon", "com.amazon.mShop.android.shopping", 0xFF232F3E, "a"),
    Fake("Uber", "com.ubercab", 0xFF000000, "U"),
    Fake("Kindle", "com.amazon.kindle", 0xFF1A1A1A, "K"),
    Fake("Lightroom", "com.adobe.lrmobile", 0xFF31A8FF, "Lr"),
    Fake("Notion", "notion.id", 0xFFFFFFFF, "N"),
    Fake("Revolut", "com.revolut.revolut", 0xFF191C1F, "R"),
    Fake("Chess", "com.chess", 0xFF769656, "♞"),
    Fake("Minecraft", "com.mojang.minecraftpe", 0xFF6A9E3A, "▦"),
)

private class GlyphDrawable(private val glyph: String, private val dark: Boolean) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (dark) 0xFF1C1C1E.toInt() else 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        paint.textSize = b.width() * (if (glyph.length > 1) 0.2f else 0.26f)
        val y = b.exactCenterY() - (paint.descent() + paint.ascent()) / 2
        canvas.drawText(glyph, b.exactCenterX(), y, paint)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

private class FakeApps(context: LatteApp, scope: kotlinx.coroutines.CoroutineScope) : AppRepository(context, scope) {
    override fun queryApps(): List<AppEntry> = fakes.mapIndexed { i, f ->
        AppEntry(
            key = "${f.pkg}/.Main#0",
            label = f.label,
            packageName = f.pkg,
            component = ComponentName(f.pkg, "${f.pkg}.Main"),
            user = Process.myUserHandle(),
            isWorkProfile = false,
            category = Categorizer.categorize(null, f.pkg, f.label),
            firstInstallTime = 1_700_000_000_000L + i * 86_400_000L,
        )
    }.sortedBy { it.label.lowercase() }

    override fun rawIcon(entry: AppEntry): Drawable {
        val f = fakes.first { it.pkg == entry.packageName }
        val light = (f.color and 0xFFFFFF) > 0xDDDDDD
        return AdaptiveIconDrawable(ColorDrawable(f.color.toInt()), GlyphDrawable(f.glyph, dark = light))
    }
}
