package com.glassfinderpro.aakif

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.abs

/**
 * Primary 10-category bottom icon rail for the unified PicsArt / Lightroom-style Photo Editor.
 */
enum class EditorCategory(val label: String) {
    AI("AI"),
    ID("ID"),
    CROP("Crop"),
    ADJUST("Adjust"),
    FILTERS("Filters"),
    RETOUCH("Retouch"),
    BG("BG"),
    TEXT("Text"),
    DRAW("Draw"),
    FRAMES("Frames")
}

enum class AiSubMode(val label: String) {
    EXTEND("Extend"),
    ERASER("Eraser"),
    REMOVE_BG("Cutout"),
    BOKEH("Bokeh"),
    UPSCALE("Upscale"),
    AUTO_ENHANCE("Auto"),
    FACE_RESTORE("Face"),
    COLORIZE("Colorize")
}

/**
 * Active sub-tool inside the editor dock that activates the inline
 * `× Cancel | Tool Name | ✓ Apply` confirmation header above the dock.
 */
sealed class EditorSubTool(val title: String) {
    data object Adjust : EditorSubTool("Adjust")
    data object Filters : EditorSubTool("Filters")
    data object CropFit : EditorSubTool("Crop & Fit")
    data object Background : EditorSubTool("Background")
    data object BorderFrame : EditorSubTool("Borders & Frames")
    data object RetouchBrush : EditorSubTool("Retouch Brush")
    data object Draw : EditorSubTool("Draw & Shapes")
    data object TextEditor : EditorSubTool("Text Layer")
    data object Sticker : EditorSubTool("Stickers")
    data object Layers : EditorSubTool("Layers")
    data object MagicEraser : EditorSubTool("Magic Eraser")
    data object AiExtend : EditorSubTool("AI Extend")
    data object AiEnhance : EditorSubTool("AI Enhance")
    data object LensBokeh : EditorSubTool("Lens Bokeh")
    data object IdPassport : EditorSubTool("ID & Passport")
}

/**
 * Non-destructive real-time color & tone adjustments.
 * Zero-lag preview runs via Android `ColorMatrix` for linear controls, and
 * full pixel commit applies vignette, fade, grain, clarity, and sharpness.
 */
@Immutable
data class AdjustParams(
    val brightness: Float = 0f,       // -1f..1f
    val contrast: Float = 0f,         // -1f..1f
    val exposure: Float = 0f,         // -1f..1f
    val highlights: Float = 0f,       // -1f..1f
    val shadows: Float = 0f,          // -1f..1f
    val saturation: Float = 0f,       // -1f..1f
    val vibrance: Float = 0f,         // -1f..1f
    val warmth: Float = 0f,           // -1f..1f
    val tint: Float = 0f,             // -1f..1f
    val clarity: Float = 0f,          // 0f..1f
    val sharpness: Float = 0f,        // 0f..1f
    val vignette: Float = 0f,         // 0f..1f
    val fade: Float = 0f,             // 0f..1f
    val grain: Float = 0f,            // 0f..1f
    val colorBalanceR: Float = 0f,    // -0.5f..0.5f
    val colorBalanceG: Float = 0f,    // -0.5f..0.5f
    val colorBalanceB: Float = 0f     // -0.5f..0.5f
) {
    fun isIdentity(): Boolean {
        val eps = 0.004f
        return abs(brightness) < eps &&
            abs(contrast) < eps &&
            abs(exposure) < eps &&
            abs(highlights) < eps &&
            abs(shadows) < eps &&
            abs(saturation) < eps &&
            abs(vibrance) < eps &&
            abs(warmth) < eps &&
            abs(tint) < eps &&
            abs(clarity) < eps &&
            abs(sharpness) < eps &&
            abs(vignette) < eps &&
            abs(fade) < eps &&
            abs(grain) < eps &&
            abs(colorBalanceR) < eps &&
            abs(colorBalanceG) < eps &&
            abs(colorBalanceB) < eps
    }

    fun needsPixelCommitOnly(): Boolean {
        val eps = 0.004f
        return abs(clarity) >= eps ||
            abs(sharpness) >= eps ||
            abs(vignette) >= eps ||
            abs(fade) >= eps ||
            abs(grain) >= eps ||
            abs(highlights) >= eps ||
            abs(shadows) >= eps ||
            abs(vibrance) >= eps
    }

    companion object {
        val IDENTITY = AdjustParams()
    }
}

