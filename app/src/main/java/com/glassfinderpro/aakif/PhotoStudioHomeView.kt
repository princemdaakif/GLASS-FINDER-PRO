package com.glassfinderpro.aakif

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.glassfinderpro.aakif.ui.theme.InterFontFamily

/**
 * Dedicated design tokens for the redesigned Photo Studio home screen.
 * Matches the obsidian dark gradient system strictly while preserving every live binding.
 */
private object StudioHomeTokens {
    val Bg = Color(0xFF070B16)
    val TopLeftGlow = Color(0xFF3B82F6).copy(alpha = 0.20f)
    val Surface = Color(0xFF0F1626)
    val Border = Color(0xFF222E48)
    val CardTop = Color(0xFF10182A)
    val CardBottom = Color(0xFF0C1322)
    val CardBorder = Color(0xFF1C2740)
    val TextPrimary = Color(0xFFF1F5FB)
    val TextMuted = Color(0xFF8A97B2)
    val QuickIconTint = Color(0xFF60A5FA)
    val StatusGreen = Color(0xFF22C55E)

    val HeroStart = Color(0xFF2563EB)
    val HeroMid = Color(0xFF4F46E5)
    val HeroEnd = Color(0xFF6D28D9)
    val HeroShadow = Color(0xFF4F46E5).copy(alpha = 0.35f)
    val HeroPrimaryText = Color(0xFF1E40AF)

    val ToolPassport = Color(0xFF3B82F6)
    val ToolA4Print = Color(0xFF22C55E)
    val ToolAiExtend = Color(0xFFA78BFA)
    val ToolEraser = Color(0xFFF59E0B)
    val ToolCutout = Color(0xFFEC4899)
    val ToolUpscale = Color(0xFF06B6D4)

    val ShimmerBase = Color(0xFF111A2E)
    val ShimmerHighlight = Color(0xFF1E2C47)
}

private fun studioInter(
    sizeSp: Float,
    weight: FontWeight = FontWeight.Normal,
    color: Color = StudioHomeTokens.TextPrimary,
    letterSpacingSp: Float = 0f,
    tabular: Boolean = false
) = TextStyle(
    fontFamily = InterFontFamily,
    fontSize = sizeSp.sp,
    fontWeight = weight,
    letterSpacing = letterSpacingSp.sp,
    color = color,
    fontFeatureSettings = if (tabular) "tnum" else null
)

/**
 * Crisp 24x24 outline icons with 1.9 stroke, rounded caps and joins.
 */
