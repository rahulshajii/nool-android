package com.example.ui.orders

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.core.localization.AppLanguage
import com.example.core.localization.LocalAppLanguage
import com.example.core.localization.appString
import com.example.core.model.DateUtils
import com.example.core.model.DesignImageType
import com.example.core.model.MeasurementConverter
import com.example.core.model.OrderItemStatus
import com.example.core.model.PaymentMethod
import com.example.core.model.PaymentType
import com.example.core.money.MoneyUtils
import com.example.core.sharing.CustomerMessageTemplate
import com.example.core.sharing.WhatsAppHelper
import com.example.data.entity.DesignImageEntity
import com.example.data.entity.PaymentEntity
import com.example.data.repository.OrderItemDetail
import com.example.data.repository.OrderSummaryModel
import com.example.data.repository.PaymentValidationResult
import com.example.ui.NoolViewModel
import com.example.ui.components.ItemStatusPill
import com.example.ui.components.NoolCard
import com.example.ui.components.NoolDatePickerDialog
import com.example.ui.components.NoolTopBar
import com.example.ui.components.OrderStatusPill
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.localizedLabel
import com.example.ui.components.localizedName
import com.example.ui.theme.LocalNoolColors
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OrderDetailScreen(
    orderId: String,
    viewModel: NoolViewModel,
    onBack: () -> Unit,
    onOpenCustomer: (String) -> Unit
) {
    val allOrders by viewModel.allOrders.collectAsStateWithLifecycle()
    val allSets by viewModel.allMeasurementSets.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val images by remember(orderId) {
        viewModel.repository.observeDesignImagesForOrder(orderId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val history by remember(orderId) {
        viewModel.repository.observeStatusHistoryForOrder(orderId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val summary = allOrders.firstOrNull { it.order.id == orderId }
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var paymentDialogType by remember { mutableStateOf<PaymentType?>(null) }
    var reversingPayment by remember { mutableStateOf<PaymentEntity?>(null) }
    var showShareDialog by rememberSaveable { mutableStateOf(false) }
    var statusChangeItem by remember { mutableStateOf<OrderItemDetail?>(null) }
    var cancellingItem by remember { mutableStateOf<OrderItemDetail?>(null) }
    var editingDueDateItem by remember { mutableStateOf<OrderItemDetail?>(null) }
    var loggingWorkItem by remember { mutableStateOf<OrderItemDetail?>(null) }
    var photoTargetItemId by remember { mutableStateOf<String?>(null) }
    var photoTypeChoice by remember { mutableStateOf(DesignImageType.CLOTH) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var fullScreenPhoto by remember { mutableStateOf<DesignImageEntity?>(null) }
    var removingPhoto by remember { mutableStateOf<DesignImageEntity?>(null) }

    val cameraUnavailableText = appString(R.string.photo_camera_unavailable)
    val cameraDeniedText = appString(R.string.photo_camera_denied)

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val targetId = photoTargetItemId
        if (uri != null && targetId != null) {
            scope.launch {
                viewModel.attachPhotoFromUri(orderId, targetId, uri, photoTypeChoice, null)
            }
        }
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        val targetId = photoTargetItemId
        if (success && uri != null && targetId != null) {
            scope.launch {
                viewModel.attachPhotoFromUri(orderId, targetId, uri, photoTypeChoice, null)
            }
        }
        pendingCameraUri = null
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val (uri, _) = viewModel.photoStorage.createTempCameraUri()
            pendingCameraUri = uri
            runCatching { cameraCaptureLauncher.launch(uri) }
                .onFailure {
                    scope.launch { snackbarHostState.showSnackbar(cameraUnavailableText) }
                }
        } else {
            scope.launch { snackbarHostState.showSnackbar(cameraDeniedText) }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            NoolTopBar(
                title = summary?.order?.orderNumber ?: appString(R.string.order_detail_title),
                subtitle = summary?.customer?.name,
                onBack = onBack,
                actions = {
                    if (summary != null) {
                        IconButton(
                            onClick = { showShareDialog = true },
                            modifier = Modifier.testTag("order_share_customer_button")
                        ) {
                            Icon(Icons.Default.Chat, contentDescription = appString(R.string.order_detail_share_customer))
                        }
                        IconButton(
                            onClick = {
                                val tagText = buildString {
                                    appendLine(summary.order.orderNumber)
                                    appendLine(summary.customer?.name.orEmpty())
                                    summary.items.forEach {
                                        appendLine("• ${it.item.quantity} × ${it.garmentType?.nameEn ?: ""} (${DateUtils.formatDate(it.item.dueDateEpochDay)})")
                                    }
                                }
                                WhatsAppHelper.shareTextSystemSheet(context, summary.order.orderNumber, tagText)
                            },
                            modifier = Modifier.testTag("order_share_tag_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = appString(R.string.order_detail_share_tag))
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (summary == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(appString(R.string.orders_empty_title))
            }
            return@Scaffold
        }

        val noolColors = LocalNoolColors.current
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Order Overview & Financial Summary Card
            item {
                NoolCard(containerColor = noolColors.sageTint) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable(enabled = summary.customer != null) {
                                    summary.customer?.let { onOpenCustomer(it.id) }
                                }
                        ) {
                            Text(
                                text = summary.customer?.name ?: "",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = appString(
                                    R.string.order_detail_received_on,
                                    DateUtils.formatDate(summary.order.receivedDateEpochDay)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OrderStatusPill(summary.aggregateStatus, summary.isOverdue)
                    }

                    if (summary.order.isDraft) {
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { viewModel.confirmDraftOrder(summary.order.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(appString(R.string.order_detail_confirm_draft))
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(10.dp))

                    FinanceRow(appString(R.string.order_detail_total), MoneyUtils.formatRupees(summary.finance.effectiveTotalPaise))
                    FinanceRow(appString(R.string.order_detail_net_paid), MoneyUtils.formatRupees(summary.finance.netReceivedPaise))
                    if (summary.finance.refundDuePaise > 0L) {
                        FinanceRow(
                            label = appString(R.string.order_detail_refund_due),
                            value = MoneyUtils.formatRupees(summary.finance.refundDuePaise),
                            highlightColor = noolColors.overdueText
                        )
                    } else {
                        FinanceRow(
                            label = appString(R.string.order_detail_balance),
                            value = MoneyUtils.formatRupees(summary.finance.outstandingPaise),
                            highlightColor = if (summary.finance.outstandingPaise > 0L) noolColors.overdueText else MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PaymentStatusPill(summary.finance.paymentStatus)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { paymentDialogType = PaymentType.RECEIPT },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 46.dp)
                                    .testTag("record_payment_button")
                            ) {
                                Icon(Icons.Default.Payments, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(appString(R.string.order_detail_record_payment))
                            }
                        }
                    }

                    if (summary.finance.netReceivedPaise > 0L) {
                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            onClick = { paymentDialogType = PaymentType.REFUND },
                            modifier = Modifier.testTag("record_refund_button")
                        ) {
                            Text(appString(R.string.order_detail_record_refund))
                        }
                    }
                }
            }

            // Garment Items
            items(summary.items, key = { it.item.id }) { itemDetail ->
                val itemImages = images.filter { it.orderItemId == itemDetail.item.id }
                val snapshot = itemDetail.item.immutableMeasurementSetId?.let { id ->
                    allSets.firstOrNull { it.set.id == id }
                }

                NoolCard(modifier = Modifier.testTag("order_item_card_${itemDetail.item.id}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${itemDetail.item.quantity} × ${itemDetail.garmentType.localizedName()}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (itemDetail.wearerName.isNotBlank()) {
                                Text(
                                    text = "${appString(R.string.new_order_wearer_label)}: ${itemDetail.wearerName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        ItemStatusPill(itemDetail.statusEnum, itemDetail.isOverdue)
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${appString(R.string.new_order_due_date_label)}: ${DateUtils.formatDate(itemDetail.item.dueDateEpochDay)}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.clickable { editingDueDateItem = itemDetail }
                        )
                        Text(
                            text = MoneyUtils.formatRupees(itemDetail.effectiveChargePaise),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (!itemDetail.item.instructions.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = itemDetail.item.instructions,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Immutable Measurement Snapshot
                    if (snapshot != null) {
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${appString(R.string.measurements_version_label, snapshot.set.version)} • ${appString(R.string.measurements_snapshot_notice)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            snapshot.values.forEach { v ->
                                val lbl = if (lang == AppLanguage.MALAYALAM) v.labelSnapshotMl.ifBlank { v.labelSnapshotEn } else v.labelSnapshotEn
                                Text(
                                    text = "$lbl: ${MeasurementConverter.formatValue(v.canonicalMicrometers, prefs.defaultUnit)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    // Action Buttons for Status Workflow
                    Spacer(Modifier.height(12.dp))
                    val nextStage = itemDetail.statusEnum.nextStage()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (nextStage != null) {
                            Button(
                                onClick = {
                                    viewModel.updateItemStatus(itemDetail.item.id, nextStage)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 46.dp)
                                    .testTag("advance_status_${itemDetail.item.id}")
                            ) {
                                Text(appString(R.string.order_detail_next_stage, nextStage.localizedLabel()))
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                        OutlinedButton(
                            onClick = { statusChangeItem = itemDetail },
                            modifier = Modifier.defaultMinSize(minHeight = 46.dp)
                        ) {
                            Text(appString(R.string.order_detail_change_status))
                        }
                    }

                    // Secondary item utilities: Work Log, Cancel, Photos
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TextButton(onClick = {
                            photoTargetItemId = itemDetail.item.id
                            photoTypeChoice = DesignImageType.CLOTH
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(appString(R.string.order_detail_add_photo_gallery))
                        }
                        TextButton(onClick = {
                            photoTargetItemId = itemDetail.item.id
                            photoTypeChoice = DesignImageType.REFERENCE
                            val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            if (hasCam) {
                                val (uri, _) = viewModel.photoStorage.createTempCameraUri()
                                pendingCameraUri = uri
                                runCatching { cameraCaptureLauncher.launch(uri) }
                                    .onFailure {
                                        scope.launch { snackbarHostState.showSnackbar(cameraUnavailableText) }
                                    }
                            } else {
                                cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }) {
                            Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(appString(R.string.order_detail_add_photo_camera))
                        }
                        TextButton(onClick = { loggingWorkItem = itemDetail }) {
                            Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(appString(R.string.order_detail_log_work))
                        }
                        if (itemDetail.statusEnum != OrderItemStatus.CANCELLED) {
                            TextButton(onClick = { cancellingItem = itemDetail }) {
                                Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(appString(R.string.order_detail_cancel_item))
                            }
                        }
                    }

                    // Attached Design & Cloth Photos (stored privately on this device only)
                    if (itemImages.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = appString(R.string.photo_device_only_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(itemImages, key = { it.id }) { img ->
                                val file = viewModel.photoStorage.resolveFile(img.relativePrivatePath)
                                Box(
                                    modifier = Modifier
                                        .size(92.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .clickable { fullScreenPhoto = img },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (file != null && file.exists()) {
                                        AsyncImage(
                                            model = file,
                                            contentDescription = DesignImageType.fromCode(img.type).localizedLabel(),
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            Icons.Default.BrokenImage,
                                            contentDescription = appString(R.string.photo_missing_file)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Payment History Ledger
            item {
                NoolCard {
                    Text(appString(R.string.customer_detail_tab_payments), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    if (summary.payments.isEmpty()) {
                        Text(
                            text = appString(R.string.payment_unpaid),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        summary.payments.forEach { p ->
                            val type = PaymentType.fromCode(p.type)
                            val method = PaymentMethod.fromCode(p.method)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${type.localizedLabel()} • ${method.localizedLabel()}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = listOfNotNull(DateUtils.formatDate(p.paidAtEpochDay), p.notes).joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = (if (type == PaymentType.RECEIPT) "+" else "−") +
                                            MoneyUtils.formatRupees(p.amountPaise),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (type == PaymentType.RECEIPT) MaterialTheme.colorScheme.primary
                                        else noolColors.overdueText
                                    )
                                    if (type == PaymentType.RECEIPT) {
                                        TextButton(onClick = { reversingPayment = p }) {
                                            Text(appString(R.string.payment_type_reversal), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Status Audit History
            if (history.isNotEmpty()) {
                item {
                    NoolCard {
                        Text(appString(R.string.order_detail_status_history), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        history.take(10).forEach { h ->
                            val newLbl = OrderItemStatus.fromCode(h.newStatus).localizedLabel()
                            val prevLbl = h.previousStatus?.let { OrderItemStatus.fromCode(it).localizedLabel() }
                            val line = if (prevLbl != null) "$prevLbl → $newLbl" else newLbl
                            Text(
                                text = listOfNotNull(line, h.reason).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Payment / Refund Recording Dialog (with overpayment confirmation & double-submit idempotency key)
    if (paymentDialogType != null && summary != null) {
        RecordPaymentDialog(
            orderSummary = summary,
            paymentType = paymentDialogType!!,
            viewModel = viewModel,
            onDismiss = { paymentDialogType = null }
        )
    }

    // Reversal confirmation (append-only ledger; requires internet to verify balance)
    val onlineRequiredMsg = appString(R.string.payment_online_required)
    if (reversingPayment != null && summary != null) {
        val target = reversingPayment!!
        AlertDialog(
            onDismissRequest = { reversingPayment = null },
            title = { Text(appString(R.string.payment_type_reversal)) },
            text = { Text(appString(R.string.payment_reverse_confirm)) },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        val res = viewModel.recordPayment(
                            orderId = summary.order.id,
                            amountPaise = target.amountPaise,
                            type = PaymentType.REVERSAL,
                            method = PaymentMethod.fromCode(target.method),
                            notes = "Reversal of ${MoneyUtils.formatRupees(target.amountPaise)}",
                            reversalOfId = target.id,
                            idempotencyKey = "rev_${target.id}"
                        )
                        if (res is PaymentValidationResult.Error) {
                            val msg = if (res.reasonCode == "ONLINE_REQUIRED") onlineRequiredMsg else res.reasonCode
                            snackbarHostState.showSnackbar(msg)
                        }
                        reversingPayment = null
                    }
                }) {
                    Text(appString(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { reversingPayment = null }) { Text(appString(R.string.action_cancel)) }
            }
        )
    }

    // Status Override Picker
    if (statusChangeItem != null) {
        val target = statusChangeItem!!
        AlertDialog(
            onDismissRequest = { statusChangeItem = null },
            title = { Text(appString(R.string.order_detail_change_status)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OrderItemStatus.entries
                        .filter { it != OrderItemStatus.CANCELLED }
                        .forEach { st ->
                            OutlinedButton(
                                onClick = {
                                    viewModel.updateItemStatus(target.item.id, st, reason = "Manual update")
                                    statusChangeItem = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(st.localizedLabel())
                            }
                        }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { statusChangeItem = null }) { Text(appString(R.string.action_cancel)) }
            }
        )
    }

    // Cancel Item with Explicit Settlement
    if (cancellingItem != null) {
        val target = cancellingItem!!
        var settlementText by rememberSaveable { mutableStateOf("0") }
        var reason by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cancellingItem = null },
            title = { Text(appString(R.string.order_detail_cancel_item)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = settlementText,
                        onValueChange = { settlementText = it },
                        label = { Text(appString(R.string.order_detail_cancel_settlement_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(appString(R.string.order_detail_cancel_reason_label)) },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val settlement = MoneyUtils.parseRupeesToPaise(settlementText) ?: 0L
                    viewModel.updateItemStatus(
                        orderItemId = target.item.id,
                        newStatus = OrderItemStatus.CANCELLED,
                        reason = reason.ifBlank { "Cancelled" },
                        cancellationSettlementPaise = settlement
                    )
                    cancellingItem = null
                }) {
                    Text(appString(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { cancellingItem = null }) { Text(appString(R.string.action_cancel)) }
            }
        )
    }

    // Edit Due Date
    if (editingDueDateItem != null) {
        val target = editingDueDateItem!!
        NoolDatePickerDialog(
            initialEpochDay = target.item.dueDateEpochDay,
            onDateSelected = { newEpoch ->
                viewModel.updateItemDueDate(target.item.id, newEpoch)
            },
            onDismiss = { editingDueDateItem = null }
        )
    }

    // Log Actual Work Time (feeds WorkloadEstimator learning)
    if (loggingWorkItem != null) {
        val target = loggingWorkItem!!
        var minsText by rememberSaveable { mutableStateOf((target.garmentType?.estimatedMinutes ?: 60).toString()) }
        var workNote by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { loggingWorkItem = null },
            title = { Text(appString(R.string.order_detail_log_work)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = minsText,
                        onValueChange = { minsText = it.filter(Char::isDigit) },
                        label = { Text(appString(R.string.templates_est_minutes)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = workNote,
                        onValueChange = { workNote = it },
                        label = { Text(appString(R.string.payment_notes_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val mins = minsText.toIntOrNull() ?: 0
                    if (mins > 0) viewModel.addWorkLog(orderId, target.item.id, mins, workNote)
                    loggingWorkItem = null
                }) { Text(appString(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { loggingWorkItem = null }) { Text(appString(R.string.action_cancel)) }
            }
        )
    }

    // WhatsApp & Share Message Preview Dialog
    if (showShareDialog && summary != null) {
        ShareCustomerMessageDialog(
            summary = summary,
            language = lang,
            onDismiss = { showShareDialog = false },
            onFeedback = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
        )
    }

    // Full-Screen Photo Viewer
    if (fullScreenPhoto != null) {
        val photo = fullScreenPhoto!!
        val file: File? = viewModel.photoStorage.resolveFile(photo.relativePrivatePath)
        Dialog(
            onDismissRequest = { fullScreenPhoto = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                if (file != null && file.exists()) {
                    AsyncImage(
                        model = file,
                        contentDescription = DesignImageType.fromCode(photo.type).localizedLabel(),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = appString(R.string.photo_missing_file),
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { fullScreenPhoto = null }) {
                        Icon(Icons.Default.Close, contentDescription = appString(R.string.action_close), tint = Color.White)
                    }
                    IconButton(onClick = {
                        fullScreenPhoto = null
                        removingPhoto = photo
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = appString(R.string.action_delete), tint = Color.White)
                    }
                }
            }
        }
    }

    if (removingPhoto != null) {
        val target = removingPhoto!!
        AlertDialog(
            onDismissRequest = { removingPhoto = null },
            title = { Text(appString(R.string.action_delete)) },
            text = { Text(appString(R.string.photo_remove_confirm)) },
            confirmButton = {
                Button(onClick = {
                    viewModel.removeDesignPhoto(target.id)
                    removingPhoto = null
                }) { Text(appString(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { removingPhoto = null }) { Text(appString(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun FinanceRow(
    label: String,
    value: String,
    highlightColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = highlightColor)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordPaymentDialog(
    orderSummary: OrderSummaryModel,
    paymentType: PaymentType,
    viewModel: NoolViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val defaultAmount = if (paymentType == PaymentType.RECEIPT) {
        MoneyUtils.formatEditableRupees(orderSummary.finance.outstandingPaise)
    } else {
        MoneyUtils.formatEditableRupees(orderSummary.finance.refundDuePaise.takeIf { it > 0L } ?: 0L)
    }

    var amountText by rememberSaveable { mutableStateOf(defaultAmount) }
    var method by rememberSaveable { mutableStateOf(PaymentMethod.CASH) }
    var notes by rememberSaveable { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pendingOverpaymentConfirm by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    // Stable idempotency key per dialog session prevents accidental rapid double-tap duplicate payments
    val submissionKey = remember { "pay_${UUID.randomUUID()}" }

    val errInvalid = appString(R.string.payment_error_invalid_amount)
    val errOnlineRequired = appString(R.string.payment_online_required)
    val errRefundFmt = appString(
        R.string.payment_error_refund_exceeds,
        MoneyUtils.formatRupees(orderSummary.finance.netReceivedPaise)
    )

    fun submitNow(paise: Long) {
        if (submitting) return
        submitting = true
        scope.launch {
            val result = viewModel.recordPayment(
                orderId = orderSummary.order.id,
                amountPaise = paise,
                type = paymentType,
                method = method,
                notes = notes,
                idempotencyKey = submissionKey
            )
            submitting = false
            when (result) {
                is PaymentValidationResult.Success,
                is PaymentValidationResult.DuplicateIgnored -> onDismiss()
                is PaymentValidationResult.Error -> {
                    errorMessage = when (result.reasonCode) {
                        "REFUND_EXCEEDS_RECEIVED" -> errRefundFmt
                        "ONLINE_REQUIRED" -> errOnlineRequired
                        else -> errInvalid
                    }
                }
            }
        }
    }

    if (pendingOverpaymentConfirm) {
        val paise = MoneyUtils.parseRupeesToPaise(amountText) ?: 0L
        AlertDialog(
            onDismissRequest = { pendingOverpaymentConfirm = false },
            title = { Text(appString(R.string.payment_overpayment_title)) },
            text = {
                Text(
                    appString(
                        R.string.payment_overpayment_body,
                        MoneyUtils.formatRupees(orderSummary.finance.outstandingPaise)
                    )
                )
            },
            confirmButton = {
                Button(onClick = {
                    pendingOverpaymentConfirm = false
                    submitNow(paise)
                }) { Text(appString(R.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingOverpaymentConfirm = false }) {
                    Text(appString(R.string.action_cancel))
                }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (paymentType == PaymentType.RECEIPT) appString(R.string.order_detail_record_payment)
                else appString(R.string.order_detail_record_refund)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        errorMessage = null
                    },
                    label = { Text(appString(R.string.payment_amount_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("payment_amount_input")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentMethod.entries.forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(m.localizedLabel()) }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(appString(R.string.payment_notes_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val paise = MoneyUtils.parseRupeesToPaise(amountText)
                    if (paise == null || paise <= 0L) {
                        errorMessage = errInvalid
                        return@Button
                    }
                    if (paymentType == PaymentType.RECEIPT && paise > orderSummary.finance.outstandingPaise) {
                        pendingOverpaymentConfirm = true
                        return@Button
                    }
                    submitNow(paise)
                },
                enabled = !submitting,
                modifier = Modifier.testTag("confirm_payment_button")
            ) {
                Text(appString(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(appString(R.string.action_cancel)) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareCustomerMessageDialog(
    summary: OrderSummaryModel,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedTemplate by remember { mutableStateOf(CustomerMessageTemplate.READY) }
    var messageText by remember(selectedTemplate, language) {
        mutableStateOf(WhatsAppHelper.buildOrderMessage(context, summary, selectedTemplate, language))
    }
    val whatsappInstalled = remember { WhatsAppHelper.isWhatsAppInstalled(context) }
    val copiedMsg = appString(R.string.share_copied)
    val missingWaMsg = appString(R.string.share_whatsapp_missing)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appString(R.string.share_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        CustomerMessageTemplate.READY to appString(R.string.share_template_ready),
                        CustomerMessageTemplate.RECEIVED to appString(R.string.share_template_received),
                        CustomerMessageTemplate.DATE_CHANGE to appString(R.string.share_template_date_change),
                        CustomerMessageTemplate.PAYMENT_REMINDER to appString(R.string.share_template_payment)
                    ).forEach { (tpl, label) ->
                        FilterChip(
                            selected = selectedTemplate == tpl,
                            onClick = { selectedTemplate = tpl },
                            label = { Text(label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = messageText,
                    onValueChange = { messageText = it },
                    label = { Text(appString(R.string.share_preview_label)) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = appString(R.string.share_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            WhatsAppHelper.copyToClipboard(context, "Nool Message", messageText)
                            onFeedback(copiedMsg)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(appString(R.string.action_copy))
                    }
                    OutlinedButton(
                        onClick = {
                            WhatsAppHelper.shareTextSystemSheet(context, summary.order.orderNumber, messageText)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(appString(R.string.action_share))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val opened = WhatsAppHelper.openWhatsApp(context, summary.customer?.phone, messageText)
                    if (!opened && !whatsappInstalled) {
                        onFeedback(missingWaMsg)
                    } else {
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("open_whatsapp_confirm_button")
            ) {
                Text(appString(R.string.share_open_whatsapp))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(appString(R.string.action_cancel)) }
        }
    )
}