enum class AdjustControl(
    val label: String,
    val min: Float,
    val max: Float
) {
    BRIGHTNESS("Brightness", -1f, 1f),
    CONTRAST("Contrast", -1f, 1f),
    EXPOSURE("Exposure", -1f, 1f),
    HIGHLIGHTS("Highlights", -1f, 1f),
    SHADOWS("Shadows", -1f, 1f),
    SATURATION("Saturation", -1f, 1f),
    VIBRANCE("Vibrance", -1f, 1f),
    WARMTH("Warmth", -1f, 1f),
    TINT("Tint", -1f, 1f),
    CLARITY("Clarity", 0f, 1f),
    SHARPNESS("Sharpness", 0f, 1f),
    VIGNETTE("Vignette", 0f, 1f),
    FADE("Fade", 0f, 1f),
    GRAIN("Grain", 0f, 1f),
    BALANCE_R("Red", -0.5f, 0.5f),
    BALANCE_G("Green", -0.5f, 0.5f),
    BALANCE_B("Blue", -0.5f, 0.5f)
}

/**
 * Built-in offline studio & print filter presets.
 */
enum class FilterPreset(val label: String, val requiresPixelPass: Boolean = false) {
    ORIGINAL("Original"),
    CRISP_PRINT("Crisp Print"),
    STUDIO_BRIGHT("Studio Bright"),
    COOL_STUDIO("Cool Studio"),
    WARM_STUDIO("Warm Studio"),
    BW("B&W"),
    HIGH_CONTRAST_INK("High Ink"),
    VINTAGE("Vintage"),
    SEPIA("Sepia"),
    MATTE_FADE("Matte Fade"),
    HDR_POP("HDR Pop"),
    DRAMATIC("Dramatic"),
    PASTEL("Pastel"),
    RETRO("Retro"),
    POSTERIZE("Posterize", requiresPixelPass = true),
    GAUSSIAN_BLUR("Soft Blur", requiresPixelPass = true),
    COLOR_SPLASH("Color Splash", requiresPixelPass = true)
}

enum class CropAspectRatio(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    PORTRAIT_4_5("4:5", 4f / 5f),
    PORTRAIT_3_4("3:4", 3f / 4f),
    LANDSCAPE_4_3("4:3", 4f / 3f),
    WIDE_16_9("16:9", 16f / 9f),
    STORY_9_16("9:16", 9f / 16f),
    BANNER_3_1("3:1", 3f),
    CINEMA_21_9("21:9", 21f / 9f),
    A4_PORTRAIT("A4", 210f / 297f)
}

enum class SquareFitMode(val label: String) {
    NONE("None"),
    COLOR("Solid Color"),
    GRADIENT("Gradient"),
    BLUR("Blur Fit")
}

@Immutable
data class CropFitParams(
    val aspectRatio: CropAspectRatio = CropAspectRatio.FREE,
    val rotation90Steps: Int = 0, // 0, 1, 2, 3
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val straightenDeg: Float = 0f, // -45..45
    val tiltH: Float = 0f,         // -25..25
    val tiltV: Float = 0f,         // -25..25
    val squareFitMode: SquareFitMode = SquareFitMode.NONE,
    val fitBgArgb: Int = Color.WHITE,
    val targetResizeW: Int? = null,
    val targetResizeH: Int? = null,
    val targetDpi: Int = 300
) {
    fun isIdentity(): Boolean =
        aspectRatio == CropAspectRatio.FREE &&
            (rotation90Steps % 4 == 0) &&
            !flipH &&
            !flipV &&
            abs(straightenDeg) < 0.1f &&
            abs(tiltH) < 0.1f &&
            abs(tiltV) < 0.1f &&
            squareFitMode == SquareFitMode.NONE &&
            targetResizeW == null &&
            targetResizeH == null
}

enum class BackgroundMode(val label: String) {
    ORIGINAL("Original"),
    TRANSPARENT("Transparent"),
    SOLID("Solid"),
    GRADIENT("Gradient"),
    BLUR("Blur")
}

@Immutable
data class BackgroundLayerConfig(
    val mode: BackgroundMode = BackgroundMode.ORIGINAL,
    val solidArgb: Int = Color.parseColor("#FFFFFF"),
    val gradientEndArgb: Int = Color.parseColor("#DBEAFE"),
    val edgeSoftness: Float = 0.35f,
    val blurStrength: Float = 0.55f
)

enum class BorderStyle(val label: String) {
    NONE("None"),
    CUT_BORDER("Cut Line"),
    INNER_OUTER("Double"),
    ROUNDED("Rounded"),
    POLAROID("Polaroid"),
    STUDIO_FRAME("Studio")
}

@Immutable
data class BorderFrameConfig(
    val style: BorderStyle = BorderStyle.NONE,
    val widthPx: Int = 18,
    val cornerRadiusDp: Float = 24f,
    val colorArgb: Int = Color.WHITE
)

