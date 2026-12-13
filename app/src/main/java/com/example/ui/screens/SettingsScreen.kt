package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.accessibility.SystemPermissionHelper
import com.example.model.CaptureSettings
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: CaptureSettings,
    onUpdateScrollDelay: (Long) -> Unit,
    onUpdateMaxScrollSteps: (Int) -> Unit,
    onUpdateIncludeTranscript: (Boolean) -> Unit,
    onUpdateSaveCopyToDownloads: (Boolean) -> Unit,
    onUpdateTrackballOpacity: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Extractor Settings",
                        style = MaterialTheme.typography.headlineLarge
                    )
                    Text(
                        text = "Tune auto-scroll cadence, PDF formatting, and trackball appearance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Auto-scroll Tuning
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("Auto-Scroll Behavior", style = MaterialTheme.typography.titleLarge)

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Scroll Settle Pace",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Longer pauses give WhatsApp extra time to load older broadcast media & links.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    Triple("Fast", 550L, "speed_fast_chip"),
                                    Triple("Balanced", 850L, "speed_balanced_chip"),
                                    Triple("Thorough", 1200L, "speed_thorough_chip")
                                ).forEach { (label, delayMs, tag) ->
                                    FilterChip(
                                        selected = settings.scrollDelayMs == delayMs,
                                        onClick = { onUpdateScrollDelay(delayMs) },
                                        label = { Text("$label (${delayMs}ms)") },
                                        modifier = Modifier.testTag(tag)
                                    )
                                }
                            }
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Max Scroll Steps",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${settings.maxScrollSteps} scrolls",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = settings.maxScrollSteps.toFloat(),
                                onValueChange = { onUpdateMaxScrollSteps(it.roundToInt()) },
                                valueRange = 15f..120f,
                                steps = 20,
                                modifier = Modifier.testTag("max_scroll_steps_slider")
                            )
                        }
                    }
                }
            }

            // PDF & Floating Trackball Preferences
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("PDF & Trackball", style = MaterialTheme.typography.titleLarge)

                        SettingsToggleRow(
                            title = "Include Raw Transcript Appendix",
                            subtitle = "Append chronological captured broadcast messages at the end of the PDF.",
                            checked = settings.includeRawTranscript,
                            testTag = "include_transcript_switch",
                            onCheckedChange = onUpdateIncludeTranscript
                        )

                        SettingsToggleRow(
                            title = "Save Copy to Downloads/BriefCast",
                            subtitle = "Automatically exports generated PDFs into your device Downloads folder.",
                            checked = settings.saveCopyToDownloads,
                            testTag = "save_to_downloads_switch",
                            onCheckedChange = onUpdateSaveCopyToDownloads
                        )

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Trackball Resting Opacity",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${(settings.trackballOpacity * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = settings.trackballOpacity,
                                onValueChange = onUpdateTrackballOpacity,
                                valueRange = 0.50f..1.0f,
                                modifier = Modifier.testTag("trackball_opacity_slider")
                            )
                        }
                    }
                }
            }

            // System Shortcuts & Privacy
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text("Privacy & System Controls", style = MaterialTheme.typography.titleLarge)
                        }
                        Text(
                            text = stringResource(R.string.accessibility_service_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(SystemPermissionHelper.accessibilitySettingsIntent())
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_open_accessibility_button")
                            ) {
                                Icon(Icons.Rounded.AccessibilityNew, contentDescription = null)
                                Spacer(Modifier.widthIn(min = 6.dp))
                                Text("Accessibility")
                            }
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(SystemPermissionHelper.overlayPermissionIntent(context))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_open_overlay_button")
                            ) {
                                Icon(Icons.Rounded.Layers, contentDescription = null)
                                Spacer(Modifier.widthIn(min = 6.dp))
                                Text("Overlay")
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
