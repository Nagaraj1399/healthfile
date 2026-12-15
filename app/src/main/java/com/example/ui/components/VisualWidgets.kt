package com.example.ui.components

import android.provider.Settings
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.MeasurementEntity
import com.example.data.PersonEntity
import com.example.ingest.IngestProgress
import com.example.ui.theme.AvatarRingPalette
import com.example.ui.theme.HealthAmber
import com.example.ui.theme.HealthBg
import com.example.ui.theme.HealthError
import com.example.ui.theme.HealthInfoBlue
import com.example.ui.theme.HealthOutline
import com.example.ui.theme.HealthOutlineSubtle
import com.example.ui.theme.HealthPrimary
import com.example.ui.theme.HealthSurface
import com.example.ui.theme.HealthSurfaceHigh
import java.util.Locale

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
            scale == 0f
        }.getOrDefault(false)
    }
}

fun personRingColor(personId: Long): Color {
    val idx = ((personId.coerceAtLeast(0L)) % AvatarRingPalette.size).toInt()
    return AvatarRingPalette[idx]
}

fun personInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase(Locale.ROOT)
        else -> "${parts[0].first()}${parts[1].first()}".uppercase(Locale.ROOT)
    }
}

@Composable
fun HealthFileLogoMark(
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.085f

        val shieldPath = Path().apply {
            moveTo(w * 0.36f, h * 0.14f)
            lineTo(w * 0.56f, h * 0.14f)
            cubicTo(w * 0.66f, h * 0.22f, w * 0.78f, h * 0.24f, w * 0.84f, h * 0.25f)
            lineTo(w * 0.84f, h * 0.54f)
            cubicTo(w * 0.84f, h * 0.74f, w * 0.68f, h * 0.86f, w * 0.50f, h * 0.92f)
            cubicTo(w * 0.32f, h * 0.86f, w * 0.16f, h * 0.74f, w * 0.16f, h * 0.54f)
            lineTo(w * 0.16f, h * 0.34f)
            close()
        }
        drawPath(
            path = shieldPath,
            brush = Brush.linearGradient(
                colors = listOf(HealthPrimary, Color(0xFF3E9C7E)),
                start = Offset(0f, 0f),
                end = Offset(w, h),
            ),
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // Folded corner hint
        val foldPath = Path().apply {
            moveTo(w * 0.16f, h * 0.34f)
            lineTo(w * 0.36f, h * 0.34f)
            lineTo(w * 0.36f, h * 0.14f)
        }
        drawPath(
            path = foldPath,
            color = HealthPrimary,
            style = Stroke(width = stroke * 0.82f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // Pulse line
        val pulsePath = Path().apply {
            moveTo(w * 0.24f, h * 0.56f)
            lineTo(w * 0.38f, h * 0.56f)
            lineTo(w * 0.44f, h * 0.44f)
            lineTo(w * 0.50f, h * 0.68f)
            lineTo(w * 0.57f, h * 0.38f)
            lineTo(w * 0.63f, h * 0.56f)
            lineTo(w * 0.76f, h * 0.56f)
        }
        drawPath(
            path = pulsePath,
            color = HealthAmber,
            style = Stroke(width = stroke * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
fun PersonAvatarCircle(
    name: String,
    ringColor: Color,
    size: Dp = 44.dp,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val bgColor = if (selected) ringColor.copy(alpha = 0.25f) else HealthSurfaceHigh
    val borderWidth = if (selected) 2.5.dp else 1.75.dp
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
            .border(borderWidth, if (selected) ringColor else ringColor.copy(alpha = 0.7f), CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = personInitials(name),
            style = if (size >= 40.dp) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (selected) HealthBg.takeIf { false } ?: ringColor else ringColor,
            maxLines = 1,
        )
    }
}

@Composable
fun DemoDataTag(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = HealthAmber.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, HealthAmber.copy(alpha = 0.45f)),
    ) {
        Text(
            text = "DEMO DATA",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = HealthAmber,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

data class SparkPoint(
    val value: Float,
    val label: String,
    val dateShort: String,
    val outsideRange: Boolean,
)

@Composable
fun PersonTrendsCard(
    person: PersonEntity,
    measurements: List<MeasurementEntity>,
    modifier: Modifier = Modifier,
) {
    val hba1cPoints = remember(measurements) {
        measurements.filter { it.canonicalName.equals("HbA1c", ignoreCase = true) && it.valueNumeric != null }
            .takeLast(6)
            .map {
                SparkPoint(
                    value = it.valueNumeric!!.toFloat(),
                    label = "${it.valueDisplay}%",
                    dateShort = formatShortDate(it.dateIso),
                    outsideRange = it.flag == "HIGH" || it.flag == "LOW",
                )
            }
    }
    val fastingPoints = remember(measurements) {
        measurements.filter { it.canonicalName.equals("Fasting Sugar", ignoreCase = true) && it.valueNumeric != null }
            .takeLast(6)
            .map {
                SparkPoint(
                    value = it.valueNumeric!!.toFloat(),
                    label = it.valueDisplay,
                    dateShort = formatShortDate(it.dateIso),
                    outsideRange = it.flag == "HIGH" || it.flag == "LOW",
                )
            }
    }
    val bpPoints = remember(measurements) {
        measurements.filter { it.canonicalName.equals("BP", ignoreCase = true) && it.valueNumeric != null }
            .takeLast(6)
            .map {
                SparkPoint(
                    value = it.valueNumeric!!.toFloat(),
                    label = it.valueDisplay,
                    dateShort = formatShortDate(it.dateIso),
                    outsideRange = it.flag == "HIGH" || it.flag == "LOW",
                )
            }
    }

    val ring = personRingColor(person.id)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("person_trends_card"),
        shape = RoundedCornerShape(20.dp),
        color = HealthSurface,
        border = BorderStroke(1.dp, ring.copy(alpha = 0.35f)),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PersonAvatarCircle(name = person.name, ringColor = ring, size = 40.dp, selected = true)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${person.name} · Trends",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = buildString {
                            append(person.relation.replaceFirstChar { it.uppercase() })
                            if (person.aliases.isNotBlank()) append(" (${person.aliases})")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.ShowChart,
                    contentDescription = "Trends",
                    tint = ring,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (hba1cPoints.isEmpty() && fastingPoints.isEmpty() && bpPoints.isEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "No HbA1c, fasting sugar, or BP readings recorded for ${person.name} yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Spacer(Modifier.height(14.dp))
                if (hba1cPoints.isNotEmpty()) {
                    SparklineRow(title = "HbA1c (%)", points = hba1cPoints, lineColor = HealthPrimary, refMax = 5.6f)
                    if (fastingPoints.isNotEmpty() || bpPoints.isNotEmpty()) {
                        HorizontalDivider(color = HealthOutlineSubtle, modifier = Modifier.padding(vertical = 10.dp))
                    }
                }
                if (fastingPoints.isNotEmpty()) {
                    SparklineRow(title = "Fasting Sugar (mg/dL)", points = fastingPoints, lineColor = HealthAmber, refMax = 100f)
                    if (bpPoints.isNotEmpty()) {
                        HorizontalDivider(color = HealthOutlineSubtle, modifier = Modifier.padding(vertical = 10.dp))
                    }
                }
                if (bpPoints.isNotEmpty()) {
                    SparklineRow(title = "Blood Pressure (mmHg)", points = bpPoints, lineColor = HealthInfoBlue, refMax = 120f)
                }
            }
        }
    }
}

@Composable
private fun SparklineRow(
    title: String,
    points: List<SparkPoint>,
    lineColor: Color,
    refMax: Float?,
) {
    val latest = points.last()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (latest.outsideRange) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(HealthAmber),
                    )
                }
                Text(
                    text = latest.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (latest.outsideRange) HealthAmber else lineColor,
                )
            }
        }
        Spacer(Modifier.height(6.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
        ) {
            val padX = 16.dp.toPx()
            val padY = 10.dp.toPx()
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
            val usableH = (size.height - padY * 2f).coerceAtLeast(1f)

            val minVal = (points.minOf { it.value }.let { if (refMax != null) minOf(it, refMax * 0.9f) else it })
            val maxVal = (points.maxOf { it.value }.let { if (refMax != null) maxOf(it, refMax * 1.05f) else it })
            val span = (maxVal - minVal).takeIf { it > 0.01f } ?: 1f

            fun xAt(i: Int): Float = if (points.size == 1) size.width / 2f else padX + (i.toFloat() / (points.size - 1)) * usableW
            fun yAt(v: Float): Float = padY + (1f - ((v - minVal) / span)) * usableH

            // Dashed printed reference upper line
            if (refMax != null && refMax in minVal..maxVal) {
                val ry = yAt(refMax)
                drawLine(
                    color = HealthOutline,
                    start = Offset(padX, ry),
                    end = Offset(size.width - padX, ry),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                )
            }

            if (points.size >= 2) {
                val linePath = Path()
                val fillPath = Path()
                points.forEachIndexed { idx, pt ->
                    val x = xAt(idx)
                    val y = yAt(pt.value)
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, size.height)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(xAt(points.lastIndex), size.height)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.25f), Color.Transparent),
                    ),
                )
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            // Data point circles
            points.forEachIndexed { idx, pt ->
                val cx = xAt(idx)
                val cy = yAt(pt.value)
                drawCircle(color = HealthBg, radius = 5.5.dp.toPx(), center = Offset(cx, cy))
                drawCircle(
                    color = if (pt.outsideRange) HealthAmber else lineColor,
                    radius = 3.8.dp.toPx(),
                    center = Offset(cx, cy),
                )
            }
        }

        // Value + Date labels aligned below sparkline points
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (points.size == 1) Arrangement.Center else Arrangement.SpaceBetween,
        ) {
            points.forEach { pt ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = pt.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (pt.outsideRange) HealthAmber else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = pt.dateShort,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun formatShortDate(dateIso: String): String {
    if (dateIso.length < 10) return dateIso
    val months = listOf("", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val m = dateIso.substring(5, 7).toIntOrNull() ?: return dateIso
    val d = dateIso.substring(8, 10).toIntOrNull() ?: return dateIso
    return "$d ${months.getOrElse(m) { "" }}"
}

private val IngestSteps = listOf(
    1 to "Seen",
    2 to "Same file",
    3 to "Same picture",
    4 to "Medical?",
    5 to "Read",
    6 to "Same report",
    7 to "Filed",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IngestStepperBottomSheet(
    progress: IngestProgress,
    reducedMotion: Boolean,
    onDismiss: () -> Unit,
) {
    val activeStep = remember(progress.stepLabel, progress.isRunning) {
        val m = Regex("""([1-7])/7""").find(progress.stepLabel)
        when {
            !progress.isRunning && progress.completedBanner != null -> 8
            m != null -> m.groupValues[1].toIntOrNull() ?: 1
            else -> 1
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pulseTransition = rememberInfiniteTransition(label = "stepPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (!reducedMotion && progress.isRunning) 1.22f else 1f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "pulseScale",
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = HealthSurface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("ingest_stepper_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (progress.isPausedForThermal) "Paused to cool down" else if (progress.isRunning) "Filing records on-device" else "Ingest complete",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (progress.isPausedForThermal) HealthAmber else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (progress.isRunning) "Item ${progress.currentIndex} of ${progress.totalCount} · ${progress.lastReaderUsed}" else progress.completedBanner.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!progress.isRunning) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close sheet")
                    }
                }
            }

            if (progress.isPausedForThermal) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = HealthAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, HealthAmber.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = HealthAmber, modifier = Modifier.size(18.dp))
                        Text(
                            text = progress.pauseReason ?: "Waiting for device temperature to drop",
                            style = MaterialTheme.typography.bodySmall,
                            color = HealthAmber,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // 7-step animated stepper
            IngestSteps.forEachIndexed { idx, (stepNum, title) ->
                val done = stepNum < activeStep
                val current = stepNum == activeStep && progress.isRunning
                val dotColor = when {
                    done -> HealthPrimary
                    current -> if (progress.isPausedForThermal) HealthAmber else HealthPrimary
                    else -> HealthOutline
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .scale(if (current) pulseScale else 1f)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        done -> HealthPrimary
                                        current -> dotColor.copy(alpha = 0.22f)
                                        else -> HealthSurfaceHigh
                                    }
                                )
                                .border(1.5.dp, dotColor, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (done) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    tint = HealthBg,
                                    modifier = Modifier.size(14.dp),
                                )
                            } else {
                                Text(
                                    text = "$stepNum",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (current) dotColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (idx < IngestSteps.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(14.dp)
                                    .background(if (done) HealthPrimary.copy(alpha = 0.65f) else HealthOutlineSubtle),
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = when {
                            done || current -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(bottom = if (idx < IngestSteps.lastIndex) 14.dp else 0.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    if (current) {
                        Text(
                            text = "ACTIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = dotColor,
                            modifier = Modifier.padding(bottom = if (idx < IngestSteps.lastIndex) 14.dp else 0.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Counts summary row: Filed / Duplicates / Not medical
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CountChip(label = "Filed", value = "${progress.indexedCount}", accent = HealthPrimary, modifier = Modifier.weight(1f))
                CountChip(label = "Duplicates", value = "${progress.skippedDuplicateCount}", accent = HealthAmber, modifier = Modifier.weight(1f))
                CountChip(label = "Not medical", value = "${progress.skippedNonMedicalCount}", accent = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CountChip(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = HealthSurfaceHigh,
        border = BorderStroke(1.dp, HealthOutlineSubtle),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