private object StudioOutlineIcons {
    private fun outlineIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
    }

    val Back: ImageVector by lazy {
        outlineIcon("studio_back") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 18f)
                lineTo(9f, 12f)
                lineTo(15f, 6f)
            }
        }
    }

    val ImagePlus: ImageVector by lazy {
        outlineIcon("studio_image_plus") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19f, 5f)
                horizontalLineTo(5f)
                curveTo(3.9f, 5f, 3f, 5.9f, 3f, 7f)
                verticalLineTo(17f)
                curveTo(3f, 18.1f, 3.9f, 19f, 5f, 19f)
                horizontalLineTo(12.5f)
                moveTo(3f, 15.5f)
                lineTo(8f, 10.5f)
                lineTo(12.5f, 15f)
                moveTo(11f, 13.5f)
                lineTo(13.5f, 11f)
                lineTo(17f, 14.5f)
                moveTo(19f, 13f)
                verticalLineTo(21f)
                moveTo(15f, 17f)
                horizontalLineTo(23f)
            }
            path(
                fill = SolidColor(Color.White),
                stroke = null
            ) {
                moveTo(8.5f, 9f)
                curveTo(7.95f, 9f, 7.5f, 8.55f, 7.5f, 8f)
                curveTo(7.5f, 7.45f, 7.95f, 7f, 8.5f, 7f)
                curveTo(9.05f, 7f, 9.5f, 7.45f, 9.5f, 8f)
                curveTo(9.5f, 8.55f, 9.05f, 9f, 8.5f, 9f)
                close()
            }
        }
    }

    val Camera: ImageVector by lazy {
        outlineIcon("studio_camera") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 8.5f)
                curveTo(4f, 7.4f, 4.9f, 6.5f, 6f, 6.5f)
                horizontalLineTo(8f)
                lineTo(9.4f, 4.5f)
                horizontalLineTo(14.6f)
                lineTo(16f, 6.5f)
                horizontalLineTo(18f)
                curveTo(19.1f, 6.5f, 20f, 7.4f, 20f, 8.5f)
                verticalLineTo(17.5f)
                curveTo(20f, 18.6f, 19.1f, 19.5f, 18f, 19.5f)
                horizontalLineTo(6f)
                curveTo(4.9f, 19.5f, 4f, 18.6f, 4f, 17.5f)
                close()
                moveTo(15.2f, 13f)
                curveTo(15.2f, 14.77f, 13.77f, 16.2f, 12f, 16.2f)
                curveTo(10.23f, 16.2f, 8.8f, 14.77f, 8.8f, 13f)
                curveTo(8.8f, 11.23f, 10.23f, 9.8f, 12f, 9.8f)
                curveTo(13.77f, 9.8f, 15.2f, 11.23f, 15.2f, 13f)
                close()
            }
        }
    }

    val PrintSheet: ImageVector by lazy {
        outlineIcon("studio_print_sheet") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 9f)
                verticalLineTo(4f)
                horizontalLineTo(17f)
                verticalLineTo(9f)
                moveTo(7f, 17f)
                horizontalLineTo(5f)
                curveTo(3.9f, 17f, 3f, 16.1f, 3f, 15f)
                verticalLineTo(11f)
                curveTo(3f, 9.9f, 3.9f, 9f, 5f, 9f)
                horizontalLineTo(19f)
                curveTo(20.1f, 9f, 21f, 9.9f, 21f, 11f)
                verticalLineTo(15f)
                curveTo(21f, 16.1f, 20.1f, 17f, 19f, 17f)
                horizontalLineTo(17f)
                moveTo(7f, 14f)
                horizontalLineTo(17f)
                verticalLineTo(20f)
                horizontalLineTo(7f)
                close()
            }
        }
    }

    val Blank: ImageVector by lazy {
        outlineIcon("studio_blank") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 4.5f)
                horizontalLineTo(17.5f)
                curveTo(18.6f, 4.5f, 19.5f, 5.4f, 19.5f, 6.5f)
                verticalLineTo(17.5f)
                curveTo(19.5f, 18.6f, 18.6f, 19.5f, 17.5f, 19.5f)
                horizontalLineTo(6.5f)
                curveTo(5.4f, 19.5f, 4.5f, 18.6f, 4.5f, 17.5f)
                verticalLineTo(6.5f)
                curveTo(4.5f, 5.4f, 5.4f, 4.5f, 6.5f, 4.5f)
                close()
            }
        }
    }

    val Collage: ImageVector by lazy {
        outlineIcon("studio_collage") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 4f)
                horizontalLineTo(10.5f)
                verticalLineTo(10.5f)
                horizontalLineTo(4f)
                close()
                moveTo(13.5f, 4f)
                horizontalLineTo(20f)
                verticalLineTo(10.5f)
                horizontalLineTo(13.5f)
                close()
                moveTo(4f, 13.5f)
                horizontalLineTo(10.5f)
                verticalLineTo(20f)
                horizontalLineTo(4f)
                close()
                moveTo(13.5f, 13.5f)
                horizontalLineTo(20f)
                verticalLineTo(20f)
                horizontalLineTo(13.5f)
                close()
            }
        }
    }

    val Passport: ImageVector by lazy {
        outlineIcon("studio_passport") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 4f)
                horizontalLineTo(19f)
                curveTo(20.1f, 4f, 21f, 4.9f, 21f, 6f)
                verticalLineTo(18f)
                curveTo(21f, 19.1f, 20.1f, 20f, 19f, 20f)
                horizontalLineTo(5f)
                curveTo(3.9f, 20f, 3f, 19.1f, 3f, 18f)
                verticalLineTo(6f)
                curveTo(3f, 4.9f, 3.9f, 4f, 5f, 4f)
                close()
                moveTo(12f, 11.2f)
                curveTo(13.3f, 11.2f, 14.3f, 10.2f, 14.3f, 8.9f)
                curveTo(14.3f, 7.6f, 13.3f, 6.6f, 12f, 6.6f)
                curveTo(10.7f, 6.6f, 9.7f, 7.6f, 9.7f, 8.9f)
                curveTo(9.7f, 10.2f, 10.7f, 11.2f, 12f, 11.2f)
                close()
                moveTo(7.4f, 16.9f)
                curveTo(8.1f, 14.8f, 9.9f, 13.6f, 12f, 13.6f)
                curveTo(14.1f, 13.6f, 15.9f, 14.8f, 16.6f, 16.9f)
            }
        }
    }

    val A4Print: ImageVector by lazy {
        outlineIcon("studio_a4_print") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(14f, 3.5f)
                horizontalLineTo(7f)
                curveTo(5.9f, 3.5f, 5f, 4.4f, 5f, 5.5f)
                verticalLineTo(18.5f)
                curveTo(5f, 19.6f, 5.9f, 20.5f, 7f, 20.5f)
                horizontalLineTo(17f)
                curveTo(18.1f, 20.5f, 19f, 19.6f, 19f, 18.5f)
                verticalLineTo(8.5f)
                close()
                moveTo(14f, 3.5f)
                verticalLineTo(8.5f)
                horizontalLineTo(19f)
                moveTo(8.5f, 12.5f)
                horizontalLineTo(15.5f)
                moveTo(8.5f, 16f)
                horizontalLineTo(13f)
            }
        }
    }

    val AiExtend: ImageVector by lazy {
        outlineIcon("studio_ai_extend") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 4f)
                horizontalLineTo(20f)
                verticalLineTo(9f)
                moveTo(20f, 4f)
                lineTo(14f, 10f)
                moveTo(9f, 20f)
                horizontalLineTo(4f)
                verticalLineTo(15f)
                moveTo(4f, 20f)
                lineTo(10f, 14f)
            }
        }
    }

    val Eraser: ImageVector by lazy {
        outlineIcon("studio_eraser") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7.5f, 19.5f)
                horizontalLineTo(20f)
                moveTo(4.2f, 14.8f)
                lineTo(13.2f, 5.8f)
                curveTo(14f, 5f, 15.3f, 5f, 16.1f, 5.8f)
                lineTo(18.7f, 8.4f)
                curveTo(19.5f, 9.2f, 19.5f, 10.5f, 18.7f, 11.3f)
                lineTo(10.5f, 19.5f)
                horizontalLineTo(7.5f)
                lineTo(4.2f, 16.2f)
                curveTo(3.6f, 15.6f, 3.6f, 15.4f, 4.2f, 14.8f)
                close()
                moveTo(10.2f, 8.8f)
                lineTo(15.2f, 13.8f)
            }
        }
    }

    val Cutout: ImageVector by lazy {
        outlineIcon("studio_cutout") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 7.2f)
                curveTo(9f, 8.6f, 7.8f, 9.8f, 6.4f, 9.8f)
                curveTo(5f, 9.8f, 3.8f, 8.6f, 3.8f, 7.2f)
                curveTo(3.8f, 5.8f, 5f, 4.6f, 6.4f, 4.6f)
                curveTo(7.8f, 4.6f, 9f, 5.8f, 9f, 7.2f)
                close()
                moveTo(9f, 16.8f)
                curveTo(9f, 18.2f, 7.8f, 19.4f, 6.4f, 19.4f)
                curveTo(5f, 19.4f, 3.8f, 18.2f, 3.8f, 16.8f)
                curveTo(3.8f, 15.4f, 5f, 14.2f, 6.4f, 14.2f)
                curveTo(7.8f, 14.2f, 9f, 15.4f, 9f, 16.8f)
                close()
                moveTo(8.5f, 9f)
                lineTo(19.5f, 18.5f)
                moveTo(8.5f, 15f)
                lineTo(19.5f, 5.5f)
            }
        }
    }

    val Upscale: ImageVector by lazy {
        outlineIcon("studio_upscale") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.5f)
                lineTo(13.9f, 8.6f)
                lineTo(19f, 10.5f)
                lineTo(13.9f, 12.4f)
                lineTo(12f, 17.5f)
                lineTo(10.1f, 12.4f)
                lineTo(5f, 10.5f)
                lineTo(10.1f, 8.6f)
                close()
                moveTo(18.5f, 16.5f)
                lineTo(19.1f, 18.1f)
                lineTo(20.7f, 18.7f)
                lineTo(19.1f, 19.3f)
                lineTo(18.5f, 20.9f)
                lineTo(17.9f, 19.3f)
                lineTo(16.3f, 18.7f)
                lineTo(17.9f, 18.1f)
                close()
            }
        }
    }
}

