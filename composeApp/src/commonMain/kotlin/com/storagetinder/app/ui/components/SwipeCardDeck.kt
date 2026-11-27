package com.storagetinder.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import com.storagetinder.app.model.MediaItem
import com.storagetinder.app.model.MediaType
import com.storagetinder.app.model.formatByteSize
import com.storagetinder.app.ui.theme.LocalExtendedColors
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SwipeCardDeck(
    deck: List<MediaItem>,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
    onOpenExternally: (MediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalExtendedColors.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 130.dp.toPx() }
    val flyOutPx = with(density) { 640.dp.toPx() }

    val topItem = deck.firstOrNull()
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }

    LaunchedEffect(topItem?.id) {
        offsetX.snapTo(0f)
        offsetY.snapTo(0f)
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // Render up to 3 stacked cards back-to-front
        val visible = deck.take(3).reversed()
        visible.forEachIndexed { reverseIndex, item ->
            val depth = visible.size - 1 - reverseIndex
            val isTop = depth == 0

            val scale = 1f - (depth * 0.045f)
            val verticalShift = (depth * 14).dp
            val cardAlpha = if (isTop) 1f else (1f - depth * 0.22f)

            val dragModifier = if (isTop) {
                Modifier
                    .offset {
                        IntOffset(
                            offsetX.value.roundToInt(),
                            offsetY.value.roundToInt()
                        )
                    }
                    .graphicsLayer {
                        rotationZ = (offsetX.value / 24f).coerceIn(-18f, 18f)
                    }
                    .pointerInput(item.id) {
                        detectDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    when {
                                        offsetX.value > swipeThresholdPx -> {
                                            offsetX.animateTo(
                                                targetValue = flyOutPx,
                                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                            )
                                            onSwipeRight()
                                        }
                                        offsetX.value < -swipeThresholdPx -> {
                                            offsetX.animateTo(
                                                targetValue = -flyOutPx,
                                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                            )
                                            onSwipeLeft()
                                        }
                                        else -> {
                                            launch {
                                                offsetX.animateTo(
                                                    0f,
                                                    spring(
                                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                                        stiffness = Spring.StiffnessMedium
                                                    )
                                                )
                                            }
                                            launch {
                                                offsetY.animateTo(
                                                    0f,
                                                    spring(
                                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                                        stiffness = Spring.StiffnessMedium
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    launch { offsetX.animateTo(0f) }
                                    launch { offsetY.animateTo(0f) }
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                scope.launch {
                                    offsetX.snapTo(offsetX.value + dragAmount.x)
                                    offsetY.snapTo(offsetY.value + dragAmount.y * 0.45f)
                                }
                            }
                        )
                    }
            } else {
                Modifier
                    .offset(y = verticalShift)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .alpha(cardAlpha)
            }

            val stampProgress = if (isTop) {
                (abs(offsetX.value) / swipeThresholdPx).coerceIn(0f, 1f)
            } else {
                0f
            }
            val isSwipingRight = isTop && offsetX.value > 18f
            val isSwipingLeft = isTop && offsetX.value < -18f

            MediaSwipeCard(
                item = item,
                keepProgress = if (isSwipingRight) stampProgress else 0f,
                trashProgress = if (isSwipingLeft) stampProgress else 0f,
                keepColor = extended.keepAccent,
                trashColor = extended.trashAccent,
                onOpenExternally = { onOpenExternally(item) },
                modifier = Modifier
                    .fillMaxSize()
                    .then(dragModifier)
            )
        }
    }
}

@Composable
private fun MediaSwipeCard(
    item: MediaItem,
    keepProgress: Float,
    trashProgress: Float,
    keepColor: Color,
    trashColor: Color,
    onOpenExternally: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalExtendedColors.current
    val shape = RoundedCornerShape(extended.cardCornerRadius)
    var imageFailed by remember(item.id) { mutableStateOf(false) }

    Surface(
        modifier = modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.5.dp,
            color = when {
                keepProgress > 0.25f -> keepColor.copy(alpha = keepProgress)
                trashProgress > 0.25f -> trashColor.copy(alpha = trashProgress)
                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
            }
        ),
        shadowElevation = if (extended.isMetroSharp) 0.dp else 6.dp
    ) {
        Box(modifier = Modifier.fillMaxSize().clip(shape)) {
            if (item.type == MediaType.IMAGE && !imageFailed) {
                SubcomposeAsyncImage(
                    model = item.pathOrUri,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onError = { imageFailed = true },
                    loading = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "LOADING MEDIA...",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            } else {
                // Video card or fallback preview
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    MaterialTheme.colorScheme.surface
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = if (item.type == MediaType.VIDEO) {
                                Icons.Outlined.Videocam
                            } else {
                                Icons.Outlined.BrokenImage
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(64.dp)
                        )
                        Text(
                            text = if (item.type == MediaType.VIDEO) "VIDEO CLIP" else "PREVIEW UNAVAILABLE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Button(
                            onClick = onOpenExternally,
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PlayCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = "OPEN IN PLAYER",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            // Bottom Metro metadata gradient strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.78f),
                                Color.Black.copy(alpha = 0.92f)
                            )
                        )
                    )
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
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
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Metro KEEP / TRASH Stamp Overlays
            if (keepProgress > 0.05f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(22.dp)
                        .alpha(keepProgress)
                        .border(3.dp, keepColor, MaterialTheme.shapes.small)
                        .background(keepColor.copy(alpha = 0.20f), MaterialTheme.shapes.small)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "KEEP",
                        color = keepColor,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp
                    )
                }
            }

            if (trashProgress > 0.05f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(22.dp)
                        .alpha(trashProgress)
                        .border(3.dp, trashColor, MaterialTheme.shapes.small)
                        .background(trashColor.copy(alpha = 0.20f), MaterialTheme.shapes.small)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "TRASH",
                        color = trashColor,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp
                    )
                }
            }
        }
    }
}
