package com.example.ui.theme

import android.graphics.BlurMaskFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.intellij.lang.annotations.Language
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

// =======================================================================
// NEXUS — REAL iOS 26 LIQUID GLASS SYSTEM (AGSL + RENDER EFFECT + HAZE-STYLE CAPTURE)
// =======================================================================

@Immutable
data class LiquidGlassColors(
    val canvasTop: Color = GlassCanvasTop,
    val canvasMid: Color = GlassCanvasMid,
    val canvasBottom: Color = GlassCanvasBottom,
    val surfacePrimary: Color = GlassSurfacePrimary,
    val surfaceElevated: Color = GlassSurfaceElevated,
    val surfaceSecondary: Color = GlassSurfaceSecondary,
    val surfaceSubtle: Color = GlassSurfaceSubtle,
    val surfaceSheet: Color = GlassSurfaceSheet,
    val borderSpecular: Color = GlassBorderSpecularTop,
    val borderHairline: Color = GlassBorderHairline,
    val divider: Color = GlassDivider,
    val textPrimary: Color = GlassTextPrimary,
    val textSecondary: Color = GlassTextSecondary,
    val textTertiary: Color = GlassTextTertiary,
    val accent: Color = NexusCobalt,
    val accentCyan: Color = NexusCyan,
    val success: Color = NexusSuccess,
    val warning: Color = NexusWarning,
    val error: Color = NexusError
)

val LightLiquidGlassColors = LiquidGlassColors()
val LocalLiquidGlassColors = compositionLocalOf { LightLiquidGlassColors }

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

@Composable
fun rememberNexusMultiColorBrush(alpha: Float = 0.88f): Brush {
    return remember(alpha) {
        Brush.sweepGradient(
            colors = NexusMultiColorStops.map { it.copy(alpha = alpha) } + NexusMultiColorStops.first().copy(alpha = alpha)
        )
    }
}

object GlassRadius {
    val Card = 24.dp
    val Sheet = 28.dp
    val Button = 999.dp
    val Input = 999.dp
    val Pill = 999.dp
}

/**
 * AGSL Shader (Android 13+ / API 33+) for real iOS 26 Liquid Glass lens refraction:
 * Computes a rounded-capsule SDF, magnifies the center slightly, bends/refracts
 * background UVs inward along the curved glass rim (1.1x–1.25x lens distortion),
 * and adds subtle RGB chromatic dispersion along the refracted edge.
 */
@Language("AGSL")
private const val LIQUID_GLASS_LENS_AGSL = """
uniform shader content;
uniform float2 size;
uniform float cornerRadius;
uniform float refractionStrength;
uniform float zoomFactor;
uniform float chromaticAmount;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 fragCoord) {
    float2 halfSize = max(size * 0.5, float2(1.0));
    float r = clamp(cornerRadius, 1.0, min(halfSize.x, halfSize.y));
    float2 p = fragCoord - halfSize;

    float d = sdRoundedBox(p, halfSize, r);
    float edgeDist = max(-d, 0.0);
    float bevel = clamp(min(size.x, size.y) * 0.42, 10.0, 32.0);
    float rimT = clamp(1.0 - edgeDist / bevel, 0.0, 1.0);
    float curve = rimT * rimT;

    float dx = sdRoundedBox(p + float2(1.0, 0.0), halfSize, r) - d;
    float dy = sdRoundedBox(p + float2(0.0, 1.0), halfSize, r) - d;
    float2 grad = float2(dx, dy);
    float gLen = max(length(grad), 0.0001);
    float2 normal = grad / gLen;

    // Magnify through glass center + bend stronger near the glass rim (1.1-1.25x lens)
    float localZoom = mix(zoomFactor, zoomFactor + 0.16 * refractionStrength, curve);
    float2 zoomed = halfSize + (fragCoord - halfSize) / max(localZoom, 1.0);
    float2 rimPull = -normal * (curve * bevel * 0.48 * refractionStrength);

    float2 maxCoord = max(size - float2(1.0), float2(1.0));
    float2 sampleCoord = clamp(zoomed + rimPull, float2(0.0), maxCoord);
    float2 disp = normal * (curve * chromaticAmount);

    half4 cG = content.eval(sampleCoord);
    half cR = content.eval(clamp(sampleCoord + disp, float2(0.0), maxCoord)).r;
    half cB = content.eval(clamp(sampleCoord - disp, float2(0.0), maxCoord)).b;

    return half4(cR, cG.g, cB, cG.a);
}
"""

// =======================================================================
// SHARED SINGLE-PASS BACKDROP CAPTURE ENGINE (ZERO PER-ITEM RE-BLUR)
// =======================================================================

@Stable
class LiquidGlassBackdropLayer(val graphicsLayer: GraphicsLayer) {
    var originInWindow: Offset = Offset.Zero
    var hasContent: Boolean = false
    @Volatile
    var isRecording: Boolean = false
    private val listeners = LinkedHashSet<DrawModifierNode>()

    fun register(node: DrawModifierNode) {
        listeners.add(node)
    }

    fun unregister(node: DrawModifierNode) {
        listeners.remove(node)
    }

    fun notifySourceDrawn() {
        listeners.forEach { it.invalidateDraw() }
    }
}

@Stable
class LiquidGlassBackdropHolder(
    val ambient: LiquidGlassBackdropLayer,
    val content: LiquidGlassBackdropLayer
)

val LocalLiquidGlassBackdrop = compositionLocalOf<LiquidGlassBackdropHolder?> { null }
val LocalUseContentBackdrop = compositionLocalOf { false }

@Composable
fun rememberLiquidGlassBackdropHolder(): LiquidGlassBackdropHolder {
    val ambientLayer = rememberGraphicsLayer()
    val contentLayer = rememberGraphicsLayer()
    return remember(ambientLayer, contentLayer) {
        LiquidGlassBackdropHolder(
            ambient = LiquidGlassBackdropLayer(ambientLayer),
            content = LiquidGlassBackdropLayer(contentLayer)
        )
    }
}

