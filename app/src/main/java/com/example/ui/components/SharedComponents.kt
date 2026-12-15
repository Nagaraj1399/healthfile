package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DocumentType
import com.example.data.SourceCardInfo
import com.example.device.DeviceTelemetry
import com.example.ui.theme.HealthBillTint
import com.example.ui.theme.HealthDischargeTint
import com.example.ui.theme.HealthError
import com.example.ui.theme.HealthLabTint
import com.example.ui.theme.HealthOutlineSubtle
import com.example.ui.theme.HealthPrimary
import com.example.ui.theme.HealthRxTint
import com.example.ui.theme.HealthSurface
import com.example.ui.theme.HealthSurfaceHigh
import com.example.ui.theme.HealthWarnAmber
import java.util.Locale

fun documentTypeVisuals(rawType: String): Pair<ImageVector, Color> {
    return when (DocumentType.fromRaw(rawType)) {
        DocumentType.LAB_REPORT -> Icons.Outlined.Science to HealthLabTint
        DocumentType.PRESCRIPTION -> Icons.Outlined.Medication to HealthRxTint
        DocumentType.BILL -> Icons.Outlined.ReceiptLong to HealthBillTint
        DocumentType.DISCHARGE -> Icons.Outlined.LocalHospital to HealthDischargeTint
        DocumentType.OTHER -> Icons.Outlined.Description to HealthPrimary
    }
}

fun openOriginalDocument(context: Context, uriString: String, mimeType: String) {
    if (uriString.isBlank()) {
        Toast.makeText(context, "Original file link unavailable", Toast.LENGTH_SHORT).show()
        return
    }
    val uri = Uri.parse(uriString)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType.ifBlank { "image/*" })
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Open original"))
    }.onFailure {
        Toast.makeText(context, "No viewer app available or access revoked", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun StatusTelemetryStrip(
    readerLabel: String,
    modelMs: Long,
    docsPerMin: Float,
    telemetry: DeviceTelemetry,
    modifier: Modifier = Modifier,
) {
    val thermalColor = when {
        telemetry.shouldPauseIngest -> HealthError
        telemetry.thermalStatusCode >= 2 || telemetry.batteryTempC >= 39f -> HealthWarnAmber
        else -> HealthPrimary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("status_telemetry_strip"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TelemetryPill(
            icon = Icons.Outlined.Memory,
            text = readerLabel,
            accent = if (readerLabel.startsWith("Gemma")) HealthPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TelemetryPill(
            icon = Icons.Outlined.Speed,
            text = if (modelMs > 0L) "$modelMs ms" else "0 ms",
        )
        TelemetryPill(
            icon = null,
            text = "${"%.1f".format(Locale.US, docsPerMin)} docs/m",
        )
        TelemetryPill(
            icon = Icons.Outlined.Thermostat,
            text = if (telemetry.shouldPauseIngest) "${telemetry.thermalStatusLabel} · paused" else telemetry.thermalStatusLabel,
            accent = thermalColor,
        )
        TelemetryPill(
            icon = null,
            text = if (telemetry.batteryTempC > 0f) "${"%.1f".format(Locale.US, telemetry.batteryTempC)}°C" else "--°C",
            accent = if (telemetry.batteryTempC >= 42f) HealthError else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TelemetryPill(
            icon = null,
            text = "${"%.1f".format(Locale.US, telemetry.freeRamGb)} GB free",
        )
        TelemetryPill(
            icon = Icons.Outlined.WifiOff,
            text = "offline",
            accent = HealthPrimary,
            highlighted = true,
        )
    }
}

@Composable
private fun TelemetryPill(
    icon: ImageVector?,
    text: String,
    accent: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    highlighted: Boolean = false,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (highlighted) HealthPrimary.copy(alpha = 0.14f) else HealthSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) HealthPrimary.copy(alpha = 0.45f) else HealthOutlineSubtle,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun OfflineShieldBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = HealthPrimary.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, HealthPrimary.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Shield,
                contentDescription = "On-device only",
                tint = HealthPrimary,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = "ON-DEVICE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = HealthPrimary,
            )
        }
    }
}

@Composable
fun SourceReferenceCard(
    source: SourceCardInfo,
    onOpenDetail: (Long) -> Unit,
    onOpenOriginal: (SourceCardInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    val (icon, tint) = documentTypeVisuals(source.type)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onOpenDetail(source.documentId) },
        shape = RoundedCornerShape(14.dp),
        color = HealthSurfaceHigh,
        border = BorderStroke(1.dp, HealthOutlineSubtle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = source.type,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = source.facility,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${DocumentType.fromRaw(source.type).label} · ${source.personName} · ${source.dateIso}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(
                onClick = { onOpenOriginal(source) },
                modifier = Modifier.testTag("source_open_original_button"),
            ) {
                Text(
                    text = "Open original",
                    style = MaterialTheme.typography.labelMedium,
                    color = HealthPrimary,
                )
                Spacer(Modifier.width(3.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = "Open original file",
                    tint = HealthPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
