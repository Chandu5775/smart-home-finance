package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.repository.AiChatTurn
import com.example.ui.theme.CoralNegative
import com.example.ui.theme.EmeraldPositive
import com.example.ui.theme.TealSecondary

private val QuickPrompts = listOf(
    "Analyze my monthly household cash flow",
    "Which loan or credit card should I prioritize paying off?",
    "Give me 3 personalized budget cuts for this month",
    "Project when we can reach our savings goals"
)

@Composable
fun AiAssistantScreen(
    financialContextSummary: String,
    chatTurns: List<AiChatTurn>,
    streamingReply: String?,
    isLoading: Boolean,
    isSpeaking: Boolean,
    isLiveVoiceActive: Boolean,
    liveTranscripts: List<String>,
    errorMessage: String?,
    onSendQuestion: (contextSummary: String, question: String) -> Unit,
    onSpeakMessage: (String) -> Unit,
    onStartLiveVoice: (contextSummary: String) -> Unit,
    onStopLiveVoice: () -> Unit,
    onDismissError: () -> Unit
) {
    val context = LocalContext.current
    var promptInput by remember { mutableStateOf("") }
    var micDeniedNote by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micDeniedNote = false
            onStartLiveVoice(financialContextSummary)
        } else {
            micDeniedNote = true
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Live Voice Advisor Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isLiveVoiceActive) TealSecondary.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.surface
            )
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isLiveVoiceActive) Icons.Default.GraphicEq else Icons.Default.AutoAwesome,
                            contentDescription = "Gemini Live Voice",
                            tint = if (isLiveVoiceActive) EmeraldPositive else TealSecondary
                        )
                        Column {
                            Text(
                                text = "Gemini Live Voice Advisor",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isLiveVoiceActive) "Connected · Speak naturally" else "Ask hands-free using live voice",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (isLiveVoiceActive) {
                        Button(
                            onClick = onStopLiveVoice,
                            colors = ButtonDefaults.buttonColors(containerColor = CoralNegative),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("stop_live_voice_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = "Stop live voice")
                            Text(" Stop")
                        }
                    } else {
                        Button(
                            onClick = {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    micDeniedNote = false
                                    onStartLiveVoice(financialContextSummary)
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("start_live_voice_button")
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = "Start live voice")
                            Text(" Talk")
                        }
                    }
                }

                if (micDeniedNote) {
                    Text(
                        text = "Microphone permission is required for Live Voice. You can still use text chat below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralNegative
                    )
                }

                if (liveTranscripts.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            liveTranscripts.takeLast(4).forEach { line ->
                                Text(text = line, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    AssistChip(onClick = onDismissError, label = { Text("Dismiss") })
                }
            }
        }

        // Quick Prompt Suggestions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickPrompts.forEach { suggestion ->
                AssistChip(
                    onClick = { onSendQuestion(financialContextSummary, suggestion) },
                    label = { Text(suggestion) },
                    enabled = !isLoading
                )
            }
        }

        // Chat Transcript
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (chatTurns.isEmpty() && streamingReply == null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "SmartHome AI Financial Advisor",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Grounded strictly in your family's live balances, budgets, loans, cards, goals, and stock holdings. Tap a suggestion above or ask any question below.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            items(chatTurns) { turn ->
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = if (turn.isUser) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    Surface(
                        color = if (turn.isUser) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surface,
                        contentColor = if (turn.isUser) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface,
                        shape = MaterialTheme.shapes.medium,
                        tonalElevation = if (turn.isUser) 0.dp else 2.dp,
                        modifier = Modifier.widthIn(max = 520.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(text = turn.text, style = MaterialTheme.typography.bodyMedium)
                            if (!turn.isUser) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    IconButton(
                                        onClick = { onSpeakMessage(turn.text) },
                                        enabled = !isSpeaking,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = "Read response aloud",
                                            tint = TealSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (streamingReply != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        tonalElevation = 2.dp,
                        modifier = Modifier.widthIn(max = 520.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (streamingReply.isBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Text("Analyzing household finances...", style = MaterialTheme.typography.bodySmall)
                                }
                            } else {
                                Text(text = streamingReply, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }

        // Input Composer
        Surface(
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = promptInput,
                    onValueChange = { promptInput = it },
                    placeholder = { Text("Ask about budgets, EMIs, savings...") },
                    maxLines = 3,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_prompt_input")
                )
                IconButton(
                    onClick = {
                        val q = promptInput
                        promptInput = ""
                        onSendQuestion(financialContextSummary, q)
                    },
                    enabled = promptInput.isNotBlank() && !isLoading,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("send_ai_prompt_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send prompt",
                        tint = if (promptInput.isNotBlank() && !isLoading) TealSecondary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