private class BackdropSourceNode(
    var layer: LiquidGlassBackdropLayer
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        layer.originInWindow = coordinates.positionInWindow()
    }

    override fun ContentDrawScope.draw() {
        if (size.width > 0f && size.height > 0f && !layer.isRecording) {
            layer.isRecording = true
            try {
                layer.graphicsLayer.record {
                    this@draw.drawContent()
                }
                layer.hasContent = true
            } finally {
                layer.isRecording = false
            }
            drawLayer(layer.graphicsLayer)
            layer.notifySourceDrawn()
        } else {
            drawContent()
        }
    }
}

private data class BackdropSourceElement(
    val layer: LiquidGlassBackdropLayer
) : ModifierNodeElement<BackdropSourceNode>() {
    override fun create() = BackdropSourceNode(layer)
    override fun update(node: BackdropSourceNode) {
        node.layer = layer
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "liquidGlassBackdropSource"
    }
}

fun Modifier.liquidGlassBackdropSource(layer: LiquidGlassBackdropLayer): Modifier =
    this.then(BackdropSourceElement(layer))

private class BackdropObserverNode(
    var layer: LiquidGlassBackdropLayer
) : Modifier.Node(), DrawModifierNode {
    override fun onAttach() {
        layer.register(this)
    }
    override fun onDetach() {
        layer.unregister(this)
    }
    override fun ContentDrawScope.draw() {
        drawContent()
    }
}

private data class BackdropObserverElement(
    val layer: LiquidGlassBackdropLayer
) : ModifierNodeElement<BackdropObserverNode>() {
    override fun create() = BackdropObserverNode(layer)
    override fun update(node: BackdropObserverNode) {
        if (node.layer != layer) {
            node.layer.unregister(node)
            node.layer = layer
            node.layer.register(node)
        }
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "liquidGlassBackdropObserver"
    }
}

/**
 * Pure White + Faint Colorful Soft Blurred Gradient Blobs Backdrop (15–25% opacity)
 * so every Liquid Glass bar, pill, and card always has soft chromatic gradients or
 * scrolling page content to refract and magnify underneath it.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    holder: LiquidGlassBackdropHolder = rememberLiquidGlassBackdropHolder(),
    showAmbientBlobs: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalLiquidGlassColors.current
    CompositionLocalProvider(LocalLiquidGlassBackdrop provides holder) {
        Box(modifier = modifier.fillMaxSize()) {
            // Layer 0: Clean White Canvas + Faint Soft Blurred Pastel Blobs (captured in `ambient`)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdropSource(holder.ambient)
                    .drawBehind {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(colors.canvasTop, colors.canvasMid, colors.canvasBottom)
                            )
                        )
                        if (showAmbientBlobs) {
                            val w = size.width
                            val h = size.height
                            // Top-left soft sky blue blob (~21% alpha)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(GlassBlobBlue, Color.Transparent),
                                    center = Offset(w * 0.16f, h * 0.14f),
                                    radius = w * 0.72f
                                ),
                                radius = w * 0.72f,
                                center = Offset(w * 0.16f, h * 0.14f)
                            )
                            // Top-right / upper-mid soft blossom pink blob (~18% alpha)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(GlassBlobPink, Color.Transparent),
                                    center = Offset(w * 0.86f, h * 0.24f),
                                    radius = w * 0.68f
                                ),
                                radius = w * 0.68f,
                                center = Offset(w * 0.86f, h * 0.24f)
                            )
                            // Center / lower-left soft lavender blob (~20% alpha)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(GlassBlobLavender, Color.Transparent),
                                    center = Offset(w * 0.28f, h * 0.58f),
                                    radius = w * 0.78f
                                ),
                                radius = w * 0.78f,
                                center = Offset(w * 0.28f, h * 0.58f)
                            )
                            // Bottom-right soft aqua blob (~15% alpha)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(GlassBlobAqua, Color.Transparent),
                                    center = Offset(w * 0.82f, h * 0.82f),
                                    radius = w * 0.66f
                                ),
                                radius = w * 0.66f,
                                center = Offset(w * 0.82f, h * 0.82f)
                            )
                        }
                    }
            )

            // Foreground Content Layer (captured into `content` layer when wrapped by screens)
            content()
        }
    }
}

// =======================================================================
// ONE REUSABLE LiquidGlass COMPOSABLE (USED EVERYWHERE)
// =======================================================================

/**
 * Reusable real iOS 26 Liquid Glass container:
 * - Captures & blurs content behind the glass (RenderEffect 18-24dp blur + 1.7x saturation)
 * - Android 13+ AGSL RuntimeShader rim lens distortion & magnification (1.1-1.25x)
 * - Ultra-transparent 8-18% white tint (fallback 72% white on devices < API 31)
 * - 1.2dp chromatic sweepGradient edge rim (white -> light-blue -> pink -> white)
 * - Curved inner top specular highlight streak
 * - Wide, ultra-soft 24dp black 9% drop shadow (zero hard gray outline)
 */
