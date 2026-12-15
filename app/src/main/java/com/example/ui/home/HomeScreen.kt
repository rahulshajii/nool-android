package com.example.ui.home

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.localization.AppLanguage
import com.example.core.localization.LocalAppLanguage
import com.example.core.localization.appString
import com.example.core.model.DateUtils
import com.example.core.money.MoneyUtils
import com.example.core.sharing.DailyAudioSummary
import com.example.data.repository.OrderItemDetail
import com.example.data.repository.OrderSummaryModel
import com.example.data.repository.SyncBadgeState
import com.example.domain.usecase.ParsedVoiceOrder
import com.example.domain.usecase.VoiceOrderParser
import com.example.ui.NoolViewModel
import com.example.ui.components.ItemStatusPill
import com.example.ui.components.NoolCard
import com.example.ui.components.NoolEmptyState
import com.example.ui.components.OrderStatusPill
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.SectionHeader
import com.example.ui.components.localizedName
import com.example.ui.theme.LocalNoolColors
import kotlinx.coroutines.launch
import java.time.LocalTime

@Composable
fun HomeScreen(
    viewModel: NoolViewModel,
    onNewOrder: () -> Unit,
    onOpenOrdersWithFilter: (String) -> Unit,
    onOpenCustomers: () -> Unit,
    onOpenMeasurements: () -> Unit,
    onOpenOrderDetail: (String) -> Unit,
    onOpenPayments: () -> Unit,
    onOpenSyncBackup: () -> Unit,
    onVoiceOrderParsed: (ParsedVoiceOrder) -> Unit
) {
    val metrics by viewModel.dashboardMetrics.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val lang = LocalAppLanguage.current
    val noolColors = LocalNoolColors.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val audioSummary = remember { DailyAudioSummary(context) }
    DisposableEffect(Unit) {
        onDispose { audioSummary.release() }
    }

    val speechAvailable = remember { SpeechRecognizer.isRecognitionAvailable(context) }
    var showVoiceDialog by rememberSaveable { mutableStateOf(false) }

    val hour = LocalTime.now().hour
    val greetingBase = when {
        hour < 12 -> appString(R.string.greeting_morning)
        hour < 17 -> appString(R.string.greeting_afternoon)
        else -> appString(R.string.greeting_evening)
    }
    val greeting = if (prefs.tailorName.isNotBlank()) "$greetingBase, ${prefs.tailorName}" else greetingBase
    val ttsUnavailableMsg = appString(R.string.tts_unavailable)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNewOrder,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("home_new_order_fab")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(appString(R.string.action_new_order), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Warm Tailor's Notebook Greeting Banner
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.86f)
                                    )
                                )
                            )
                            .padding(18.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = greeting,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = DateUtils.formatHeaderDate(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        audioSummary.speakDailySummary(
                                            language = lang,
                                            dueTodayCount = metrics.itemsDueTodayCount,
                                            overdueCount = metrics.overdueItemsCount,
                                            readyCount = metrics.readyItemsCount
                                        ) { spoken, fallbackText ->
                                            scope.launch {
                                                val msg = if (spoken) fallbackText else "$ttsUnavailableMsg $fallbackText"
                                                snackbarHostState.showSnackbar(msg)
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f))
                                        .testTag("home_speak_summary_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = appString(R.string.dashboard_action_speak_summary),
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = appString(
                                        R.string.dashboard_daily_summary,
                                        metrics.itemsDueTodayCount,
                                        metrics.overdueItemsCount,
                                        metrics.readyItemsCount
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            val (syncIcon, syncLabel) = when (syncStatus.badge) {
                                SyncBadgeState.SYNCED -> Icons.Default.CloudDone to appString(R.string.sync_status_synced)
                                SyncBadgeState.PENDING_SYNC -> Icons.Default.CloudSync to appString(R.string.sync_status_pending)
                                SyncBadgeState.OFFLINE -> Icons.Default.CloudOff to appString(R.string.sync_status_offline)
                                SyncBadgeState.SYNC_ERROR -> Icons.Default.SyncProblem to appString(R.string.sync_status_error)
                            }
                            Surface(
                                onClick = onOpenSyncBackup,
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.20f),
                                modifier = Modifier.testTag("home_sync_status_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = syncIcon,
                                        contentDescription = syncLabel,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = syncLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live 2x2 Metric Cards
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DashboardMetricCard(
                            label = appString(R.string.dashboard_active_orders),
                            value = metrics.activeOrdersCount.toString(),
                            containerColor = noolColors.sageTint,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("metric_active_orders"),
                            onClick = { onOpenOrdersWithFilter("IN_PROGRESS") }
                        )
                        DashboardMetricCard(
                            label = appString(R.string.dashboard_due_today),
                            value = metrics.itemsDueTodayCount.toString(),
                            containerColor = noolColors.sandTint,
                            accentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("metric_due_today"),
                            onClick = { onOpenOrdersWithFilter("ALL") }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DashboardMetricCard(
                            label = appString(R.string.dashboard_ready_items),
                            value = metrics.readyItemsCount.toString(),
                            containerColor = noolColors.lavenderTint,
                            accentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("metric_ready_items"),
                            onClick = { onOpenOrdersWithFilter("READY") }
                        )
                        DashboardMetricCard(
                            label = appString(R.string.dashboard_outstanding),
                            value = MoneyUtils.formatRupees(metrics.totalOutstandingPaise),
                            containerColor = if (metrics.totalOutstandingPaise > 0L) noolColors.overdueTint else noolColors.sageTint,
                            accentColor = if (metrics.totalOutstandingPaise > 0L) noolColors.overdueText else MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("metric_outstanding"),
                            onClick = onOpenPayments
                        )
                    }
                }
            }

            // Quick Actions Row
            item {
                Text(
                    text = appString(R.string.dashboard_quick_actions),
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Default.People,
                        label = appString(R.string.nav_customers),
                        onClick = onOpenCustomers,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_action_customers")
                    )
                    QuickActionTile(
                        icon = Icons.Default.Straighten,
                        label = appString(R.string.dashboard_action_measurements),
                        onClick = onOpenMeasurements,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_action_measurements")
                    )
                    if (speechAvailable) {
                        QuickActionTile(
                            icon = Icons.Default.Mic,
                            label = appString(R.string.dashboard_action_voice),
                            onClick = { showVoiceDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_action_voice")
                        )
                    }
                }
            }

            // Empty first-time state when no orders exist yet
            if (metrics.recentOrders.isEmpty()) {
                item {
                    NoolEmptyState(
                        icon = Icons.Default.Checkroom,
                        title = appString(R.string.dashboard_empty_title),
                        subtitle = appString(R.string.dashboard_empty_subtitle),
                        actionLabel = appString(R.string.action_new_order),
                        onAction = onNewOrder
                    )
                }
            } else {
                // Overdue Section (always highlighted when present)
                if (metrics.overdueItems.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "${appString(R.string.dashboard_overdue_section)} (${metrics.overdueItems.size})",
                            actionLabel = appString(R.string.action_view_all),
                            onAction = { onOpenOrdersWithFilter("OVERDUE") }
                        )
                    }
                    items(metrics.overdueItems.take(4), key = { "ov_${it.second.item.id}" }) { (order, item) ->
                        DeliveryItemRowCard(
                            order = order,
                            item = item,
                            containerColor = noolColors.overdueTint.copy(alpha = 0.5f),
                            onClick = { onOpenOrderDetail(order.order.id) }
                        )
                    }
                }

                // Today's Deliveries
                item {
                    SectionHeader(
                        title = "${appString(R.string.dashboard_today_section)} (${metrics.todayItems.size})"
                    )
                }
                if (metrics.todayItems.isEmpty()) {
                    item {
                        NoolCard {
                            Text(
                                text = appString(R.string.dashboard_no_due_today),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(metrics.todayItems, key = { "td_${it.second.item.id}" }) { (order, item) ->
                        DeliveryItemRowCard(
                            order = order,
                            item = item,
                            containerColor = MaterialTheme.colorScheme.surface,
                            onClick = { onOpenOrderDetail(order.order.id) }
                        )
                    }
                }

                // Recent Orders
                item {
                    SectionHeader(
                        title = appString(R.string.dashboard_recent_orders),
                        actionLabel = appString(R.string.action_view_all),
                        onAction = { onOpenOrdersWithFilter("ALL") }
                    )
                }
                items(metrics.recentOrders, key = { "rec_${it.order.id}" }) { summary ->
                    NoolCard(onClick = { onOpenOrderDetail(summary.order.id) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = summary.customer?.name ?: "",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${summary.order.orderNumber} • ${summary.items.joinToString(", ") { "${it.item.quantity} ${it.garmentType.localizedName(lang)}" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            OrderStatusPill(summary.aggregateStatus, summary.isOverdue)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = MoneyUtils.formatRupees(summary.finance.effectiveTotalPaise),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            PaymentStatusPill(summary.finance.paymentStatus)
                        }
                    }
                }
            }
        }
    }

    if (showVoiceDialog) {
        VoiceOrderDialog(
            language = lang,
            onDismiss = { showVoiceDialog = false },
            onApply = { parsed ->
                showVoiceDialog = false
                onVoiceOrderParsed(parsed)
            }
        )
    }
}

@Composable
private fun DashboardMetricCard(
    label: String,
    value: String,
    containerColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    NoolCard(
        modifier = modifier,
        containerColor = containerColor,
        onClick = onClick
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    NoolCard(
        modifier = modifier,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DeliveryItemRowCard(
    order: OrderSummaryModel,
    item: OrderItemDetail,
    containerColor: Color,
    onClick: () -> Unit
) {
    NoolCard(
        containerColor = containerColor,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${order.customer?.name ?: ""} • ${item.item.quantity} × ${item.garmentType.localizedName()}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${order.order.orderNumber} • ${DateUtils.formatDate(item.item.dueDateEpochDay)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            ItemStatusPill(item.statusEnum, item.isOverdue)
        }
    }
}

@Composable
private fun VoiceOrderDialog(
    language: AppLanguage,
    onDismiss: () -> Unit,
    onApply: (ParsedVoiceOrder) -> Unit
) {
    val context = LocalContext.current
    var transcript by rememberSaveable { mutableStateOf("") }
    var isListening by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { recognizer?.destroy() } }
    }

    fun startListening() {
        val sr = recognizer ?: run {
            errorMsg = "Speech service unavailable"
            return
        }
        errorMsg = null
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                if (language == AppLanguage.MALAYALAM) "ml-IN" else "en-IN"
            )
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { isListening = true }
            override fun onBeginningOfSpeech() { isListening = true }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { isListening = false }
            override fun onError(error: Int) {
                isListening = false
                errorMsg = "Could not recognize speech ($error)"
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    transcript = matches.first()
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    transcript = matches.first()
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        sr.startListening(intent)
    }

    val micDeniedLabel = appString(R.string.voice_mic_denied)
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startListening() else errorMsg = micDeniedLabel
    }

    val parsed = remember(transcript) { VoiceOrderParser.parse(transcript) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appString(R.string.voice_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = appString(R.string.voice_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) startListening()
                        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                ) {
                    Icon(Icons.Default.Mic, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isListening) appString(R.string.voice_listening)
                        else appString(R.string.voice_tap_to_speak)
                    )
                }
                OutlinedTextField(
                    value = transcript,
                    onValueChange = { transcript = it },
                    placeholder = { Text(appString(R.string.voice_hint)) },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (transcript.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        parsed.suggestedCustomerName?.let {
                            Text("• ${appString(R.string.nav_customers)}: $it", style = MaterialTheme.typography.bodySmall)
                        }
                        parsed.suggestedGarmentCode?.let {
                            Text("• ${appString(R.string.new_order_garment_label)}: $it", style = MaterialTheme.typography.bodySmall)
                        }
                        parsed.suggestedQuantity?.let {
                            Text("• ${appString(R.string.new_order_quantity_label)}: $it", style = MaterialTheme.typography.bodySmall)
                        }
                        parsed.suggestedUnitRatePaise?.let {
                            Text("• ${appString(R.string.new_order_unit_rate_label)}: ${MoneyUtils.formatRupees(it)}", style = MaterialTheme.typography.bodySmall)
                        }
                        parsed.suggestedDueDateEpochDay?.let {
                            Text("• ${appString(R.string.new_order_due_date_label)}: ${DateUtils.formatDate(it)}", style = MaterialTheme.typography.bodySmall)
                        }
                        parsed.suggestedAdvancePaise?.let {
                            Text("• ${appString(R.string.new_order_advance_label)}: ${MoneyUtils.formatRupees(it)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(parsed) },
                enabled = transcript.isNotBlank()
            ) {
                Text(appString(R.string.voice_apply_draft))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(appString(R.string.action_cancel)) }
        }
    )
}
