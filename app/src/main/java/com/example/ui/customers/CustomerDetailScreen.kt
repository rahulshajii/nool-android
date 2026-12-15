package com.example.ui.customers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.localization.LocalAppLanguage
import com.example.core.localization.appString
import com.example.core.model.DateUtils
import com.example.core.model.PaymentMethod
import com.example.core.model.PaymentType
import com.example.core.money.MoneyUtils
import com.example.core.sharing.WhatsAppHelper
import com.example.ui.NoolViewModel
import com.example.ui.components.NoolCard
import com.example.ui.components.NoolTopBar
import com.example.ui.components.OrderStatusPill
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.localizedLabel
import com.example.ui.components.localizedName
import com.example.ui.theme.LocalNoolColors
import kotlinx.coroutines.launch

@Composable
fun CustomerDetailScreen(
    customerId: String,
    viewModel: NoolViewModel,
    onBack: () -> Unit,
    onOpenMeasurementsForWearer: (wearerId: String) -> Unit,
    onOpenOrder: (orderId: String) -> Unit,
    onNewOrderForCustomer: (customerId: String) -> Unit
) {
    val allCustomers by viewModel.allCustomers.collectAsStateWithLifecycle()
    val allWearers by viewModel.allWearers.collectAsStateWithLifecycle()
    val allOrders by viewModel.allOrders.collectAsStateWithLifecycle()
    val allSets by viewModel.allMeasurementSets.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    val customer = allCustomers.firstOrNull { it.id == customerId }
    val wearers = remember(allWearers, customerId) {
        allWearers.filter { it.customerId == customerId }
    }
    val customerOrders = remember(allOrders, customerId) {
        allOrders.filter { it.order.customerId == customerId }
    }
    val customerPayments = remember(customerOrders) {
        customerOrders.flatMap { summary ->
            summary.payments.map { summary.order.orderNumber to it }
        }.sortedByDescending { it.second.paidAtTimestamp }
    }
    val totalOutstanding = remember(customerOrders) {
        customerOrders.filter { !it.order.isDraft }.sumOf { it.finance.outstandingPaise }
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showEditCustomer by rememberSaveable { mutableStateOf(false) }
    var showArchiveConfirm by rememberSaveable { mutableStateOf(false) }
    var showAddWearer by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            NoolTopBar(
                title = customer?.name ?: appString(R.string.customers_title),
                subtitle = customer?.phone,
                onBack = onBack,
                actions = {
                    if (customer != null) {
                        IconButton(
                            onClick = { showEditCustomer = true },
                            modifier = Modifier.testTag("edit_customer_button")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = appString(R.string.action_edit))
                        }
                        IconButton(
                            onClick = {
                                if (customer.archivedAt == null) showArchiveConfirm = true
                                else viewModel.setCustomerArchived(customer.id, false)
                            },
                            modifier = Modifier.testTag("archive_customer_button")
                        ) {
                            Icon(
                                imageVector = if (customer.archivedAt == null) Icons.Default.Archive else Icons.Default.Unarchive,
                                contentDescription = if (customer.archivedAt == null) appString(R.string.action_archive) else appString(R.string.action_restore)
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (customer == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(appString(R.string.customers_empty_title))
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Balance & quick actions header
            NoolCard(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                containerColor = LocalNoolColors.current.sageTint
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = appString(R.string.customer_outstanding_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = MoneyUtils.formatRupees(totalOutstanding),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (totalOutstanding > 0) LocalNoolColors.current.overdueText
                            else MaterialTheme.colorScheme.primary
                        )
                    }
                    Button(
                        onClick = { onNewOrderForCustomer(customer.id) },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("customer_new_order_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(appString(R.string.action_new_order))
                    }
                }

                if (!customer.phone.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { WhatsAppHelper.openDialer(context, customer.phone) },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("customer_call_button")
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(appString(R.string.action_call))
                        }
                        if (DateUtils.toWhatsAppDigits(customer.phone) != null) {
                            OutlinedButton(
                                onClick = { WhatsAppHelper.openWhatsApp(context, customer.phone, "") },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("customer_whatsapp_button")
                            ) {
                                Icon(Icons.Default.Chat, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(appString(R.string.action_whatsapp))
                            }
                        }
                    }
                }
            }

            val tabs = listOf(
                appString(R.string.customer_detail_tab_overview),
                appString(R.string.customer_detail_tab_measurements),
                appString(R.string.customer_detail_tab_orders),
                appString(R.string.customer_detail_tab_payments)
            )
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background,
                edgePadding = 16.dp
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label) },
                        modifier = Modifier.testTag("customer_tab_$idx")
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        item {
                            NoolCard {
                                Text(appString(R.string.customer_detail_tab_overview), style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                if (!customer.phone.isNullOrBlank()) {
                                    Text("${appString(R.string.customer_phone_label)}: ${customer.phone}")
                                }
                                if (!customer.address.isNullOrBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text("${appString(R.string.customer_address_label)}: ${customer.address}")
                                }
                                if (!customer.notes.isNullOrBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text("${appString(R.string.customer_notes_label)}: ${customer.notes}")
                                }
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(appString(R.string.customer_wearers_title), style = MaterialTheme.typography.titleMedium)
                                TextButton(
                                    onClick = { showAddWearer = true },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("add_wearer_button")
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text(appString(R.string.customer_add_wearer))
                                }
                            }
                        }
                        items(wearers, key = { it.id }) { wearer ->
                            val setCount = allSets.count { it.set.wearerId == wearer.id }
                            NoolCard(
                                onClick = { onOpenMeasurementsForWearer(wearer.id) },
                                modifier = Modifier.testTag("wearer_card_${wearer.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(wearer.name, style = MaterialTheme.typography.titleMedium)
                                        if (wearer.relationship.isNotBlank()) {
                                            Text(
                                                wearer.relationship,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.Straighten,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "$setCount",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(appString(R.string.measurements_title), style = MaterialTheme.typography.titleMedium)
                                TextButton(onClick = { showAddWearer = true }) {
                                    Text(appString(R.string.customer_add_wearer))
                                }
                            }
                        }
                        items(wearers, key = { "m_${it.id}" }) { wearer ->
                            val wearerSets = allSets.filter { it.set.wearerId == wearer.id }
                                .groupBy { it.set.garmentTypeId }
                                .mapValues { (_, list) -> list.maxByOrNull { it.set.version } }
                            NoolCard(onClick = { onOpenMeasurementsForWearer(wearer.id) }) {
                                Text(
                                    text = listOfNotNull(wearer.name, wearer.relationship.takeIf { it.isNotBlank() })
                                        .joinToString(" • "),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(Modifier.height(6.dp))
                                if (wearerSets.isEmpty()) {
                                    Text(
                                        text = appString(R.string.measurements_empty),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    wearerSets.values.filterNotNull().forEach { setWithVals ->
                                        Text(
                                            text = "${setWithVals.garmentType.localizedName()} — ${appString(R.string.measurements_version_label, setWithVals.set.version)}",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = appString(R.string.measurements_add_new),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    2 -> {
                        if (customerOrders.isEmpty()) {
                            item {
                                NoolCard {
                                    Text(appString(R.string.orders_empty_title))
                                }
                            }
                        } else {
                            items(customerOrders, key = { it.order.id }) { summary ->
                                NoolCard(onClick = { onOpenOrder(summary.order.id) }) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = summary.order.orderNumber,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        OrderStatusPill(summary.aggregateStatus, summary.isOverdue)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = summary.items.joinToString(", ") {
                                            "${it.item.quantity} × ${it.garmentType.localizedName(lang)}"
                                        },
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = MoneyUtils.formatRupees(summary.finance.effectiveTotalPaise),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        PaymentStatusPill(summary.finance.paymentStatus)
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        if (customerPayments.isEmpty()) {
                            item {
                                NoolCard { Text(appString(R.string.reports_empty)) }
                            }
                        } else {
                            items(customerPayments, key = { it.second.id }) { (orderNo, payment) ->
                                val typeEnum = PaymentType.fromCode(payment.type)
                                val methodEnum = PaymentMethod.fromCode(payment.method)
                                NoolCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(
                                                text = "$orderNo • ${typeEnum.localizedLabel()}",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = "${DateUtils.formatDate(payment.paidAtEpochDay)} • ${methodEnum.localizedLabel()}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = (if (typeEnum == PaymentType.RECEIPT) "+" else "−") +
                                                MoneyUtils.formatRupees(payment.amountPaise),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (typeEnum == PaymentType.RECEIPT) MaterialTheme.colorScheme.primary
                                            else LocalNoolColors.current.overdueText
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditCustomer && customer != null) {
        CustomerFormDialog(
            initialCustomer = customer,
            viewModel = viewModel,
            onDismiss = { showEditCustomer = false },
            onSaved = { showEditCustomer = false }
        )
    }

    if (showArchiveConfirm && customer != null) {
        AlertDialog(
            onDismissRequest = { showArchiveConfirm = false },
            title = { Text(appString(R.string.customer_archive_confirm_title)) },
            text = { Text(appString(R.string.customer_archive_confirm_body)) },
            confirmButton = {
                Button(onClick = {
                    viewModel.setCustomerArchived(customer.id, true)
                    showArchiveConfirm = false
                }) {
                    Text(appString(R.string.action_archive))
                }
            },
            dismissButton = {
                TextButton(onClick = { showArchiveConfirm = false }) {
                    Text(appString(R.string.action_cancel))
                }
            }
        )
    }

    if (showAddWearer && customer != null) {
        AddWearerDialog(
            onDismiss = { showAddWearer = false },
            onSave = { wName, rel, wNotes ->
                scope.launch {
                    viewModel.addWearer(customer.id, wName, rel, wNotes)
                    showAddWearer = false
                }
            }
        )
    }
}

@Composable
fun AddWearerDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, relationship: String, notes: String?) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var relationship by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var showError by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appString(R.string.customer_add_wearer)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        showError = false
                    },
                    label = { Text(appString(R.string.wearer_name_label)) },
                    isError = showError,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wearer_name_input")
                )
                OutlinedTextField(
                    value = relationship,
                    onValueChange = { relationship = it },
                    label = { Text(appString(R.string.wearer_relationship_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wearer_relationship_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(appString(R.string.wearer_notes_label)) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.trim().isEmpty()) {
                        showError = true
                    } else {
                        onSave(name.trim(), relationship.trim(), notes.trim().ifEmpty { null })
                    }
                },
                modifier = Modifier.testTag("save_wearer_button")
            ) {
                Text(appString(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(appString(R.string.action_cancel)) }
        }
    )
}