@Composable
fun LiquidGlass(
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    cornerRadiusHint: Dp = 999.dp,
    useContentLayer: Boolean = LocalUseContentBackdrop.current,
    customBackdropLayer: LiquidGlassBackdropLayer? = null,
    blurRadius: Dp = 20.dp,
    saturationBoost: Float = 1.7f,
    tintAlpha: Float = 0.13f,
    tintColor: Color = Color.White,
    refractionStrength: Float = 1.0f,
    zoomFactor: Float = 1.06f,
    chromaticAmount: Float = 1.6f,
    shadowBlur: Dp = 24.dp,
    shadowAlpha: Float = 0.09f,
    shadowOffsetY: Dp = 6.dp,
    rimWidth: Dp = 1.25.dp,
    rimAlphaMultiplier: Float = 1.0f,
    rimBrushOverride: Brush? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit
) {
    val holder = LocalLiquidGlassBackdrop.current
    val targetLayer = customBackdropLayer ?: if (useContentLayer) holder?.content else holder?.ambient
    val density = LocalDensity.current

    var myOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    var componentSize by remember { mutableStateOf(IntSize.Zero) }

    val agslShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_GLASS_LENS_AGSL) }.getOrNull()
        } else null
    }

    val blurPx = with(density) { blurRadius.toPx() }.coerceAtLeast(1f)
    val shadowBlurPx = with(density) { shadowBlur.toPx() }.coerceAtLeast(1f)
    val shadowOffsetYPx = with(density) { shadowOffsetY.toPx() }
    val rimWidthPx = with(density) { rimWidth.toPx() }
    val cornerHintPx = with(density) { cornerRadiusHint.toPx() }

    val supportsRenderEffectBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val hasLiveBackdrop = targetLayer != null && supportsRenderEffectBlur

    val composeRenderEffect = remember(
        supportsRenderEffectBlur,
        agslShader,
        componentSize,
        blurPx,
        saturationBoost,
        refractionStrength,
        zoomFactor,
        chromaticAmount,
        cornerHintPx
    ) {
        if (!supportsRenderEffectBlur || componentSize.width <= 0 || componentSize.height <= 0) {
            null
        } else {
            val blurEffect = AndroidRenderEffect.createBlurEffect(
                blurPx,
                blurPx,
                Shader.TileMode.MIRROR
            )
            val satMatrix = ColorMatrix().apply { setSaturation(saturationBoost) }
            val satBlurEffect = AndroidRenderEffect.createColorFilterEffect(
                ColorMatrixColorFilter(satMatrix),
                blurEffect
            )

            val nativeEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslShader != null) {
                val w = componentSize.width.toFloat()
                val h = componentSize.height.toFloat()
                val maxR = min(w, h) * 0.5f
                val resolvedR = if (cornerRadiusHint >= 500.dp) maxR else min(cornerHintPx, maxR)

                agslShader.setFloatUniform("size", w, h)
                agslShader.setFloatUniform("cornerRadius", resolvedR)
                agslShader.setFloatUniform("refractionStrength", refractionStrength)
                agslShader.setFloatUniform("zoomFactor", zoomFactor)
                agslShader.setFloatUniform("chromaticAmount", chromaticAmount)

                val lensEffect = AndroidRenderEffect.createRuntimeShaderEffect(agslShader, "content")
                AndroidRenderEffect.createChainEffect(lensEffect, satBlurEffect)
            } else {
                satBlurEffect
            }
            nativeEffect.asComposeRenderEffect()
        }
    }

    val observerMod = if (targetLayer != null && supportsRenderEffectBlur) {
        Modifier.then(BackdropObserverElement(targetLayer))
    } else Modifier

    val rimBrush = remember(rimAlphaMultiplier) {
        val m = rimAlphaMultiplier.coerceIn(0.5f, 1.3f)
        Brush.sweepGradient(
            0.00f to Color.White.copy(alpha = (0.90f * m).coerceAtMost(1f)),
            0.16f to GlassRimBlue.copy(alpha = (0.72f * m).coerceAtMost(1f)),
            0.34f to GlassRimPink.copy(alpha = (0.66f * m).coerceAtMost(1f)),
            0.50f to Color.White.copy(alpha = (0.92f * m).coerceAtMost(1f)),
            0.68f to GlassRimLavender.copy(alpha = (0.62f * m).coerceAtMost(1f)),
            0.84f to GlassRimPink.copy(alpha = (0.66f * m).coerceAtMost(1f)),
            1.00f to Color.White.copy(alpha = (0.90f * m).coerceAtMost(1f))
        )
    }

    Box(
        contentAlignment = contentAlignment,
        modifier = modifier
            .onGloballyPositioned { coords ->
                myOriginInWindow = coords.positionInWindow()
                componentSize = coords.size
            }
            // Wide, ultra-soft 24dp drop shadow (black 8-10%, offset y=6dp, NO hard gray outline)
            .drawBehind {
                if (shadowAlpha > 0.005f && size.width > 0f && size.height > 0f) {
                    val outline = shape.createOutline(size, layoutDirection, this)
                    val path = Path().apply { addOutline(outline) }
                    drawIntoCanvas { canvas ->
                        val paint = Paint().apply {
                            asFrameworkPaint().apply {
                                isAntiAlias = true
                                color = Color.Black.copy(alpha = shadowAlpha).toArgb()
                                maskFilter = BlurMaskFilter(shadowBlurPx, BlurMaskFilter.Blur.NORMAL)
                            }
                        }
                        canvas.save()
                        canvas.translate(0f, shadowOffsetYPx)
                        canvas.drawPath(path, paint)
                        canvas.restore()
                    }
                }
            }
    ) {
        // Real Blurred + Refracted Backdrop Sub-Layer (does NOT blur foreground text/icons)
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(shape)
                .then(observerMod)
                .graphicsLayer {
                    clip = true
                    if (composeRenderEffect != null) {
                        renderEffect = composeRenderEffect
                    }
                }
                .drawBehind {
                    if (hasLiveBackdrop && targetLayer != null && targetLayer.hasContent && !targetLayer.isRecording) {
                        val ambientLayer = holder?.ambient
                        if (ambientLayer != null && ambientLayer != targetLayer && ambientLayer.hasContent && !ambientLayer.isRecording) {
                            val ambRelX = myOriginInWindow.x - ambientLayer.originInWindow.x
                            val ambRelY = myOriginInWindow.y - ambientLayer.originInWindow.y
                            translate(left = -ambRelX, top = -ambRelY) {
                                drawLayer(ambientLayer.graphicsLayer)
                            }
                        }
                        val relX = myOriginInWindow.x - targetLayer.originInWindow.x
                        val relY = myOriginInWindow.y - targetLayer.originInWindow.y
                        translate(left = -relX, top = -relY) {
                            drawLayer(targetLayer.graphicsLayer)
                        }
                    } else {
                        // Graceful fallback when recording, outside backdrop window, or < Android 12
                        drawRect(GlassFallbackSurface)
                    }
                }
        )

        // Ultra-Transparent White Tint + Curved Specular Top Highlight + Chromatic Rim Border
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(shape)
                .drawBehind {
                    // Minimal translucent glass tint (over live blurred backdrop)
                    val effectiveTint = if (hasLiveBackdrop && targetLayer?.hasContent == true) {
                        tintAlpha
                    } else {
                        (tintAlpha + 0.05f).coerceAtLeast(0.18f)
                    }
                    drawRect(tintColor.copy(alpha = effectiveTint))

                    // Soft curved top specular highlight streak inside the glass
                    val highlightH = (size.height * 0.42f).coerceAtMost(28.dp.toPx())
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.54f),
                                Color.White.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = highlightH
                        ),
                        size = Size(size.width, highlightH)
                    )

                    // Subtle diagonal bright top-left -> bottom-right edge sheen
                    val outline = shape.createOutline(size, layoutDirection, this)
                    val path = Path().apply { addOutline(outline) }
                    clipPath(path) {
                        drawPath(
                            path = path,
                            brush = rimBrushOverride ?: rimBrush,
                            style = Stroke(width = rimWidthPx * 2f)
                        )
                    }
                }
                .border(
                    width = rimWidth,
                    brush = rimBrushOverride ?: Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.88f),
                            GlassRimBlue.copy(alpha = 0.52f),
                            GlassRimPink.copy(alpha = 0.48f),
                            Color.White.copy(alpha = 0.82f)
                        ),
                        start = Offset.Zero,
                        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                    ),
                    shape = shape
                )
        )

        // Foreground Sharp Children inside the EXACT same Box container (centered cleanly)
        Box(
            contentAlignment = contentAlignment,
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

/**
 * Compatibility surface modifier for inline badges/containers that cannot wrap in LiquidGlass Box;
 * removes all old hard gray borders and draws the chromatic glass rim + translucent tint + soft shadow.
 */
fun Modifier.liquidGlassSurface(
    shape: Shape = RoundedCornerShape(GlassRadius.Card),
    fillColor: Color = GlassSurfacePrimary,
    borderColor: Color = GlassRimBlue,
    specularTopColor: Color = GlassBorderSpecularTop,
    shadowElevation: Dp = 12.dp,
    borderWidth: Dp = 1.2.dp
): Modifier = this
    .drawBehind {
        if (shadowElevation > 0.dp && size.width > 0f && size.height > 0f) {
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = Path().apply { addOutline(outline) }
            val blurPx = (shadowElevation.toPx() * 1.4f).coerceAtLeast(4f)
            drawIntoCanvas { canvas ->
                val paint = Paint().apply {
                    asFrameworkPaint().apply {
                        isAntiAlias = true
                        color = GlassShadowAmbient.toArgb()
                        maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                    }
                }
                canvas.save()
                canvas.translate(0f, 4.dp.toPx())
                canvas.drawPath(path, paint)
                canvas.restore()
            }
        }
    }
    .clip(shape)
    .background(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (fillColor.alpha + 0.48f).coerceAtMost(0.84f)),
                Color.White.copy(alpha = (fillColor.alpha + 0.36f).coerceAtMost(0.74f))
            )
        ),
        shape = shape
    )
    .drawWithContent {
        drawContent()
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    specularTopColor.copy(alpha = 0.72f),
                    Color.Transparent
                )
            ),
            start = Offset(size.width * 0.1f, 1.dp.toPx()),
            end = Offset(size.width * 0.9f, 1.dp.toPx()),
            strokeWidth = 1.2.dp.toPx()
        )
    }
    .border(
        width = borderWidth,
        brush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.88f),
                borderColor.copy(alpha = 0.58f),
                GlassRimPink.copy(alpha = 0.50f),
                Color.White.copy(alpha = 0.84f)
            )
        ),
        shape = shape
    )

