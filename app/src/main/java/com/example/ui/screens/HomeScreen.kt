package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.R
import com.example.data.DocumentType
import com.example.data.DocumentWithDetails
import com.example.data.PersonEntity
import com.example.device.DeviceTelemetry
import com.example.ingest.IngestProgress
import com.example.ui.components.OfflineShieldBadge
import com.example.ui.components.StatusTelemetryStrip
import com.example.ui.components.documentTypeVisuals
import com.example.ui.theme.HealthBg
import com.example.ui.theme.HealthError
import com.example.ui.theme.HealthOutline
import com.example.ui.theme.HealthOutlineSubtle
import com.example.ui.theme.HealthPrimary
import com.example.ui.theme.HealthSurface
import com.example.ui.theme.HealthSurfaceHigh
import com.example.ui.theme.HealthWarnAmber
import java.io.File
import java.util.Locale

@Composable
fun HomeScreen(
    documents: List<DocumentWithDetails>,
    persons: List<PersonEntity>,
    selectedPersonFilterId: Long?,
    onSelectPersonFilter: (Long?) -> Unit,
    readerLabel: String,
    modelMs: Long,
    docsPerMin: Float,
    telemetry: DeviceTelemetry,
    ingestProgress: IngestProgress,
    onIngestUris: (List<Uri>, String) -> Unit,
    onDismissBanner: () -> Unit,
    onOpenDocument: (Long) -> Unit,
    onNavigateAsk: () -> Unit,
    onNavigateSetup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 25),
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
            onIngestUris(uris, "photo_picker")
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            onIngestUris(listOf(uri), "camera_scan")
        }
    }

    fun launchCameraScan() {
        runCatching {
            val scansDir = File(context.filesDir, "scans").apply { if (!exists()) mkdirs() }
            val file = File(scansDir, "scan_${System.currentTimeMillis()}.jpg")
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }.onFailure {
            Toast.makeText(context, "Could not launch camera", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchCameraScan()
        } else {
            Toast.makeText(context, "Camera permission is needed to scan records", Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HealthBg),
    ) {
        // Subtle generated dark header wave texture fading smoothly into #0F1A17
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_home_banner_1797322803063),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.55f),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, HealthBg),
                            startY = 80f,
                        )
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Branded Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "HealthFile",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "Private family health vault",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OfflineShieldBadge()
                    }
                }

                // Live Telemetry Status Strip
                item {
                    StatusTelemetryStrip(
                        readerLabel = readerLabel,
                        modelMs = modelMs,
                        docsPerMin = docsPerMin,
                        telemetry = telemetry,
                    )
                }

                // Primary Actions: Pick photos / Scan
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("pick_photos_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HealthPrimary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Pick photos",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val hasCam = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasCam) launchCameraScan() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("scan_camera_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.2.dp, HealthPrimary.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = HealthSurface.copy(alpha = 0.7f),
                                contentColor = HealthPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DocumentScanner,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Scan",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        }
                    }
                }

                // Live Progress Line / Thermal Pause / Completion Banner
                item {
                    AnimatedVisibility(
                        visible = ingestProgress.isRunning || ingestProgress.isPausedForThermal || ingestProgress.completedBanner != null,
                    ) {
                        IngestProgressCard(
                            progress = ingestProgress,
                            onDismiss = onDismissBanner,
                        )
                    }
                }

                // Family filter chips
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("family_filter_chips"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = selectedPersonFilterId == null,
                            onClick = { onSelectPersonFilter(null) },
                            label = { Text("All (${documents.size})", style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HealthPrimary.copy(alpha = 0.18f),
                                selectedLabelColor = HealthPrimary,
                                containerColor = HealthSurface,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selectedPersonFilterId == null,
                                borderColor = HealthOutlineSubtle,
                                selectedBorderColor = HealthPrimary.copy(alpha = 0.55f),
                            ),
                        )
                        persons.forEach { person ->
                            val selected = selectedPersonFilterId == person.id
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectPersonFilter(if (selected) null else person.id) },
                                label = {
                                    Text(
                                        text = person.name,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = HealthPrimary.copy(alpha = 0.18f),
                                    selectedLabelColor = HealthPrimary,
                                    containerColor = HealthSurface,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = HealthOutlineSubtle,
                                    selectedBorderColor = HealthPrimary.copy(alpha = 0.55f),
                                ),
                            )
                        }
                    }
                }

                // Timeline or Empty State
                if (documents.isEmpty()) {
                    item {
                        EmptyVaultCard(
                            hasFamilyMembers = persons.isNotEmpty(),
                            onPickPhotos = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onSetupFamily = onNavigateSetup,
                        )
                    }
                } else {
                    items(items = documents, key = { it.document.id }) { doc ->
                        TimelineDocumentCard(
                            item = doc,
                            onClick = { onOpenDocument(doc.document.id) },
                        )
                    }
                }
            }
        }

        // FAB "Ask"
        ExtendedFloatingActionButton(
            onClick = onNavigateAsk,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 18.dp)
                .testTag("ask_fab"),
            containerColor = HealthPrimary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = "Ask by voice",
                )
            },
            text = {
                Text(
                    text = "Ask",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            },
        )
    }
}

