package com.omgore.nirvanaspace.feature.voice

import android.Manifest
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omgore.nirvanaspace.core.database.CallerAnnouncementMode
import com.omgore.nirvanaspace.core.design.NirvanaTheme
import com.omgore.nirvanaspace.core.design.components.NirvanaCard
import com.omgore.nirvanaspace.core.design.components.PermissionBanner
import com.omgore.nirvanaspace.core.design.components.StatusPill
import com.omgore.nirvanaspace.core.permissions.PermissionHelper

@Composable
fun VoiceScreen(viewModel: VoiceViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extras = NirvanaTheme.extras
    val context = LocalContext.current

    var ttsInput by remember { mutableStateOf("Nirvana Space audio ready.") }
    var langExpanded by remember { mutableStateOf(false) }
    var hasListenerAccess by remember { mutableStateOf(PermissionHelper.hasNotificationListenerAccess(context)) }
    var hasCallerIdRole by remember { mutableStateOf(PermissionHelper.hasCallScreeningRole(context)) }
    var pendingCallerMode by remember { mutableStateOf<CallerAnnouncementMode?>(null) }

    // Re-check Notification Listener, Caller ID role & runtime permissions whenever returning from Settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val granted = PermissionHelper.hasNotificationListenerAccess(context)
        if (granted != hasListenerAccess) {
            hasListenerAccess = granted
            if (granted) viewModel.refreshSelectableApps()
        }
        hasCallerIdRole = PermissionHelper.hasCallScreeningRole(context)
        viewModel.refreshPermissions()
    }

    val callerIdRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasCallerIdRole = PermissionHelper.hasCallScreeningRole(context)
        if (hasCallerIdRole) {
            viewModel.setActionMessage("Caller ID role enabled. Incoming caller names and numbers will now be announced.")
        } else {
            viewModel.setActionMessage("Caller ID role not granted — Android 12+ will announce 'Incoming call.' without caller details.")
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions()
        if (granted) {
            viewModel.toggleListening()
        } else {
            viewModel.setActionMessage("Microphone permission denied. Enable it in App Settings to use voice input.")
        }
    }

    val phonePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val pending = pendingCallerMode
        pendingCallerMode = null
        val phoneGranted = PermissionHelper.hasReadPhoneState(context)
        if (pending != null && phoneGranted) {
            viewModel.setCallerMode(pending)
        } else if (grants.isNotEmpty()) {
            viewModel.setActionMessage("Phone permission is needed to announce incoming calls.")
        }
        viewModel.refreshPermissions()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header") {
            Column {
                Text(
                    text = "VOICE & ASSISTANT",
                    style = MaterialTheme.typography.labelMedium,
                    color = extras.accent
                )
                Text(
                    text = "Voice",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (state.actionMessage != null) {
            item(key = "notice") {
                PermissionBanner(
                    title = "Notice",
                    description = state.actionMessage.orEmpty(),
                    icon = Icons.Rounded.AutoAwesome,
                    tint = extras.statusWarning,
                    actionLabel = "Dismiss",
                    onAction = { viewModel.clearMessage() }
                )
            }
        }

        item(key = "stt") {
            NirvanaCard(highlighted = state.voice.isListening, cornerRadius = 26.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Voice Input (STT)", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        label = if (state.voice.isListening) "Mic Active" else "Mic Inactive",
                        dotColor = if (state.voice.isListening) extras.statusError else extras.statusInactive,
                        pulse = state.voice.isListening
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Foreground-only microphone capture. Nirvana Space never listens in the background.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textSecondary
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    PulsingMicButton(
                        isListening = state.voice.isListening,
                        rmsLevel = state.voice.rmsLevel,
                        onClick = {
                            if (PermissionHelper.hasRecordAudio(context)) {
                                viewModel.toggleListening()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val transcript = state.voice.partialTranscript.ifBlank { state.voice.finalTranscript }
                        Text(
                            text = if (transcript.isNotBlank()) transcript else "Tap microphone to dictate text",
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (transcript.isNotBlank()) MaterialTheme.colorScheme.onSurface else extras.textTertiary
                        )
                        state.voice.statusMessage?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = extras.textSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.launchAssistant(context as? Activity) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(100.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Default Assistant")
                    }
                    if (state.voice.finalTranscript.isNotBlank() ||
                        state.voice.partialTranscript.isNotBlank() ||
                        state.voice.statusMessage != null
                    ) {
                        TextButton(onClick = { viewModel.clearTranscript() }) {
                            Text("Clear")
                        }
                    }
                }
            }
        }

        item(key = "tts") {
            var draggingVol by remember { mutableStateOf(false) }
            var sliderVol by remember { mutableFloatStateOf(state.settings.announcementVolume) }
            LaunchedEffect(state.settings.announcementVolume, draggingVol) {
                if (!draggingVol) sliderVol = state.settings.announcementVolume
            }

            var draggingRate by remember { mutableStateOf(false) }
            var sliderRate by remember { mutableFloatStateOf(state.settings.voiceSpeechRate) }
            LaunchedEffect(state.settings.voiceSpeechRate, draggingRate) {
                if (!draggingRate) sliderRate = state.settings.voiceSpeechRate
            }

            NirvanaCard(cornerRadius = 26.dp) {
                Text("Voice Feedback (TTS)", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = ttsInput,
                    onValueChange = { ttsInput = it },
                    label = { Text("Announcement preview text") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Language", style = MaterialTheme.typography.bodyMedium)
                    Box {
                        val activeLabel = state.availableLanguages
                            .firstOrNull { it.first == state.settings.voiceLanguageTag }?.second
                            ?: state.settings.voiceLanguageTag
                        TextButton(
                            onClick = { langExpanded = true },
                            modifier = Modifier.semantics { stateDescription = "Voice language: $activeLabel" }
                        ) {
                            Text(activeLabel, color = extras.accent)
                        }
                        DropdownMenu(expanded = langExpanded, onDismissRequest = { langExpanded = false }) {
                            state.availableLanguages.forEach { (tag, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        langExpanded = false
                                        viewModel.setLanguage(tag)
                                    }
                                )
                            }
                        }
                    }
                }
                Text(
                    "Announcement volume: ${(sliderVol * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textSecondary
                )
                Slider(
                    value = sliderVol,
                    onValueChange = {
                        draggingVol = true
                        sliderVol = it
                    },
                    onValueChangeFinished = {
                        viewModel.setAnnouncementVolume(sliderVol)
                        draggingVol = false
                    },
                    valueRange = 0.1f..1.0f,
                    modifier = Modifier.semantics {
                        contentDescription = "Announcement volume"
                        stateDescription = "${(sliderVol * 100).toInt()} percent"
                    }
                )
                Text(
                    "Speech rate: ${"%.1f".format(sliderRate)}x",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textSecondary
                )
                Slider(
                    value = sliderRate,
                    onValueChange = {
                        draggingRate = true
                        sliderRate = it
                    },
                    onValueChangeFinished = {
                        viewModel.setSpeechRate(sliderRate)
                        draggingRate = false
                    },
                    valueRange = 0.6f..1.8f,
                    modifier = Modifier.semantics {
                        contentDescription = "Speech rate"
                        stateDescription = "${"%.1f".format(sliderRate)} times"
                    }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = state.settings.duckMediaDuringAnnouncement,
                            role = Role.Switch,
                            onValueChange = { viewModel.setDuckMedia(it) }
                        )
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Duck media during speech", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = state.settings.duckMediaDuringAnnouncement, onCheckedChange = null)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = state.settings.respectDnd,
                            role = Role.Switch,
                            onValueChange = { viewModel.setRespectDnd(it) }
                        )
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Respect Do Not Disturb", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = state.settings.respectDnd, onCheckedChange = null)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { viewModel.speakText(ttsInput) },
                        shape = RoundedCornerShape(100.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.accent,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Test Voice")
                    }
                    if (state.isSpeaking) {
                        OutlinedButton(
                            onClick = { viewModel.stopSpeaking() },
                            shape = RoundedCornerShape(100.dp)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Stop")
                        }
                    }
                }
            }
        }

        item(key = "caller_announcements") {
            NirvanaCard(cornerRadius = 26.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = null, tint = extras.accent, modifier = Modifier.size(20.dp))
                        Text("Caller Announcements", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusPill(
                        label = if (hasCallerIdRole) "Caller ID On" else "Role Needed",
                        dotColor = if (hasCallerIdRole) extras.statusConnected else extras.statusWarning
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (hasCallerIdRole) {
                        "Caller ID access is active. Incoming calls will announce contact names or pronounce phone numbers clearly (calls are never blocked)."
                    } else {
                        "On Android 12–17, grant the Caller ID & Spam role so Nirvana Space can read the real incoming phone number and contact name (never blocks calls)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textSecondary
                )
                if (!hasCallerIdRole) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            val roleIntent = PermissionHelper.createCallScreeningRoleIntent(context)
                            if (roleIntent != null) {
                                callerIdRoleLauncher.launch(roleIntent)
                            } else {
                                viewModel.setActionMessage("Caller ID role is unavailable on this device.")
                            }
                        },
                        shape = RoundedCornerShape(100.dp)
                    ) {
                        Text("Enable Caller ID Access")
                    }
                }
                Spacer(Modifier.height(8.dp))
                CallerAnnouncementMode.entries.forEach { mode ->
                    val selected = state.settings.callerAnnouncementMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = {
                                    when (mode) {
                                        CallerAnnouncementMode.OFF -> viewModel.setCallerMode(mode)
                                        CallerAnnouncementMode.CALLER_NAME -> {
                                            val needed = mutableListOf<String>()
                                            if (!PermissionHelper.hasReadPhoneState(context)) needed.add(Manifest.permission.READ_PHONE_STATE)
                                            if (!PermissionHelper.hasReadContacts(context)) needed.add(Manifest.permission.READ_CONTACTS)
                                            if (needed.isNotEmpty()) {
                                                pendingCallerMode = mode
                                                phonePermissionLauncher.launch(needed.toTypedArray())
                                            } else {
                                                viewModel.setCallerMode(mode)
                                            }
                                        }
                                        CallerAnnouncementMode.PHONE_NUMBER,
                                        CallerAnnouncementMode.GENERIC_ALERT -> {
                                            if (!PermissionHelper.hasReadPhoneState(context)) {
                                                pendingCallerMode = mode
                                                phonePermissionLauncher.launch(arrayOf(Manifest.permission.READ_PHONE_STATE))
                                            } else {
                                                viewModel.setCallerMode(mode)
                                            }
                                        }
                                    }
                                }
                            )
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Spacer(Modifier.size(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mode.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(mode.description, style = MaterialTheme.typography.bodySmall, color = extras.textTertiary)
                        }
                    }
                }
            }
        }

        item(key = "notif_header") {
            NirvanaCard(cornerRadius = 26.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = extras.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Notification Reader", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusPill(
                        label = if (hasListenerAccess) "Granted" else "Locked",
                        dotColor = if (hasListenerAccess) extras.statusConnected else extras.statusWarning
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Reads notification title and text only for apps you select below when headphones are connected.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.textSecondary
                )
                Spacer(Modifier.height(10.dp))
                if (!hasListenerAccess) {
                    OutlinedButton(
                        onClick = { PermissionHelper.openNotificationListenerSettings(context) },
                        shape = RoundedCornerShape(100.dp)
                    ) {
                        Text("Enable Notification Access")
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = state.settings.notificationAnnouncementsEnabled,
                                role = Role.Switch,
                                onValueChange = { viewModel.setNotificationAnnouncements(it) }
                            )
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Announce selected apps", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = state.settings.notificationAnnouncementsEnabled, onCheckedChange = null)
                    }
                }
            }
        }

        if (hasListenerAccess && state.settings.notificationAnnouncementsEnabled) {
            items(state.selectableApps.take(25), key = { "app_${it.packageName}" }) { app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = app.isSelected,
                            role = Role.Checkbox,
                            onValueChange = { checked -> viewModel.toggleAppPackage(app.packageName, checked) }
                        )
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = app.isSelected, onCheckedChange = null)
                    Spacer(Modifier.size(10.dp))
                    Text(app.label, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun PulsingMicButton(
    isListening: Boolean,
    rmsLevel: Float,
    onClick: () -> Unit
) {
    val extras = NirvanaTheme.extras
    val micScaleState = animateFloatAsState(
        targetValue = if (isListening) 1.08f + rmsLevel * 0.14f else 1f,
        label = "mic_scale"
    )
    FilledIconButton(
        onClick = onClick,
        modifier = Modifier
            .size(62.dp)
            .graphicsLayer {
                scaleX = micScaleState.value
                scaleY = micScaleState.value
            },
        shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (isListening) extras.statusError else extras.accent,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Icon(
            if (isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
            contentDescription = if (isListening) "Stop listening" else "Start voice input",
            modifier = Modifier.size(28.dp)
        )
    }
}