@Composable
fun Modifier.glassPressScale(pressed: Boolean): Modifier {
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "glassScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

// =======================================================================
// iOS 26 DRAG-TO-SELECT LIQUID GLASS PILL GROUP + MAGNIFYING LENS
// =======================================================================

/**
 * Real iOS 26 Pill Group with ONE shared glass backdrop for the bar and an
 * interactive clear magnifying Drag Lens driven by Animatable + spring physics:
 * - Rests on active item with bright chromatic rim + subtle lens zoom
 * - Press & hold: lens lifts & scales to 1.15f with higher refraction
 * - Drag horizontally: follows finger continuously, stretches/squishes like liquid
 *   (dampingRatio = 0.6f, stiffness = MediumLow), and magnifies icons underneath
 * - Release: snaps to nearest item with spring settle + haptic tick, then triggers action
 */
@Composable
fun <T> LiquidGlassPillGroup(
    items: List<T>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    itemHeight: Dp = 42.dp,
    containerPadding: Dp = 4.dp,
    equalWidth: Boolean = false,
    useContentLayer: Boolean = LocalUseContentBackdrop.current,
    customBackdropLayer: LiquidGlassBackdropLayer? = null,
    activeLensTintColor: ((T) -> Color)? = null,
    testTag: String? = null,
    itemContent: @Composable (index: Int, item: T, isSelectedOrHovered: Boolean) -> Unit
) {
    if (items.isEmpty()) return

    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val lensPadding = 2.dp

    val slotOffsets = remember(items.size) { mutableStateListOf<Float>().apply { repeat(items.size) { add(0f) } } }
    val slotWidths = remember(items.size) { mutableStateListOf<Float>().apply { repeat(items.size) { add(0f) } } }

    var isPressedOrDragging by remember { mutableStateOf(false) }
    var hoveredIndex by remember { mutableIntStateOf(selectedIndex.coerceIn(0, items.lastIndex)) }

    val lensLeft = remember { Animatable(0f) }
    val lensWidth = remember { Animatable(0f) }
    val lensScale = remember { Animatable(1f) }
    val lensStretchX = remember { Animatable(1f) }
    val lensSquishY = remember { Animatable(1f) }

    val safeSelectedIdx = selectedIndex.coerceIn(0, items.lastIndex)

    // Sync resting lens to selectedIndex when not actively dragged
    LaunchedEffect(safeSelectedIdx, slotOffsets.toList(), slotWidths.toList(), isPressedOrDragging) {
        if (!isPressedOrDragging) {
            val targetL = slotOffsets.getOrElse(safeSelectedIdx) { 0f }
            val targetW = slotWidths.getOrElse(safeSelectedIdx) { 0f }
            if (targetW > 1f) {
                if (lensWidth.value <= 1f) {
                    lensLeft.snapTo(targetL)
                    lensWidth.snapTo(targetW)
                } else {
                    launch {
                        lensLeft.animateTo(
                            targetL,
                            spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
                        )
                    }
                    launch {
                        lensWidth.animateTo(
                            targetW,
                            spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium)
                        )
                    }
                }
            }
        }
    }

    val padPx = with(density) { containerPadding.toPx() }
    fun resolveIndexForLocalX(rawX: Float): Int {
        val x = (rawX - padPx).coerceAtLeast(0f)
        var best = 0
        var bestDist = Float.MAX_VALUE
        for (i in items.indices) {
            val left = slotOffsets.getOrElse(i) { 0f }
            val w = slotWidths.getOrElse(i) { 0f }
            if (w <= 0f) continue
            if (x in left..(left + w)) return i
            val center = left + w / 2f
            val dist = abs(x - center)
            if (dist < bestDist) {
                bestDist = dist
                best = i
            }
        }
        return best
    }

    val activeIdx = if (isPressedOrDragging) hoveredIndex else safeSelectedIdx
    val lensCenterPx = lensLeft.value + lensWidth.value * 0.5f
    val activeAccent = activeLensTintColor?.invoke(items[activeIdx])

    LiquidGlass(
        shape = shape,
        useContentLayer = useContentLayer,
        customBackdropLayer = customBackdropLayer,
        blurRadius = 22.dp,
        saturationBoost = 1.75f,
        tintAlpha = 0.13f,
        refractionStrength = 0.9f,
        zoomFactor = 1.04f,
        shadowBlur = 24.dp,
        shadowAlpha = 0.09f,
        shadowOffsetY = 6.dp,
        rimWidth = 1.25.dp,
        contentPadding = PaddingValues(containerPadding),
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .pointerInput(items.size) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()

                    val startX = (down.position.x - padPx).coerceAtLeast(0f)
                    val initIdx = resolveIndexForLocalX(down.position.x)
                    isPressedOrDragging = true
                    hoveredIndex = initIdx
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                    val slotW = slotWidths.getOrElse(initIdx) { 80f }.coerceAtLeast(48f)
                    val minX = slotOffsets.firstOrNull() ?: 0f
                    val maxX = ((slotOffsets.lastOrNull() ?: 0f) + (slotWidths.lastOrNull() ?: slotW) - slotW)
                        .coerceAtLeast(minX)

                    scope.launch {
                        lensScale.animateTo(
                            1.15f,
                            spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)
                        )
                    }
                    scope.launch {
                        lensLeft.animateTo(
                            (startX - slotW / 2f).coerceIn(minX, maxX),
                            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
                        )
                    }
                    scope.launch {
                        lensWidth.animateTo(
                            slotW,
                            spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium)
                        )
                    }

                    var prevX = startX
                    var finalIdx = initIdx
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            finalIdx = resolveIndexForLocalX(change.position.x)
                            break
                        }
                        val currX = (change.position.x - padPx).coerceAtLeast(0f)
                        val vx = abs(currX - prevX)
                        prevX = currX

                        val nextIdx = resolveIndexForLocalX(change.position.x)
                        if (nextIdx != hoveredIndex) {
                            hoveredIndex = nextIdx
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }

                        val curSlotW = slotWidths.getOrElse(nextIdx) { slotW }.coerceAtLeast(48f)
                        val curMaxX = ((slotOffsets.lastOrNull() ?: 0f) + (slotWidths.lastOrNull() ?: curSlotW) - curSlotW)
                            .coerceAtLeast(minX)
                        val clampedLeft = (currX - curSlotW / 2f).coerceIn(minX, curMaxX)

                        val stretchTarget = (1.02f + (vx / 28f)).coerceIn(1.0f, 1.18f)
                        val squishTarget = (1.0f - (vx / 90f)).coerceIn(0.90f, 1.0f)

                        scope.launch { lensLeft.snapTo(clampedLeft) }
                        scope.launch {
                            lensWidth.animateTo(
                                curSlotW,
                                spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium)
                            )
                        }
                        scope.launch {
                            lensStretchX.animateTo(
                                stretchTarget,
                                spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                        scope.launch {
                            lensSquishY.animateTo(
                                squishTarget,
                                spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                        change.consume()
                    }

                    isPressedOrDragging = false
                    hoveredIndex = finalIdx
                    val snapLeft = slotOffsets.getOrElse(finalIdx) { 0f }
                    val snapW = slotWidths.getOrElse(finalIdx) { slotW }

                    scope.launch {
                        lensScale.animateTo(
                            1.0f,
                            spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow)
                        )
                    }
                    scope.launch {
                        lensStretchX.animateTo(
                            1.0f,
                            spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)
                        )
                    }
                    scope.launch {
                        lensSquishY.animateTo(
                            1.0f,
                            spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)
                        )
                    }
                    scope.launch {
                        lensLeft.animateTo(
                            snapLeft,
                            spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)
                        )
                    }
                    scope.launch {
                        lensWidth.animateTo(
                            snapW,
                            spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)
                        )
                    }

                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onItemSelected(finalIdx)
                }
            }
    ) {
        // Shared inner Box so lens coordinates and slot coordinates live in the EXACT same parent!
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = if (equalWidth) Modifier.fillMaxWidth() else Modifier
        ) {
            if (lensWidth.value > 1f) {
                LiquidGlass(
                    shape = CircleShape,
                    useContentLayer = useContentLayer,
                    customBackdropLayer = customBackdropLayer,
                    blurRadius = if (isPressedOrDragging) 12.dp else 16.dp,
                    saturationBoost = 1.8f,
                    tintAlpha = if (activeAccent != null) 0.16f else if (isPressedOrDragging) 0.11f else 0.18f,
                    tintColor = activeAccent ?: Color.White,
                    refractionStrength = if (isPressedOrDragging) 2.25f else 1.5f,
                    zoomFactor = if (isPressedOrDragging) 1.24f else 1.15f,
                    chromaticAmount = if (isPressedOrDragging) 2.4f else 1.85f,
                    shadowBlur = if (isPressedOrDragging) 20.dp else 10.dp,
                    shadowAlpha = if (isPressedOrDragging) 0.11f else 0.06f,
                    shadowOffsetY = if (isPressedOrDragging) 5.dp else 2.dp,
                    rimWidth = if (isPressedOrDragging) 1.6.dp else 1.35.dp,
                    rimAlphaMultiplier = 1.28f,
                    rimBrushOverride = if (activeAccent != null) {
                        Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.92f),
                                activeAccent.copy(alpha = 0.55f),
                                Color.White.copy(alpha = 0.85f)
                            )
                        )
                    } else null,
                    modifier = Modifier
                        .offset { IntOffset(lensLeft.value.roundToInt(), 0) }
                        .width(with(density) { lensWidth.value.toDp() })
                        .height(itemHeight)
                        .padding(vertical = lensPadding)
                        .graphicsLayer {
                            scaleX = lensScale.value * lensStretchX.value
                            scaleY = lensScale.value * lensSquishY.value
                        }
                ) {}
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (equalWidth) Modifier.fillMaxWidth() else Modifier
            ) {
                items.forEachIndexed { index, item ->
                    val isFocused = index == activeIdx
                    val itemCenter = slotOffsets.getOrElse(index) { 0f } + slotWidths.getOrElse(index) { 0f } * 0.5f
                    val distPx = abs(itemCenter - lensCenterPx)
                    val normRadius = slotWidths.getOrElse(index) { 64f }.coerceAtLeast(36f)
                    val overlap = (1f - (distPx / normRadius)).coerceIn(0f, 1f)
                    val itemMagnification = 1f + overlap * (if (isPressedOrDragging) 0.20f else 0.06f)

                    val itemModifier = (if (equalWidth) Modifier.weight(1f) else Modifier)
                        .height(itemHeight)
                        .onGloballyPositioned { coords ->
                            slotOffsets[index] = coords.positionInParent().x
                            slotWidths[index] = coords.size.width.toFloat()
                        }
                        .graphicsLayer {
                            scaleX = itemMagnification
                            scaleY = itemMagnification
                        }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = itemModifier
                    ) {
                        itemContent(index, item, isFocused)
                    }
                }
            }
        }
    }
}

