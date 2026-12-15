package com.example.ui.orders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.localization.LocalAppLanguage
import com.example.core.localization.appString
import com.example.core.model.AggregateOrderStatus
import com.example.core.model.DateUtils
import com.example.core.money.MoneyUtils
import com.example.ui.NoolViewModel
import com.example.ui.components.NoolCard
import com.example.ui.components.NoolEmptyState
import com.example.ui.components.NoolTopBar
import com.example.ui.components.OrderStatusPill
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.localizedName

@Composable
fun OrdersScreen(
    viewModel: NoolViewModel,
    onOrderClick: (String) -> Unit,
    onNewOrder: () -> Unit
) {
    val allOrders by viewModel.allOrders.collectAsStateWithLifecycle()
    val requestedFilter by viewModel.ordersFilterRequest.collectAsStateWithLifecycle()
    val lang = LocalAppLanguage.current

    var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var sortByDueDate by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(requestedFilter) {
        if (requestedFilter != null) {
            selectedFilter = requestedFilter!!
            viewModel.requestOrdersFilter(null)
        }
    }

    val filterOptions = listOf(
        "ALL" to appString(R.string.orders_filter_all),
        "PENDING" to appString(R.string.orders_filter_pending),
        "IN_PROGRESS" to appString(R.string.orders_filter_in_progress),
        "READY" to appString(R.string.orders_filter_ready),
        "DELIVERED" to appString(R.string.orders_filter_delivered),
        "OVERDUE" to appString(R.string.orders_filter_overdue),
        "CANCELLED" to appString(R.string.orders_filter_cancelled)
    )

    val filteredOrders = remember(allOrders, selectedFilter, searchQuery, sortByDueDate) {
        val q = searchQuery.trim().lowercase()
        val matched = allOrders.filter { summary ->
            val filterMatch = when (selectedFilter) {
                "PENDING" -> summary.aggregateStatus == AggregateOrderStatus.PENDING || summary.aggregateStatus == AggregateOrderStatus.DRAFT
                "IN_PROGRESS" -> summary.aggregateStatus == AggregateOrderStatus.IN_PROGRESS || summary.aggregateStatus == AggregateOrderStatus.PARTIALLY_DELIVERED || summary.aggregateStatus == AggregateOrderStatus.PENDING
                "READY" -> summary.aggregateStatus == AggregateOrderStatus.READY
                "DELIVERED" -> summary.aggregateStatus == AggregateOrderStatus.DELIVERED
                "OVERDUE" -> summary.isOverdue
                "CANCELLED" -> summary.aggregateStatus == AggregateOrderStatus.CANCELLED
                else -> true
            }
            if (!filterMatch) return@filter false
            if (q.isEmpty()) return@filter true
            val matchNum = summary.order.orderNumber.lowercase().contains(q)
            val matchCustomer = summary.customer?.name?.lowercase()?.contains(q) == true ||
                summary.customer?.phone?.lowercase()?.contains(q) == true
            val matchGarment = summary.items.any { item ->
                item.garmentType?.nameEn?.lowercase()?.contains(q) == true ||
                    item.garmentType?.nameMl?.lowercase()?.contains(q) == true ||
                    item.wearerName.lowercase().contains(q)
            }
            matchNum || matchCustomer || matchGarment
        }

        if (sortByDueDate) {
            matched.sortedBy { it.nextOutstandingDueDateEpochDay ?: Long.MAX_VALUE }
        } else {
            matched.sortedByDescending { it.order.createdAt }
        }
    }

    Scaffold(
        topBar = {
            NoolTopBar(
                title = appString(R.string.orders_title),
                actions = {
                    TextButton(
                        onClick = { sortByDueDate = !sortByDueDate },
                        modifier = Modifier.testTag("orders_sort_toggle")
                    ) {
                        Icon(Icons.Default.SwapVert, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (sortByDueDate) appString(R.string.orders_sort_due_date)
                            else appString(R.string.orders_sort_newest),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNewOrder,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("orders_new_order_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = appString(R.string.action_new_order))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(appString(R.string.orders_search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("orders_search_input")
            )

            Spacer(Modifier.height(10.dp))

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filterOptions, key = { it.first }) { (key, label) ->
                    FilterChip(
                        selected = selectedFilter == key,
                        onClick = { selectedFilter = key },
                        label = { Text(label) },
                        modifier = Modifier.testTag("orders_filter_$key")
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (filteredOrders.isEmpty()) {
                BoxEmptyOrders(onNewOrder = onNewOrder)
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredOrders, key = { it.order.id }) { summary ->
                        NoolCard(
                            onClick = { onOrderClick(summary.order.id) },
                            modifier = Modifier.testTag("order_card_${summary.order.orderNumber}")
                        ) {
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
                                        text = summary.order.orderNumber,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                OrderStatusPill(summary.aggregateStatus, summary.isOverdue)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = summary.items.joinToString(" • ") {
                                    "${it.item.quantity} × ${it.garmentType.localizedName(lang)}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                summary.nextOutstandingDueDateEpochDay?.let { due ->
                                    Text(
                                        text = "${appString(R.string.new_order_due_date_label)}: ${DateUtils.formatDate(due)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = MoneyUtils.formatRupees(summary.finance.effectiveTotalPaise),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    PaymentStatusPill(summary.finance.paymentStatus)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxEmptyOrders(onNewOrder: () -> Unit) {
    Column(modifier = Modifier.padding(16.dp)) {
        NoolEmptyState(
            icon = Icons.Default.ReceiptLong,
            title = appString(R.string.orders_empty_title),
            subtitle = appString(R.string.orders_empty_subtitle),
            actionLabel = appString(R.string.action_new_order),
            onAction = onNewOrder
        )
    }
}