enum class LayerBlendMode(val label: String) {
    NORMAL("Normal"),
    MULTIPLY("Multiply"),
    SCREEN("Screen"),
    OVERLAY("Overlay")
}

enum class StickerGlyph(val label: String, val badgeText: String, val accentArgb: Int) {
    VERIFIED("Verified", "OK", Color.parseColor("#2563EB")),
    STAR("Star", "★", Color.parseColor("#F59E0B")),
    HEART("Heart", "♥", Color.parseColor("#EF4444")),
    CROWN("VIP", "VIP", Color.parseColor("#8B5CF6")),
    STAMP("Official", "OFFICIAL", Color.parseColor("#0EA5E9")),
    NEW_BADGE("New", "NEW", Color.parseColor("#10B981")),
    SALE("Offer", "OFFER", Color.parseColor("#F97316")),
    CHECK("Done", "✓", Color.parseColor("#22C55E")),
    SPARK("Spark", "✦", Color.parseColor("#38BDF8")),
    CAMERA("Photo", "HD", Color.parseColor("#6366F1"))
}

/**
 * Non-destructive overlay layers rendered on top of the active canvas bitmap.
 * All transforms are normalized (`0f..1f` relative to canvas dimensions) so layers
 * match identically between the <= 800px interactive preview and full-res export.
 */
@Immutable
sealed class EditorLayer {
    abstract val id: String
    abstract val label: String
    abstract val xNorm: Float
    abstract val yNorm: Float
    abstract val scale: Float
    abstract val rotationDeg: Float
    abstract val opacity: Float
    abstract val visible: Boolean
    abstract val locked: Boolean
    abstract val blendMode: LayerBlendMode

    abstract fun copyBase(
        xNorm: Float = this.xNorm,
        yNorm: Float = this.yNorm,
        scale: Float = this.scale,
        rotationDeg: Float = this.rotationDeg,
        opacity: Float = this.opacity,
        visible: Boolean = this.visible,
        locked: Boolean = this.locked,
        blendMode: LayerBlendMode = this.blendMode
    ): EditorLayer

    abstract fun duplicate(): EditorLayer

    @Immutable
    data class TextLayer(
        override val id: String = UUID.randomUUID().toString(),
        val text: String,
        val colorArgb: Int = Color.WHITE,
        val bgColorArgb: Int? = null,
        val strokeColorArgb: Int? = Color.BLACK,
        val textSizeSp: Float = 26f,
        val isBold: Boolean = true,
        val isShadow: Boolean = true,
        val isWatermark: Boolean = false,
        val curveDeg: Float = 0f,
        override val xNorm: Float = 0.5f,
        override val yNorm: Float = 0.5f,
        override val scale: Float = 1f,
        override val rotationDeg: Float = 0f,
        override val opacity: Float = 1f,
        override val visible: Boolean = true,
        override val locked: Boolean = false,
        override val blendMode: LayerBlendMode = LayerBlendMode.NORMAL
    ) : EditorLayer() {
        override val label: String
            get() = if (isWatermark) "Watermark" else text.take(18).ifBlank { "Text" }

        override fun copyBase(
            xNorm: Float,
            yNorm: Float,
            scale: Float,
            rotationDeg: Float,
            opacity: Float,
            visible: Boolean,
            locked: Boolean,
            blendMode: LayerBlendMode
        ): EditorLayer = copy(
            xNorm = xNorm,
            yNorm = yNorm,
            scale = scale,
            rotationDeg = rotationDeg,
            opacity = opacity,
            visible = visible,
            locked = locked,
            blendMode = blendMode
        )

        override fun duplicate(): EditorLayer = copy(
            id = UUID.randomUUID().toString(),
            xNorm = (xNorm + 0.04f).coerceIn(0.05f, 0.95f),
            yNorm = (yNorm + 0.04f).coerceIn(0.05f, 0.95f)
        )
    }

