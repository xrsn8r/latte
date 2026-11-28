package app.latte.data

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/** What the launcher draws as its backdrop (and blurs behind the dock, folders and library). */
sealed interface WallpaperImage {
    /** A bitmap we can blur: user photo or readable system wallpaper. */
    data class Bitmap(val image: ImageBitmap, val isLight: Boolean) : WallpaperImage

    /** A built-in gradient drawn in code. */
    data class Preset(val preset: WallpaperPreset) : WallpaperImage

    /** System wallpaper that Android won't let us read: shown through the window, blurred via the window. */
    data object Unreadable : WallpaperImage
}

data class WallpaperPreset(
    val id: String,
    val name: String,
    val colors: List<Color>,
    val glows: List<Pair<Color, Offset>>,
)

object WallpaperPresets {
    val all = listOf(
        WallpaperPreset(
            "latte", "Latte",
            listOf(Color(0xFFF3E3CF), Color(0xFFC89F78), Color(0xFF6B4630), Color(0xFF2E1D14)),
            listOf(Color(0xCCFFF4E6) to Offset(0.15f, 0.12f), Color(0x99A0623A) to Offset(0.9f, 0.55f)),
        ),
        WallpaperPreset(
            "dusk", "Dusk",
            listOf(Color(0xFF2B1B5A), Color(0xFF7B2F7A), Color(0xFFE0566B), Color(0xFFF7A35C)),
            listOf(Color(0xAAFFC27A) to Offset(0.8f, 0.85f), Color(0x995B3BE0) to Offset(0.1f, 0.2f)),
        ),
        WallpaperPreset(
            "ocean", "Ocean",
            listOf(Color(0xFF041B3A), Color(0xFF0B4F7A), Color(0xFF1C8BA8), Color(0xFF7FD3D0)),
            listOf(Color(0x9960E0FF) to Offset(0.85f, 0.2f), Color(0x88004466) to Offset(0.2f, 0.8f)),
        ),
        WallpaperPreset(
            "meadow", "Meadow",
            listOf(Color(0xFFDDF2C2), Color(0xFF8CC57E), Color(0xFF2E7D5B), Color(0xFF0E3B33)),
            listOf(Color(0xAAFFF6B0) to Offset(0.2f, 0.15f), Color(0x8836A07A) to Offset(0.9f, 0.7f)),
        ),
        WallpaperPreset(
            "graphite", "Graphite",
            listOf(Color(0xFF3A3D45), Color(0xFF1F2127), Color(0xFF0D0E11), Color(0xFF000000)),
            listOf(Color(0x664E5D7A) to Offset(0.8f, 0.15f), Color(0x55785A4E) to Offset(0.15f, 0.75f)),
        ),
        WallpaperPreset(
            "blossom", "Blossom",
            listOf(Color(0xFFFFE4EC), Color(0xFFF7A8C4), Color(0xFFB86FC9), Color(0xFF4C3A8F)),
            listOf(Color(0xBBFFFFFF) to Offset(0.25f, 0.1f), Color(0x88FF7AA8) to Offset(0.85f, 0.6f)),
        ),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all.first()
}

fun DrawScope.drawPreset(preset: WallpaperPreset) {
    drawRect(Brush.linearGradient(preset.colors, start = Offset.Zero, end = Offset(size.width * 0.6f, size.height)))
    val r = max(size.width, size.height) * 0.6f
    for ((color, at) in preset.glows) {
        val center = Offset(at.x * size.width, at.y * size.height)
        drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, r), r, center)
    }
}

