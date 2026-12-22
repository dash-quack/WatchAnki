package com.watchanki.wear.ui.decks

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.watchanki.wear.data.FullSyncDirection
import com.watchanki.wear.data.SyncState
import com.watchanki.wear.data.prefs.SyncMode
import com.watchanki.wear.ui.components.WatchAnkiIcons
import com.watchanki.wear.ui.theme.WatchAnkiColors
import java.text.DateFormat
import java.util.Date

@Composable
fun DeckListScreen(
    state: DeckListUiState,
    onOpenDeck: (Long) -> Unit,
    onToggleDeckCollapsed: (Long) -> Unit,
    onSync: () -> Unit,
    onFullSync: (FullSyncDirection) -> Unit,
    onOpenLogin: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val isSyncing = state.syncState is SyncState.Syncing
    val lastSyncLabel = remember(state.lastSyncedAtMs) {
        if (state.lastSyncedAtMs > 0L) {
            "Last: ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(state.lastSyncedAtMs))}"
        } else null
    }

    ScreenScaffold(scrollState = listState) {
        TransformingLazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxSize()
                .background(WatchAnkiColors.SurfaceCanvas),
        ) {
            item(key = "header", contentType = "header") {
                ListHeader {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "WatchAnki",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = WatchAnkiColors.TextPrimary,
                        )
                        Text(
                            text = "${state.totalDue} due · ${state.syncMode.label}",
                            fontSize = 10.sp,
                            color = WatchAnkiColors.TextFurigana,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (state.syncMode == SyncMode.STANDALONE && !state.isAuthenticated) {
                item(key = "login_btn", contentType = "button") {
                    Button(
                        onClick = onOpenLogin,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WatchAnkiColors.AccentPrimary.copy(alpha = 0.2f),
                            contentColor = WatchAnkiColors.AccentPrimary,
                        ),
                        icon = {
                            Icon(
                                imageVector = WatchAnkiIcons.AccountCircle,
                                contentDescription = "Sign In",
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        label = {
                            Text(
                                text = "Sign in to AnkiWeb",
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        },
                    )
                }
            }

            item(key = "sync_btn", contentType = "button") {
                Button(
                    onClick = onSync,
                    enabled = !isSyncing,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WatchAnkiColors.SurfaceCard,
                        contentColor = WatchAnkiColors.AccentPrimary,
                    ),
                    icon = {
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp))
                        } else {
                            Icon(
                                imageVector = WatchAnkiIcons.Sync,
                                contentDescription = "Sync",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    label = {
                        val text = when (val s = state.syncState) {
                            is SyncState.Syncing -> s.message
                            is SyncState.Success -> s.summary
                            is SyncState.Error -> "Retry Sync"
                            is SyncState.FullSyncRequired -> "Full Sync Needed"
                            SyncState.Idle -> "Sync Now"
                        }
                        Text(
                            text = text,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    secondaryLabel = if (lastSyncLabel != null && state.syncState !is SyncState.Syncing) {
                        {
                            Text(
                                text = lastSyncLabel,
                                fontSize = 9.sp,
                                color = WatchAnkiColors.TextFurigana,
                            )
                        }
                    } else null,
                )
            }

            if (state.mediaSyncMessage != null) {
                item(key = "media_status", contentType = "status") {
                    Text(
                        text = state.mediaSyncMessage,
                        fontSize = 9.5.sp,
                        color = WatchAnkiColors.AccentPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                    )
                }
            }

            if (state.syncState is SyncState.FullSyncRequired) {
                item(key = "full_sync", contentType = "prompt") {
                    FullSyncPromptCard(
                        reason = state.syncState.reason,
                        onDownload = { onFullSync(FullSyncDirection.DOWNLOAD_FROM_SERVER) },
                        onUpload = { onFullSync(FullSyncDirection.UPLOAD_TO_SERVER) },
                    )
                }
            } else if (state.syncState is SyncState.Error) {
                item(key = "sync_error", contentType = "status") {
                    Text(
                        text = state.syncState.message,
                        fontSize = 10.sp,
                        color = WatchAnkiColors.SemanticAgain,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                    )
                }
            }

            if (state.decks.isEmpty()) {
                item(key = "empty_decks", contentType = "status") {
                    Text(
                        text = "No decks loaded yet.\nSync or push from Phone Companion.",
                        fontSize = 11.sp,
                        color = WatchAnkiColors.TextFurigana,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                    )
                }
            } else {
                items(
                    items = state.visibleDecks,
                    key = { it.deck.id },
                    contentType = { "deck" },
                ) { item ->
                    DeckRowCard(
                        item = item,
                        onClick = { onOpenDeck(item.deck.id) },
                        onToggleCollapse = { onToggleDeckCollapsed(item.deck.id) },
                    )
                }
            }

            item(key = "settings_btn", contentType = "button") {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WatchAnkiColors.SurfaceCard,
                        contentColor = WatchAnkiColors.TextPrimary,
                    ),
                    icon = {
                        Icon(
                            imageVector = WatchAnkiIcons.Settings,
                            contentDescription = "Settings",
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    label = {
                        Text(text = "Settings & Gestures", fontSize = 12.sp)
                    },
                )
            }
        }
    }
}

@Composable
private fun DeckRowCard(
    item: DeckListItem,
    onClick: () -> Unit,
    onToggleCollapse: () -> Unit,
) {
    val deck = item.deck
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (deck.depth.coerceAtMost(3) * 8).dp),
        colors = CardDefaults.cardColors(containerColor = WatchAnkiColors.SurfaceCard),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = deck.shortName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = WatchAnkiColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CountBadge(deck.newCount, WatchAnkiColors.AccentPrimary)
                    CountBadge(deck.learnCount, WatchAnkiColors.SemanticAgain)
                    CountBadge(deck.reviewCount, WatchAnkiColors.SemanticGood)
                    if (item.isCollapsed && item.hiddenSubdeckCount > 0) {
                        Text(
                            text = "+${item.hiddenSubdeckCount}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = WatchAnkiColors.TextFurigana,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (item.hasChildren) {
                IconButton(
                    onClick = onToggleCollapse,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = if (item.isCollapsed) {
                            WatchAnkiIcons.ChevronRight
                        } else {
                            WatchAnkiIcons.ExpandMore
                        },
                        contentDescription = if (item.isCollapsed) {
                            "Expand subdecks"
                        } else {
                            "Minimize subdecks"
                        },
                        tint = WatchAnkiColors.TextFurigana,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CountBadge(count: Int, color: Color) {
    Text(
        text = count.toString(),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (count > 0) color else WatchAnkiColors.TextFurigana.copy(alpha = 0.55f),
    )
}

@Composable
private fun FullSyncPromptCard(
    reason: String,
    onDownload: () -> Unit,
    onUpload: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(WatchAnkiColors.SemanticHardContainer)
            .padding(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Full Sync Required",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = WatchAnkiColors.SemanticHard,
            )
            Text(
                text = reason,
                fontSize = 10.sp,
                color = WatchAnkiColors.TextPrimary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(
                    onClick = onDownload,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WatchAnkiColors.AccentPrimary.copy(alpha = 0.25f),
                        contentColor = WatchAnkiColors.AccentPrimary,
                    ),
                    label = { Text("Download", fontSize = 10.sp, maxLines = 1) },
                )
                Button(
                    onClick = onUpload,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WatchAnkiColors.SurfaceSubtle,
                        contentColor = WatchAnkiColors.TextPrimary,
                    ),
                    label = { Text("Upload", fontSize = 10.sp, maxLines = 1) },
                )
            }
        }
    }
}
