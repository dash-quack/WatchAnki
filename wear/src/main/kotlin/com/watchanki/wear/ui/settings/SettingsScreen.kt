package com.watchanki.wear.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import com.watchanki.wear.data.prefs.AppSettings
import com.watchanki.wear.data.prefs.SyncMode
import com.watchanki.wear.ui.components.WatchAnkiIcons
import com.watchanki.wear.ui.theme.WatchAnkiColors

@Composable
fun SettingsScreen(
    settings: AppSettings,
    isAuthenticated: Boolean,
    username: String?,
    onToggleHideHardAndEasy: (Boolean) -> Unit,
    onToggleSyncMode: (SyncMode) -> Unit,
    onToggleAutoPlayFront: (Boolean) -> Unit,
    onToggleAutoPlayBack: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleImuGestures: (Boolean) -> Unit,
    onOpenGestureMapping: () -> Unit,
    onOpenCalibration: () -> Unit,
    onOpenLogin: () -> Unit,
    onSignOut: () -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()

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
                    Text(
                        text = "Settings",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = WatchAnkiColors.TextPrimary,
                    )
                }
            }

            // Prominent Hard & Easy removal toggle (default ON)
            item(key = "hide_hard_easy", contentType = "switch") {
                SwitchButton(
                    checked = settings.hideHardAndEasy,
                    onCheckedChange = onToggleHideHardAndEasy,
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text(
                            text = "Remove Hard & Easy",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                    secondaryLabel = {
                        Text(
                            text = if (settings.hideHardAndEasy) "Again & Good only" else "4-button mode",
                            fontSize = 9.5.sp,
                            color = WatchAnkiColors.TextFurigana,
                        )
                    },
                )
            }

            item(key = "sync_mode", contentType = "button") {
                Button(
                    onClick = {
                        val next = if (settings.syncMode == SyncMode.STANDALONE) {
                            SyncMode.ANKIDROID_COMPANION
                        } else {
                            SyncMode.STANDALONE
                        }
                        onToggleSyncMode(next)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WatchAnkiColors.SurfaceCard,
                        contentColor = WatchAnkiColors.TextPrimary,
                    ),
                    label = { Text("Sync Mode", fontSize = 12.sp) },
                    secondaryLabel = {
                        Text(
                            text = settings.syncMode.label,
                            fontSize = 10.sp,
                            color = WatchAnkiColors.AccentPrimary,
                        )
                    },
                )
            }

            item(key = "imu_gestures", contentType = "switch") {
                SwitchButton(
                    checked = settings.imuGesturesEnabled,
                    onCheckedChange = onToggleImuGestures,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("One-Handed Gestures", fontSize = 12.sp) },
                    secondaryLabel = {
                        Text("Pinch / Double / Wrist", fontSize = 9.5.sp, color = WatchAnkiColors.TextFurigana)
                    },
                )
            }

            item(key = "gesture_mapping", contentType = "button") {
                Button(
                    onClick = onOpenGestureMapping,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WatchAnkiColors.SurfaceCard,
                        contentColor = WatchAnkiColors.TextPrimary,
                    ),
                    icon = {
                        Icon(
                            imageVector = WatchAnkiIcons.PanTool,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text("Gesture Mapping", fontSize = 12.sp) },
                )
            }

            item(key = "calibrate_gestures", contentType = "button") {
                Button(
                    onClick = onOpenCalibration,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WatchAnkiColors.SurfaceCard,
                        contentColor = WatchAnkiColors.TextPrimary,
                    ),
                    icon = {
                        Icon(
                            imageVector = WatchAnkiIcons.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text("Calibrate Gestures", fontSize = 12.sp) },
                )
            }

            item(key = "autoplay_front", contentType = "switch") {
                SwitchButton(
                    checked = settings.autoPlayAudioFront,
                    onCheckedChange = onToggleAutoPlayFront,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Auto-play Front Audio", fontSize = 11.5.sp) },
                )
            }

            item(key = "autoplay_back", contentType = "switch") {
                SwitchButton(
                    checked = settings.autoPlayAudioBack,
                    onCheckedChange = onToggleAutoPlayBack,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Auto-play Back Audio", fontSize = 11.5.sp) },
                )
            }

            item(key = "keep_screen_on", contentType = "switch") {
                SwitchButton(
                    checked = settings.keepScreenOnStudying,
                    onCheckedChange = onToggleKeepScreenOn,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Keep Screen On", fontSize = 11.5.sp) },
                )
            }

            item(key = "auth_action", contentType = "button") {
                Button(
                    onClick = { if (isAuthenticated) onSignOut() else onOpenLogin() },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isAuthenticated) {
                            WatchAnkiColors.SemanticAgainContainer
                        } else {
                            WatchAnkiColors.AccentPrimary.copy(alpha = 0.2f)
                        },
                        contentColor = if (isAuthenticated) {
                            WatchAnkiColors.SemanticAgain
                        } else {
                            WatchAnkiColors.AccentPrimary
                        },
                    ),
                    icon = {
                        Icon(
                            imageVector = WatchAnkiIcons.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = {
                        Text(
                            text = if (isAuthenticated) "Sign Out" else "AnkiWeb Sign-In",
                            fontSize = 12.sp,
                        )
                    },
                    secondaryLabel = if (isAuthenticated && !username.isNullOrBlank()) {
                        { Text(username, fontSize = 9.5.sp, color = WatchAnkiColors.TextFurigana) }
                    } else null,
                )
            }
        }
    }
}