@Composable
private fun IngestProgressCard(
    progress: IngestProgress,
    onDismiss: () -> Unit,
) {
    val isHot = progress.isPausedForThermal
    val accent = if (isHot) HealthWarnAmber else HealthPrimary
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ingest_progress_card"),
        shape = RoundedCornerShape(14.dp),
        color = if (isHot) HealthWarnAmber.copy(alpha = 0.1f) else HealthSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (isHot) Icons.Outlined.WarningAmber else Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (isHot) (progress.pauseReason ?: "Paused to cool down") else progress.stepLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!progress.isRunning) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Dismiss progress",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                } else {
                    Text(
                        text = "${progress.currentIndex}/${progress.totalCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                    )
                }
            }
            if (progress.isRunning && progress.totalCount > 0) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (progress.currentIndex.toFloat() / progress.totalCount.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(99.dp)),
                    color = accent,
                    trackColor = HealthOutlineSubtle,
                )
            }
        }
    }
}

@Composable
private fun TimelineDocumentCard(
    item: DocumentWithDetails,
    onClick: () -> Unit,
) {
    val doc = item.document
    val docType = DocumentType.fromRaw(doc.type)
    val (icon, tint) = documentTypeVisuals(doc.type)
    val personName = item.person?.name ?: doc.patientNamePrinted.ifBlank { "Unassigned" }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("timeline_document_card_${doc.id}"),
        shape = RoundedCornerShape(18.dp),
        color = HealthSurface,
        border = BorderStroke(1.dp, HealthOutlineSubtle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // Left: Type Icon or subtle thumbnail
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tint.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center,
            ) {
                if (item.sourceFile?.mimeType?.startsWith("image/") == true) {
                    AsyncImage(
                        model = Uri.parse(item.sourceFile.uri),
                        contentDescription = docType.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(HealthBg.copy(alpha = 0.85f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = docType.label,
                        tint = tint,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = doc.facility.ifBlank { docType.label },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = doc.dateIso.ifBlank { "Undated" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = tint.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = docType.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = HealthSurfaceHigh,
                    ) {
                        Text(
                            text = personName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (doc.isHandwritten) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = HealthWarnAmber.copy(alpha = 0.16f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Draw,
                                    contentDescription = "Handwritten",
                                    tint = HealthWarnAmber,
                                    modifier = Modifier.size(10.dp),
                                )
                                Text(
                                    text = "Handwritten",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HealthWarnAmber,
                                )
                            }
                        }
                    }
                }

                // Top extracted values (e.g., "HbA1c 7.1 %", "BP 118/76", "₹1,240")
                Spacer(Modifier.height(8.dp))
                val valueBadges = buildList {
                    item.measurements.take(3).forEach { m ->
                        val unit = if (m.unit.isNotBlank()) " ${m.unit}" else ""
                        add(Triple("${m.canonicalName} ${m.valueDisplay}$unit", m.flag, false))
                    }
                    if (isEmpty() && item.medicines.isNotEmpty()) {
                        val extra = if (item.medicines.size > 1) " +${item.medicines.size - 1}" else ""
                        add(Triple("${item.medicines.first().name}$extra", "", false))
                    }
                    item.bills.firstOrNull()?.let { b ->
                        val formatted = if (b.totalAmount % 1.0 == 0.0) {
                            "₹%,d".format(Locale.US, b.totalAmount.toLong())
                        } else {
                            "₹%,.2f".format(Locale.US, b.totalAmount)
                        }
                        add(Triple(formatted, "", true))
                    }
                }

                if (valueBadges.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        valueBadges.forEach { (label, flag, isBill) ->
                            val badgeColor = when {
                                flag == "HIGH" || flag == "LOW" -> HealthError
                                isBill -> HealthPrimary
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = HealthSurfaceHigh,
                                border = BorderStroke(
                                    1.dp,
                                    if (flag == "HIGH" || flag == "LOW") HealthError.copy(alpha = 0.4f) else HealthOutlineSubtle,
                                ),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = badgeColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = doc.summaryLine.ifBlank { "Tap to inspect details & OCR text" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyVaultCard(
    hasFamilyMembers: Boolean,
    onPickPhotos: () -> Unit,
    onSetupFamily: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        shape = RoundedCornerShape(22.dp),
        color = HealthSurface,
        border = BorderStroke(1.dp, HealthOutline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_vault_empty_1797322802766),
                contentDescription = "Private family health vault illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(16.dp)),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Your family vault is ready",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Pick lab reports, prescriptions, or bills from your phone, scan with the camera, or share PDFs directly into HealthFile. Every photo stays on-device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onPickPhotos,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HealthPrimary.copy(alpha = 0.5f)),
                ) {
                    Text("Add first photo", color = HealthPrimary)
                }
                if (!hasFamilyMembers) {
                    OutlinedButton(
                        onClick = onSetupFamily,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HealthOutline),
                    ) {
                        Text("Add family", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
