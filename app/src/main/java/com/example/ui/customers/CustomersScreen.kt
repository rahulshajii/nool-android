package com.example.ui.customers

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.localization.appString
import com.example.core.money.MoneyUtils
import com.example.core.sharing.WhatsAppHelper
import com.example.data.entity.CustomerEntity
import com.example.ui.NoolViewModel
import com.example.ui.components.NoolCard
import com.example.ui.components.NoolEmptyState
import com.example.ui.components.NoolTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalNoolColors
import kotlinx.coroutines.launch

@Composable
fun CustomersScreen(
    viewModel: NoolViewModel,
    onCustomerClick: (String) -> Unit
) {
    val allCustomers by viewModel.allCustomers.collectAsStateWithLifecycle()
    val allWearers by viewModel.allWearers.collectAsStateWithLifecycle()
    val allOrders by viewModel.allOrders.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }

    val wearersByCustomer = remember(allWearers) { allWearers.groupBy { it.customerId } }
    val ordersByCustomer = remember(allOrders) { allOrders.groupBy { it.order.customerId } }

    val filteredCustomers = remember(allCustomers, wearersByCustomer, ordersByCustomer, searchQuery, showArchived) {
        val q = searchQuery.trim().lowercase()
        allCustomers.filter { customer ->
            if (!showArchived && customer.archivedAt != null) return@filter false
            if (q.isEmpty()) return@filter true
            val matchName = customer.name.lowercase().contains(q)
            val matchPhone = customer.phone?.lowercase()?.contains(q) == true ||
                customer.normalizedPhone.contains(q)
            val matchWearer = wearersByCustomer[customer.id].orEmpty()
                .any { it.name.lowercase().contains(q) }
            val matchOrder = ordersByCustomer[customer.id].orEmpty()
                .any { it.order.orderNumber.lowercase().contains(q) }
            matchName || matchPhone || matchWearer || matchOrder
        }
    }

    Scaffold(
        topBar = { NoolTopBar(title = appString(R.string.customers_title)) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_customer_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = appString(R.string.customers_add_new))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(appString(R.string.customers_search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customers_search_input")
            )

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = showArchived,
                    onClick = { showArchived = !showArchived },
                    label = { Text(appString(R.string.customers_show_archived)) },
                    modifier = Modifier.testTag("toggle_archived_customers")
                )
                Text(
                    text = "${filteredCustomers.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(8.dp))

            if (filteredCustomers.isEmpty()) {
                NoolEmptyState(
                    icon = Icons.Default.PersonAdd,
                    title = appString(R.string.customers_empty_title),
                    subtitle = appString(R.string.customers_empty_subtitle),
                    actionLabel = appString(R.string.customers_add_new),
                    onAction = { showAddDialog = true }
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(filteredCustomers, key = { it.id }) { customer ->
                        val customerOrders = ordersByCustomer[customer.id].orEmpty()
                        val balancePaise = customerOrders
                            .filter { !it.order.isDraft }
                            .sumOf { it.finance.outstandingPaise }
                        val wearerCount = wearersByCustomer[customer.id]?.size ?: 1

                        CustomerListCard(
                            customer = customer,
                            wearerCount = wearerCount,
                            outstandingPaise = balancePaise,
                            onClick = { onCustomerClick(customer.id) },
                            onCall = customer.phone?.let { phone ->
                                { WhatsAppHelper.openDialer(context, phone) }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        CustomerFormDialog(
            initialCustomer = null,
            viewModel = viewModel,
            onDismiss = { showAddDialog = false },
            onSaved = { createdId ->
                showAddDialog = false
                if (createdId != null) onCustomerClick(createdId)
            }
        )
    }
}

@Composable
private fun CustomerListCard(
    customer: CustomerEntity,
    wearerCount: Int,
    outstandingPaise: Long,
    onClick: () -> Unit,
    onCall: (() -> Unit)?
) {
    val noolColors = LocalNoolColors.current
    NoolCard(
        onClick = onClick,
        modifier = Modifier.testTag("customer_card_${customer.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(noolColors.sageTint),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = customer.name.trim().take(1).uppercase(),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = customer.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (customer.archivedAt != null) {
                        StatusPill(
                            label = appString(R.string.customer_archived_badge),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!customer.phone.isNullOrBlank()) {
                    Text(
                        text = customer.phone,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (wearerCount > 1) {
                        Text(
                            text = "$wearerCount ${appString(R.string.customer_wearers_title)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (outstandingPaise > 0L) {
                        Text(
                            text = "${appString(R.string.order_detail_balance)}: ${MoneyUtils.formatRupees(outstandingPaise)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = noolColors.overdueText
                        )
                    }
                }
            }
            if (onCall != null) {
                IconButton(
                    onClick = onCall,
                    modifier = Modifier.testTag("call_customer_${customer.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = appString(R.string.action_call),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun CustomerFormDialog(
    initialCustomer: CustomerEntity?,
    viewModel: NoolViewModel,
    onDismiss: () -> Unit,
    onSaved: (createdCustomerId: String?) -> Unit
) {
    val scope = rememberCoroutineScope()
    val selfLabel = appString(R.string.wearer_self_default)

    var name by rememberSaveable { mutableStateOf(initialCustomer?.name ?: "") }
    var phone by rememberSaveable { mutableStateOf(initialCustomer?.phone ?: "") }
    var address by rememberSaveable { mutableStateOf(initialCustomer?.address ?: "") }
    var notes by rememberSaveable { mutableStateOf(initialCustomer?.notes ?: "") }
    var showNameError by rememberSaveable { mutableStateOf(false) }
    var duplicateMatches by remember { mutableStateOf<List<CustomerEntity>>(emptyList()) }

    fun persistCustomer() {
        scope.launch {
            if (initialCustomer == null) {
                val (created, _) = viewModel.createCustomer(
                    name = name,
                    phone = phone,
                    address = address,
                    notes = notes,
                    selfLabel = selfLabel
                )
                onSaved(created.id)
            } else {
                viewModel.updateCustomer(
                    customerId = initialCustomer.id,
                    name = name,
                    phone = phone,
                    address = address,
                    notes = notes
                )
                onSaved(null)
            }
        }
    }

    if (duplicateMatches.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { duplicateMatches = emptyList() },
            title = { Text(appString(R.string.customer_duplicate_warning_title)) },
            text = {
                Text(
                    appString(
                        R.string.customer_duplicate_warning_body,
                        duplicateMatches.joinToString(", ") { c ->
                            listOfNotNull(c.name, c.phone).joinToString(" • ")
                        }
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        duplicateMatches = emptyList()
                        persistCustomer()
                    },
                    modifier = Modifier.testTag("confirm_duplicate_customer")
                ) {
                    Text(appString(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { duplicateMatches = emptyList() }) {
                    Text(appString(R.string.action_cancel))
                }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialCustomer == null) appString(R.string.customers_add_new)
                else appString(R.string.action_edit)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        showNameError = false
                    },
                    label = { Text(appString(R.string.customer_name_label)) },
                    isError = showNameError,
                    supportingText = if (showNameError) {
                        { Text(appString(R.string.error_name_required)) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customer_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(appString(R.string.customer_phone_label)) },
                    placeholder = { Text(appString(R.string.customer_phone_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customer_phone_input")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text(appString(R.string.customer_address_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(appString(R.string.customer_notes_label)) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.trim().isEmpty()) {
                        showNameError = true
                        return@Button
                    }
                    scope.launch {
                        val duplicates = viewModel.findDuplicateCustomers(name, phone, initialCustomer?.id)
                        if (duplicates.isNotEmpty()) {
                            duplicateMatches = duplicates
                        } else {
                            persistCustomer()
                        }
                    }
                },
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("save_customer_button")
            ) {
                Text(appString(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(appString(R.string.action_cancel))
            }
        }
    )
}