    @Immutable
    data class StickerLayer(
        override val id: String = UUID.randomUUID().toString(),
        val sticker: StickerGlyph,
        val tintArgb: Int = sticker.accentArgb,
        override val xNorm: Float = 0.5f,
        override val yNorm: Float = 0.35f,
        override val scale: Float = 1f,
        override val rotationDeg: Float = 0f,
        override val opacity: Float = 1f,
        override val visible: Boolean = true,
        override val locked: Boolean = false,
        override val blendMode: LayerBlendMode = LayerBlendMode.NORMAL
    ) : EditorLayer() {
        override val label: String get() = "Sticker • ${sticker.label}"

        override fun copyBase(
            xNorm: Float,
            yNorm: Float,
            scale: Float,
            rotationDeg: Float,
            opacity: Float,
            visible: Boolean,
            locked: Boolean,
            blendMode: LayerBlendMode
        ): EditorLayer = copy(
            xNorm = xNorm,
            yNorm = yNorm,
            scale = scale,
            rotationDeg = rotationDeg,
            opacity = opacity,
            visible = visible,
            locked = locked,
            blendMode = blendMode
        )

        override fun duplicate(): EditorLayer = copy(
            id = UUID.randomUUID().toString(),
            xNorm = (xNorm + 0.05f).coerceIn(0.05f, 0.95f),
            yNorm = (yNorm + 0.05f).coerceIn(0.05f, 0.95f)
        )
    }

    @Immutable
    data class PipImageLayer(
        override val id: String = UUID.randomUUID().toString(),
        val imagePath: String,
        override val label: String = "Photo Overlay",
        val cornerRadiusNorm: Float = 0.06f,
        override val xNorm: Float = 0.5f,
        override val yNorm: Float = 0.5f,
        override val scale: Float = 0.45f,
        override val rotationDeg: Float = 0f,
        override val opacity: Float = 1f,
        override val visible: Boolean = true,
        override val locked: Boolean = false,
        override val blendMode: LayerBlendMode = LayerBlendMode.NORMAL
    ) : EditorLayer() {
        override fun copyBase(
            xNorm: Float,
            yNorm: Float,
            scale: Float,
            rotationDeg: Float,
            opacity: Float,
            visible: Boolean,
            locked: Boolean,
            blendMode: LayerBlendMode
        ): EditorLayer = copy(
            xNorm = xNorm,
            yNorm = yNorm,
            scale = scale,
            rotationDeg = rotationDeg,
            opacity = opacity,
            visible = visible,
            locked = locked,
            blendMode = blendMode
        )

        override fun duplicate(): EditorLayer = copy(
            id = UUID.randomUUID().toString(),
            xNorm = (xNorm + 0.04f).coerceIn(0.05f, 0.95f),
            yNorm = (yNorm + 0.04f).coerceIn(0.05f, 0.95f)
        )
    }

    @Immutable
    data class SuitOverlayLayer(
        override val id: String = UUID.randomUUID().toString(),
        val suitStyle: FormalSuitStyle,
        override val xNorm: Float = 0.5f,
        override val yNorm: Float = 0.86f,
        override val scale: Float = 1f,
        override val rotationDeg: Float = 0f,
        override val opacity: Float = 1f,
        override val visible: Boolean = true,
        override val locked: Boolean = false,
        override val blendMode: LayerBlendMode = LayerBlendMode.NORMAL
    ) : EditorLayer() {
        override val label: String get() = suitStyle.label

        override fun copyBase(
            xNorm: Float,
            yNorm: Float,
            scale: Float,
            rotationDeg: Float,
            opacity: Float,
            visible: Boolean,
            locked: Boolean,
            blendMode: LayerBlendMode
        ): EditorLayer = copy(
            xNorm = xNorm,
            yNorm = yNorm,
            scale = scale,
            rotationDeg = rotationDeg,
            opacity = opacity,
            visible = visible,
            locked = locked,
            blendMode = blendMode
        )

        override fun duplicate(): EditorLayer = copy(
            id = UUID.randomUUID().toString()
        )
    }
}

enum class DrawBrushType(val label: String) {
    SOLID("Brush"),
    SOFT("Soft"),
    NEON("Neon"),
    DASHED("Dashed"),
    ERASER("Eraser"),
    LINE("Line"),
    ARROW("Arrow"),
    RECT("Rect"),
    CIRCLE("Circle")
}

@Immutable
data class NormPoint(val x: Float, val y: Float)

@Immutable
data class DrawStroke(
    val id: String = UUID.randomUUID().toString(),
    val brush: DrawBrushType,
    val colorArgb: Int,
    val widthNorm: Float, // relative to min(w, h)
    val opacity: Float = 1f,
    val points: List<NormPoint>
)

enum class RetouchBrushMode(val label: String) {
    SKIN_SMOOTH("Smooth"),
    BLEMISH_HEAL("Heal"),
    BRIGHTEN("Brighten"),
    DODGE("Dodge"),
    BURN("Burn")
}

enum class CollageLayout(val label: String, val requiredMin: Int, val slotCount: Int) {
    TWO_VERT("2 Split", 2, 2),
    TWO_HORIZ("2 Stack", 2, 2),
    THREE_GRID("3 Grid", 3, 3),
    FOUR_GRID("4 Grid", 4, 4),
    FIVE_MIX("5 Mix", 5, 5),
    SIX_GRID("6 Grid", 6, 6)
}

