package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.DemoDataSeeder
import com.example.data.DocumentType
import com.example.data.DocumentWithDetails
import com.example.data.MeasurementEntity
import com.example.data.PersonEntity
import com.example.device.DeviceTelemetry
import com.example.ingest.IngestProgress
import com.example.ui.components.DemoDataTag
import com.example.ui.components.HealthFileLogoMark
import com.example.ui.components.IngestStepperBottomSheet
import com.example.ui.components.OfflineShieldBadge
import com.example.ui.components.PersonAvatarCircle
import com.example.ui.components.PersonTrendsCard
import com.example.ui.components.StatusTelemetryStrip
import com.example.ui.components.documentTypeVisuals
import com.example.ui.components.personRingColor
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.HealthAmber
import com.example.ui.theme.HealthBg
import com.example.ui.theme.HealthError
import com.example.ui.theme.HealthHeroEnd
import com.example.ui.theme.HealthHeroMid
import com.example.ui.theme.HealthHeroStart
import com.example.ui.theme.HealthOutline
import com.example.ui.theme.HealthOutlineSubtle
import com.example.ui.theme.HealthPrimary
import com.example.ui.theme.HealthSurface
import com.example.ui.theme.HealthSurfaceHigh
import java.io.File
import java.util.Locale

@Composable
fun HomeScreen(
    documents: List<DocumentWithDetails>,
    allDocumentCount: Int,
    persons: List<PersonEntity>,
    selectedPersonFilterId: Long?,
    selectedPersonMeasurements: List<MeasurementEntity>,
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
    val reducedMotion = rememberReducedMotion()
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showStepperSheet by remember { mutableStateOf(false) }

    LaunchedEffect(ingestProgress.isRunning) {
        if (ingestProgress.isRunning) {
            showStepperSheet = true
        }
    }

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
            showStepperSheet = true
            onIngestUris(uris, "photo_picker")
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            showStepperSheet = true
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
        if (granted) launchCameraScan()
        else Toast.makeText(context, "Camera permission is needed to scan records", Toast.LENGTH_SHORT).show()
    }

    val selectedPerson = remember(persons, selectedPersonFilterId) {
        persons.firstOrNull { it.id == selectedPersonFilterId }
    }

    if (showStepperSheet && (ingestProgress.isRunning || ingestProgress.completedBanner != null)) {
        IngestStepperBottomSheet(
            progress = ingestProgress,
            reducedMotion = reducedMotion,
            onDismiss = {
                showStepperSheet = false
                if (!ingestProgress.isRunning) onDismissBanner()
            },
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HealthBg),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. Hero Header Card (mint-to-teal gradient + logo + greeting + shield badge)
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hero_header_card"),
                        shape = RoundedCornerShape(24.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, HealthPrimary.copy(alpha = 0.28f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(HealthHeroStart, HealthHeroMid, HealthHeroEnd),
                                    )
                                ),
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_home_banner_1797322803063),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .matchParentSize()
                                    .alpha(0.32f),
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(HealthBg.copy(alpha = 0.55f))
                                                .border(1.dp, HealthPrimary.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            HealthFileLogoMark(size = 30.dp)
                                        }
                                        Text(
                                            text = "HealthFile",
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                    }
                                    OfflineShieldBadge()
                                }

                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = "Your family's health,\non this phone",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Spacer(Modifier.height(14.dp))

                                // Action Row inside Hero for clean hierarchy
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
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
                                            .height(48.dp)
                                            .testTag("pick_photos_button"),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = HealthPrimary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                    ) {
                                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(7.dp))
                                        Text("Pick photos", style = MaterialTheme.typography.labelLarge, maxLines = 1)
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
                                            .height(48.dp)
                                            .testTag("scan_camera_button"),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.2.dp, HealthPrimary.copy(alpha = 0.55f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = HealthBg.copy(alpha = 0.45f),
                                            contentColor = HealthPrimary,
                                        ),
                                    ) {
                                        Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(7.dp))
                                        Text("Scan", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Glass Telemetry Status Strip
                item {
                    StatusTelemetryStrip(
                        readerLabel = readerLabel,
                        modelMs = modelMs,
                        docsPerMin = docsPerMin,
                        telemetry = telemetry,
                    )
                }

                // Compact live progress strip (tapping opens full 7-step bottom sheet)
                item {
                    AnimatedVisibility(
                        visible = ingestProgress.isRunning || ingestProgress.isPausedForThermal || ingestProgress.completedBanner != null,
                    ) {
                        IngestProgressStrip(
                            progress = ingestProgress,
                            onTapOpenSheet = { showStepperSheet = true },
                            onDismiss = onDismissBanner,
                        )
                    }
                }

                // 3. Family Member Circular Avatars Row
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 2.dp)
                            .testTag("family_avatar_row"),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        // "All" avatar button
                        val allSelected = selectedPersonFilterId == null
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .widthIn(min = 56.dp)
                                .clickable { onSelectPersonFilter(null) },
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (allSelected) HealthPrimary.copy(alpha = 0.2f) else HealthSurface)
                                    .border(
                                        width = if (allSelected) 2.5.dp else 1.5.dp,
                                        color = if (allSelected) HealthPrimary else HealthOutline,
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Groups,
                                    contentDescription = "All family",
                                    tint = if (allSelected) HealthPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = "All ($allDocumentCount)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (allSelected) HealthPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }

                        persons.forEach { person ->
                            val selected = selectedPersonFilterId == person.id
                            val ring = personRingColor(person.id)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .widthIn(min = 56.dp)
                                    .testTag("avatar_filter_${person.id}")
                                    .clickable { onSelectPersonFilter(if (selected) null else person.id) },
                            ) {
                                PersonAvatarCircle(
                                    name = person.name,
                                    ringColor = ring,
                                    size = 48.dp,
                                    selected = selected,
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    text = person.name.split(" ").first(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) ring else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // 4. Person Trends Sparklines Card (visible when tapping a person avatar)
                item {
                    AnimatedVisibility(
                        visible = selectedPerson != null,
                        enter = if (reducedMotion) fadeIn() else fadeIn() + expandVertically(),
                        exit = if (reducedMotion) fadeOut() else fadeOut() + shrinkVertically(),
                    ) {
                        selectedPerson?.let { person ->
                            PersonTrendsCard(
                                person = person,
                                measurements = selectedPersonMeasurements,
                            )
                        }
                    }
                }

                // 5. Timeline Cards or Empty State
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
                    item {
                        Text(
                            text = if (selectedPerson != null) "${selectedPerson.name}'s timeline" else "Recent records",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    items(items = documents, key = { it.document.id }) { doc ->
                        TimelineDocumentCard(
                            item = doc,
                            onClick = { onOpenDocument(doc.document.id) },
                            modifier = if (reducedMotion) Modifier else Modifier.animateItem(),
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
            icon = { Icon(Icons.Outlined.Mic, contentDescription = "Ask by voice") },
            text = { Text("Ask", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) },
        )
    }
}

@Composable
private fun IngestProgressStrip(
    progress: IngestProgress,
    onTapOpenSheet: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isHot = progress.isPausedForThermal
    val accent = if (isHot) HealthAmber else HealthPrimary
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onTapOpenSheet() }
            .testTag("ingest_progress_card"),
        shape = RoundedCornerShape(14.dp),
        color = if (isHot) HealthAmber.copy(alpha = 0.1f) else HealthSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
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
                        maxLines = 1,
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
                        text = "Details",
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
    modifier: Modifier = Modifier,
) {
    val doc = item.document
    val docType = DocumentType.fromRaw(doc.type)
    val (icon, tint) = documentTypeVisuals(doc.type)
    val personName = item.person?.name ?: doc.patientNamePrinted.ifBlank { "Unassigned" }
    val ringColor = personRingColor(item.person?.id ?: 0L)
    val isDemo = doc.tags.contains(DemoDataSeeder.DEMO_TAG)
    val hasOutsideRange = item.measurements.any { it.flag == "HIGH" || it.flag == "LOW" }
    val isImage = item.sourceFile?.mimeType?.startsWith("image/") == true &&
        !(item.sourceFile.uri.startsWith("demo://"))

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("timeline_document_card_${doc.id}"),
        shape = RoundedCornerShape(18.dp),
        color = HealthSurface,
        border = BorderStroke(1.dp, if (isDemo) HealthAmber.copy(alpha = 0.28f) else HealthOutlineSubtle),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Top row: coloured type chip + DEMO badge + date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = tint.copy(alpha = 0.16f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
                            Text(
                                text = docType.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = tint,
                            )
                        }
                    }
                    if (isDemo) {
                        DemoDataTag()
                    }
                    if (doc.isHandwritten) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = HealthAmber.copy(alpha = 0.16f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(Icons.Outlined.Draw, contentDescription = null, tint = HealthAmber, modifier = Modifier.size(10.dp))
                                Text("Handwritten", style = MaterialTheme.typography.labelSmall, color = HealthAmber)
                            }
                        }
                    }
                }
                Text(
                    text = doc.dateIso.ifBlank { "Undated" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(10.dp))

            // Middle row: thumbnail or person avatar + facility + person name
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isImage) {
                    AsyncImage(
                        model = Uri.parse(item.sourceFile!!.uri),
                        contentDescription = docType.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                } else {
                    PersonAvatarCircle(name = personName, ringColor = ringColor, size = 38.dp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = doc.facility.ifBlank { docType.label },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(personName)
                            if (doc.doctor.isNotBlank()) append(" · ${doc.doctor}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Bottom value pills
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
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    valueBadges.forEach { (label, flag, isBill) ->
                        val isOutside = flag == "HIGH" || flag == "LOW"
                        val accent = when {
                            flag == "HIGH" -> HealthError
                            flag == "LOW" -> HealthAmber
                            isBill -> HealthAmber
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = HealthSurfaceHigh,
                            border = BorderStroke(
                                1.dp,
                                if (isOutside) accent.copy(alpha = 0.45f) else HealthOutlineSubtle,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                if (isOutside) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(accent),
                                    )
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accent,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            if (hasOutsideRange) {
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(HealthAmber),
                    )
                    Text(
                        text = "outside printed range",
                        style = MaterialTheme.typography.labelSmall,
                        color = HealthAmber,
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
                text = "Pick photos, scan with the camera, share PDFs, or load demo family records in Setup to explore the timeline and voice Ask.",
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
                        border = BorderStroke(1.dp, HealthAmber.copy(alpha = 0.5f)),
                    ) {
                        Text("Setup / Demo", color = HealthAmber)
                    }
                }
            }
        }
    }
}
