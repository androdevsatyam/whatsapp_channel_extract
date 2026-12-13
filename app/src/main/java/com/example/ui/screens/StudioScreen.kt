package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwipeUp
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.accessibility.SystemPermissionHelper
import com.example.model.CaptureState
import com.example.pdf.PdfActionsHelper
import com.example.ui.PermissionReadiness

@Composable
fun StudioScreen(
    readiness: PermissionReadiness,
    captureState: CaptureState,
    totalDigests: Int,
    totalLinksExtracted: Int,
    onRequestTrackballToggle: (Boolean) -> Unit,
    onOpenPracticeChannel: () -> Unit,
    onOpenDigestDetail: (Long) -> Unit,
    onStopScrollAndBuildPdf: () -> Unit,
    onCancelCapture: () -> Unit,
    onResetCaptureState: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }

    if (showAccessibilityDisclosure) {
        AlertDialog(
            onDismissRequest = { showAccessibilityDisclosure = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.AccessibilityNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.disclosure_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.disclosure_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccessibilityDisclosure = false
                        context.startActivity(SystemPermissionHelper.accessibilitySettingsIntent())
                    },
                    modifier = Modifier.testTag("disclosure_confirm_button")
                ) {
                    Text(stringResource(R.string.disclosure_accept))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAccessibilityDisclosure = false },
                    modifier = Modifier.testTag("disclosure_cancel_button")
                ) {
                    Text(stringResource(R.string.disclosure_cancel))
                }
            }
        )
    }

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
                EditorialHeroCard(
                    readiness = readiness,
                    totalDigests = totalDigests,
                    totalLinksExtracted = totalLinksExtracted
                )
            }

            item {
                AnimatedVisibility(
                    visible = captureState !is CaptureState.Idle,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    LiveCaptureTelemetryCard(
                        captureState = captureState,
                        onStopAndBuildPdf = onStopScrollAndBuildPdf,
                        onCancel = onCancelCapture,
                        onOpenPdf = { path -> PdfActionsHelper.openPdf(context, path) },
                        onOpenDigest = onOpenDigestDetail,
                        onDismiss = onResetCaptureState
                    )
                }
            }

            item {
                TrackballControlCard(
                    readiness = readiness,
                    onToggleTrackball = onRequestTrackballToggle,
                    onLaunchWhatsApp = {
                        val launched = PdfActionsHelper.launchWhatsApp(context)
                        if (!launched) {
                            Toast.makeText(
                                context,
                                "WhatsApp isn't installed here—try the built-in Practice Channel!",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    onOpenPracticeChannel = onOpenPracticeChannel
                )
            }

            item {
                PermissionReadinessCard(
                    readiness = readiness,
                    onGrantOverlay = {
                        context.startActivity(SystemPermissionHelper.overlayPermissionIntent(context))
                    },
                    onGrantAccessibility = {
                        showAccessibilityDisclosure = true
                    }
                )
            }

            item {
                WorkflowGuideCard()
            }

            item {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun EditorialHeroCard(
    readiness: PermissionReadiness,
    totalDigests: Int,
    totalLinksExtracted: Int
) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(212.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_digest_hero_1797090753609),
                contentDescription = "Editorial illustration of broadcast messages transforming into a bound PDF digest",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xBB082B1B),
                                Color(0xE80A3320)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color(0x33F5A623),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, Color(0x88F5A623))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (readiness.isOverlayActive) Color(0xFF66DDA0) else Color(0xFFF5A623)
                                    )
                            )
                            Text(
                                text = when {
                                    readiness.isOverlayActive && readiness.isAccessibilityEnabled -> "TRACKBALL ARMED"
                                    readiness.isFullyReady -> "READY TO LAUNCH"
                                    else -> "SETUP REQUIRED"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFFFE5B4)
                            )
                        }
                    }

                    Text(
                        text = "BRIEFCAST",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xBBE3F4EB)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Broadcast to PDF,\nwith Every Link Preserved",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Auto-scroll WhatsApp channels to the top, summarize with AI, and export clean PDFs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xD9E4F2EB)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HeroMetricPill(
                        icon = Icons.Rounded.PictureAsPdf,
                        value = "$totalDigests PDFs"
                    )
                    HeroMetricPill(
                        icon = Icons.Rounded.Link,
                        value = "$totalLinksExtracted Links"
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetricPill(icon: ImageVector, value: String) {
    Surface(
        color = Color(0x2BFFFFFF),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFFFFD28A),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White
            )
        }
    }
}

