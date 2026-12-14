package com.opentune.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.opentune.ui.theme.Icon
import com.opentune.ui.theme.Text
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.tan
import kotlinx.coroutines.launch

/** Which way a card in a [SwipeDeck] was swiped. */
enum class SwipeDirection { LEFT, RIGHT }

/** One swipe made in a [SwipeDeck]. */
data class SwipeDeckDecision(
    val id: String,
    val direction: SwipeDirection,
)

// Physics constants ported 1:1 from beui.dev/components/blocks/swipe-deck:
// - Each card behind sits 5% smaller and 12dp lower, anchored to the bottom edge.
private const val DEPTH_SCALE = 0.05f
private val DEPTH_OFFSET = 12.dp
// - Tilt follows horizontal drag: 0.07 deg per dp, capped at 20 deg.
private const val ROTATE_PER_DP = 0.07f
private const val MAX_ROTATE = 20f
// - Fast flick threshold: 600 dp/s and at least 30 dp of travel.
private val FLICK_VELOCITY = 600.dp
private val FLICK_DISTANCE = 30.dp
// - Vertical drag rubber-bands and never travels past 90 dp.
private val MAX_LIFT = 90.dp
// - Horizontal shear (jelly deformation): peaks at 7 deg at 1800 dp/s.
private const val SHEAR_SPEED_DP = 1800f
private const val MAX_SHEAR = 7f
// - Exit / undo timing and offscreen multiplier.
private const val EXIT_DURATION_MS = 300
private const val OFFSCREEN = 1.4f

// Underdamped jelly wobble spring (stiffness 260, damping 12, mass 0.6 -> ~0.48 dampingRatio, 433 stiffness).
private val WOBBLE_SPRING = spring<Float>(dampingRatio = 0.4804f, stiffness = 433.33f)
// Snap-back & Undo fly-in spring (stiffness 320, damping 16, mass 0.8 -> 0.50 dampingRatio, 400 stiffness).
private val SPRING_BACK = spring<Float>(dampingRatio = 0.50f, stiffness = 400f)
// Thrown card fling spring (stiffness 180, damping 30, mass 0.6 -> overdamped 1.44 dampingRatio, 300 stiffness).
private val FLING_SPRING = spring<Float>(dampingRatio = 1.443f, stiffness = 300f)
// Stack catch-up glide spring when the top card leaves.
private val SPRING_LAYOUT = spring<Float>(dampingRatio = 0.78f, stiffness = 380f)
// Tactile press spring for the circular control buttons.
private val SPRING_PRESS = spring<Float>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 520f)

internal fun rubberBand(value: Float, maxLift: Float): Float {
    if (maxLift <= 0f || value == 0f) return 0f
    return sign(value) * maxLift * (1f - 1f / (1f + (abs(value) * 0.55f) / maxLift))
}

internal fun resolveSwipeDirection(
    dxPx: Float,
    vxPxPerSec: Float,
    thresholdPx: Float,
    flickVelocityPx: Float,
    flickDistancePx: Float,
): SwipeDirection? = when {
    dxPx > thresholdPx || (vxPxPerSec > flickVelocityPx && dxPx > flickDistancePx) -> SwipeDirection.RIGHT
    dxPx < -thresholdPx || (vxPxPerSec < -flickVelocityPx && dxPx < -flickDistancePx) -> SwipeDirection.LEFT
    else -> null
}

private data class LeavingCard<T>(
    val id: String,
    val item: T,
    val direction: SwipeDirection,
    val startX: Float,
    val startY: Float,
    val vx: Float,
    val vy: Float,
    val grab: Float,
    val startRotate: Float,
    val startSkewX: Float,
)

/**
 * A Tinder-style stack of swipeable cards with jelly-like spring physics
 * modeled 1:1 after beui.dev's Swipe Deck:
 * - The top card follows the finger and tilts around the grab half (top vs bottom)
 *   on an underdamped spring, while shearing horizontally against fast drags.
 * - Vertical drag rubber-bands softly.
 * - Background cards lean forward during a drag and glide smoothly up a slot on release.
 * - Undo flies the last card back in from the side it left with a single-overshoot spring.
 */