// =======================================================================
// REUSABLE GLASS COMPONENTS DELEGATING TO LiquidGlass(...)
// =======================================================================

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(GlassRadius.Card),
    elevated: Boolean = false,
    padding: Dp = 16.dp,
    useContentLayer: Boolean = LocalUseContentBackdrop.current,
    customBackdropLayer: LiquidGlassBackdropLayer? = null,
    rimBrushOverride: Brush? = null,
    content: @Composable BoxScope.() -> Unit
) {
    LiquidGlass(
        shape = shape,
        cornerRadiusHint = GlassRadius.Card,
        useContentLayer = useContentLayer,
        customBackdropLayer = customBackdropLayer,
        blurRadius = if (elevated) 22.dp else 18.dp,
        saturationBoost = 1.65f,
        tintAlpha = if (elevated) 0.18f else 0.14f,
        refractionStrength = if (elevated) 1.05f else 0.8f,
        zoomFactor = 1.04f,
        shadowBlur = 24.dp,
        shadowAlpha = if (elevated) 0.095f else 0.075f,
        shadowOffsetY = 6.dp,
        rimWidth = if (rimBrushOverride != null) 1.6.dp else 1.2.dp,
        rimBrushOverride = rimBrushOverride,
        contentPadding = PaddingValues(padding),
        contentAlignment = Alignment.TopStart,
        modifier = modifier,
        content = content
    )
}

