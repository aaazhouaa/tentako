package io.github.professorengineergit.tentako.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.professorengineergit.tentako.data.MotionLevel

/** FULL = springs, REDUCED = short fades, OFF = nothing. No bounce on content people read */
object Motion {
    // fixed times: slide and fade end together, and the old page is gone as soon as it has faded out
    private val slideIn = tween<IntOffset>(240, easing = FastOutSlowInEasing)
    private val slideOut = tween<IntOffset>(140, easing = FastOutSlowInEasing)
    private val fadeInLong = tween<Float>(240)
    private val fadeOutQuick = tween<Float>(140)
    private val quickFade = tween<Float>(140)
    val sizeSpring = spring(dampingRatio = 0.9f, stiffness = 500f, visibilityThreshold = IntSize.VisibilityThreshold)

    /** [forward] = new tab is further right */
    fun tabs(level: MotionLevel, forward: Boolean): ContentTransform = when (level) {
        MotionLevel.OFF -> none()
        MotionLevel.REDUCED -> fadeIn(quickFade) togetherWith fadeOut(quickFade)
        MotionLevel.FULL -> {
            val shift = { width: Int -> (width / 10) * if (forward) 1 else -1 }
            (slideInHorizontally(slideIn) { shift(it) } + fadeIn(fadeInLong)) togetherWith
                (slideOutHorizontally(slideOut) { -shift(it) } + fadeOut(fadeOutQuick))
        }
    }.still()

    /** with a shared element the container transform does the work, screens just fade */
    fun push(level: MotionLevel, shared: Boolean): ContentTransform = when (level) {
        MotionLevel.OFF -> none()
        MotionLevel.REDUCED -> fadeIn(quickFade) togetherWith fadeOut(quickFade)
        MotionLevel.FULL -> if (shared) {
            fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(120))
        } else {
            (slideInHorizontally(slideIn) { it / 12 } + fadeIn(fadeInLong)) togetherWith
                (slideOutHorizontally(slideOut) { -it / 24 } + fadeOut(fadeOutQuick))
        }
    }.still()

    fun pop(level: MotionLevel, shared: Boolean): ContentTransform = when (level) {
        MotionLevel.OFF -> none()
        MotionLevel.REDUCED -> fadeIn(quickFade) togetherWith fadeOut(quickFade)
        MotionLevel.FULL -> if (shared) {
            fadeIn(tween(200)) togetherWith fadeOut(tween(160))
        } else {
            (slideInHorizontally(slideIn) { -it / 24 } + fadeIn(fadeInLong)) togetherWith
                (slideOutHorizontally(slideOut) { it / 12 } + fadeOut(fadeOutQuick))
        }
    }.still()

    fun swap(level: MotionLevel): ContentTransform = when (level) {
        MotionLevel.OFF -> none()
        MotionLevel.REDUCED -> fadeIn(quickFade) togetherWith fadeOut(quickFade)
        MotionLevel.FULL -> (fadeIn(fadeInLong) + scaleIn(tween(240), initialScale = 0.98f)) togetherWith fadeOut(fadeOutQuick)
    }.still()

    private fun none() = EnterTransition.None togetherWith ExitTransition.None

    /**
     * screens fill the window; the default size animation of AnimatedContent would still run when a bar
     * comes or goes and would move the whole page up or down, whatever the motion setting says
     */
    private fun ContentTransform.still(): ContentTransform =
        ContentTransform(targetContentEnter, initialContentExit, targetContentZIndex, sizeTransform = null)

    fun itemPlacement(level: MotionLevel): FiniteAnimationSpec<IntOffset>? = when (level) {
        MotionLevel.FULL -> spring(dampingRatio = 0.8f, stiffness = 500f, visibilityThreshold = IntOffset(1, 1))
        MotionLevel.REDUCED -> tween(150)
        MotionLevel.OFF -> null
    }

    fun itemFade(level: MotionLevel): FiniteAnimationSpec<Float>? = when (level) {
        MotionLevel.FULL -> spring(stiffness = Spring.StiffnessMediumLow)
        MotionLevel.REDUCED -> tween(120)
        MotionLevel.OFF -> null
    }

    /** may overshoot a little */
    fun <T> bouncy(level: MotionLevel): FiniteAnimationSpec<T> = when (level) {
        MotionLevel.FULL -> spring(dampingRatio = 0.5f, stiffness = 600f)
        MotionLevel.REDUCED -> tween(120)
        MotionLevel.OFF -> tween(0)
    }

    fun threadKey(repository: String, number: Int) = "thread:$repository#$number"
}

private object ContainerBounds : BoundsTransform {
    override fun createAnimationSpec(initialBounds: Rect, targetBounds: Rect): FiniteAnimationSpec<Rect> =
        spring(dampingRatio = 0.9f, stiffness = 380f, visibilityThreshold = Rect.VisibilityThreshold)
}

/** only present while screens animate as a whole */
@OptIn(ExperimentalSharedTransitionApi::class)
class SharedScopes(val transition: SharedTransitionScope, val visibility: AnimatedVisibilityScope)

val LocalSharedScopes = compositionLocalOf<SharedScopes?> { null }

/** true once the screen's enter animation has finished; heavy content waits for it so the slide stays smooth */
val LocalScreenSettled = compositionLocalOf<State<Boolean>> { mutableStateOf(true) }

/** row -> screen container transform. No-op without shared scopes (two panes, reduced motion) */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.containerTransform(key: String?): Modifier {
    val scopes = LocalSharedScopes.current ?: return this
    if (key == null) return this
    return with(scopes.transition) {
        this@containerTransform.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = scopes.visibility,
            enter = fadeIn(tween(200, delayMillis = 60)),
            exit = fadeOut(tween(100)),
            boundsTransform = ContainerBounds,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(16.dp)),
        )
    }
}
