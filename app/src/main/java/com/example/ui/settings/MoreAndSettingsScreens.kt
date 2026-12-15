package com.example.ui.settings

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.backup.BackupInspectResult
import com.example.core.backup.BackupPreviewSummary
import com.example.core.backup.StagedBackupPayload
import com.example.core.firebase.FirestoreErrorKind
import com.example.core.localization.AppLanguage
import com.example.core.localization.appString
import com.example.core.model.MeasurementUnit
import com.example.data.repository.SyncBadgeState
import com.example.ui.NoolViewModel
import com.example.ui.components.NoolCard
import com.example.ui.components.NoolTopBar
import com.example.ui.theme.LocalNoolColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun MoreScreen(
    onOpenMeasurements: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenPayments: () -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHelp: () -> Unit
) {
    Scaffold(
        topBar = { NoolTopBar(title = appString(R.string.more_title)) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                MoreMenuItem(
                    icon = Icons.Default.Straighten,
                    title = appString(R.string.measurements_title),
                    testTag = "more_measurements",
                    onClick = onOpenMeasurements
                )
            }
            item {
                MoreMenuItem(
                    icon = Icons.Default.Checkroom,
                    title = appString(R.string.templates_title),
                    testTag = "more_templates",
                    onClick = onOpenTemplates
                )
            }
            item {
                MoreMenuItem(
                    icon = Icons.Default.Payments,
                    title = appString(R.string.payments_title),
                    testTag = "more_payments",
                    onClick = onOpenPayments
                )
            }
            item {
                MoreMenuItem(
                    icon = Icons.Default.Receipt,
                    title = appString(R.string.expenses_title),
                    testTag = "more_expenses",
                    onClick = onOpenExpenses
                )
            }
            item {
                MoreMenuItem(
                    icon = Icons.Default.BarChart,
                    title = appString(R.string.reports_title),
                    testTag = "more_reports",
                    onClick = onOpenReports
                )
            }
            item {
                MoreMenuItem(
                    icon = Icons.Default.Backup,
                    title = appString(R.string.backup_title),
                    testTag = "more_backup",
                    onClick = onOpenBackup
                )
            }
            item {
                MoreMenuItem(
                    icon = Icons.Default.Settings,
                    title = appString(R.string.settings_title),
                    testTag = "more_settings",
                    onClick = onOpenSettings
                )
            }
            item {
                MoreMenuItem(
                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                    title = appString(R.string.help_title),
                    testTag = "more_help",
                    onClick = onOpenHelp
                )
            }
        }
    }
}