@Composable
fun GlassInsetBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    padding: Dp = 12.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0x140F172A))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.82f),
                        GlassRimBlue.copy(alpha = 0.42f),
                        Color.White.copy(alpha = 0.72f)
                    )
                ),
                shape = shape
            )
            .padding(padding),
        content = content
    )
}

@Composable
fun GlassGroupedSection(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalLiquidGlassColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title.uppercase(),
                style = Typography.labelSmall.copy(color = colors.textTertiary),
                modifier = Modifier.padding(start = 16.dp, bottom = 6.dp)
            )
        }
        LiquidGlass(
            shape = RoundedCornerShape(24.dp),
            cornerRadiusHint = 24.dp,
            tintAlpha = 0.16f,
            blurRadius = 20.dp,
            shadowBlur = 24.dp,
            shadowAlpha = 0.08f,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
fun GlassGroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 52.dp, end = 16.dp),
        thickness = 0.75.dp,
        color = LocalLiquidGlassColors.current.divider
    )
}

@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPrimary: Boolean = false,
    shape: Shape = CircleShape,
    testTag: String? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalLiquidGlassColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    if (isPrimary) {
        val fillBrush = if (!enabled) {
            Brush.horizontalGradient(listOf(colors.textTertiary.copy(alpha = 0.35f), colors.textTertiary.copy(alpha = 0.35f)))
        } else {
            Brush.horizontalGradient(listOf(colors.accent, NexusAzure))
        }
        Box(
            modifier = modifier
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .glassPressScale(isPressed && enabled)
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .drawBehind {
                    if (enabled) {
                        val outline = shape.createOutline(size, layoutDirection, this)
                        val path = Path().apply { addOutline(outline) }
                        drawIntoCanvas { canvas ->
                            val paint = Paint().apply {
                                asFrameworkPaint().apply {
                                    isAntiAlias = true
                                    color = GlassShadowBlue.toArgb()
                                    maskFilter = BlurMaskFilter(20.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                                }
                            }
                            canvas.save()
                            canvas.translate(0f, 6.dp.toPx())
                            canvas.drawPath(path, paint)
                            canvas.restore()
                        }
                    }
                }
                .clip(shape)
                .background(fillBrush, shape)
                .border(
                    width = 1.2.dp,
                    brush = Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.65f), GlassRimBlue.copy(alpha = 0.45f), Color.White.copy(alpha = 0.55f))
                    ),
                    shape = shape
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick
                )
                .padding(horizontal = 20.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                content()
            }
        }
    } else {
        LiquidGlass(
            shape = shape,
            tintAlpha = if (enabled) 0.14f else 0.08f,
            blurRadius = 18.dp,
            refractionStrength = 1.0f,
            zoomFactor = 1.06f,
            shadowBlur = if (enabled) 20.dp else 8.dp,
            shadowAlpha = if (enabled) 0.08f else 0.03f,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
            modifier = modifier
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .glassPressScale(isPressed && enabled)
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick
                )
        ) {
            val contentColor = if (!enabled) colors.textTertiary.copy(alpha = 0.6f) else colors.accent
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                content()
            }
        }
    }
}