private data class StudioToolCardSpec(
    val toolKey: String,
    val title: String,
    val description: String,
    val color: Color,
    val icon: ImageVector,
    val testTag: String
)

private val StudioHomeToolCards: List<StudioToolCardSpec> = listOf(
    StudioToolCardSpec(
        toolKey = "PASSPORT",
        title = "Passport",
        description = "ID photo sizes",
        color = StudioHomeTokens.ToolPassport,
        icon = StudioOutlineIcons.Passport,
        testTag = "editor_quick_tool_PASSPORT"
    ),
    StudioToolCardSpec(
        toolKey = "A4_PRINT",
        title = "A4 Print",
        description = "Fit on a page",
        color = StudioHomeTokens.ToolA4Print,
        icon = StudioOutlineIcons.A4Print,
        testTag = "editor_quick_tool_A4_PRINT"
    ),
    StudioToolCardSpec(
        toolKey = "AI_EXTEND",
        title = "AI Extend",
        description = "Expand canvas",
        color = StudioHomeTokens.ToolAiExtend,
        icon = StudioOutlineIcons.AiExtend,
        testTag = "editor_quick_tool_AI_EXTEND"
    ),
    StudioToolCardSpec(
        toolKey = "ERASER",
        title = "Eraser",
        description = "Remove objects",
        color = StudioHomeTokens.ToolEraser,
        icon = StudioOutlineIcons.Eraser,
        testTag = "editor_quick_tool_ERASER"
    ),
    StudioToolCardSpec(
        toolKey = "CUTOUT",
        title = "Cutout",
        description = "Remove BG",
        color = StudioHomeTokens.ToolCutout,
        icon = StudioOutlineIcons.Cutout,
        testTag = "editor_quick_tool_CUTOUT"
    ),
    StudioToolCardSpec(
        toolKey = "UPSCALE",
        title = "Upscale",
        description = "HD enhance",
        color = StudioHomeTokens.ToolUpscale,
        icon = StudioOutlineIcons.Upscale,
        testTag = "editor_quick_tool_UPSCALE"
    )
)

