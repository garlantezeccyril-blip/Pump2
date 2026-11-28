package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.AiEngine
import com.example.data.ai.EngineOutputCard
import com.example.data.ai.IsabellePromptMode
import com.example.domain.model.CryptoScanResult
import com.example.ui.AiUiState
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CyanData
import com.example.ui.theme.EmeraldImpulse
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.RoseDanger
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletAi
import com.example.ui.theme.VioletContainer

@Composable
fun IsabelleAiScreen(
    selectedEngine: AiEngine,
    aiState: AiUiState,
    focusedAsset: CryptoScanResult?,
    openAiConfigured: Boolean,
    groqConfigured: Boolean,
    onSelectEngine: (AiEngine) -> Unit,
    onRunPrompt: (IsabellePromptMode, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var customQuestion by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Header with ISABELLE AI avatar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_isabelle_avatar),
                contentDescription = "Avatar ISABELLE AI",
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, VioletAi.copy(alpha = 0.7f), CircleShape),
                contentScale = ContentScale.Crop
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ISABELLE AI • Multi-Moteurs",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = "Analyse strictement fondée sur les données réelles du scanner${focusedAsset?.let { " • Cible : ${it.baseAsset}" } ?: ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Firebase / Gemini notice banner (required when Firebase was declined)
            item {
                Surface(
                    color = AmberContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = "Information Firebase AI",
                            tint = AmberWarning,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.gemini_firebase_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }

            // Engine Selector
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Moteur d'intelligence cloud",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AiEngine.entries.forEach { engine ->
                            val selected = selectedEngine == engine
                            val statusSuffix = when (engine) {
                                AiEngine.OPENAI -> if (openAiConfigured) " ✓" else " (Clé?)"
                                AiEngine.GROQ -> if (groqConfigured) " ✓" else " (Clé?)"
                                AiEngine.GEMINI_DEMO -> " (Démo)"
                                AiEngine.MULTI_COMPARE -> ""
                            }
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectEngine(engine) },
                                modifier = Modifier.testTag("ai_engine_${engine.name.lowercase()}"),
                                label = {
                                    Text(
                                        text = engine.displayName + statusSuffix,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ObsidianSurface,
                                    labelColor = TextSecondary,
                                    selectedContainerColor = VioletContainer,
                                    selectedLabelColor = VioletAi
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = ObsidianBorder,
                                    selectedBorderColor = VioletAi
                                )
                            )
                        }
                    }
                }
            }

            // Quick Analysis Mode Buttons
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Analyses rapides sur données réelles",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickModeButton(
                            label = "Meilleures opportunités",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_mode_opportunities"),
                            onClick = { onRunPrompt(IsabellePromptMode.OPPORTUNITIES, "") }
                        )
                        QuickModeButton(
                            label = "Analyser ${focusedAsset?.baseAsset ?: "Actif"}",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_mode_analyze_asset"),
                            onClick = { onRunPrompt(IsabellePromptMode.ANALYZE_ASSET, "") }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickModeButton(
                            label = "Comparer Top 3",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_mode_compare"),
                            onClick = { onRunPrompt(IsabellePromptMode.COMPARE_TOP, "") }
                        )
                        QuickModeButton(
                            label = "Contradictions",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_mode_contradictions"),
                            onClick = { onRunPrompt(IsabellePromptMode.CONTRADICTIONS, "") }
                        )
                    }
                }
            }

            // Custom Prompt Box
            item {
                OutlinedTextField(
                    value = customQuestion,
                    onValueChange = { customQuestion = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_custom_question_input"),
                    placeholder = {
                        Text(
                            "Poser une question sur le scan actuel (ex: Quelle crypto hors Coinbase a le meilleur Squeeze ?)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                if (customQuestion.isNotBlank()) {
                                    onRunPrompt(IsabellePromptMode.CUSTOM, customQuestion)
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ai_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Envoyer à ISABELLE AI",
                                tint = VioletAi
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ObsidianSurface,
                        unfocusedContainerColor = ObsidianSurface,
                        focusedBorderColor = VioletAi,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            }

            // AI Output Area
            when (aiState) {
                is AiUiState.Idle -> {
                    item {
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ObsidianBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Prête pour l'analyse quantitative",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Choisissez un mode ci-dessus pour comparer les cryptos du scanner, détecter les contradictions 15m/1h/4h ou auditer un actif précis sans aucune donnée inventée.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                is AiUiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = VioletAi)
                                Text(
                                    text = "ISABELLE AI analyse les métriques réelles...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                is AiUiState.Error -> {
                    item {
                        Surface(
                            color = RoseContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RoseDanger.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = aiState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                is AiUiState.Success -> {
                    items(aiState.response.outputs) { card ->
                        EngineResultCard(card = card)
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun QuickModeButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = ObsidianSurfaceElevated,
            contentColor = TextPrimary
        ),
        border = BorderStroke(1.dp, ObsidianBorder),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1
        )
    }
}

@Composable
private fun EngineResultCard(card: EngineOutputCard) {
    val borderColor = when {
        card.errorMessage != null -> RoseDanger.copy(alpha = 0.5f)
        card.isMissingCredentials -> AmberWarning.copy(alpha = 0.5f)
        card.isDemoPlaceholder -> VioletAi.copy(alpha = 0.5f)
        else -> EmeraldImpulse.copy(alpha = 0.5f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianSurface, RoundedCornerShape(14.dp))
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = card.engineName,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            if (card.isDemoPlaceholder) {
                Surface(
                    color = AmberContainer,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "EXEMPLE / FIREBASE REQUIS",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberWarning,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            } else if (card.isMissingCredentials) {
                Icon(
                    imageVector = Icons.Outlined.Key,
                    contentDescription = "Clé API manquante",
                    tint = AmberWarning,
                    modifier = Modifier.size(18.dp)
                )
            } else if (card.errorMessage == null) {
                Surface(
                    color = ObsidianSurfaceElevated,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "CLOUD RÉEL",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanData,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }

        if (card.errorMessage != null) {
            Text(
                text = card.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = RoseDanger
            )
        } else {
            Text(
                text = card.content,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
        }
    }
}
