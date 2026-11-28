package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ErrorContainer
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.SuccessContainer
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.StudioUiState

@Composable
fun SettingsScreen(
  uiState: StudioUiState,
  onSaveBackendUrl: (String) -> Unit,
  onTestBackendHealth: (String) -> Unit,
  onSaveImageModel: (String) -> Unit,
  onSaveEditModel: (String) -> Unit,
  onClearHistory: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var backendUrlDraft by remember(uiState.backendBaseUrl) { mutableStateOf(uiState.backendBaseUrl) }
  var imageModelDraft by remember(uiState.imageModel) { mutableStateOf(uiState.imageModel) }
  var editModelDraft by remember(uiState.editModel) { mutableStateOf(uiState.editModel) }
  var showClearDialog by remember { mutableStateOf(false) }

  LaunchedEffect(uiState.backendBaseUrl) { backendUrlDraft = uiState.backendBaseUrl }
  LaunchedEffect(uiState.imageModel) { imageModelDraft = uiState.imageModel }
  LaunchedEffect(uiState.editModel) { editModelDraft = uiState.editModel }

  if (showClearDialog) {
    AlertDialog(
      onDismissRequest = { showClearDialog = false },
      containerColor = SurfaceElevated,
      titleContentColor = TextPrimary,
      textContentColor = TextSecondary,
      title = { Text("Clear Local Image History?") },
      text = { Text("This deletes all ${uiState.historyItems.size} saved image(s) from your device history.") },
      confirmButton = {
        Button(
          onClick = {
            showClearDialog = false
            onClearHistory()
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorCoral, contentColor = TextPrimary),
        ) {
          Text("Clear All")
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearDialog = false }) { Text("Cancel", color = TextSecondary) }
      },
    )
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
      modifier =
        Modifier.widthIn(max = 680.dp)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        Text(
          "API connection, OpenAI models, local history, and privacy",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
      }

      // API Connection Status Card
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, BorderSubtle),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = NeonCyan)
            Text("API Connection & Backend", style = MaterialTheme.typography.titleMedium)
          }

          val isServerMode = uiState.backendBaseUrl.isNotBlank()
          val statusOk = isServerMode || uiState.hasPrototypeApiKey
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (statusOk) SuccessContainer else ErrorContainer,
            border =
              BorderStroke(
                1.dp,
                if (statusOk) SuccessEmerald.copy(alpha = 0.5f) else WarningAmber.copy(alpha = 0.5f),
              ),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = if (statusOk) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (statusOk) SuccessEmerald else WarningAmber,
              )
              Text(
                text =
                  when {
                    isServerMode -> "Production Backend Mode: ${uiState.backendBaseUrl}"
                    uiState.hasPrototypeApiKey ->
                      "Prototype Direct Mode: OpenAI key loaded from AI Studio Secrets"
                    else ->
                      "Not Configured: Set OPENAI_API_KEY in AI Studio Secrets or enter your HTTPS Backend URL below."
                  },
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
              )
            }
          }

          OutlinedTextField(
            value = backendUrlDraft,
            onValueChange = { backendUrlDraft = it },
            label = { Text("Production Backend URL (HTTPS)") },
            placeholder = { Text("https://your-ai-assistant-api.example.com", color = TextMuted) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ElectricViolet,
                unfocusedBorderColor = BorderSubtle,
                focusedContainerColor = SurfaceDark,
                unfocusedContainerColor = SurfaceDark,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
              ),
            modifier = Modifier.fillMaxWidth().testTag("settings_backend_url_input"),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = { onTestBackendHealth(backendUrlDraft) },
              enabled = backendUrlDraft.isNotBlank() && !uiState.isCheckingHealth,
              modifier = Modifier.weight(1f),
            ) {
              if (uiState.isCheckingHealth) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Text("Test Health")
              }
            }
            Button(
              onClick = { onSaveBackendUrl(backendUrlDraft) },
              colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
              modifier = Modifier.weight(1f),
            ) {
              Text("Save URL")
            }
          }

          uiState.healthResult?.let { health ->
            Text(
              text =
                if (health.isConnected) {
                  "Health OK: ${health.message}" +
                    (health.serverModel?.let { " • Server Model: $it" } ?: "")
                } else {
                  "Health Check Failed: ${health.message}"
                },
              style = MaterialTheme.typography.bodySmall,
              color = if (health.isConnected) SuccessEmerald else ErrorCoral,
            )
          }
        }
      }

      // OpenAI Image Models Configuration Card
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, BorderSubtle),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("OpenAI Image Models", style = MaterialTheme.typography.titleMedium)
          Text(
            "Defaults to gpt-image-2.6-flare (generation) and gpt-image-2.6-sunburst (editing). If your account requires another supported model, select or enter it below.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )

          OutlinedTextField(
            value = imageModelDraft,
            onValueChange = { imageModelDraft = it },
            label = { Text("Image Generation Model") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ElectricViolet,
                unfocusedBorderColor = BorderSubtle,
                focusedContainerColor = SurfaceDark,
                unfocusedContainerColor = SurfaceDark,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
              ),
            modifier = Modifier.fillMaxWidth().testTag("settings_image_model_input"),
          )

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("gpt-image-2.6-flare", "gpt-image-1", "dall-e-3").forEach { preset ->
              FilterChip(
                selected = imageModelDraft == preset,
                onClick = {
                  imageModelDraft = preset
                  onSaveImageModel(preset)
                },
                label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    containerColor = SurfaceDark,
                    selectedContainerColor = VioletContainer,
                  ),
              )
            }
          }

          Button(
            onClick = { onSaveImageModel(imageModelDraft) },
            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Apply Generation Model")
          }

          OutlinedTextField(
            value = editModelDraft,
            onValueChange = { editModelDraft = it },
            label = { Text("Detailed Editing Model") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = NeonCyan,
                unfocusedBorderColor = BorderSubtle,
                focusedContainerColor = SurfaceDark,
                unfocusedContainerColor = SurfaceDark,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
              ),
            modifier = Modifier.fillMaxWidth().testTag("settings_edit_model_input"),
          )

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("gpt-image-2.6-sunburst", "gpt-image-2.6-flare", "gpt-image-1").forEach { preset ->
              FilterChip(
                selected = editModelDraft == preset,
                onClick = {
                  editModelDraft = preset
                  onSaveEditModel(preset)
                },
                label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    containerColor = SurfaceDark,
                    selectedContainerColor = VioletContainer,
                  ),
              )
            }
          }

          Button(
            onClick = { onSaveEditModel(editModelDraft) },
            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Apply Editing Model")
          }
        }
      }

      // Local Storage & Clear History
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, BorderSubtle),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Local History Storage", style = MaterialTheme.typography.titleMedium)
          Text(
            "Currently storing ${uiState.historyItems.size} image(s) privately on your device.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
          OutlinedButton(
            onClick = { showClearDialog = true },
            enabled = uiState.historyItems.isNotEmpty(),
            border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().testTag("settings_clear_history_button"),
          ) {
            Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = ErrorCoral)
            Spacer(Modifier.width(8.dp))
            Text("Clear Local History", color = ErrorCoral)
          }
        }
      }

      // Privacy & App Info Card
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
        border = BorderStroke(1.dp, BorderSubtle),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Rounded.Security, contentDescription = null, tint = NeonCyan)
            Text("Privacy & Quota Policy", style = MaterialTheme.typography.titleMedium)
          }
          Text(
            "• Strict limit: 7 generated/edited images per 20-minute window.\n" +
              "• Failed API requests and image uploads never consume quota.\n" +
              "• Generated images are saved locally on your device, not uploaded to a permanent cloud gallery.\n" +
              "• For public APK distribution, configure your HTTPS Express + MongoDB backend URL above so no OpenAI API key is packaged in the APK.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
            Text(
              "AI Assistant – Image Generator v1.0",
              style = MaterialTheme.typography.labelMedium,
              color = TextSecondary,
            )
          }
        }
      }

      Spacer(Modifier.height(16.dp))
    }
  }
}