enum class ExportImageFormat(val label: String, val extension: String, val mimeType: String) {
    JPG("JPG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png")
}

@Immutable
data class ExportConfig(
    val format: ExportImageFormat = ExportImageFormat.JPG,
    val targetKb: Int? = null, // null = Auto high quality, else 20/30/50/100/200
    val dpi: Int = 300,
    val quality: Int = 92
)

@Immutable
data class RecentEditItem(
    val id: String,
    val filePath: String,
    val displayName: String,
    val timestampMs: Long
)

/**
 * Disk-backed bounded undo/redo stack (max 12 snapshots) storing compressed JPEG/PNG bytes in
 * `cacheDir/editor_history/`. Never retains 12 raw ARGB bitmaps in RAM, eliminating OOM crashes
 * on budget devices while allowing instant undo/redo.
 */
class EditorHistoryStack(
    context: Context,
    private val maxSteps: Int = 12
) {
    private val historyDir = File(context.cacheDir, "editor_history").apply { mkdirs() }
    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()

    var canUndo: Boolean = false
        private set
    var canRedo: Boolean = false
        private set
    var stepCount: Int = 0
        private set

    private fun syncFlags() {
        canUndo = undoStack.size > 1
        canRedo = redoStack.isNotEmpty()
        stepCount = undoStack.size
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        undoStack.clear()
        redoStack.clear()
        historyDir.listFiles()?.forEach { runCatching { it.delete() } }
        syncFlags()
    }

    suspend fun pushBitmap(bitmap: Bitmap) = withContext(Dispatchers.IO) {
        if (bitmap.isRecycled) return@withContext
        val fileName = "snap_${System.nanoTime()}_${UUID.randomUUID().toString().take(6)}.png"
        val outFile = File(historyDir, fileName)
        FileOutputStream(outFile).use { fos ->
            // Use fast JPEG for opaque high-res photos to save flash & I/O; PNG if alpha present
            if (bitmap.hasAlpha()) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            } else {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
            fos.flush()
        }

        // Clear redo branch on new commit
        while (redoStack.isNotEmpty()) {
            val stale = redoStack.removeLast()
            runCatching { File(historyDir, stale).delete() }
        }

        undoStack.addLast(fileName)
        while (undoStack.size > maxSteps) {
            val oldest = undoStack.removeFirst()
            runCatching { File(historyDir, oldest).delete() }
        }
        syncFlags()
    }

    suspend fun undo(): Bitmap? = withContext(Dispatchers.IO) {
        if (undoStack.size <= 1) return@withContext null
        val current = undoStack.removeLast()
        redoStack.addLast(current)
        val previous = undoStack.lastOrNull() ?: return@withContext null
        syncFlags()
        decodeSnapshot(previous)
    }

    suspend fun redo(): Bitmap? = withContext(Dispatchers.IO) {
        if (redoStack.isEmpty()) return@withContext null
        val next = redoStack.removeLast()
        undoStack.addLast(next)
        syncFlags()
        decodeSnapshot(next)
    }

    private fun decodeSnapshot(fileName: String): Bitmap? {
        val file = File(historyDir, fileName)
        if (!file.exists()) return null
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }
        return runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
    }
}

/**
 * Helper color swatch palette shared across Background, Text, Border, and Draw pickers.
 */
object EditorColorSwatches {
    val backgroundPresets: List<Pair<String, Int>> = listOf(
        "White" to Color.parseColor("#FFFFFF"),
        "Passport Blue" to Color.parseColor("#2563EB"),
        "Sky Blue" to Color.parseColor("#93C5FD"),
        "Ice Grey" to Color.parseColor("#E2E8F0"),
        "Light Grey" to Color.parseColor("#CBD5E1"),
        "Charcoal" to Color.parseColor("#1E293B"),
        "Navy" to Color.parseColor("#0F172A"),
        "Red" to Color.parseColor("#DC2626"),
        "Black" to Color.parseColor("#000000")
    )

    val drawAndTextPresets: List<Int> = listOf(
        Color.parseColor("#FFFFFF"),
        Color.parseColor("#000000"),
        Color.parseColor("#2563EB"),
        Color.parseColor("#38BDF8"),
        Color.parseColor("#22C55E"),
        Color.parseColor("#F59E0B"),
        Color.parseColor("#EF4444"),
        Color.parseColor("#EC4899"),
        Color.parseColor("#A855F7")
    )
}
