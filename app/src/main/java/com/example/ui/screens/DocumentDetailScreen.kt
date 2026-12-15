package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.DemoDataSeeder
import com.example.data.DocumentType
import com.example.data.DocumentWithDetails
import com.example.data.PersonEntity
import com.example.ui.components.DemoDataTag
import com.example.ui.components.documentTypeVisuals
import com.example.ui.components.openOriginalDocument
import com.example.ui.theme.HealthAmber
import com.example.ui.theme.HealthBg
import com.example.ui.theme.HealthBillTint
import com.example.ui.theme.HealthError
import com.example.ui.theme.HealthOutline
import com.example.ui.theme.HealthOutlineSubtle
import com.example.ui.theme.HealthPrimary
import com.example.ui.theme.HealthRxTint
import com.example.ui.theme.HealthSurface
import com.example.ui.theme.HealthSurfaceHigh
import com.example.ui.theme.HealthWarnAmber
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentDetailScreen(
    item: DocumentWithDetails?,
    persons: List<PersonEntity>,
    onBack: () -> Unit,
    onReassignPerson: (Long, Long?) -> Unit,
    onDeleteDocument: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var dropdownExpanded by remember { mutableStateOf(false) }
    var showOcrText by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (item == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(HealthBg),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Record not found", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onBack) { Text("Back to vault") }
            }
        }
        return
    }

    val doc = item.document
    val docType = DocumentType.fromRaw(doc.type)
    val (typeIcon, typeTint) = documentTypeVisuals(doc.type)
    val selectedPersonLabel = item.person?.name ?: "Unassigned"
    val ocrConfidencePct = ((item.sourceFile?.ocrConfidence ?: 0f) * 100).toInt()

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = HealthSurface,
            title = { Text("Delete this record?") },
            text = {
                Text(
                    "Removes this entry from HealthFile's local database. Your original gallery photo is never deleted.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDeleteDocument(doc.id)
                        onBack()
                    },
                ) { Text("Delete", color = HealthError) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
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
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(
                    text = docType.label,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.testTag("detail_delete_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete record",
                        tint = HealthError,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header card + Thumbnail
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = HealthSurface,
                        border = BorderStroke(1.dp, HealthOutlineSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(typeTint.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(typeIcon, contentDescription = null, tint = typeTint)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = doc.facility.ifBlank { docType.label },
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Date: ${doc.dateIso.ifBlank { "Undated" }}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            if (item.sourceFile?.mimeType?.startsWith("image/") == true) {
                                Spacer(Modifier.height(12.dp))
                                AsyncImage(
                                    model = Uri.parse(item.sourceFile.uri),
                                    contentDescription = "Original record image",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(190.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            openOriginalDocument(context, item.sourceFile.uri, item.sourceFile.mimeType)
                                        },
                                )
                            }

                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = {
                                        openOriginalDocument(
                                            context,
                                            item.sourceFile?.uri ?: "",
                                            item.sourceFile?.mimeType ?: "image/*",
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("detail_open_original_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = HealthPrimary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open original")
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MetaPill("Reader: ${doc.readerUsed}")
                                MetaPill("${doc.inferenceMs} ms")
                                if (doc.isHandwritten) MetaPill("Handwritten", tint = HealthWarnAmber)
                                if (doc.tags.contains(DemoDataSeeder.DEMO_TAG)) DemoDataTag()
                            }
                        }
                    }
                }

                // Person reassign dropdown + printed metadata
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = HealthSurface,
                        border = BorderStroke(1.dp, HealthOutlineSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Assigned person",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            ExposedDropdownMenuBox(
                                expanded = dropdownExpanded,
                                onExpandedChange = { dropdownExpanded = it },
                            ) {
                                OutlinedTextField(
                                    value = selectedPersonLabel,
                                    onValueChange = {},
                                    readOnly = true,
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                        .testTag("person_reassign_dropdown"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = HealthPrimary,
                                        unfocusedBorderColor = HealthOutline,
                                    ),
                                )
                                ExposedDropdownMenu(
                                    expanded = dropdownExpanded,
                                    onDismissRequest = { dropdownExpanded = false },
                                    containerColor = HealthSurfaceHigh,
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Unassigned") },
                                        onClick = {
                                            dropdownExpanded = false
                                            onReassignPerson(doc.id, null)
                                        },
                                    )
                                    persons.forEach { person ->
                                        DropdownMenuItem(
                                            text = { Text("${person.name} (${person.relation})") },
                                            onClick = {
                                                dropdownExpanded = false
                                                onReassignPerson(doc.id, person.id)
                                            },
                                        )
                                    }
                                }
                            }

                            DetailInfoRow("Name printed", doc.patientNamePrinted.ifBlank { "Not detected" })
                            DetailInfoRow("Doctor", doc.doctor.ifBlank { "Not detected" })
                            DetailInfoRow("Facility", doc.facility.ifBlank { "Not detected" })
                            DetailInfoRow("Date", doc.dateIso.ifBlank { "Undated" })
                        }
                    }
                }

                // Lab test values with printed ranges
                if (item.measurements.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = HealthSurface,
                            border = BorderStroke(1.dp, HealthOutlineSubtle),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Outlined.Science, contentDescription = null, tint = HealthPrimary, modifier = Modifier.size(18.dp))
                                    Text("Test values", style = MaterialTheme.typography.titleMedium)
                                }
                                Spacer(Modifier.height(10.dp))
                                item.measurements.forEachIndexed { idx, m ->
                                    if (idx > 0) HorizontalDivider(color = HealthOutlineSubtle, modifier = Modifier.padding(vertical = 8.dp))
                                    val rangeStr = if (m.refLow != null && m.refHigh != null) {
                                        "Printed range: ${fmtNum(m.refLow)} – ${fmtNum(m.refHigh)} ${m.unit}"
                                    } else {
                                        "Printed range not listed"
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(m.namePrinted, style = MaterialTheme.typography.titleSmall)
                                            Text(rangeStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "${m.valueDisplay} ${m.unit}".trim(),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = when (m.flag) {
                                                    "HIGH", "LOW" -> HealthError
                                                    else -> HealthPrimary
                                                },
                                            )
                                            if (m.flag.isNotBlank()) {
                                                val isOut = m.flag == "HIGH" || m.flag == "LOW"
                                                Text(
                                                    text = if (isOut) "outside printed range" else m.flag,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = when (m.flag) {
                                                        "HIGH" -> HealthError
                                                        "LOW" -> HealthAmber
                                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Medicines
                if (item.medicines.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = HealthSurface,
                            border = BorderStroke(1.dp, HealthOutlineSubtle),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Outlined.Medication, contentDescription = null, tint = HealthRxTint, modifier = Modifier.size(18.dp))
                                    Text("Medicines", style = MaterialTheme.typography.titleMedium)
                                }
                                Spacer(Modifier.height(10.dp))
                                item.medicines.forEachIndexed { idx, med ->
                                    if (idx > 0) HorizontalDivider(color = HealthOutlineSubtle, modifier = Modifier.padding(vertical = 8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(med.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                        Text(
                                            text = listOf(med.dose, med.frequency).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "—" },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = HealthRxTint,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bill
                if (item.bills.isNotEmpty()) {
                    item {
                        val bill = item.bills.first()
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = HealthSurface,
                            border = BorderStroke(1.dp, HealthBillTint.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(Icons.Outlined.ReceiptLong, contentDescription = null, tint = HealthBillTint)
                                    Column {
                                        Text("Bill total", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "Category: ${bill.category}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Text(
                                    text = if (bill.totalAmount % 1.0 == 0.0) {
                                        "₹%,d".format(Locale.US, bill.totalAmount.toLong())
                                    } else {
                                        "₹%,.2f".format(Locale.US, bill.totalAmount)
                                    },
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = HealthBillTint,
                                )
                            }
                        }
                    }
                }

                // Expandable OCR Text
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = HealthSurface,
                        border = BorderStroke(1.dp, HealthOutlineSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showOcrText = !showOcrText }
                                    .padding(vertical = 4.dp)
                                    .testTag("toggle_ocr_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Outlined.TextSnippet, contentDescription = null, tint = HealthPrimary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (showOcrText) "Hide OCR text" else "Show OCR text",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    MetaPill("$ocrConfidencePct% conf")
                                }
                                Icon(
                                    imageVector = if (showOcrText) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            AnimatedVisibility(visible = showOcrText) {
                                SelectionContainer {
                                    Text(
                                        text = doc.ocrText.ifBlank { "(No OCR text stored)" },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun DetailInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun MetaPill(text: String, tint: androidx.compose.ui.graphics.Color = HealthPrimary) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = tint.copy(alpha = 0.12f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

private fun fmtNum(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.US, "%.1f", v)