@Composable
private fun rememberStudioShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "studio_shimmer")
    val progress by transition.animateFloat(
        initialValue = -320f,
        targetValue = 720f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "studio_shimmer_offset"
    )
    return Brush.linearGradient(
        colors = listOf(
            StudioHomeTokens.ShimmerBase,
            StudioHomeTokens.ShimmerHighlight,
            StudioHomeTokens.ShimmerBase
        ),
        start = Offset(progress, 0f),
        end = Offset(progress + 260f, 160f)
    )
}

@Composable
private fun Modifier.studioPressScale(
    interactionSource: MutableInteractionSource,
    targetScale: Float = 0.97f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) targetScale else 1f,
        animationSpec = tween(durationMillis = 200),
        label = "studio_press_scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Redesigned State A ("Photo Studio" home screen) with dark radial-glow backdrop,
 * diagonal blue-to-violet hero card, 3-chip Quick start row, and 2-column 6-tool grid.
 */
@Composable
fun PhotoStudioHomeView(
    embeddedInShell: Boolean,
    aiReadyCount: Int,
    isLoadingAiStatus: Boolean,
    isLoadingRecent: Boolean,
    recentEdits: List<RecentEditItem>,
    onBack: () -> Unit,
    onOpenModelsSheet: () -> Unit,
    onChoosePhoto: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenPrintSheet: () -> Unit,
    onOpenBlankCanvas: () -> Unit,
    onOpenCollage: () -> Unit,
    onSelectTool: (toolKey: String) -> Unit,
    onOpenRecent: (RecentEditItem) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val shimmerBrush = if (isLoadingAiStatus || isLoadingRecent) {
        rememberStudioShimmerBrush()
    } else {
        null
    }

    // Ensure dark status bar with light icons while Photo Studio home is displayed
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars
        if (controller != null) {
            controller.isAppearanceLightStatusBars = false
        }
        onDispose {
            if (controller != null && prevLightStatus != null) {
                controller.isAppearanceLightStatusBars = prevLightStatus
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioHomeTokens.Bg)
            .drawBehind {
                // Soft blue radial glow anchored at top-left
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            StudioHomeTokens.TopLeftGlow,
                            StudioHomeTokens.TopLeftGlow.copy(alpha = 0.06f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.14f, size.height * 0.04f),
                        radius = size.width * 0.95f
                    ),
                    center = Offset(size.width * 0.14f, size.height * 0.04f),
                    radius = size.width * 0.95f
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (embeddedInShell) Modifier else Modifier.statusBarsPadding())
        ) {
            if (!embeddedInShell) {
                StudioTopBar(
                    aiReadyCount = aiReadyCount,
                    isLoadingAiStatus = isLoadingAiStatus,
                    shimmerBrush = shimmerBrush,
                    onBack = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBack()
                    },
                    onOpenModelsSheet = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenModelsSheet()
                    }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(if (embeddedInShell) 14.dp else 10.dp))

                // 2. Hero banner card
                StudioHeroBanner(
                    onChoosePhoto = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onChoosePhoto()
                    },
                    onOpenCamera = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenCamera()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                )

                Spacer(Modifier.height(22.dp))

                // 3. Quick start section
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                ) {
                    Text(
                        text = "Quick start",
                        style = studioInter(13f, FontWeight.SemiBold, StudioHomeTokens.TextMuted),
                        modifier = Modifier.padding(start = 2.dp, bottom = 10.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioQuickChip(
                            icon = StudioOutlineIcons.PrintSheet,
                            label = "Print sheet",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenPrintSheet()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_quick_print_sheet")
                        )
                        StudioQuickChip(
                            icon = StudioOutlineIcons.Blank,
                            label = "Blank",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenBlankCanvas()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_quick_blank")
                        )
                        StudioQuickChip(
                            icon = StudioOutlineIcons.Collage,
                            label = "Collage",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenCollage()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_quick_collage")
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                // 4. Editing tools — 2-column grid showing all 6 tools at once
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .testTag("editor_quick_tools_strip")
                ) {
                    Text(
                        text = "Editing tools",
                        style = studioInter(13f, FontWeight.SemiBold, StudioHomeTokens.TextMuted),
                        modifier = Modifier.padding(start = 2.dp, bottom = 10.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        StudioHomeToolCards.chunked(2).forEach { rowTools ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowTools.forEach { spec ->
                                    StudioToolGridCard(
                                        spec = spec,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectTool(spec.toolKey)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowTools.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // Recent edits strip (with skeleton shimmer while loading)
                if (isLoadingRecent && recentEdits.isEmpty() && shimmerBrush != null) {
                    Spacer(Modifier.height(22.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .height(13.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(shimmerBrush)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            repeat(4) {
                                Box(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(shimmerBrush)
                                        .border(1.dp, StudioHomeTokens.CardBorder, RoundedCornerShape(14.dp))
                                )
                            }
                        }
                    }
                } else if (recentEdits.isNotEmpty()) {
                    Spacer(Modifier.height(22.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Recent",
                            style = studioInter(13f, FontWeight.SemiBold, StudioHomeTokens.TextMuted),
                            modifier = Modifier.padding(start = 2.dp)
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) {
                            items(recentEdits, key = { it.id }) { item ->
                                StudioRecentThumbTile(
                                    item = item,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenRecent(item)
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(1f).heightIn(min = 24.dp))

                Text(
                    text = "Offline AI Studio • Glass Finder by AAKIF",
                    style = studioInter(11f, FontWeight.Normal, StudioHomeTokens.TextMuted.copy(alpha = 0.65f)),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp, bottom = 18.dp)
                )
            }
        }
    }
}

@Composable
private fun StudioTopBar(
    aiReadyCount: Int,
    isLoadingAiStatus: Boolean,
    shimmerBrush: Brush?,
    onBack: () -> Unit,
    onOpenModelsSheet: () -> Unit
) {
    val backInteraction = remember { MutableInteractionSource() }
    val aiInteraction = remember { MutableInteractionSource() }
    val isReady = aiReadyCount > 0

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 13.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: 38dp rounded-12 visual tile inside a 48dp touch target
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .studioPressScale(backInteraction)
                .clip(RoundedCornerShape(14.dp))
                .clickable(
                    interactionSource = backInteraction,
                    indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.22f)),
                    onClick = onBack
                )
                .testTag("editor_home_back"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioHomeTokens.Surface)
                    .border(1.dp, StudioHomeTokens.Border, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioOutlineIcons.Back,
                    contentDescription = "Back",
                    tint = StudioHomeTokens.TextPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        Text(
            text = "Photo Studio",
            style = studioInter(17f, FontWeight.Bold, StudioHomeTokens.TextPrimary, letterSpacingSp = -0.2f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f)
        )

        // Right: Live AI pill badge inside a 48dp-tall touch target
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .studioPressScale(aiInteraction)
                .clip(CircleShape)
                .clickable(
                    interactionSource = aiInteraction,
                    indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.2f)),
                    onClick = onOpenModelsSheet
                )
                .padding(end = 5.dp)
                .testTag("editor_home_models_folder"),
            contentAlignment = Alignment.CenterEnd
        ) {
            if (isLoadingAiStatus && shimmerBrush != null) {
                Box(
                    modifier = Modifier
                        .width(66.dp)
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(shimmerBrush)
                        .border(1.dp, StudioHomeTokens.Border, CircleShape)
                )
            } else {
                Surface(
                    shape = CircleShape,
                    color = StudioHomeTokens.Surface,
                    border = BorderStroke(1.dp, StudioHomeTokens.Border)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isReady) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                StudioHomeTokens.StatusGreen.copy(alpha = 0.65f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isReady) StudioHomeTokens.StatusGreen
                                        else StudioHomeTokens.TextMuted
                                    )
                            )
                        }
                        Text(
                            text = "AI · $aiReadyCount",
                            style = studioInter(
                                12f,
                                FontWeight.Bold,
                                StudioHomeTokens.TextPrimary,
                                tabular = true
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioHeroBanner(
    onChoosePhoto: () -> Unit,
    onOpenCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    val heroShape = RoundedCornerShape(26.dp)
    val chooseInteraction = remember { MutableInteractionSource() }
    val cameraInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .shadow(
                elevation = 24.dp,
                shape = heroShape,
                ambientColor = StudioHomeTokens.HeroShadow,
                spotColor = StudioHomeTokens.HeroShadow,
                clip = false
            )
            .clip(heroShape)
            .background(
                brush = Brush.linearGradient(
                    0f to StudioHomeTokens.HeroStart,
                    0.70f to StudioHomeTokens.HeroMid,
                    1f to StudioHomeTokens.HeroEnd
                )
            )
            .drawBehind {
                // Translucent white depth circle at the top-right corner
                drawCircle(
                    color = Color.White.copy(alpha = 0.12f),
                    radius = size.height * 0.62f,
                    center = Offset(size.width * 0.90f, size.height * 0.08f)
                )
            }
            .padding(horizontal = 18.dp, vertical = 22.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Open a photo to edit",
                style = studioInter(
                    sizeSp = 21f,
                    weight = FontWeight.Bold,
                    color = Color.White,
                    letterSpacingSp = -0.4f
                ),
                maxLines = 2
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Passport, AI Extend, Eraser, Retouch & A4 Print in one canvas",
                style = studioInter(
                    sizeSp = 12.5f,
                    weight = FontWeight.Normal,
                    color = Color.White.copy(alpha = 0.78f)
                ).copy(lineHeight = 17.sp),
                modifier = Modifier.widthIn(max = 230.dp)
            )
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Primary button: Choose photo (1.4x width)
                Box(
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .studioPressScale(chooseInteraction)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .clickable(
                            interactionSource = chooseInteraction,
                            indication = ripple(bounded = true, color = StudioHomeTokens.HeroPrimaryText.copy(alpha = 0.18f)),
                            onClick = onChoosePhoto
                        )
                        .testTag("editor_upload_gallery"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = StudioOutlineIcons.ImagePlus,
                            contentDescription = null,
                            tint = StudioHomeTokens.HeroPrimaryText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "Choose photo",
                            style = studioInter(13.5f, FontWeight.Bold, StudioHomeTokens.HeroPrimaryText),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Secondary button: Camera (1x width)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .studioPressScale(cameraInteraction)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                        .clickable(
                            interactionSource = cameraInteraction,
                            indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.28f)),
                            onClick = onOpenCamera
                        )
                        .testTag("editor_upload_camera"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = StudioOutlineIcons.Camera,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Camera",
                            style = studioInter(13.5f, FontWeight.SemiBold, Color.White),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioQuickChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    // Visual chip stays 44dp high inside a 48dp minimum touch-target slot
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .studioPressScale(interaction)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true, color = StudioHomeTokens.QuickIconTint.copy(alpha = 0.22f)),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(StudioHomeTokens.Surface)
                .border(1.dp, StudioHomeTokens.Border, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = StudioHomeTokens.QuickIconTint,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = label,
                    style = studioInter(12f, FontWeight.SemiBold, StudioHomeTokens.TextPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StudioToolGridCard(
    spec: StudioToolCardSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(17.dp)

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 62.dp)
            .studioPressScale(interaction)
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(StudioHomeTokens.CardTop, StudioHomeTokens.CardBottom)
                )
            )
            .border(1.dp, StudioHomeTokens.CardBorder, shape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true, color = spec.color.copy(alpha = 0.22f)),
                onClick = onClick
            )
            .padding(horizontal = 11.dp, vertical = 12.dp)
            .testTag(spec.testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(spec.color.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = spec.icon,
                    contentDescription = spec.title,
                    tint = spec.color,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = spec.title,
                    style = studioInter(12.5f, FontWeight.Bold, StudioHomeTokens.TextPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = spec.description,
                    style = studioInter(10.5f, FontWeight.Normal, StudioHomeTokens.TextMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StudioRecentThumbTile(
    item: RecentEditItem,
    onClick: () -> Unit,
    tileSize: Dp = 62.dp
) {
    val interaction = remember { MutableInteractionSource() }
    val thumb = remember(item.filePath) {
        runCatching { BitmapFactory.decodeFile(item.filePath) }.getOrNull()
    }
    Box(
        modifier = Modifier
            .size(tileSize)
            .studioPressScale(interaction)
            .clip(RoundedCornerShape(14.dp))
            .background(StudioHomeTokens.Surface)
            .border(1.dp, StudioHomeTokens.CardBorder, RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.2f)),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb.asImageBitmap(),
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
