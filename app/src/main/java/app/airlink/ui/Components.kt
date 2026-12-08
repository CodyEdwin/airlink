package app.airlink.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.airlink.data.FileMeta
import app.airlink.data.Peer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Subtle aurora glows behind the whole app. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier) {
    Box(modifier.background(BackgroundGradient)) {
        Canvas(Modifier.matchParentSize()) {
            val topGlow = Offset(size.width * 0.82f, -size.height * 0.02f)
            val bottomGlow = Offset(size.width * 0.08f, size.height * 0.72f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Air.Indigo.copy(alpha = 0.22f), Color.Transparent),
                    center = topGlow,
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.72f,
                center = topGlow
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Air.Cyan.copy(alpha = 0.10f), Color.Transparent),
                    center = bottomGlow,
                    radius = size.width * 0.62f
                ),
                radius = size.width * 0.62f,
                center = bottomGlow
            )
        }
    }
}

@Composable
fun BrandMark(modifier: Modifier = Modifier, size: Dp = 38.dp) {
    Canvas(modifier.size(size)) {
        drawCircle(brush = AccentGradient)
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.055f, cap = StrokeCap.Round)
        drawArc(
            color = Color.White.copy(alpha = 0.58f),
            startAngle = 205f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w * 0.24f, h * 0.32f),
            size = Size(w * 0.52f, h * 0.52f),
            style = stroke
        )
        drawArc(
            color = Color.White.copy(alpha = 0.82f),
            startAngle = 205f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w * 0.33f, h * 0.40f),
            size = Size(w * 0.34f, h * 0.34f),
            style = stroke
        )
        drawArc(
            color = Color.White,
            startAngle = 205f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w * 0.42f, h * 0.48f),
            size = Size(w * 0.16f, h * 0.16f),
            style = stroke
        )
        drawCircle(color = Color.White, radius = w * 0.045f, center = Offset(w / 2f, h * 0.70f))
    }
}

@Composable
fun Avatar(
    name: String,
    seed: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(avatarBrush(seed))
            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initialsOf(name),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.32f).sp
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color = Air.Good,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(Air.PillShape)
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.28f), Air.PillShape)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = text,
            color = color,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp
        )
    }
}

@Composable
fun GradientButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = Icons.Default.Send,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val shape = Air.ButtonShape
    val background = if (enabled) {
        AccentGradient
    } else {
        Brush.linearGradient(listOf(Air.SurfaceHigh, Air.SurfaceHigh))
    }
    val contentColor = if (enabled) Color(0xFF06101E) else Air.TextMuted

    Box(
        modifier = modifier
            .then(
                if (enabled) Modifier.shadow(
                    elevation = 18.dp,
                    shape = shape,
                    ambientColor = Air.Indigo.copy(alpha = 0.55f),
                    spotColor = Air.Indigo.copy(alpha = 0.55f)
                ) else Modifier
            )
            .clip(shape)
            .background(background)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 17.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = text,
                color = contentColor,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                letterSpacing = 0.1.sp
            )
        }
    }
}

@Composable
fun CardSurface(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = Air.CardShape,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(Air.Surface.copy(alpha = 0.94f))
            .border(1.dp, Air.BorderSoft, shape)
    ) {
        content()
    }
}

@Composable
fun IconCircleButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Air.Surface.copy(alpha = 0.9f))
            .border(1.dp, Air.BorderSoft, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Air.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun PeerRow(
    peer: Peer,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        label = "peer-press"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(Air.RowShape)
            .background(Air.Surface.copy(alpha = 0.94f))
            .border(1.dp, Air.BorderSoft, Air.RowShape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(name = peer.name, seed = peer.id, size = 50.dp)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = peer.name,
                style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                color = Air.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Air.Good)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Ready on this Wi-Fi",
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                    color = Air.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.Default.KeyboardArrowRight,
            contentDescription = null,
            tint = Air.TextMuted,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun FileTypeBadge(
    name: String,
    mime: String,
    size: Dp = 46.dp
) {
    val color = fileBadgeColor(name, mime)
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.13f))
            .border(1.dp, color.copy(alpha = 0.26f), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = fileTypeLabel(name, mime),
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 10.5.sp,
            letterSpacing = 0.4.sp
        )
    }
}

@Composable
fun FileRow(
    meta: FileMeta,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(Air.RowShape)
            .background(Air.Surface.copy(alpha = 0.7f))
            .border(1.dp, Air.BorderSoft, Air.RowShape)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FileTypeBadge(name = meta.name, mime = meta.mime)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = meta.name,
                style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = Air.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = formatBytes(meta.size),
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                color = Air.TextMuted
            )
        }
        if (onRemove != null) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove file",
                    tint = Air.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun Radar(
    displayName: String,
    seed: String,
    peersCount: Int,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "radar")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse"
    )

    Box(modifier = modifier.size(252.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val unit = size.minDimension
            val base = unit * 0.20f

            drawCircle(
                color = Air.BorderSoft.copy(alpha = 0.65f),
                radius = base + unit * 0.11f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = Air.BorderSoft.copy(alpha = 0.38f),
                radius = base + unit * 0.22f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            repeat(2) { index ->
                val t = (pulse + index * 0.5f) % 1f
                val radius = base + t * unit * 0.32f
                drawCircle(
                    color = Air.Cyan.copy(alpha = (1f - t) * 0.30f),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 1.4.dp.toPx())
                )
                drawCircle(
                    color = Air.Indigo.copy(alpha = (1f - t) * 0.13f),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 5.dp.toPx())
                )
            }

            val dots = min(peersCount, 6)
            if (dots > 0) {
                for (i in 0 until dots) {
                    val angle = (-90.0 + i * (360.0 / dots)) * PI / 180.0
                    val radius = unit * 0.37f
                    val point = Offset(
                        center.x + (cos(angle) * radius).toFloat(),
                        center.y + (sin(angle) * radius).toFloat()
                    )
                    drawCircle(color = Air.Good.copy(alpha = 0.16f), radius = 9.dp.toPx(), center = point)
                    drawCircle(color = Air.Good, radius = 3.4.dp.toPx(), center = point)
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(name = displayName, seed = seed, size = 82.dp)
            Spacer(Modifier.height(14.dp))
            StatusPill(
                text = if (peersCount == 0) "Discoverable" else "$peersCount nearby",
                color = if (peersCount == 0) Air.Cyan else Air.Good
            )
        }
    }
}

@Composable
fun TopBar(
    title: String,
    onSettings: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconCircleButton(
                icon = androidx.compose.material.icons.Icons.Default.ArrowBack,
                contentDescription = "Back",
                onClick = onBack
            )
        } else {
            BrandMark(size = 38.dp)
        }
        Spacer(Modifier.width(13.dp))
        Text(
            text = title,
            style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
            color = Air.TextPrimary,
            modifier = Modifier.weight(1f)
        )
        if (onSettings != null) {
            IconCircleButton(
                icon = Icons.Default.Settings,
                contentDescription = "Settings",
                onClick = onSettings
            )
        }
        trailing?.invoke()
    }
}

/** Progress ring with a gradient sweep and a soft glowing track. */
@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 188.dp,
    strokeWidth: Dp = 10.dp,
    color: Color = Air.Cyan,
    content: @Composable () -> Unit
) {
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                color = Air.BorderSoft,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (progress > 0.001f) {
                drawArc(
                    brush = if (color == Air.Cyan) AccentGradient else Brush.linearGradient(listOf(color, color)),
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        content()
    }
}