@Composable
fun <T> SwipeDeck(
    items: List<T>,
    itemId: (T) -> String,
    decisions: List<SwipeDeckDecision>,
    onSwipe: (item: T, direction: SwipeDirection) -> Unit,
    onUndo: (item: T, direction: SwipeDirection) -> Unit,
    modifier: Modifier = Modifier,
    leftLabel: String = "Pass",
    rightLabel: String = "Like",
    undoLabel: String = "Undo",
    leftIcon: ImageVector = Icons.Rounded.Close,
    rightIcon: ImageVector = Icons.Rounded.Favorite,
    leftColor: Color = MaterialTheme.colorScheme.error,
    rightColor: Color = Color(0xFF22C55E),
    threshold: Dp = 110.dp,
    visible: Int = 3,
    controls: Boolean = true,
    reduceMotion: Boolean = false,
    cardAspectRatio: Float = 3f / 4f,
    cardShape: Shape = RoundedCornerShape(24.dp),
    emptyContent: @Composable BoxScope.() -> Unit = {
        Text(
            "No more cards",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    },
    cardContent: @Composable BoxScope.(item: T, isTop: Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val thresholdPx = with(density) { threshold.toPx() }
    val depthOffsetPx = with(density) { DEPTH_OFFSET.toPx() }
    val maxLiftPx = with(density) { MAX_LIFT.toPx() }
    val flickVelocityPx = with(density) { FLICK_VELOCITY.toPx() }
    val flickDistancePx = with(density) { FLICK_DISTANCE.toPx() }

    val decidedIds = remember(decisions) { decisions.mapTo(HashSet()) { it.id } }
    val remaining = items.filter { itemId(it) !in decidedIds }
    val top = remaining.firstOrNull()
    val shownCount = visible.coerceAtLeast(1)
    val shown = remaining.take(shownCount)
    val lastDecision = decisions.lastOrNull()
    val lastItem = lastDecision?.let { d -> items.firstOrNull { itemId(it) == d.id } }

    // Shared stack lean (0..1 from top card's drag) and catchUp glide after a swipe.
    var lean by remember { mutableFloatStateOf(0f) }
    val catchUp = remember { Animatable(0f) }
    var restoring by remember { mutableStateOf<SwipeDeckDecision?>(null) }
    var deckSize by remember { mutableStateOf(IntSize.Zero) }
    val leavingCards = remember { mutableStateListOf<LeavingCard<T>>() }

    fun triggerSwipe(
        item: T,
        direction: SwipeDirection,
        startX: Float = 0f,
        startY: Float = 0f,
        vx: Float = 0f,
        vy: Float = 0f,
        grab: Float = 1f,
        startRotate: Float = 0f,
        startSkewX: Float = 0f,
    ) {
        val id = itemId(item)
        val leaned = lean
        restoring = null
        leavingCards.removeAll { it.id == id }
        leavingCards.add(
            LeavingCard(
                id = id,
                item = item,
                direction = direction,
                startX = startX,
                startY = startY,
                vx = vx,
                vy = vy,
                grab = grab,
                startRotate = startRotate,
                startSkewX = startSkewX,
            ),
        )
        lean = 0f
        scope.launch {
            if (reduceMotion) {
                catchUp.snapTo(0f)
            } else {
                catchUp.snapTo((catchUp.value + leaned - 1f).coerceAtLeast(-shownCount.toFloat()))
                catchUp.animateTo(0f, SPRING_LAYOUT)
            }
        }
        haptics.tick()
        onSwipe(item, direction)
    }

    fun triggerUndo() {
        val last = lastDecision ?: return
        val item = lastItem ?: return
        leavingCards.removeAll { it.id == last.id }
        restoring = last
        haptics.tick()
        onUndo(item, last.direction)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = DEPTH_OFFSET * (shownCount - 1)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(cardAspectRatio)
                    .onSizeChanged { deckSize = it },
            ) {
                // Empty deck frame underneath the stack.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(cardShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            shape = cardShape,
                        )
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                    content = emptyContent,
                )

                // Active stack (back to front so depth 0 is on top).
                shown.asReversed().forEach { item ->
                    val id = itemId(item)
                    val depth = shown.indexOfFirst { itemId(it) == id }.coerceAtLeast(0)
                    key(id) {
                        val isTop = depth == 0
                        val enterFrom = if (restoring?.id == id) restoring?.direction else null
                        DeckCard(
                            depth = depth,
                            count = shown.size,
                            isTop = isTop,
                            deckWidthPx = deckSize.width.toFloat().coerceAtLeast(300f),
                            thresholdPx = thresholdPx,
                            depthOffsetPx = depthOffsetPx,
                            maxLiftPx = maxLiftPx,
                            flickVelocityPx = flickVelocityPx,
                            flickDistancePx = flickDistancePx,
                            leanProvider = { lean },
                            onLeanChange = { lean = it },
                            catchUpProvider = { catchUp.value },
                            reduceMotion = reduceMotion,
                            enterFrom = enterFrom,
                            onEnterConsumed = {
                                if (restoring?.id == id) restoring = null
                            },
                            leftLabel = leftLabel,
                            rightLabel = rightLabel,
                            leftColor = leftColor,
                            rightColor = rightColor,
                            cardShape = cardShape,
                            onRelease = { dir, x, y, vx, vy, grab, rot, skew ->
                                triggerSwipe(item, dir, x, y, vx, vy, grab, rot, skew)
                            },
                        ) {
                            cardContent(item, isTop)
                        }
                    }
                }

                // Leaving cards fly off above the stack with their release velocity.
                leavingCards.forEach { leaving ->
                    key("leaving_${leaving.id}") {
                        LeavingDeckCard(
                            leaving = leaving,
                            deckWidthPx = deckSize.width.toFloat().coerceAtLeast(300f),
                            thresholdPx = thresholdPx,
                            maxLiftPx = maxLiftPx,
                            reduceMotion = reduceMotion,
                            zIndex = (shown.size + 2).toFloat(),
                            leftLabel = leftLabel,
                            rightLabel = rightLabel,
                            leftColor = leftColor,
                            rightColor = rightColor,
                            cardShape = cardShape,
                            onFinished = { leavingCards.removeAll { it.id == leaving.id } },
                        ) {
                            cardContent(leaving.item, false)
                        }
                    }
                }
            }
        }

        if (controls) {
            Spacer(Modifier.height(20.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DeckControlButton(
                    icon = leftIcon,
                    label = leftLabel,
                    size = 54.dp,
                    iconSize = 24.dp,
                    accent = leftColor,
                    enabled = top != null,
                    reduceMotion = reduceMotion,
                    onClick = { top?.let { triggerSwipe(it, SwipeDirection.LEFT) } },
                )
                DeckControlButton(
                    icon = Icons.Rounded.Replay,
                    label = undoLabel,
                    size = 42.dp,
                    iconSize = 20.dp,
                    accent = MaterialTheme.colorScheme.onSurface,
                    enabled = lastDecision != null && lastItem != null,
                    reduceMotion = reduceMotion,
                    onClick = ::triggerUndo,
                )
                DeckControlButton(
                    icon = rightIcon,
                    label = rightLabel,
                    size = 54.dp,
                    iconSize = 24.dp,
                    accent = rightColor,
                    enabled = top != null,
                    reduceMotion = reduceMotion,
                    onClick = { top?.let { triggerSwipe(it, SwipeDirection.RIGHT) } },
                )
            }
        }
    }
}