class WallpaperRepository(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settings: SettingsRepository,
) {
    private val wm = WallpaperManager.getInstance(context)
    private val photoFile = File(context.filesDir, "wallpaper.jpg")
    private val _image = MutableStateFlow<WallpaperImage?>(null)
    val image: StateFlow<WallpaperImage?> = _image.asStateFlow()
    private var loadJob: Job? = null
    private var ignoreNextSystemChange = false

    init {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) runCatching {
            wm.addOnColorsChangedListener({ _, which ->
                if (which and WallpaperManager.FLAG_SYSTEM != 0) {
                    if (ignoreNextSystemChange) {
                        ignoreNextSystemChange = false
                    } else if (settings.current.wallpaper != WallpaperChoice.System) {
                        // The user picked a wallpaper elsewhere: follow the system again.
                        settings.update { it.copy(wallpaper = WallpaperChoice.System) }
                    }
                    reload()
                }
            }, Handler(Looper.getMainLooper()))
        }
        reload()
    }

    fun reload() {
        loadJob?.cancel()
        loadJob = scope.launch(Dispatchers.IO) {
            _image.value = when (val choice = settings.current.wallpaper) {
                WallpaperChoice.System -> readSystem()
                WallpaperChoice.Photo -> readPhoto() ?: readSystem()
                is WallpaperChoice.Preset -> WallpaperImage.Preset(WallpaperPresets.byId(choice.id))
            }
        }
    }

    val canReadSystemWallpaper: Boolean
        get() = runCatching { wm.drawable != null }.getOrDefault(false)

    private fun screenSize(): Pair<Int, Int> {
        val dm = context.resources.displayMetrics
        return dm.widthPixels to dm.heightPixels
    }

    private fun readSystem(): WallpaperImage {
        val drawable = runCatching { wm.drawable }.getOrNull() ?: return WallpaperImage.Unreadable
        val (w, h) = screenSize()
        val bmp = (drawable as? BitmapDrawable)?.bitmap ?: drawable.toBitmap(w, h)
        return WallpaperImage.Bitmap(fitToScreen(bmp, w, h).asImageBitmap(), isLight(bmp))
    }

    private fun readPhoto(): WallpaperImage? {
        if (!photoFile.exists()) return null
        val bmp = BitmapFactory.decodeFile(photoFile.absolutePath) ?: return null
        return WallpaperImage.Bitmap(bmp.asImageBitmap(), isLight(bmp))
    }

    /** Center-crops to the screen aspect so blur coordinates line up with what is shown. */
    private fun fitToScreen(src: Bitmap, w: Int, h: Int): Bitmap {
        val scale = max(w.toFloat() / src.width, h.toFloat() / src.height)
        val sw = (src.width * scale).toInt().coerceAtLeast(w)
        val sh = (src.height * scale).toInt().coerceAtLeast(h)
        val scaled = if (sw == src.width && sh == src.height) src else src.scale(sw, sh)
        val x = (sw - w) / 2
        val y = (sh - h) / 2
        return Bitmap.createBitmap(scaled, x, y, w, h)
    }

    private fun isLight(bmp: Bitmap): Boolean {
        val small = bmp.scale(8, 8)
        var lum = 0.0
        for (x in 0 until 8) for (y in 0 until 8) {
            val c = small.getPixel(x, y)
            lum += (0.2126 * android.graphics.Color.red(c) + 0.7152 * android.graphics.Color.green(c) + 0.0722 * android.graphics.Color.blue(c)) / 255.0
        }
        return lum / 64 > 0.72
    }

    /** Copies a picked photo into Latte (downscaled), optionally applying it system-wide. */
    suspend fun setPhoto(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val (w, h) = screenSize()
        val bmp = runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            var sample = 1
            while (opts.outWidth / (sample * 2) >= w && opts.outHeight / (sample * 2) >= h) sample *= 2
            val decode = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decode) }
        }.getOrNull() ?: return@withContext false
        val fitted = fitToScreen(bmp, w, h)
        photoFile.outputStream().use { fitted.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        settings.update { it.copy(wallpaper = WallpaperChoice.Photo) }
        if (settings.current.applyWallpaperToSystem) applyToSystem(fitted)
        reload()
        true
    }

    suspend fun setPreset(preset: WallpaperPreset) = withContext(Dispatchers.IO) {
        settings.update { it.copy(wallpaper = WallpaperChoice.Preset(preset.id)) }
        reload()
        if (settings.current.applyWallpaperToSystem) {
            val (w, h) = screenSize()
            val img = ImageBitmap(w, h)
            CanvasDrawScope().draw(Density(context), LayoutDirection.Ltr, Canvas(img), Size(w.toFloat(), h.toFloat())) {
                drawPreset(preset)
            }
            applyToSystem(img.asAndroidBitmap())
        }
    }

    fun useSystem() {
        settings.update { it.copy(wallpaper = WallpaperChoice.System) }
        reload()
    }

    private fun applyToSystem(bitmap: Bitmap) {
        runCatching {
            ignoreNextSystemChange = true
            wm.setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
        }.onFailure {
            ignoreNextSystemChange = false
            Log.w("LatteWallpaper", "Could not set system wallpaper", it)
        }
    }
}