@Composable
private fun LiveCaptureTelemetryCard(
    captureState: CaptureState,
    onStopAndBuildPdf: () -> Unit,
    onCancel: () -> Unit,
    onOpenPdf: (String) -> Unit,
    onOpenDigest: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val containerColor = when (captureState) {
        is CaptureState.Error -> MaterialTheme.colorScheme.errorContainer
        is CaptureState.Completed -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = when (captureState) {
        is CaptureState.Error -> MaterialTheme.colorScheme.onErrorContainer
        is CaptureState.Completed -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (captureState) {
                is CaptureState.Scrolling -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.SwipeUp, contentDescription = null)
                            Text(
                                text = "Auto-Scrolling: ${captureState.channelTitle}",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = "${captureState.scrollStep}/${captureState.maxScrollSteps}",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    LinearProgressIndicator(
                        progress = {
                            (captureState.scrollStep.toFloat() / captureState.maxScrollSteps.coerceAtLeast(1))
                                .coerceIn(0.05f, 1f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                    )
                    Text(
                        text = "${captureState.statusNote} • ${captureState.capturedMessageCount} messages • ${captureState.attachmentCount} links",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onStopAndBuildPdf,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stop_scroll_build_pdf_button")
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Stop & Build PDF")
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("cancel_capture_button")
                        ) {
                            Text("Cancel")
                        }
                    }
                }

                is CaptureState.Processing -> {
                    Text(
                        text = captureState.stage.label,
                        style = MaterialTheme.typography.titleMedium
                    )
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                    )
                    Text(
                        text = "${captureState.channelTitle} • ${captureState.messageCount} messages • ${captureState.attachmentCount} links",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                is CaptureState.Completed -> {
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
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                            Column {
                                Text(
                                    text = "PDF Digest Ready",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${captureState.channelTitle} • ${captureState.messageCount} msgs • ${captureState.attachmentCount} links",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("dismiss_completed_banner_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss notification")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onOpenPdf(captureState.pdfFilePath) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("banner_open_pdf_button")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open PDF")
                        }
                        FilledTonalButton(
                            onClick = { onOpenDigest(captureState.digestId) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("banner_view_summary_button")
                        ) {
                            Text("View Summary")
                        }
                    }
                }

                is CaptureState.Error -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null)
                            Text(
                                text = captureState.message,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("dismiss_error_banner_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss error")
                        }
                    }
                    if (captureState.savedPdfFilePath != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onOpenPdf(captureState.savedPdfFilePath) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("error_open_saved_pdf_button")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open Saved PDF")
                            }
                            if (captureState.savedDigestId != null) {
                                FilledTonalButton(
                                    onClick = { onOpenDigest(captureState.savedDigestId) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("error_view_saved_digest_button")
                                ) {
                                    Text("View & Export")
                                }
                            }
                        }
                    }
                }

                CaptureState.Idle -> Unit
            }
        }
    }
}

@Composable
private fun TrackballControlCard(
    readiness: PermissionReadiness,
    onToggleTrackball: (Boolean) -> Unit,
    onLaunchWhatsApp: () -> Unit,
    onOpenPracticeChannel: () -> Unit
) {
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(
                                if (readiness.isOverlayActive) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.primaryContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RadioButtonChecked,
                            contentDescription = null,
                            tint = if (readiness.isOverlayActive) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Column {
                        Text(
                            text = "Floating Trackball Trigger",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (readiness.isOverlayActive) {
                                "Floating over all apps — drag to dock, tap to extract"
                            } else {
                                "Floats over WhatsApp like an Android system trackball"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = readiness.isOverlayActive,
                    onCheckedChange = onToggleTrackball,
                    modifier = Modifier.testTag("floating_trackball_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onLaunchWhatsApp,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("launch_whatsapp_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Open WhatsApp")
                }

                FilledTonalButton(
                    onClick = onOpenPracticeChannel,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("open_practice_channel_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Practice Feed")
                }
            }
        }
    }
}

@Composable
private fun PermissionReadinessCard(
    readiness: PermissionReadiness,
    onGrantOverlay: () -> Unit,
    onGrantAccessibility: () -> Unit
) {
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
            Text(
                text = "System Permissions",
                style = MaterialTheme.typography.titleLarge
            )

            PermissionStepRow(
                icon = Icons.Rounded.Layers,
                title = "Display Over Other Apps",
                subtitle = "Lets the extract trackball float smoothly over WhatsApp.",
                granted = readiness.canDrawOverlays,
                actionLabel = "Allow",
                testTag = "grant_overlay_permission_button",
                onAction = onGrantOverlay
            )

            PermissionStepRow(
                icon = Icons.Rounded.AccessibilityNew,
                title = "Accessibility Screen Extractor",
                subtitle = "Reads visible broadcast posts & auto-scrolls to the top when you tap Extract.",
                granted = readiness.isAccessibilityEnabled,
                actionLabel = "Enable",
                testTag = "grant_accessibility_permission_button",
                onAction = onGrantAccessibility
            )
        }
    }
}

@Composable
private fun PermissionStepRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    testTag: String,
    onAction: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (granted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(26.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (granted) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "ACTIVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            } else {
                FilledTonalButton(
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag(testTag)
                ) {
                    Text(actionLabel)
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkflowGuideCard() {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "How Extraction Works",
                style = MaterialTheme.typography.titleLarge
            )
            val steps = listOf(
                Triple("01", "Open Broadcast Channel", "Navigate to any WhatsApp broadcast channel (or open our Practice Feed)."),
                Triple("02", "Tap the Floating Trackball", "Drag the orb anywhere; tap it and press Extract & Scroll to Top."),
                Triple("03", "Auto-Scroll to the Top", "BriefCast scrolls upward automatically, capturing messages and attachment links in order."),
                Triple("04", "AI Summary & PDF Ready", "When the top is reached, Gemini summarizes the feed and exports a PDF with download links.")
            )
            steps.forEach { (num, title, desc) ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = num,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
