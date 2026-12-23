package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.JobStage
import com.example.ui.theme.FogBlue
import com.example.ui.theme.FogCoral
import com.example.ui.theme.FogPurple
import com.example.ui.theme.FogTeal
import com.example.ui.theme.FogTheme
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun FogAuroraBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val palette = FogTheme.palette
    val transition = rememberInfiniteTransition(label = "fog_aurora")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aurora_drift"
    )

    Box(modifier = modifier.fillMaxSize().background(palette.canvas)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            val purpleCenter = Offset(
                x = w * (0.18f + 0.08f * cos(drift)),
                y = h * (0.14f + 0.05f * sin(drift))
            )
            val blueCenter = Offset(
                x = w * (0.82f + 0.06f * sin(drift)),
                y = h * (0.24f + 0.07f * cos(drift))
            )
            val tealCenter = Offset(
                x = w * (0.24f + 0.07f * sin(drift * 0.8f)),
                y = h * (0.76f + 0.06f * cos(drift * 0.8f))
            )
            val coralCenter = Offset(
                x = w * (0.84f + 0.07f * cos(drift * 0.7f)),
                y = h * (0.82f + 0.05f * sin(drift * 0.7f))
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.orbPurple, Color.Transparent),
                    center = purpleCenter,
                    radius = w * 0.72f
                ),
                center = purpleCenter,
                radius = w * 0.72f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.orbBlue, Color.Transparent),
                    center = blueCenter,
                    radius = w * 0.65f
                ),
                center = blueCenter,
                radius = w * 0.65f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.orbTeal, Color.Transparent),
                    center = tealCenter,
                    radius = w * 0.68f
                ),
                center = tealCenter,
                radius = w * 0.68f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.orbCoral, Color.Transparent),
                    center = coralCenter,
                    radius = w * 0.62f
                ),
                center = coralCenter,
                radius = w * 0.62f
            )
        }
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    strong: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    borderBrush: Brush? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = FogTheme.palette
    val shape = RoundedCornerShape(cornerRadius)
    val fill = if (strong) palette.glassStrong else palette.glassFill
    val borderMod = if (borderBrush != null) {
        Modifier.border(width = 1.dp, brush = borderBrush, shape = shape)
    } else {
        Modifier.border(width = 1.dp, color = palette.glassBorder, shape = shape)
    }

    val clickMod = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else Modifier

    Column(
        modifier = modifier
            .clip(shape)
            .background(fill)
            .then(borderMod)
            .then(clickMod)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun GradientActionButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    brush: Brush? = null
) {
    val palette = FogTheme.palette
    val shape = RoundedCornerShape(16.dp)
    val effectiveBrush = brush ?: palette.ctaBrush
    val alpha = if (enabled) 1f else 0.45f

    Box(
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(shape)
            .background(
                brush = if (enabled) effectiveBrush else Brush.horizontalGradient(
                    listOf(palette.textMuted.copy(alpha = 0.4f), palette.textMuted.copy(alpha = 0.3f))
                )
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = alpha),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White.copy(alpha = alpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun FormatPill(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.4.sp
            ),
            color = accent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            maxLines = 1
        )
    }
}

@Composable
fun FogPipelineStepper(
    currentStage: JobStage,
    stageProgress: Float,
    modifier: Modifier = Modifier
) {
    val palette = FogTheme.palette
    val stages = listOf(
        JobStage.UPLOADING to "Upload",
        JobStage.EXTRACTING_AUDIO to "Audio",
        JobStage.TRANSCRIBING to "Speech",
        JobStage.TRANSLATING to "Khmer",
        JobStage.CREATING_SRT to "SRT",
        JobStage.READY to "Ready"
    )
    val stageColors = listOf(FogPurple, FogBlue, FogBlue, FogTeal, FogTeal, FogCoral)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            stages.forEachIndexed { idx, (stage, shortLabel) ->
                val isCompleted = currentStage == JobStage.READY || (currentStage.stepIndex > stage.stepIndex && currentStage != JobStage.ERROR)
                val isActive = currentStage == stage && currentStage != JobStage.READY
                val isFailed = currentStage == JobStage.ERROR && idx == 0

                val accent = stageColors[idx]
                val circleColor by animateColorAsState(
                    targetValue = when {
                        isCompleted -> FogTeal
                        isActive -> accent
                        isFailed -> MaterialTheme.colorScheme.error
                        else -> palette.textMuted.copy(alpha = 0.22f)
                    },
                    label = "stage_circle"
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(44.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(circleColor)
                            .then(
                                if (isActive) {
                                    Modifier.border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isCompleted -> Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "$shortLabel complete",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            isFailed -> Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = "Failed",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            else -> Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isActive) Color.White else palette.textSecondary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = if (isActive || isCompleted) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = when {
                            isActive -> palette.textPrimary
                            isCompleted -> FogTeal
                            else -> palette.textMuted
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (idx < stages.lastIndex) {
                    val connectorFilled = currentStage == JobStage.READY ||
                        (currentStage != JobStage.ERROR && currentStage.stepIndex > stage.stepIndex)
                    val connectorPartial = currentStage == stage && currentStage != JobStage.READY
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = 18.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(palette.textMuted.copy(alpha = 0.22f))
                    ) {
                        if (connectorFilled) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(stageColors[idx], stageColors[idx + 1])
                                        )
                                    )
                            )
                        } else if (connectorPartial) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(stageProgress.coerceIn(0.15f, 1f))
                                    .height(3.dp)
                                    .background(stageColors[idx])
                            )
                        }
                    }
                }
            }
        }
    }
}
