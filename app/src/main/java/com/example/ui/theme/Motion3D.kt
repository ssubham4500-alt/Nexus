package com.example.ui.theme

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay

/**
 * 3D perspective screen transition for top-level AnimatedContent navigation.
 */
fun <S> nexus3dScreenTransform(reduceMotion: Boolean): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
    if (reduceMotion) {
        fadeIn(tween(140)) togetherWith fadeOut(tween(100))
    } else {
        (slideInHorizontally3d() + scaleIn(
            initialScale = 0.92f,
            animationSpec = spring(
                dampingRatio = 0.86f,
                stiffness = Spring.StiffnessMediumLow
            )
        ) + fadeIn(tween(260, easing = FastOutSlowInEasing))) togetherWith (
            slideOutHorizontally3d() + scaleOut(
                targetScale = 0.94f,
                animationSpec = tween(210, easing = FastOutSlowInEasing)
            ) + fadeOut(tween(180))
            )
    }
}

private fun <S> AnimatedContentTransitionScope<S>.slideInHorizontally3d() =
    slideIntoContainer(
        towards = AnimatedContentTransitionScope.SlideDirection.Start,
        animationSpec = spring(
            dampingRatio = 0.85f,
            stiffness = Spring.StiffnessMediumLow
        ),
        initialOffset = { fullWidth -> (fullWidth * 0.22f).toInt() }
    )

private fun <S> AnimatedContentTransitionScope<S>.slideOutHorizontally3d() =
    slideOutOfContainer(
        towards = AnimatedContentTransitionScope.SlideDirection.Start,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        targetOffset = { fullWidth -> -(fullWidth * 0.14f).toInt() }
    )

/**
 * Search-bar 3D perspective modifier:
 * - Tilts subtly in 3D space (rotationX + slight scale lift) when focused or typing.
 * - Plays a tactile 3D launch impulse when `launchPulse` increments (on Search submit / Enter).
 */
fun Modifier.nexus3dSearchMotion(
    isFocused: Boolean,
    hasText: Boolean,
    launchPulse: Int
): Modifier = composed {
    val reduceMotion = rememberReduceMotion()
    val density = LocalDensity.current.density
    val rotX by animateFloatAsState(
        targetValue = when {
            reduceMotion -> 0f
            isFocused && hasText -> -3.8f
            isFocused -> -2.4f
            else -> 0f
        },
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "search_3d_rot_x"
    )
    val liftScale by animateFloatAsState(
        targetValue = when {
            reduceMotion -> 1f
            isFocused -> 1.018f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMediumLow),
        label = "search_3d_scale"
    )
    val impulse = remember { Animatable(0f) }
    LaunchedEffect(launchPulse) {
        if (launchPulse > 0 && !reduceMotion) {
            impulse.snapTo(1f)
            impulse.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)
            )
        }
    }
    this.graphicsLayer {
        cameraDistance = 14f * density
        rotationX = rotX + impulse.value * 9f
        rotationY = impulse.value * -4f
        val sc = liftScale + impulse.value * 0.025f
        scaleX = sc
        scaleY = sc
        translationY = if (isFocused && !reduceMotion) -3f * density else 0f
    }
}

/**
 * 3D perspective card entrance with staggered Z/X tilt settle.
 */
fun Modifier.nexus3dCardEntrance(index: Int): Modifier = composed {
    val reduceMotion = rememberReduceMotion()
    val density = LocalDensity.current.density
    var shown by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(index, reduceMotion) {
        if (reduceMotion) {
            shown = true
        } else {
            delay((index.coerceAtMost(8) * 32L))
            shown = true
        }
    }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow),
        label = "card_3d_reveal"
    )
    this.graphicsLayer {
        if (!reduceMotion) {
            cameraDistance = 16f * density
            rotationX = (1f - progress) * 14f
            rotationY = (1f - progress) * if (index % 2 == 0) -5f else 5f
            translationY = (1f - progress) * 26f * density
            val sc = 0.93f + 0.07f * progress
            scaleX = sc
            scaleY = sc
            alpha = progress
            transformOrigin = TransformOrigin(0.5f, 0.25f)
        }
    }
}

/**
 * Subtle 3D tilt when pressing / focusing interactive cards or pills.
 */
fun Modifier.nexus3dInteractiveTilt(
    pressed: Boolean,
    tiltX: Float = 4.5f,
    tiltY: Float = -3.0f
): Modifier = composed {
    val reduceMotion = rememberReduceMotion()
    val density = LocalDensity.current.density
    val progress by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMedium),
        label = "interactive_3d_tilt"
    )
    this.graphicsLayer {
        if (!reduceMotion) {
            cameraDistance = 12f * density
            rotationX = progress * tiltX
            rotationY = progress * tiltY
            val sc = 1f - progress * 0.025f
            scaleX = sc
            scaleY = sc
        }
    }
}