@Composable
private fun MoreMenuItem(
    icon: ImageVector,
    title: String,
    testTag: String,
    onClick: () -> Unit
) {
    NoolCard(
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(14.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: NoolViewModel,
    onBack: () -> Unit,
    onSignOut: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }

    var tailorName by rememberSaveable(prefs.tailorName) { mutableStateOf(prefs.tailorName) }
    var capacityText by rememberSaveable(prefs.dailyCapacityMinutes) {
        mutableStateOf(prefs.dailyCapacityMinutes.toString())
    }
    var oldDaysText by rememberSaveable(prefs.oldMeasurementWarningDays) {
        mutableStateOf(prefs.oldMeasurementWarningDays.toString())
    }
    var dayBeforeHourText by rememberSaveable(prefs.reminderDayBeforeHour) {
        mutableStateOf(prefs.reminderDayBeforeHour.toString())
    }
    var dueDayHourText by rememberSaveable(prefs.reminderDueDayHour) {
        mutableStateOf(prefs.reminderDueDayHour.toString())
    }

    val notifDeniedText = appString(R.string.reminder_permission_denied)
    val lockUnavailableText = appString(R.string.settings_app_lock_unavailable)

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.updateReminders(true, prefs.reminderDayBeforeHour, prefs.reminderDueDayHour)
        } else {
            viewModel.updateReminders(false, prefs.reminderDayBeforeHour, prefs.reminderDueDayHour)
            scope.launch { snackbarHostState.showSnackbar(notifDeniedText) }
        }
    }

    val dayLabels = if (prefs.language == AppLanguage.MALAYALAM) {
        listOf(1 to "തിങ്കൾ", 2 to "ചൊവ്വ", 3 to "ബുധൻ", 4 to "വ്യാഴം", 5 to "വെള്ളി", 6 to "ശനി", 7 to "ഞായർ")
    } else {
        listOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun")
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { NoolTopBar(title = appString(R.string.settings_title), onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Signed-in Google Account & Safe Sign-Out
            item {
                NoolCard(containerColor = LocalNoolColors.current.sageTint) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = appString(R.string.auth_account_section),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = viewModel.ownerDisplayName?.takeIf { it.isNotBlank() }
                                    ?: viewModel.ownerEmail ?: viewModel.ownerUid,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (!viewModel.ownerEmail.isNullOrBlank()) {
                                Text(
                                    text = viewModel.ownerEmail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showSignOutDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("settings_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(appString(R.string.auth_sign_out))
                    }
                }
            }

            // Language
            item {
                NoolCard {
                    Text(appString(R.string.settings_language), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = prefs.language == AppLanguage.MALAYALAM,
                            onClick = { viewModel.setLanguage(AppLanguage.MALAYALAM) },
                            label = { Text("മലയാളം") },
                            modifier = Modifier.testTag("settings_lang_ml")
                        )
                        FilterChip(
                            selected = prefs.language == AppLanguage.ENGLISH,
                            onClick = { viewModel.setLanguage(AppLanguage.ENGLISH) },
                            label = { Text("English") },
                            modifier = Modifier.testTag("settings_lang_en")
                        )
                    }
                }
            }

            // Tailor name
            item {
                NoolCard {
                    OutlinedTextField(
                        value = tailorName,
                        onValueChange = { tailorName = it },
                        label = { Text(appString(R.string.onboarding_tailor_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { viewModel.updateTailorName(tailorName) }) {
                        Text(appString(R.string.action_save))
                    }
                }
            }

            // Appearance & Measurement Units
            item {
                NoolCard {
                    Text(appString(R.string.settings_appearance), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "SYSTEM" to appString(R.string.settings_theme_system),
                            "LIGHT" to appString(R.string.settings_theme_light),
                            "DARK" to appString(R.string.settings_theme_dark)
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = prefs.themeMode == mode,
                                onClick = { viewModel.updateThemeMode(mode) },
                                label = { Text(label) }
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(appString(R.string.settings_units), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = prefs.defaultUnit == MeasurementUnit.INCHES,
                            onClick = { viewModel.updateDefaultUnit(MeasurementUnit.INCHES) },
                            label = { Text(appString(R.string.measurements_unit_inches)) }
                        )
                        FilterChip(
                            selected = prefs.defaultUnit == MeasurementUnit.CM,
                            onClick = { viewModel.updateDefaultUnit(MeasurementUnit.CM) },
                            label = { Text(appString(R.string.measurements_unit_cm)) }
                        )
                    }
                }
            }

            // Reminders
            item {
                NoolCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = appString(R.string.settings_reminders_enabled),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = prefs.remindersEnabled,
                            onCheckedChange = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        viewModel.updateReminders(true, prefs.reminderDayBeforeHour, prefs.reminderDueDayHour)
                                    } else {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                } else {
                                    viewModel.updateReminders(enable, prefs.reminderDayBeforeHour, prefs.reminderDueDayHour)
                                }
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = dayBeforeHourText,
                            onValueChange = { dayBeforeHourText = it.filter(Char::isDigit).take(2) },
                            label = { Text(appString(R.string.settings_reminder_day_before)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dueDayHourText,
                            onValueChange = { dueDayHourText = it.filter(Char::isDigit).take(2) },
                            label = { Text(appString(R.string.settings_reminder_due_day)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        val h1 = (dayBeforeHourText.toIntOrNull() ?: 18).coerceIn(0, 23)
                        val h2 = (dueDayHourText.toIntOrNull() ?: 8).coerceIn(0, 23)
                        viewModel.updateReminders(prefs.remindersEnabled, h1, h2)
                    }) { Text(appString(R.string.action_save)) }
                }
            }

            // Working Schedule & Old Measurement Warning
            item {
                NoolCard {
                    Text(appString(R.string.settings_workload), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    val currentDays = prefs.workingDaySet()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        dayLabels.forEach { (num, label) ->
                            val selected = num in currentDays
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val updated = if (selected) currentDays - num else currentDays + num
                                    if (updated.isNotEmpty()) {
                                        viewModel.updateWorkingSchedule(
                                            updated.sorted().joinToString(","),
                                            prefs.dailyCapacityMinutes
                                        )
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = capacityText,
                        onValueChange = { capacityText = it.filter(Char::isDigit) },
                        label = { Text(appString(R.string.settings_daily_minutes)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = oldDaysText,
                        onValueChange = { oldDaysText = it.filter(Char::isDigit) },
                        label = { Text(appString(R.string.settings_old_measurement_days)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        viewModel.updateWorkingSchedule(
                            prefs.workingDaysCsv,
                            capacityText.toIntOrNull() ?: 300
                        )
                        viewModel.updateOldMeasurementWarningDays(oldDaysText.toIntOrNull() ?: 180)
                    }) { Text(appString(R.string.action_save)) }
                }
            }

            // Optional App Lock using device credentials
            item {
                NoolCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(appString(R.string.settings_app_lock), style = MaterialTheme.typography.titleMedium)
                            Text(
                                appString(R.string.settings_app_lock_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = prefs.appLockEnabled,
                            onCheckedChange = { enable ->
                                val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
                                if (enable && !km.isDeviceSecure) {
                                    scope.launch { snackbarHostState.showSnackbar(lockUnavailableText) }
                                } else {
                                    viewModel.updateAppLockEnabled(enable)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text(appString(R.string.auth_sign_out_title)) },
            text = {
                Text(
                    if (syncStatus.hasPendingWrites) {
                        appString(R.string.auth_sign_out_unsynced_warning)
                    } else {
                        appString(R.string.auth_sign_out_body)
                    }
                )
            },
            confirmButton = {
                Button(onClick = {
                    showSignOutDialog = false
                    onSignOut()
                }) {
                    Text(
                        if (syncStatus.hasPendingWrites) {
                            appString(R.string.auth_sign_out_anyway)
                        } else {
                            appString(R.string.auth_sign_out)
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text(appString(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
fun BackupRestoreScreen(
    viewModel: NoolViewModel,
    onBack: () -> Unit
) {
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val legacyPreview by viewModel.legacyMigrationPreview.collectAsStateWithLifecycle()
    val localPhotoCount by viewModel.localPhotoCount.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var exportPassword by rememberSaveable { mutableStateOf("") }
    var pendingExportEncrypted by rememberSaveable { mutableStateOf(true) }
    var showUnencryptedWarning by rememberSaveable { mutableStateOf(false) }
    var refreshingSync by remember { mutableStateOf(false) }
    var migratingLegacy by remember { mutableStateOf(false) }
    var importingBackup by remember { mutableStateOf(false) }
    var importProcessed by remember { mutableIntStateOf(0) }
    var importTotal by remember { mutableIntStateOf(0) }

    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var showRestorePasswordDialog by remember { mutableStateOf(false) }
    var restorePasswordInput by remember { mutableStateOf("") }
    var pendingRestoreSummary by remember { mutableStateOf<Pair<BackupPreviewSummary, StagedBackupPayload>?>(null) }

    val backupOkMsg = appString(R.string.backup_success)
    val restoreOkMsg = appString(R.string.backup_restore_success)
    val corruptMsg = appString(R.string.backup_error_corrupt)
    val wrongPwdMsg = appString(R.string.backup_error_wrong_password)
    val importOnlineMsg = appString(R.string.import_online_required)
    val migrationFailedMsg = appString(R.string.migration_failed)
    val syncNeverLabel = appString(R.string.sync_never)

    val formattedLastSync = remember(syncStatus.lastConfirmedSyncMillis, syncNeverLabel) {
        syncStatus.lastConfirmedSyncMillis?.let { millis ->
            DateTimeFormatter.ofPattern("dd MMM, hh:mm a")
                .withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(millis))
        } ?: syncNeverLabel
    }

    val createBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val pwd = if (pendingExportEncrypted) exportPassword.trim() else null
                val res = viewModel.exportBackup(uri, pwd)
                snackbarHostState.showSnackbar(
                    if (res.isSuccess) backupOkMsg else corruptMsg
                )
            }
        }
    }

    fun inspectSelectedBackup(uri: Uri, password: String?) {
        scope.launch {
            when (val res = viewModel.inspectBackup(uri, password)) {
                is BackupInspectResult.NeedsPassword -> {
                    restoreUri = uri
                    restorePasswordInput = ""
                    showRestorePasswordDialog = true
                }
                is BackupInspectResult.Ready -> {
                    showRestorePasswordDialog = false
                    pendingRestoreSummary = res.summary to res.staged
                }
                is BackupInspectResult.Error -> {
                    showRestorePasswordDialog = false
                    snackbarHostState.showSnackbar(
                        if (res.code == "WRONG_PASSWORD") wrongPwdMsg else corruptMsg
                    )
                }
            }
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            restoreUri = uri
            inspectSelectedBackup(uri, null)
        }
    }

    val migrationSuccessTemplate = appString(R.string.migration_success, 0)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { NoolTopBar(title = appString(R.string.backup_title), onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Cloud Sync Status Card
            item {
                val (badgeIcon, badgeLabel) = when (syncStatus.badge) {
                    SyncBadgeState.SYNCED -> Icons.Default.CloudDone to appString(R.string.sync_status_synced)
                    SyncBadgeState.PENDING_SYNC -> Icons.Default.CloudSync to appString(R.string.sync_status_pending)
                    SyncBadgeState.OFFLINE -> Icons.Default.CloudOff to appString(R.string.sync_status_offline)
                    SyncBadgeState.SYNC_ERROR -> Icons.Default.SyncProblem to appString(R.string.sync_status_error)
                }
                val cardTint = when (syncStatus.badge) {
                    SyncBadgeState.SYNCED -> LocalNoolColors.current.sageTint
                    SyncBadgeState.SYNC_ERROR -> LocalNoolColors.current.overdueTint
                    else -> LocalNoolColors.current.sandTint
                }
                NoolCard(containerColor = cardTint) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(badgeIcon, contentDescription = badgeLabel, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = viewModel.ownerEmail ?: viewModel.ownerDisplayName ?: viewModel.ownerUid,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = appString(R.string.sync_last_confirmed, formattedLastSync),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = appString(R.string.sync_local_photos_label, localPhotoCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (syncStatus.lastErrorKind != null) {
                        Spacer(Modifier.height(6.dp))
                        val errText = when (syncStatus.lastErrorKind) {
                            FirestoreErrorKind.QUOTA_EXCEEDED -> appString(R.string.sync_error_quota)
                            FirestoreErrorKind.PERMISSION_DENIED -> appString(R.string.sync_error_permission)
                            FirestoreErrorKind.CONFLICT_OR_PRECONDITION -> appString(R.string.sync_error_conflict)
                            else -> syncStatus.lastErrorMessage ?: appString(R.string.sync_status_error)
                        }
                        Text(
                            text = errText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            if (refreshingSync) return@OutlinedButton
                            refreshingSync = true
                            scope.launch {
                                viewModel.refreshSync()
                                viewModel.refreshLocalPhotoCount()
                                refreshingSync = false
                            }
                        },
                        enabled = !refreshingSync,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 46.dp)
                            .testTag("sync_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(appString(R.string.sync_refresh_now))
                    }
                }
            }

            // Explicit One-Time Legacy Room-to-Cloud Migration Card (only shown if previous local records exist)
            if (legacyPreview != null && legacyPreview!!.hasLegacyData) {
                val preview = legacyPreview!!
                item {
                    NoolCard(containerColor = LocalNoolColors.current.lavenderTint) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = appString(R.string.migration_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = appString(R.string.migration_body, preview.customerCount, preview.orderCount),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                if (migratingLegacy) return@Button
                                migratingLegacy = true
                                scope.launch {
                                    val res = viewModel.runLegacyRoomMigration()
                                    migratingLegacy = false
                                    if (res.isSuccess) {
                                        val count = res.getOrNull()?.importedCount ?: 0
                                        snackbarHostState.showSnackbar(
                                            migrationSuccessTemplate.replace("0", count.toString())
                                        )
                                    } else {
                                        snackbarHostState.showSnackbar(migrationFailedMsg)
                                    }
                                }
                            },
                            enabled = !migratingLegacy && syncStatus.isOnline,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("legacy_migration_button")
                        ) {
                            Text(appString(R.string.migration_button))
                        }
                    }
                }
            }

            item {
                NoolCard(containerColor = LocalNoolColors.current.sandTint) {
                    Text(
                        text = appString(R.string.backup_privacy_notice),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            item {
                val isServerConfirmed = syncStatus.badge == SyncBadgeState.SYNCED &&
                    !syncStatus.hasPendingWrites && !syncStatus.isShowingCachedData
                NoolCard {
                    Text(appString(R.string.backup_create_encrypted), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isServerConfirmed) {
                            appString(R.string.backup_export_scope_server)
                        } else {
                            appString(R.string.backup_export_scope_cache)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = exportPassword,
                        onValueChange = { exportPassword = it },
                        label = { Text(appString(R.string.backup_password_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_password_input")
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            pendingExportEncrypted = true
                            createBackupLauncher.launch("nool_backup_${LocalDate.now()}.noolbak")
                        },
                        enabled = exportPassword.trim().length >= 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 50.dp)
                            .testTag("create_encrypted_backup_button")
                    ) {
                        Text(appString(R.string.backup_create_encrypted))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showUnencryptedWarning = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("create_unencrypted_backup_button")
                    ) {
                        Text(appString(R.string.backup_create_unencrypted))
                    }
                }
            }

            item {
                NoolCard {
                    Text(appString(R.string.backup_restore_button), style = MaterialTheme.typography.titleMedium)
                    if (importingBackup) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = {
                                if (importTotal > 0) importProcessed.toFloat() / importTotal.toFloat() else 0f
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = appString(R.string.import_progress_label, importProcessed, importTotal),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { openBackupLauncher.launch(arrayOf("*/*")) },
                        enabled = !importingBackup,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 50.dp)
                            .testTag("restore_backup_button")
                    ) {
                        Text(appString(R.string.backup_restore_button))
                    }
                }
            }
        }
    }

    if (showUnencryptedWarning) {
        AlertDialog(
            onDismissRequest = { showUnencryptedWarning = false },
            title = { Text(appString(R.string.backup_unencrypted_warning_title)) },
            text = { Text(appString(R.string.backup_unencrypted_warning_body)) },
            confirmButton = {
                Button(onClick = {
                    showUnencryptedWarning = false
                    pendingExportEncrypted = false
                    createBackupLauncher.launch("nool_backup_${LocalDate.now()}.zip")
                }) { Text(appString(R.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showUnencryptedWarning = false }) { Text(appString(R.string.action_cancel)) }
            }
        )
    }

    if (showRestorePasswordDialog && restoreUri != null) {
        AlertDialog(
            onDismissRequest = { showRestorePasswordDialog = false },
            title = { Text(appString(R.string.backup_restore_button)) },
            text = {
                OutlinedTextField(
                    value = restorePasswordInput,
                    onValueChange = { restorePasswordInput = it },
                    label = { Text(appString(R.string.backup_restore_password_prompt)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { inspectSelectedBackup(restoreUri!!, restorePasswordInput) }) {
                    Text(appString(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestorePasswordDialog = false }) { Text(appString(R.string.action_cancel)) }
            }
        )
    }

    if (pendingRestoreSummary != null) {
        val (summary, staged) = pendingRestoreSummary!!
        AlertDialog(
            onDismissRequest = { pendingRestoreSummary = null },
            title = { Text(appString(R.string.backup_restore_summary_title)) },
            text = {
                Text(
                    appString(
                        R.string.backup_restore_summary_body,
                        summary.customerCount,
                        summary.orderCount,
                        summary.paymentCount,
                        summary.expenseCount,
                        summary.imageCount
                    )
                )
            },
            confirmButton = {
                Button(onClick = {
                    pendingRestoreSummary = null
                    importingBackup = true
                    importProcessed = 0
                    importTotal = summary.customerCount + summary.orderCount + summary.paymentCount + summary.expenseCount
                    scope.launch {
                        val res = viewModel.importBackupToCloud(staged) { done, total ->
                            importProcessed = done
                            importTotal = total
                        }
                        importingBackup = false
                        val msg = when {
                            res.isSuccess -> restoreOkMsg
                            res.exceptionOrNull()?.message == "ONLINE_REQUIRED" -> importOnlineMsg
                            else -> corruptMsg
                        }
                        snackbarHostState.showSnackbar(msg)
                    }
                }) { Text(appString(R.string.action_restore)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreSummary = null }) { Text(appString(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
fun HelpScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = { NoolTopBar(title = appString(R.string.help_title), onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                NoolCard(containerColor = LocalNoolColors.current.sageTint) {
                    Text(appString(R.string.app_name), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(appString(R.string.app_tagline), style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                NoolCard {
                    Text(appString(R.string.help_offline_heading), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(appString(R.string.help_offline_body), style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                NoolCard {
                    Text(appString(R.string.help_cloth_tag_heading), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(appString(R.string.help_cloth_tag_body), style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                NoolCard {
                    Text(appString(R.string.help_backup_heading), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(appString(R.string.help_backup_body), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
