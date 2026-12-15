package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ask.AskMessage
import com.example.ask.VoiceUiState
import com.example.ui.components.SourceReferenceCard
import com.example.ui.components.openOriginalDocument
import com.example.ui.theme.HealthBg
import com.example.ui.theme.HealthError
import com.example.ui.theme.HealthOutline
import com.example.ui.theme.HealthOutlineSubtle
import com.example.ui.theme.HealthPrimary
import com.example.ui.theme.HealthPrimaryContainer
import com.example.ui.theme.HealthSurface
import com.example.ui.theme.HealthSurfaceHigh
import com.example.ui.theme.HealthWarnAmber

private val SuggestedQuestions = listOf(
    "When was my BP last low?",
    "Show Amma's last three sugar reports",
    "How much did we spend on medicines in March?",
    "What medicines is Appa taking?",
)

@Composable
fun AskScreen(
    messages: List<AskMessage>,
    isAnswering: Boolean,
    speechLocale: String,
    ttsEnabled: Boolean,
    voiceState: VoiceUiState,
    onSendQuestion: (String) -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onToggleLocale: () -> Unit,
    onToggleTts: () -> Unit,
    onStopSpeaking: () -> Unit,
    onClearChat: () -> Unit,
    onOpenDocument: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onStartVoice()
        } else {
            Toast.makeText(context, "Microphone permission is needed for voice Ask", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "micPulse")
    val micScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (voiceState.isListening) 1.15f else 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "micScale",
    )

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
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ask",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Grounded answers from SQLite records",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // en-IN / ta-IN Toggle Pill
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = HealthSurface,
                    border = BorderStroke(1.dp, HealthPrimary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .clickable { onToggleLocale() }
                        .testTag("locale_toggle_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "en-IN",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (speechLocale == "en-IN") HealthPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (speechLocale == "en-IN") FontWeight.Bold else FontWeight.Normal,
                        )
                        Text(
                            text = "/",
                            style = MaterialTheme.typography.labelSmall,
                            color = HealthOutline,
                        )
                        Text(
                            text = "ta-IN",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (speechLocale == "ta-IN") HealthPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (speechLocale == "ta-IN") FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }

                IconButton(
                    onClick = if (voiceState.isSpeaking) onStopSpeaking else onToggleTts,
                    modifier = Modifier.testTag("tts_toggle_button"),
                ) {
                    Icon(
                        imageVector = if (voiceState.isSpeaking) {
                            Icons.Outlined.Stop
                        } else if (ttsEnabled) {
                            Icons.AutoMirrored.Outlined.VolumeUp
                        } else {
                            Icons.AutoMirrored.Outlined.VolumeOff
                        },
                        contentDescription = if (ttsEnabled) "Mute read aloud" else "Enable read aloud",
                        tint = if (ttsEnabled) HealthPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (messages.isNotEmpty()) {
                    IconButton(onClick = onClearChat) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = "Clear conversation",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Messages or Suggestion Splash
            if (messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "Try asking about your family records",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    SuggestedQuestions.forEach { q ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp)
                                .clickable { onSendQuestion(q) }
                                .testTag("suggestion_chip"),
                            shape = RoundedCornerShape(14.dp),
                            color = HealthSurface,
                            border = BorderStroke(1.dp, HealthOutlineSubtle),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = q,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Send,
                                    contentDescription = null,
                                    tint = HealthPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(items = messages, key = { it.id }) { msg ->
                        ChatMessageItem(
                            message = msg,
                            onOpenDocument = onOpenDocument,
                            onOpenOriginal = { src ->
                                openOriginalDocument(context, src.uri, src.mimeType)
                            },
                        )
                    }
                    if (isAnswering) {
                        item {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = HealthPrimary,
                                )
                                Text(
                                    text = "Checking your local records…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Compact horizontal suggestion bar once chat begins
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SuggestedQuestions.forEach { q ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = HealthSurface,
                            border = BorderStroke(1.dp, HealthOutlineSubtle),
                            modifier = Modifier.clickable { onSendQuestion(q) },
                        ) {
                            Text(
                                text = q,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            // Voice Listening / Error banner
            AnimatedVisibility(visible = voiceState.isListening || voiceState.error != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = if (voiceState.error != null) HealthError.copy(alpha = 0.14f) else HealthPrimary.copy(alpha = 0.14f),
                    border = BorderStroke(
                        1.dp,
                        if (voiceState.error != null) HealthError.copy(alpha = 0.4f) else HealthPrimary.copy(alpha = 0.45f),
                    ),
                ) {
                    Text(
                        text = voiceState.error ?: voiceState.partialTranscript.ifBlank { "Listening ($speechLocale, offline preferred)…" },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (voiceState.error != null) HealthError else HealthPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            // Composer Row: Text + Push-to-talk Mic + Send
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ask_input_field"),
                    placeholder = {
                        Text(
                            text = if (speechLocale == "ta-IN") "Ask in Tamil or English…" else "Ask about BP, sugar, bills…",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = HealthSurface,
                        unfocusedContainerColor = HealthSurface,
                        focusedBorderColor = HealthPrimary,
                        unfocusedBorderColor = HealthOutline,
                    ),
                )

                // Send button if typing, otherwise prominent Push-to-talk Mic
                if (inputText.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = HealthPrimary,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable {
                                val text = inputText
                                inputText = ""
                                onSendQuestion(text)
                            }
                            .testTag("ask_send_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Send,
                                contentDescription = "Send question",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = if (voiceState.isListening) HealthError else HealthPrimary,
                    modifier = Modifier
                        .size(48.dp)
                        .scale(micScale)
                        .clickable {
                            if (voiceState.isListening) {
                                onStopVoice()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    onStartVoice()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        }
                        .testTag("voice_mic_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (voiceState.isListening) Icons.Outlined.Stop else Icons.Outlined.Mic,
                            contentDescription = if (voiceState.isListening) "Stop listening" else "Push to talk",
                            tint = if (voiceState.isListening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            // Permanent required footer
            Text(
                text = "From your own records. Not medical advice.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp, top = 2.dp)
                    .testTag("medical_disclaimer_footer"),
            )
        }
    }
}

@Composable
private fun ChatMessageItem(
    message: AskMessage,
    onOpenDocument: (Long) -> Unit,
    onOpenOriginal: (com.example.data.SourceCardInfo) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (message.isUser) 18.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 18.dp,
            ),
            color = if (message.isUser) HealthPrimaryContainer else HealthSurface,
            border = BorderStroke(
                1.dp,
                if (message.isUser) HealthPrimary.copy(alpha = 0.35f) else HealthOutlineSubtle,
            ),
            modifier = Modifier.widthIn(max = 330.dp),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!message.isUser && (message.toolUsed != null || message.verificationBadge != null)) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        message.toolUsed?.let { tool ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = HealthSurfaceHigh,
                            ) {
                                Text(
                                    text = tool,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        message.verificationBadge?.let { badge ->
                            val isFallback = badge.contains("fallback", ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isFallback) HealthWarnAmber.copy(alpha = 0.14f) else HealthPrimary.copy(alpha = 0.14f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.VerifiedUser,
                                        contentDescription = null,
                                        tint = if (isFallback) HealthWarnAmber else HealthPrimary,
                                        modifier = Modifier.size(11.dp),
                                    )
                                    Text(
                                        text = badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isFallback) HealthWarnAmber else HealthPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (message.sources.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                message.sources.forEach { src ->
                    SourceReferenceCard(
                        source = src,
                        onOpenDetail = onOpenDocument,
                        onOpenOriginal = onOpenOriginal,
                    )
                }
            }
        }
    }
}