@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    enabled: Boolean = true,
    isSelected: Boolean = false,
    standaloneGlass: Boolean = true,
    useContentLayer: Boolean = LocalUseContentBackdrop.current,
    customBackdropLayer: LiquidGlassBackdropLayer? = null,
    testTag: String? = null,
    content: @Composable () -> Unit
) {
    val colors = LocalLiquidGlassColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    // Outer 48dp accessible hit target centered around the exact `size` glass circle so glass & icon never drift
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .glassPressScale(isPressed && enabled)
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        if (standaloneGlass) {
            LiquidGlass(
                shape = CircleShape,
                useContentLayer = useContentLayer,
                customBackdropLayer = customBackdropLayer,
                blurRadius = 20.dp,
                saturationBoost = 1.75f,
                tintAlpha = if (isSelected) 0.20f else 0.14f,
                refractionStrength = 1.25f,
                zoomFactor = 1.10f,
                shadowBlur = 22.dp,
                shadowAlpha = 0.09f,
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(size)
            ) {
                CompositionLocalProvider(
                    LocalContentColor provides if (isSelected) colors.accent else colors.textPrimary
                ) {
                    content()
                }
            }
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(if (isSelected) colors.accent.copy(alpha = 0.12f) else Color.Transparent)
            ) {
                CompositionLocalProvider(
                    LocalContentColor provides if (isSelected) colors.accent else colors.textPrimary
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    singleLine: Boolean = true,
    shape: Shape = CircleShape,
    useContentLayer: Boolean = LocalUseContentBackdrop.current,
    customBackdropLayer: LiquidGlassBackdropLayer? = null,
    colorfulFocusRing: Boolean = true,
    launchPulse: Int = 0,
    testTag: String? = null
) {
    val colors = LocalLiquidGlassColors.current
    var isFocused by remember { mutableStateOf(false) }

    val focusTint = if (isFocused) 0.20f else 0.14f
    val multiColorRing = rememberNexusMultiColorBrush(alpha = 0.85f)

    LiquidGlass(
        shape = shape,
        useContentLayer = useContentLayer,
        customBackdropLayer = customBackdropLayer,
        blurRadius = 22.dp,
        saturationBoost = 1.75f,
        tintAlpha = focusTint,
        refractionStrength = if (isFocused) 1.25f else 1.05f,
        zoomFactor = 1.06f,
        shadowBlur = 24.dp,
        shadowAlpha = if (isFocused) 0.10f else 0.085f,
        shadowOffsetY = 6.dp,
        rimWidth = if (isFocused) 1.75.dp else 1.25.dp,
        rimAlphaMultiplier = if (isFocused) 1.2f else 1.0f,
        rimBrushOverride = if (isFocused && colorfulFocusRing) multiColorRing else null,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .nexus3dSearchMotion(isFocused = isFocused, hasText = value.isNotEmpty(), launchPulse = launchPulse)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (leadingIcon != null) {
                CompositionLocalProvider(
                    LocalContentColor provides if (isFocused) NexusGoogleBlue else colors.textSecondary
                ) {
                    leadingIcon()
                }
                Spacer(modifier = Modifier.width(10.dp))
            }

            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        style = Typography.bodyMedium.copy(color = colors.textTertiary),
                        maxLines = 1
                    )
                }

                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused },
                    textStyle = Typography.bodyLarge.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(NexusGoogleBlue),
                    keyboardOptions = keyboardOptions,
                    keyboardActions = keyboardActions,
                    visualTransformation = visualTransformation,
                    singleLine = singleLine
                )
            }

            if (trailingIcon != null) {
                Spacer(modifier = Modifier.width(8.dp))
                CompositionLocalProvider(LocalContentColor provides colors.textSecondary) {
                    trailingIcon()
                }
            }
        }
    }
}