@Composable
private fun DeckCard(
    depth: Int,
    count: Int,
    isTop: Boolean,
    deckWidthPx: Float,
    thresholdPx: Float,
    depthOffsetPx: Float,
    maxLiftPx: Float,
    flickVelocityPx: Float,
    flickDistancePx: Float,
    leanProvider: () -> Float,
    onLeanChange: (Float) -> Unit,
    catchUpProvider: () -> Float,
    reduceMotion: Boolean,
    enterFrom: SwipeDirection?,
    onEnterConsumed: () -> Unit,
    leftLabel: String,
    rightLabel: String,
    leftColor: Color,
    rightColor: Color,
    cardShape: Shape,
    onRelease: (
        direction: SwipeDirection,
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
        grab: Float,
        rotate: Float,
        skewX: Float,
    ) -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val x = remember { Animatable(0f) }
    val y = remember { Animatable(0f) }
    val opacity = remember { Animatable(1f) }
    val rotateAnim = remember { Animatable(0f) }
    val skewXAnim = remember { Animatable(0f) }
    var grab by remember { mutableFloatStateOf(1f) }
    var cardHeightPx by remember { mutableFloatStateOf(400f) }

    // Undo fly-in from the side the card originally left from.
    // Captured once on mount so clearing `restoring` in the parent never cancels the animation.
    val initialEnter = remember { enterFrom }
    LaunchedEffect(initialEnter) {
        if (initialEnter == null) return@LaunchedEffect
        onEnterConsumed()
        if (reduceMotion) {
            x.snapTo(0f)
            y.snapTo(0f)
            opacity.snapTo(1f)
            onLeanChange(0f)
            return@LaunchedEffect
        }
        val sign = if (initialEnter == SwipeDirection.RIGHT) 1f else -1f
        x.snapTo(sign * deckWidthPx * OFFSCREEN)
        y.snapTo(0f)
        opacity.snapTo(0f)
        if (isTop) onLeanChange(1f)
        val fadeJob = launch { opacity.animateTo(1f, tween(EXIT_DURATION_MS, easing = FastOutSlowInEasing)) }
        val slideJob = launch {
            x.animateTo(0f, SPRING_BACK) {
                if (isTop) onLeanChange((abs(value) / thresholdPx).coerceIn(0f, 1f))
            }
            if (isTop) onLeanChange(0f)
        }
        fadeJob.join()
        slideJob.join()
    }

    // Keep the top card's lean synced whenever it becomes active.
    LaunchedEffect(isTop) {
        if (isTop) {
            onLeanChange((abs(x.value) / thresholdPx).coerceIn(0f, 1f))
        }
    }

    val effectiveDepth = (depth - leanProvider() - catchUpProvider()).coerceAtLeast(0f)
    val stackScale = 1f - effectiveDepth * DEPTH_SCALE
    val stackOffsetY = effectiveDepth * depthOffsetPx

    val liftY = if (reduceMotion) y.value else rubberBand(y.value, maxLiftPx)
    val rightStampAlpha = ((x.value - thresholdPx * 0.25f) / (thresholdPx * 0.75f)).coerceIn(0f, 1f)
    val leftStampAlpha = ((-x.value - thresholdPx * 0.25f) / (thresholdPx * 0.75f)).coerceIn(0f, 1f)

    // Outer wrapper handles stack depth scale & vertical peek anchored to bottom edge.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex((count - depth).toFloat())
            .then(if (!isTop) Modifier.clearAndSetSemantics {} else Modifier)
            .graphicsLayer {
                scaleX = stackScale
                scaleY = stackScale
                translationY = stackOffsetY
                transformOrigin = TransformOrigin(0.5f, 1f)
            },
    ) {
        // Inner frame handles drag, grab-point wobble rotation, and horizontal jelly shear.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { cardHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                .graphicsLayer {
                    translationX = x.value
                    translationY = liftY
                    rotationZ = if (reduceMotion) 0f else rotateAnim.value
                    alpha = opacity.value
                }
                .drawWithContent {
                    val skewDeg = if (reduceMotion) 0f else skewXAnim.value
                    if (abs(skewDeg) > 0.01f) {
                        val skewFactor = tan(Math.toRadians(skewDeg.toDouble())).toFloat()
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        drawContext.canvas.save()
                        drawContext.canvas.translate(cx, cy)
                        drawContext.canvas.skew(skewFactor, 0f)
                        drawContext.canvas.translate(-cx, -cy)
                        drawContent()
                        drawContext.canvas.restore()
                    } else {
                        drawContent()
                    }
                }
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    shape = cardShape,
                )
                .then(
                    if (isTop) {
                        Modifier.pointerInput(thresholdPx, reduceMotion) {
                            val tracker = VelocityTracker()
                            detectDragGestures(
                                onDragStart = { startOffset ->
                                    tracker.resetTracking()
                                    grab = if (startOffset.y < cardHeightPx / 2f) 1f else -1f
                                    scope.launch {
                                        x.stop()
                                        y.stop()
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        if (reduceMotion) {
                                            x.snapTo(0f)
                                            y.snapTo(0f)
                                            rotateAnim.snapTo(0f)
                                            skewXAnim.snapTo(0f)
                                            onLeanChange(0f)
                                        } else {
                                            launch {
                                                x.animateTo(0f, SPRING_BACK) {
                                                    onLeanChange((abs(value) / thresholdPx).coerceIn(0f, 1f))
                                                }
                                            }
                                            launch { y.animateTo(0f, SPRING_BACK) }
                                            launch { rotateAnim.animateTo(0f, WOBBLE_SPRING) }
                                            launch { skewXAnim.animateTo(0f, WOBBLE_SPRING) }
                                        }
                                    }
                                },
                                onDragEnd = {
                                    val velocity = tracker.calculateVelocity()
                                    val vx = velocity.x
                                    val vy = velocity.y
                                    val dir = resolveSwipeDirection(
                                        dxPx = x.value,
                                        vxPxPerSec = vx,
                                        thresholdPx = thresholdPx,
                                        flickVelocityPx = flickVelocityPx,
                                        flickDistancePx = flickDistancePx,
                                    )
                                    if (dir != null) {
                                        onRelease(
                                            dir,
                                            x.value,
                                            y.value,
                                            vx,
                                            vy,
                                            grab,
                                            rotateAnim.value,
                                            skewXAnim.value,
                                        )
                                    } else {
                                        scope.launch {
                                            if (reduceMotion) {
                                                x.snapTo(0f)
                                                y.snapTo(0f)
                                                rotateAnim.snapTo(0f)
                                                skewXAnim.snapTo(0f)
                                                onLeanChange(0f)
                                            } else {
                                                launch {
                                                    x.animateTo(0f, SPRING_BACK, initialVelocity = vx) {
                                                        onLeanChange((abs(value) / thresholdPx).coerceIn(0f, 1f))
                                                    }
                                                }
                                                launch { y.animateTo(0f, SPRING_BACK, initialVelocity = vy) }
                                                launch { rotateAnim.animateTo(0f, WOBBLE_SPRING) }
                                                launch { skewXAnim.animateTo(0f, WOBBLE_SPRING) }
                                            }
                                        }
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    val newX = x.value + dragAmount.x
                                    val newY = y.value + dragAmount.y
                                    val vxDp = with(density) { tracker.calculateVelocity().x.toDp().value }
                                    val xDp = with(density) { newX.toDp().value }
                                    val tiltTarget = (xDp * ROTATE_PER_DP * grab).coerceIn(-MAX_ROTATE, MAX_ROTATE)
                                    val pull = (vxDp / SHEAR_SPEED_DP).coerceIn(-1f, 1f)
                                    val shearTarget = -pull * MAX_SHEAR * grab
                                    onLeanChange((abs(newX) / thresholdPx).coerceIn(0f, 1f))
                                    scope.launch {
                                        x.snapTo(newX)
                                        y.snapTo(newY)
                                        if (!reduceMotion) {
                                            launch { rotateAnim.animateTo(tiltTarget, WOBBLE_SPRING) }
                                            launch { skewXAnim.animateTo(shearTarget, WOBBLE_SPRING) }
                                        }
                                    }
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            content()
            if (isTop) {
                SwipeStamp(
                    text = rightLabel,
                    color = rightColor,
                    alpha = rightStampAlpha,
                    rotation = -12f,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(18.dp),
                )
                SwipeStamp(
                    text = leftLabel,
                    color = leftColor,
                    alpha = leftStampAlpha,
                    rotation = 12f,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(18.dp),
                )
            }
        }
    }
}

@Composable
private fun <T> LeavingDeckCard(
    leaving: LeavingCard<T>,
    deckWidthPx: Float,
    thresholdPx: Float,
    maxLiftPx: Float,
    reduceMotion: Boolean,
    zIndex: Float,
    leftLabel: String,
    rightLabel: String,
    leftColor: Color,
    rightColor: Color,
    cardShape: Shape,
    onFinished: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val x = remember { Animatable(leaving.startX) }
    val y = remember { Animatable(leaving.startY) }
    val opacity = remember { Animatable(1f) }
    val rotateAnim = remember { Animatable(leaving.startRotate) }
    val skewXAnim = remember { Animatable(leaving.startSkewX) }

    LaunchedEffect(leaving.id) {
        if (reduceMotion) {
            opacity.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
            onFinished()
            return@LaunchedEffect
        }
        val sign = if (leaving.direction == SwipeDirection.RIGHT) 1f else -1f
        val defaultVx = with(density) { (sign * 900f).dp.toPx() }
        val vx = if (abs(leaving.vx) > 1f) leaving.vx else defaultVx
        val targetX = sign * deckWidthPx * OFFSCREEN * 1.5f
        val targetY = leaving.startY + if (abs(leaving.vy) > 1f) leaving.vy * 0.12f else -deckWidthPx * 0.08f
        val targetRotate = (sign * MAX_ROTATE * leaving.grab).coerceIn(-MAX_ROTATE, MAX_ROTATE)
        val targetSkew = -sign * MAX_SHEAR * 0.65f * leaving.grab

        launch { x.animateTo(targetX, FLING_SPRING, initialVelocity = vx) }
        launch { y.animateTo(targetY, FLING_SPRING, initialVelocity = leaving.vy) }
        launch { rotateAnim.animateTo(targetRotate, WOBBLE_SPRING) }
        launch { skewXAnim.animateTo(targetSkew, WOBBLE_SPRING) }
        opacity.animateTo(
            targetValue = 0f,
            animationSpec = keyframes {
                durationMillis = EXIT_DURATION_MS
                1f at 0
                1f at EXIT_DURATION_MS / 2
                0f at EXIT_DURATION_MS
            },
        )
        onFinished()
    }

    val liftY = if (reduceMotion) y.value else rubberBand(y.value, maxLiftPx)
    val rightStampAlpha = if (leaving.direction == SwipeDirection.RIGHT) {
        ((x.value - thresholdPx * 0.25f) / (thresholdPx * 0.75f)).coerceIn(0.6f, 1f)
    } else {
        0f
    }
    val leftStampAlpha = if (leaving.direction == SwipeDirection.LEFT) {
        ((-x.value - thresholdPx * 0.25f) / (thresholdPx * 0.75f)).coerceIn(0.6f, 1f)
    } else {
        0f
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(zIndex)
            .clearAndSetSemantics {}
            .graphicsLayer {
                translationX = x.value
                translationY = liftY
                rotationZ = if (reduceMotion) 0f else rotateAnim.value
                alpha = opacity.value
            }
            .drawWithContent {
                val skewDeg = if (reduceMotion) 0f else skewXAnim.value
                if (abs(skewDeg) > 0.01f) {
                    val skewFactor = tan(Math.toRadians(skewDeg.toDouble())).toFloat()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    drawContext.canvas.save()
                    drawContext.canvas.translate(cx, cy)
                    drawContext.canvas.skew(skewFactor, 0f)
                    drawContext.canvas.translate(-cx, -cy)
                    drawContent()
                    drawContext.canvas.restore()
                } else {
                    drawContent()
                }
            }
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = cardShape,
            ),
    ) {
        content()
        SwipeStamp(
            text = rightLabel,
            color = rightColor,
            alpha = rightStampAlpha,
            rotation = -12f,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(18.dp),
        )
        SwipeStamp(
            text = leftLabel,
            color = leftColor,
            alpha = leftStampAlpha,
            rotation = 12f,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(18.dp),
        )
    }
}

@Composable
private fun SwipeStamp(
    text: String,
    color: Color,
    alpha: Float,
    rotation: Float,
    modifier: Modifier = Modifier,
) {
    if (alpha <= 0.01f) return
    Box(
        modifier = modifier
            .graphicsLayer {
                this.alpha = alpha
                this.rotationZ = rotation
            }
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
            .border(2.dp, color, CircleShape)
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
            ),
            color = color,
        )
    }
}

@Composable
private fun DeckControlButton(
    icon: ImageVector,
    label: String,
    size: Dp,
    iconSize: Dp,
    accent: Color,
    enabled: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceMotion) 0.92f else 1f,
        animationSpec = SPRING_PRESS,
        label = "deck-button-scale",
    )
    val contentColor = if (enabled) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)

    Surface(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .semantics { contentDescription = label }
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) accent.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        ),
        shadowElevation = if (enabled) 2.dp else 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize), tint = contentColor)
        }
    }
}
