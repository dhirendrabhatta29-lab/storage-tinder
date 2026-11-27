package com.storagetinder.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.storagetinder.app.model.MediaItem
import com.storagetinder.app.model.MediaType
import com.storagetinder.app.model.formatByteSize
import com.storagetinder.app.platform.HapticKind
import com.storagetinder.app.platform.PlatformVideoPlayer
import com.storagetinder.app.ui.theme.LocalExtendedColors
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun SwipeCardDeck(
    currentItem: MediaItem?,
    hapticsEnabled: Boolean,
    autoPlayVideos: Boolean,
    muteVideosByDefault: Boolean,
    onHaptic: (HapticKind) -> Unit,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
    onOpenExternally: (MediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (currentItem == null) return

    val extended = LocalExtendedColors.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 108.dp.toPx() }
    val flyOutPx = with(density) { 680.dp.toPx() }

    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    var isCommitting by remember(currentItem.id) { mutableStateOf(false) }
    var crossedThreshold by remember(currentItem.id) { mutableStateOf(false) }
    var dragSnapshot by remember(currentItem.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(currentItem.id) {
        offsetX.snapTo(0f)
        offsetY.snapTo(0f)
        dragSnapshot = 0f
        crossedThreshold = false
        isCommitting = false
    }

    val stampProgress = (abs(dragSnapshot) / swipeThresholdPx).coerceIn(0f, 1f)
    val isSwipingRight = dragSnapshot > 16f
    val isSwipingLeft = dragSnapshot < -16f

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        MediaSwipeCard(
            item = currentItem,
            autoPlayVideos = autoPlayVideos,
            muteVideosByDefault = muteVideosByDefault,
            keepProgress = if (isSwipingRight) stampProgress else 0f,
            trashProgress = if (isSwipingLeft) stampProgress else 0f,
            keepColor = extended.keepAccent,
            trashColor = extended.trashAccent,
            onOpenExternally = { onOpenExternally(currentItem) },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val x = offsetX.value
                    val y = offsetY.value
                    translationX = x
                    translationY = y
                    rotationZ = (x / 28f).coerceIn(-16f, 16f)
                    alpha = (1f - (abs(x) / flyOutPx) * 0.35f).coerceIn(0.4f, 1f)
                }
                .pointerInput(currentItem.id) {
                    val velocityTracker = VelocityTracker()
                    detectDragGestures(
                        onDragStart = {
                            velocityTracker.resetTracking()
                        },
                        onDragEnd = {
                            if (isCommitting) return@detectDragGestures
                            val velocity = velocityTracker.calculateVelocity()
                            val vx = velocity.x
                            val currentX = offsetX.value
                            val commitRight = currentX > swipeThresholdPx || (vx > 950f && currentX > 24f)
                            val commitLeft = currentX < -swipeThresholdPx || (vx < -950f && currentX < -24f)

                            scope.launch {
                                when {
                                    commitRight -> {
                                        isCommitting = true
                                        if (hapticsEnabled) onHaptic(HapticKind.SWIPE_KEEP)
                                        offsetX.animateTo(
                                            targetValue = flyOutPx,
                                            animationSpec = tween(durationMillis = 165)
                                        )
                                        onSwipeRight()
                                    }
                                    commitLeft -> {
                                        isCommitting = true
                                        if (hapticsEnabled) onHaptic(HapticKind.SWIPE_TRASH)
                                        offsetX.animateTo(
                                            targetValue = -flyOutPx,
                                            animationSpec = tween(durationMillis = 165)
                                        )
                                        onSwipeLeft()
                                    }
                                    else -> {
                                        crossedThreshold = false
                                        dragSnapshot = 0f
                                        launch {
                                            offsetX.animateTo(
                                                0f,
                                                spring(
                                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                                    stiffness = Spring.StiffnessMediumLow
                                                )
                                            )
                                        }
                                        launch {
                                            offsetY.animateTo(
                                                0f,
                                                spring(
                                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                                    stiffness = Spring.StiffnessMediumLow
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            if (isCommitting) return@detectDragGestures
                            crossedThreshold = false
                            dragSnapshot = 0f
                            scope.launch {
                                launch { offsetX.animateTo(0f) }
                                launch { offsetY.animateTo(0f) }
                            }
                        },
                        onDrag = { change, dragAmount ->
                            if (isCommitting) return@detectDragGestures
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val newX = offsetX.value + dragAmount.x
                            val newY = offsetY.value + dragAmount.y * 0.35f
                            dragSnapshot = newX

                            val nowCrossed = abs(newX) >= swipeThresholdPx
                            if (nowCrossed && !crossedThreshold) {
                                crossedThreshold = true
                                if (hapticsEnabled) onHaptic(HapticKind.THRESHOLD_TICK)
                            } else if (!nowCrossed && crossedThreshold) {
                                crossedThreshold = false
                            }

                            scope.launch {
                                offsetX.snapTo(newX)
                                offsetY.snapTo(newY)
                            }
                        }
                    )
                }
        )
    }
}

@Composable
private fun MediaSwipeCard(
    item: MediaItem,
    autoPlayVideos: Boolean,
    muteVideosByDefault: Boolean,
    keepProgress: Float,
    trashProgress: Float,
    keepColor: Color,
    trashColor: Color,
    onOpenExternally: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalExtendedColors.current
    val shape = RoundedCornerShape(extended.cardCornerRadius)
    val platformContext = LocalPlatformContext.current

    var imageFailed by remember(item.id) { mutableStateOf(false) }
    var isPlaying by remember(item.id, autoPlayVideos) { mutableStateOf(autoPlayVideos) }
    var isMuted by remember(item.id, muteVideosByDefault) { mutableStateOf(muteVideosByDefault) }

    val imageRequest = remember(item.id) {
        ImageRequest.Builder(platformContext)
            .data(item.pathOrUri)
            .size(1200, 1600)
            .memoryCacheKey(item.id)
            .crossfade(100)
            .build()
    }

    val borderBrush = when {
        keepProgress > 0.18f -> Brush.linearGradient(
            listOf(keepColor.copy(alpha = keepProgress), keepColor.copy(alpha = keepProgress * 0.5f))
        )
        trashProgress > 0.18f -> Brush.linearGradient(
            listOf(trashColor.copy(alpha = trashProgress), trashColor.copy(alpha = trashProgress * 0.5f))
        )
        else -> Brush.linearGradient(
            listOf(extended.glassBorderTop, extended.glassBorderBottom)
        )
    }

    Surface(
        modifier = modifier,
        shape = shape,
        color = Color.Black.copy(alpha = 0.72f),
        border = BorderStroke(1.5.dp, borderBrush),
        shadowElevation = 10.dp
    ) {
        Box(modifier = Modifier.fillMaxSize().clip(shape)) {
            if (item.type == MediaType.IMAGE && !imageFailed) {
                // Soft blurred ambient fill so uncropped Fit photos have zero harsh black bars
                AsyncImage(
                    model = imageRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(26.dp)
                        .alpha(0.55f)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                )
                // Full uncropped image
                AsyncImage(
                    model = imageRequest,
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    onError = { imageFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (item.type == MediaType.VIDEO) {
                PlatformVideoPlayer(
                    pathOrUri = item.pathOrUri,
                    isPlaying = isPlaying,
                    isMuted = isMuted,
                    onOpenExternally = onOpenExternally,
                    modifier = Modifier.fillMaxSize()
                )

                // Floating liquid glass video controls
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassCircleControl(
                        onClick = { isPlaying = !isPlaying }
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    GlassCircleControl(
                        onClick = { isMuted = !isMuted }
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    GlassCircleControl(
                        onClick = onOpenExternally
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = "Open externally",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BrokenImage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = "PREVIEW UNAVAILABLE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Bottom Liquid Glass Metadata Pill
            LiquidGlassPanel(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp),
                shape = RoundedCornerShape((extended.cardCornerRadius - 6.dp).coerceAtLeast(8.dp)),
                backgroundColor = Color.Black.copy(alpha = 0.48f)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = item.type.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Text(
                            text = "${item.folderName.uppercase()} · ${formatByteSize(item.sizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // KEEP / TRASH Liquid Stamp Overlays
            if (keepProgress > 0.05f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(20.dp)
                        .alpha(keepProgress)
                        .border(2.5.dp, keepColor, MaterialTheme.shapes.small)
                        .background(keepColor.copy(alpha = 0.24f), MaterialTheme.shapes.small)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "KEEP",
                        color = keepColor,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp
                    )
                }
            }

            if (trashProgress > 0.05f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(20.dp)
                        .alpha(trashProgress)
                        .border(2.5.dp, trashColor, MaterialTheme.shapes.small)
                        .background(trashColor.copy(alpha = 0.24f), MaterialTheme.shapes.small)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "TRASH",
                        color = trashColor,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassCircleControl(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}