@Composable
fun GlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalLiquidGlassColors.current
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "iosToggle"
    )

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 50.dp, height = 30.dp)
                .clip(CircleShape)
                .background(
                    if (checked) colors.success else colors.textTertiary.copy(alpha = 0.22f)
                )
                .border(
                    width = 1.dp,
                    color = if (checked) colors.success.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.7f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = knobOffset)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
    }
}

@Composable
fun <T> GlassSegmentedControl(
    items: List<T>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemLabel: (T) -> String
) {
    val colors = LocalLiquidGlassColors.current
    LiquidGlassPillGroup(
        items = items,
        selectedIndex = selectedIndex,
        onItemSelected = onItemSelected,
        equalWidth = true,
        shape = CircleShape,
        itemHeight = 42.dp,
        modifier = modifier.fillMaxWidth()
    ) { _, item, isSelected ->
        Text(
            text = itemLabel(item),
            style = Typography.labelMedium.copy(
                color = if (isSelected) colors.accent else colors.textSecondary,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
            ),
            maxLines = 1
        )
    }
}

@Composable
fun GlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
    accentColor: Color? = null,
    testTag: String? = null
) {
    val colors = LocalLiquidGlassColors.current
    val resolvedAccent = accentColor ?: colors.accent
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    if (selected) {
        Box(
            modifier = modifier
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .glassPressScale(isPressed)
                .defaultMinSize(minHeight = 42.dp)
                .clip(CircleShape)
                .background(resolvedAccent)
                .border(1.2.dp, Color.White.copy(alpha = 0.65f), CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Tab,
                    onClick = onClick
                )
                .padding(horizontal = 15.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    CompositionLocalProvider(LocalContentColor provides Color.White) {
                        icon()
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = label,
                    style = Typography.labelMedium.copy(color = Color.White, fontWeight = FontWeight.SemiBold),
                    maxLines = 1
                )
            }
        }
    } else {
        LiquidGlass(
            shape = CircleShape,
            tintAlpha = 0.13f,
            blurRadius = 18.dp,
            refractionStrength = 0.95f,
            zoomFactor = 1.06f,
            shadowBlur = 18.dp,
            shadowAlpha = 0.07f,
            contentPadding = PaddingValues(horizontal = 15.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
            modifier = modifier
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .glassPressScale(isPressed)
                .defaultMinSize(minHeight = 42.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Tab,
                    onClick = onClick
                )
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    CompositionLocalProvider(LocalContentColor provides resolvedAccent) {
                        icon()
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = label,
                    style = Typography.labelMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Medium),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun GlassAvatar(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    val colors = LocalLiquidGlassColors.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(colors.accent, colors.accentCyan)
                )
            )
            .border(1.5.dp, Color.White.copy(alpha = 0.92f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = name.take(1).ifBlank { "N" }.uppercase(),
            style = Typography.labelLarge.copy(
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

@Composable
fun GlassProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    barHeight: Dp = 8.dp
) {
    val colors = LocalLiquidGlassColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(350, easing = FastOutSlowInEasing),
        label = "glassProgress"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .clip(CircleShape)
            .background(colors.textTertiary.copy(alpha = 0.14f))
    ) {
        if (animatedProgress > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .height(barHeight)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(colors.accent, colors.accentCyan)))
            )
        }
    }
}

@Composable
fun GlassCircularProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 8.dp,
    content: (@Composable BoxScope.() -> Unit)? = null
) {
    val colors = LocalLiquidGlassColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "ringProgress"
    )
    Box(
        modifier = modifier.size(88.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val radius = (size.minDimension - strokePx) / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            drawCircle(
                color = colors.textTertiary.copy(alpha = 0.22f),
                radius = radius,
                center = center,
                style = Stroke(width = strokePx)
            )
            drawArc(
                brush = Brush.sweepGradient(listOf(colors.accent, colors.accentCyan, colors.accent)),
                startAngle = -90f,
                sweepAngle = animatedProgress * 360f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        if (content != null) {
            content()
        } else {
            Text(
                text = "${(animatedProgress * 100).toInt()}%",
                style = Typography.labelLarge.copy(color = colors.accent)
            )
        }
    }
}

@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
}

@Composable
fun GlassSkeletonLoader(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp)
) {
    val reduceMotion = rememberReduceMotion()
    val shift = if (reduceMotion) {
        0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "glassSkeleton")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1050, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "skeletonAlpha"
        )
        animated
    }
    val c1 = Color(0xFFEBEFF5).copy(alpha = 0.65f + shift * 0.25f)
    val c2 = Color(0xFFF6F8FB)

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(c1, c2, c1)))
    )
}

@Composable
fun GlassEmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
    actionButton: (@Composable () -> Unit)? = null
) {
    val colors = LocalLiquidGlassColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            LiquidGlass(
                shape = CircleShape,
                tintAlpha = 0.16f,
                shadowBlur = 22.dp,
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(72.dp)
            ) {
                CompositionLocalProvider(LocalContentColor provides colors.accent) {
                    icon()
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        Text(
            text = title,
            style = Typography.headlineMedium.copy(color = colors.textPrimary),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = Typography.bodyMedium.copy(color = colors.textSecondary),
            textAlign = TextAlign.Center
        )

        if (actionButton != null) {
            Spacer(modifier = Modifier.height(20.dp))
            actionButton()
        }
    }
}

@Composable
fun GlassErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalLiquidGlassColors.current
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        elevated = true
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().padding(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = colors.error,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = message,
                style = Typography.bodyMedium.copy(color = colors.textPrimary),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(14.dp))
            GlassButton(onClick = onRetry, isPrimary = true) {
                Text("Retry Search", style = Typography.labelLarge.copy(color = Color.White))
            }
        }
    }
}
