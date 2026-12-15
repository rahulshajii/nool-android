package com.example.ui.payments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Receipt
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.localization.appString
import com.example.core.model.DateUtils
import com.example.core.model.ExpenseCategory
import com.example.core.model.PaymentMethod
import com.example.core.model.PaymentType
import com.example.core.money.MoneyUtils
import com.example.data.entity.ExpenseEntity
import com.example.ui.NoolViewModel
import com.example.ui.components.DatePickerFieldRow
import com.example.ui.components.NoolCard
import com.example.ui.components.NoolDatePickerDialog
import com.example.ui.components.NoolEmptyState
import com.example.ui.components.NoolTopBar
import com.example.ui.components.PaymentStatusPill
import com.example.ui.components.localizedLabel
import com.example.ui.theme.LocalNoolColors

@Composable
fun PaymentsLedgerScreen(
    viewModel: NoolViewModel,
    onBack: () -> Unit,
    onOpenOrder: (String) -> Unit
) {
    val allOrders by viewModel.allOrders.collectAsStateWithLifecycle()
    val allPayments by viewModel.allPayments.collectAsStateWithLifecycle()
    val noolColors = LocalNoolColors.current

    val orderMap = remember(allOrders) { allOrders.associateBy { it.order.id } }
    val pendingOrders = remember(allOrders) {
        allOrders.filter { !it.order.isDraft && (it.finance.outstandingPaise > 0L || it.finance.refundDuePaise > 0L) }
    }
    val totalOutstanding = remember(pendingOrders) {
        pendingOrders.sumOf { it.finance.outstandingPaise }
    }

    Scaffold(
        topBar = { NoolTopBar(title = appString(R.string.payments_title), onBack = onBack) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                NoolCard(containerColor = noolColors.sageTint) {
                    Text(appString(R.string.dashboard_outstanding), style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = MoneyUtils.formatRupees(totalOutstanding),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (totalOutstanding > 0L) noolColors.overdueText else MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (pendingOrders.isNotEmpty()) {
                item {
                    Text(appString(R.string.orders_title), style = MaterialTheme.typography.titleMedium)
                }
                items(pendingOrders, key = { "po_${it.order.id}" }) { summary ->
                    NoolCard(onClick = { onOpenOrder(summary.order.id) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(summary.customer?.name ?: "", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    summary.order.orderNumber,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            PaymentStatusPill(summary.finance.paymentStatus)
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${appString(R.string.order_detail_total)}: ${MoneyUtils.formatRupees(summary.finance.effectiveTotalPaise)}")
                            if (summary.finance.refundDuePaise > 0L) {
                                Text(
                                    text = "${appString(R.string.order_detail_refund_due)}: ${MoneyUtils.formatRupees(summary.finance.refundDuePaise)}",
                                    fontWeight = FontWeight.Bold,
                                    color = noolColors.overdueText
                                )
                            } else {
                                Text(
                                    text = "${appString(R.string.order_detail_balance)}: ${MoneyUtils.formatRupees(summary.finance.outstandingPaise)}",
                                    fontWeight = FontWeight.Bold,
                                    color = noolColors.overdueText
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(appString(R.string.customer_detail_tab_payments), style = MaterialTheme.typography.titleMedium)
            }
            if (allPayments.isEmpty()) {
                item {
                    NoolCard { Text(appString(R.string.reports_empty)) }
                }
            } else {
                items(allPayments, key = { it.id }) { p ->
                    val summary = orderMap[p.orderId]
                    val type = PaymentType.fromCode(p.type)
                    val method = PaymentMethod.fromCode(p.method)
                    NoolCard(onClick = { summary?.let { onOpenOrder(it.order.id) } }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${summary?.customer?.name ?: ""} • ${summary?.order?.orderNumber ?: ""}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${DateUtils.formatDate(p.paidAtEpochDay)} • ${type.localizedLabel()} • ${method.localizedLabel()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = (if (type == PaymentType.RECEIPT) "+" else "−") +
                                    MoneyUtils.formatRupees(p.amountPaise),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (type == PaymentType.RECEIPT) MaterialTheme.colorScheme.primary
                                else noolColors.overdueText
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpensesScreen(
    viewModel: NoolViewModel,
    onBack: () -> Unit
) {
    val expenses by viewModel.allExpenses.collectAsStateWithLifecycle()
    var editingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }

    val totalExpensesPaise = remember(expenses) { expenses.sumOf { it.amountPaise } }

    Scaffold(
        topBar = { NoolTopBar(title = appString(R.string.expenses_title), onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingExpense = null
                    showAddDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_expense_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = appString(R.string.expenses_add_new))
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                NoolCard(containerColor = LocalNoolColors.current.sandTint) {
                    Text(appString(R.string.expenses_title), style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = MoneyUtils.formatRupees(totalExpensesPaise),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (expenses.isEmpty()) {
                item {
                    NoolEmptyState(
                        icon = Icons.Default.Receipt,
                        title = appString(R.string.expenses_empty),
                        subtitle = appString(R.string.expenses_add_new),
                        actionLabel = appString(R.string.expenses_add_new),
                        onAction = { showAddDialog = true }
                    )
                }
            } else {
                items(expenses, key = { it.id }) { exp ->
                    val cat = ExpenseCategory.fromCode(exp.category)
                    NoolCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cat.localizedLabel(), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = listOfNotNull(DateUtils.formatDate(exp.expenseDateEpochDay), exp.notes)
                                        .joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = MoneyUtils.formatRupees(exp.amountPaise),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = {
                                editingExpense = exp
                                showAddDialog = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = appString(R.string.action_edit))
                            }
                            IconButton(onClick = { viewModel.deleteExpense(exp.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = appString(R.string.action_delete))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        val current = editingExpense
        var category by rememberSaveable(current?.id) {
            mutableStateOf(ExpenseCategory.fromCode(current?.category))
        }
        var amountText by rememberSaveable(current?.id) {
            mutableStateOf(current?.let { MoneyUtils.formatEditableRupees(it.amountPaise) } ?: "")
        }
        var dateEpoch by rememberSaveable(current?.id) {
            mutableStateOf(current?.expenseDateEpochDay ?: DateUtils.todayEpochDay())
        }
        var notes by rememberSaveable(current?.id) { mutableStateOf(current?.notes ?: "") }
        var showDatePicker by rememberSaveable { mutableStateOf(false) }
        var showError by rememberSaveable { mutableStateOf(false) }

        if (showDatePicker) {
            NoolDatePickerDialog(
                initialEpochDay = dateEpoch,
                onDateSelected = { dateEpoch = it },
                onDismiss = { showDatePicker = false }
            )
        }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = {
                Text(if (current == null) appString(R.string.expenses_add_new) else appString(R.string.action_edit))
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ExpenseCategory.entries.forEach { c ->
                            FilterChip(
                                selected = category == c,
                                onClick = { category = c },
                                label = { Text(c.localizedLabel()) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = {
                            amountText = it
                            showError = false
                        },
                        label = { Text(appString(R.string.payment_amount_label)) },
                        isError = showError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("expense_amount_input")
                    )
                    DatePickerFieldRow(
                        label = appString(R.string.calendar_title),
                        dateText = DateUtils.formatDate(dateEpoch),
                        onClick = { showDatePicker = true }
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(appString(R.string.payment_notes_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val paise = MoneyUtils.parseRupeesToPaise(amountText)
                        if (paise == null || paise <= 0L) {
                            showError = true
                            return@Button
                        }
                        viewModel.saveExpense(current?.id, category, paise, dateEpoch, notes)
                        showAddDialog = false
                    },
                    modifier = Modifier.testTag("save_expense_button")
                ) {
                    Text(appString(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text(appString(R.string.action_cancel)) }
            }
        )
    }
}
