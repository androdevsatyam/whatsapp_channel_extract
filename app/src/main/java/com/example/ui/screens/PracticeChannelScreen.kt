package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

private data class BroadcastFeedItem(
    val id: Int,
    val dateGroup: String,
    val time: String,
    val body: String,
    val attachmentName: String? = null,
    val downloadUrl: String? = null
)

private val PRACTICE_POSTS = listOf(
    BroadcastFeedItem(
        id = 1,
        dateGroup = "DEC 08",
        time = "09:15 AM",
        body = "Welcome to Product & AI Engineering Broadcast! Every week we share architecture briefs, release checklists, and downloadable reference sheets."
    ),
    BroadcastFeedItem(
        id = 2,
        dateGroup = "DEC 08",
        time = "11:30 AM",
        body = "Q4 Mobile Architecture Playbook is live. Key theme: offline-first local caches paired with streaming Gemini structured JSON responses for sub-second perceived latency.",
        attachmentName = "Android_Architecture_Guide.pdf",
        downloadUrl = "https://developer.android.com/topic/architecture"
    ),
    BroadcastFeedItem(
        id = 3,
        dateGroup = "DEC 09",
        time = "08:45 AM",
        body = "Reminder: Target SDK 36 compliance audit closes Friday at 18:00 UTC. Ensure all foreground services declare explicit foregroundServiceType attributes and edge-to-edge WindowInsets are verified."
    ),
    BroadcastFeedItem(
        id = 4,
        dateGroup = "DEC 09",
        time = "02:20 PM",
        body = "Updated Material Design 3 adaptive layout specification for tablets, foldables, and ChromeOS windows. Includes NavigationRail breakpoints and 48dp touch target audit sheet.",
        attachmentName = "Material3_Adaptive_Spec.pdf",
        downloadUrl = "https://m3.material.io/foundations/layout/applying-layout/window-size-classes"
    ),
    BroadcastFeedItem(
        id = 5,
        dateGroup = "DEC 10",
        time = "10:05 AM",
        body = "Firebase AI Logic Migration Note: Move away from hardcoded client API keys to Firebase App Check + Firebase.ai with automatic failover between primary and flash-lite models.",
        attachmentName = "Firebase_AI_Logic_Docs.pdf",
        downloadUrl = "https://firebase.google.com/docs/ai-logic"
    ),
    BroadcastFeedItem(
        id = 6,
        dateGroup = "DEC 10",
        time = "04:40 PM",
        body = "Benchmark update: Streaming JSON output reduced time-to-first-token by 58% compared to unary waits on cellular networks. Recommended maxOutputTokens for digest schemas: 4096."
    ),
    BroadcastFeedItem(
        id = 7,
        dateGroup = "DEC 11",
        time = "09:10 AM",
        body = "Google Play Storage Policy Digest: Never request READ_EXTERNAL_STORAGE or READ_MEDIA_IMAGES for file selection—use Photo Picker and MediaStore.Downloads for zero-permission PDF exports.",
        attachmentName = "Play_Storage_Policy_Checklist.docx",
        downloadUrl = "https://developer.android.com/training/data-storage/shared/media"
    ),
    BroadcastFeedItem(
        id = 8,
        dateGroup = "DEC 11",
        time = "01:55 PM",
        body = "Accessibility Best Practices: Always display a clear prominent disclosure explaining what on-screen data is read and when, and never inspect screens silently in the background.",
        attachmentName = "AccessibilityService_Reference.pdf",
        downloadUrl = "https://developer.android.com/reference/android/accessibilityservice/AccessibilityService"
    ),
    BroadcastFeedItem(
        id = 9,
        dateGroup = "DEC 12",
        time = "08:30 AM",
        body = "Weekly Town Hall Slides & Action Items: 1) Ship floating trackball gesture docking, 2) Verify PDF attachment link formatting across Adobe & Drive viewers, 3) Publish Q1 roadmap.",
        attachmentName = "Q1_TownHall_Slides.pptx",
        downloadUrl = "https://developer.android.com/jetpack/compose/documentation"
    ),
    BroadcastFeedItem(
        id = 10,
        dateGroup = "DEC 12",
        time = "10:12 AM",
        body = "Final Release Note: Tap your floating BriefCast Trackball right now and select 'Extract & Scroll to Top' to watch AccessibilityService scroll this entire broadcast to the top and generate a summarized PDF with every link above!"
    )
)

/**
 * Interactive local broadcast feed scrolled initially to the newest post at the bottom,
 * allowing users to test the real Floating Trackball + Accessibility auto-scroll + Gemini PDF pipeline
 * directly inside the app even on emulators without WhatsApp installed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeChannelScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    // Start at the bottom (newest message) exactly like a real WhatsApp broadcast channel.
    LaunchedEffect(Unit) {
        listState.scrollToItem(PRACTICE_POSTS.size)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                title = {
                    Column {
                        Text(
                            text = "Product & AI Broadcast",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Practice Channel • 10 posts • 5 attachment links",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("practice_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Studio"
                        )
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .testTag("practice_channel_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "top_channel_banner") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Channel created • Beginning of broadcast. Messages and attachments in this channel are ready for extraction.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                items(PRACTICE_POSTS, key = { it.id }) { post ->
                    BroadcastMessageCard(post = post)
                }

                item { Spacer(Modifier.height(36.dp)) }
            }
        }
    }
}

@Composable
private fun BroadcastMessageCard(post: BroadcastFeedItem) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Campaign,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = post.dateGroup,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = post.time,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = post.body,
                style = MaterialTheme.typography.bodyLarge
            )

            if (post.attachmentName != null || post.downloadUrl != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (post.attachmentName != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AttachFile,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = post.attachmentName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        if (post.downloadUrl != null) {
                            Text(
                                text = post.downloadUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
