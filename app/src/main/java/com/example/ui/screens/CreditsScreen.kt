package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.HealthFileLogoMark
import com.example.ui.theme.HealthAmber
import com.example.ui.theme.HealthBg
import com.example.ui.theme.HealthOutlineSubtle
import com.example.ui.theme.HealthPrimary
import com.example.ui.theme.HealthSurface

private data class CreditEntry(
    val name: String,
    val license: String,
    val role: String,
)

private val OpenSourceCredits = listOf(
    CreditEntry("Gemma 4 E2B", "Apache-2.0 / Gemma Terms", "On-device multimodal model for document extraction & phrasing"),
    CreditEntry("LiteRT-LM (Google AI Edge)", "Apache-2.0", "On-device LLM runtime (CPU & GPU OpenCL acceleration)"),
    CreditEntry("Google ML Kit Text Recognition", "Google APIs Terms of Service", "Bundled offline Latin OCR & medical keyword pre-filtering"),
    CreditEntry("Jetpack Compose & Material 3", "Apache-2.0", "Modern declarative Android UI & theming"),
    CreditEntry("AndroidX Room", "Apache-2.0", "Local SQLite database persistence"),
    CreditEntry("AndroidX WorkManager", "Apache-2.0", "Optional charging + idle folder scanning"),
    CreditEntry("AndroidX Navigation & DataStore", "Apache-2.0", "In-app routing & local preferences"),
    CreditEntry("Coil", "Apache-2.0", "Local content URI thumbnail rendering"),
    CreditEntry("Space Grotesk", "SIL Open Font License 1.1", "Display & section heading typeface"),
    CreditEntry("Plus Jakarta Sans", "SIL Open Font License 1.1", "Readable body & UI typeface"),
    CreditEntry("JetBrains Mono", "SIL Open Font License 1.1", "Telemetry, lab values & OCR monospace typeface"),
)

@Composable
fun CreditsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onBack() }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("credits_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(
                    text = "Open-source credits",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = HealthSurface,
                        border = BorderStroke(1.dp, HealthPrimary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            HealthFileLogoMark(size = 42.dp)
                            Column {
                                Text("HealthFile", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = "Built on open-weight AI and open-source Android libraries. All health records stay strictly on-device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                items(OpenSourceCredits) { entry ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = HealthSurface,
                        border = BorderStroke(1.dp, HealthOutlineSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (entry.license.contains("SIL")) HealthAmber.copy(alpha = 0.14f) else HealthPrimary.copy(alpha = 0.12f),
                                ) {
                                    Text(
                                        text = entry.license,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (entry.license.contains("SIL")) HealthAmber else HealthPrimary,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = entry.role,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(20.dp)) }
            }
        }
    }
}
