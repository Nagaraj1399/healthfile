package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ai.DownloadStatus
import com.example.ai.ModelRuntimeState
import com.example.data.HealthSettings
import com.example.data.PersonEntity
import com.example.data.StorageStats
import com.example.device.DeviceTelemetry
import com.example.ui.theme.HealthAmber
import com.example.ui.theme.HealthBg
import com.example.ui.theme.HealthError
import com.example.ui.theme.HealthOutline
import com.example.ui.theme.HealthOutlineSubtle
import com.example.ui.theme.HealthPrimary
import com.example.ui.theme.HealthSurface
import com.example.ui.theme.HealthSurfaceHigh
import com.example.ui.theme.HealthWarnAmber
import java.util.Locale

private val RelationOptions = listOf("self", "mother", "father", "spouse", "child", "other")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
    persons: List<PersonEntity>,
    settings: HealthSettings,
    modelState: ModelRuntimeState,
    downloadStatus: DownloadStatus,
    telemetry: DeviceTelemetry,
    storageStats: StorageStats,
    demoDocumentCount: Int,
    onLoadDemoRecords: () -> Unit,
    onClearDemoData: () -> Unit,
    onOpenCredits: () -> Unit,
    onAddFamilyMember: (String, String, String) -> Unit,
    onDeleteFamilyMember: (PersonEntity) -> Unit,
    onSetLiteMode: (Boolean) -> Unit,
    onStartGemmaDownload: () -> Unit,
    onCancelGemmaDownload: () -> Unit,
    onDeleteGemmaModel: () -> Unit,
    onUnloadModelNow: () -> Unit,
    onSetScanCamera: (Boolean) -> Unit,
    onSetScanWhatsApp: (Boolean) -> Unit,
    onSetScanDownloads: (Boolean) -> Unit,
    onScanNow: () -> Unit,
    onSetScanWhileCharging: (Boolean) -> Unit,
    onClearSkippedLogs: () -> Unit,
    onClearAllRecords: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var memberName by remember { mutableStateOf("") }
    var memberRelation by remember { mutableStateOf("mother") }
    var memberAliases by remember { mutableStateOf("") }
    var relationExpanded by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }

    val requiredMediaPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var pendingScanAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            pendingScanAction?.invoke()
        } else {
            Toast.makeText(context, "Gallery permission required for optional folder scan", Toast.LENGTH_SHORT).show()
        }
        pendingScanAction = null
    }

    fun runWithMediaPermission(action: () -> Unit) {
        val granted = ContextCompat.checkSelfPermission(context, requiredMediaPermission) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            action()
        } else {
            pendingScanAction = action
            mediaPermissionLauncher.launch(requiredMediaPermission)
        }
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            containerColor = HealthSurface,
            title = { Text("Clear all local records?") },
            text = { Text("Removes all indexed documents, extracted values, and dedupe logs from HealthFile. Original gallery photos are untouched.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearAll = false
                        onClearAllRecords()
                    },
                ) { Text("Clear all", color = HealthError) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") }
            },
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HealthBg),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column {
                    Text(
                        text = "Setup",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Family profiles, on-device model, demo mode & credits",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 0. Demo Mode (clearly labelled fake sample data for jury demos)
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = HealthAmber.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, HealthAmber.copy(alpha = 0.4f)),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = HealthAmber,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Demo mode (jury preview)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = HealthAmber,
                                )
                                Text(
                                    text = "Inserts clearly tagged fake records (Me, Lakshmi R, Ravi K) into Room so Vault sparklines and voice Ask work immediately.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onLoadDemoRecords,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("load_demo_records_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HealthAmber,
                                contentColor = MaterialTheme.colorScheme.onTertiary,
                            ),
                        ) {
                            Text("Load demo family records", style = MaterialTheme.typography.labelLarge)
                        }
                        if (demoDocumentCount > 0) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onClearDemoData,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("clear_demo_data_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, HealthAmber.copy(alpha = 0.5f)),
                            ) {
                                Text("Clear demo data ($demoDocumentCount)", color = HealthAmber)
                            }
                        }
                    }
                }
            }

            // 1. Family Members
            item {
                SectionCard(
                    icon = Icons.Outlined.GroupAdd,
                    title = "Family members",
                    subtitle = "Match names as printed on lab reports & prescriptions",
                ) {
                    OutlinedTextField(
                        value = memberName,
                        onValueChange = { memberName = it },
                        label = { Text("Name as printed") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("family_name_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HealthPrimary,
                            unfocusedBorderColor = HealthOutline,
                        ),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExposedDropdownMenuBox(
                            expanded = relationExpanded,
                            onExpandedChange = { relationExpanded = it },
                            modifier = Modifier.weight(1f),
                        ) {
                            OutlinedTextField(
                                value = memberRelation.replaceFirstChar { it.uppercase() },
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Relation") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = relationExpanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = HealthPrimary,
                                    unfocusedBorderColor = HealthOutline,
                                ),
                            )
                            ExposedDropdownMenu(
                                expanded = relationExpanded,
                                onDismissRequest = { relationExpanded = false },
                                containerColor = HealthSurfaceHigh,
                            ) {
                                RelationOptions.forEach { rel ->
                                    DropdownMenuItem(
                                        text = { Text(rel.replaceFirstChar { it.uppercase() }) },
                                        onClick = {
                                            memberRelation = rel
                                            relationExpanded = false
                                        },
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = memberAliases,
                            onValueChange = { memberAliases = it },
                            label = { Text("Aliases (e.g. Amma)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = HealthPrimary,
                                unfocusedBorderColor = HealthOutline,
                            ),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (memberName.isNotBlank()) {
                                onAddFamilyMember(memberName, memberRelation, memberAliases)
                                memberName = ""
                                memberAliases = ""
                            }
                        },
                        enabled = memberName.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_family_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HealthPrimary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text("Add family member")
                    }

                    if (persons.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = HealthOutlineSubtle)
                        persons.forEachIndexed { idx, p ->
                            if (idx > 0) HorizontalDivider(color = HealthOutlineSubtle)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(p.name, style = MaterialTheme.typography.titleSmall)
                                    val aliasInfo = if (p.aliases.isNotBlank()) " · aliases: ${p.aliases}" else ""
                                    Text(
                                        text = "${p.relation.replaceFirstChar { it.uppercase() }}$aliasInfo",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { onDeleteFamilyMember(p) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Remove ${p.name}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Gemma 4 E2B Model + Lite Mode
            item {
                SectionCard(
                    icon = Icons.Outlined.Memory,
                    title = "On-device AI reader",
                    subtitle = "Gemma 4 E2B (LiteRT-LM) with automatic Lite regex fallback",
                ) {
                    val ramText = "${"%.1f".format(Locale.US, telemetry.totalRamGb)} GB total RAM"
                    val ramWarning = !telemetry.hasEnoughRamForGemma
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = when {
                                modelState.isLoaded -> "Status: Loaded (${modelState.activeBackendLabel})"
                                modelState.modelFileExists -> "Status: Downloaded (${"%.2f".format(Locale.US, modelState.modelSizeBytes / (1024f * 1024f * 1024f))} GB)"
                                downloadStatus.isActive -> "Status: ${downloadStatus.statusText}"
                                else -> "Status: Not downloaded (using Lite)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (modelState.modelFileExists) HealthPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = ramText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ramWarning) HealthWarnAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (ramWarning) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "This device has under 6 GB RAM. HealthFile automatically uses the fast Lite regex reader.",
                            style = MaterialTheme.typography.bodySmall,
                            color = HealthWarnAmber,
                        )
                    }

                    if (downloadStatus.isActive) {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { downloadStatus.progressPercent / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            color = HealthPrimary,
                            trackColor = HealthOutlineSubtle,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(downloadStatus.statusText, style = MaterialTheme.typography.labelSmall, color = HealthPrimary)
                            TextButton(onClick = onCancelGemmaDownload) {
                                Text("Cancel", color = HealthError)
                            }
                        }
                    } else if (!modelState.modelFileExists) {
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = onStartGemmaDownload,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("download_gemma_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HealthPrimary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Download Gemma 4 E2B (2.6 GB, Wi-Fi)", style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Saves directly to getExternalFilesDir(\"models\") over Wi-Fi only.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (modelState.isLoaded) {
                                OutlinedButton(
                                    onClick = onUnloadModelNow,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Text("Unload from RAM")
                                }
                            }
                            OutlinedButton(
                                onClick = onDeleteGemmaModel,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, HealthError.copy(alpha = 0.4f)),
                            ) {
                                Text("Delete model", color = HealthError)
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = HealthOutlineSubtle)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Lite mode (regex only)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Skip Gemma 4 E2B and read via on-device OCR + rules",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.liteMode,
                            onCheckedChange = onSetLiteMode,
                            modifier = Modifier.testTag("lite_mode_switch"),
                            colors = SwitchDefaults.colors(checkedTrackColor = HealthPrimary),
                        )
                    }
                }
            }

            // 3. Optional Folder Scan
            item {
                SectionCard(
                    icon = Icons.Outlined.FolderOpen,
                    title = "Optional folder scan",
                    subtitle = "Scan device folders via MediaStore + WorkManager",
                ) {
                    FolderCheckRow("Camera (DCIM/Camera)", settings.scanCameraFolder, onSetScanCamera)
                    FolderCheckRow("WhatsApp Images", settings.scanWhatsAppFolder, onSetScanWhatsApp)
                    FolderCheckRow("Downloads", settings.scanDownloadsFolder, onSetScanDownloads)

                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { runWithMediaPermission { onScanNow() } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("scan_now_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HealthSurfaceHigh,
                            contentColor = HealthPrimary,
                        ),
                        border = BorderStroke(1.dp, HealthPrimary.copy(alpha = 0.45f)),
                    ) {
                        Text("Scan now")
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Scan while charging", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Runs periodically only while charging & idle",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.scanWhileCharging,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    runWithMediaPermission { onSetScanWhileCharging(true) }
                                } else {
                                    onSetScanWhileCharging(false)
                                }
                            },
                            modifier = Modifier.testTag("scan_charging_switch"),
                            colors = SwitchDefaults.colors(checkedTrackColor = HealthPrimary),
                        )
                    }

                    if (settings.lastFolderScanSummary.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Last scan: ${settings.lastFolderScanSummary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 4. Device Care & Privacy
            item {
                SectionCard(
                    icon = Icons.Outlined.Thermostat,
                    title = "Device care",
                    subtitle = "Pauses ingest automatically when thermal status is high",
                ) {
                    CareStatRow("Thermal status", telemetry.thermalStatusLabel)
                    CareStatRow(
                        "Thermal headroom (10s)",
                        telemetry.thermalHeadroom?.let { "%.2f".format(Locale.US, it) } ?: "Not reported",
                    )
                    CareStatRow(
                        "Battery temp",
                        if (telemetry.batteryTempC > 0f) "${"%.1f".format(Locale.US, telemetry.batteryTempC)}°C" else "--",
                    )
                    CareStatRow(
                        "RAM free / total",
                        "${"%.1f".format(Locale.US, telemetry.freeRamGb)} / ${"%.1f".format(Locale.US, telemetry.totalRamGb)} GB",
                    )
                    CareStatRow("Models in memory", if (modelState.isLoaded) "1 (auto-unloads on trim)" else "0")
                }
            }

            item {
                SectionCard(
                    icon = Icons.Outlined.Shield,
                    title = "Privacy & local storage",
                    subtitle = "Zero uploads. Original gallery photos are referenced by URI.",
                ) {
                    CareStatRow("Indexed documents", "${storageStats.indexedDocuments}")
                    CareStatRow("Skipped duplicates", "${storageStats.skippedDuplicates}")
                    CareStatRow("Skipped non-medical", "${storageStats.skippedNonMedical}")
                    CareStatRow("Total URIs logged", "${storageStats.totalSourceFiles}")
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onClearSkippedLogs,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Clear skip log", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { confirmClearAll = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HealthError.copy(alpha = 0.4f)),
                        ) {
                            Text("Clear vault", color = HealthError, maxLines = 1)
                        }
                    }
                }
            }

            // 5. Open-source credits entry
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenCredits() }
                        .testTag("open_credits_row"),
                    shape = RoundedCornerShape(18.dp),
                    color = HealthSurface,
                    border = BorderStroke(1.dp, HealthOutlineSubtle),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = null,
                            tint = HealthPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Open-source credits", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Gemma 4, LiteRT-LM, ML Kit, Compose, Room & fonts",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = "Open credits",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = HealthSurface,
        border = BorderStroke(1.dp, HealthOutlineSubtle),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = HealthPrimary,
                    modifier = Modifier.size(20.dp),
                )
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun FolderCheckRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onToggle,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun CareStatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
