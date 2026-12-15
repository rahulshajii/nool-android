package com.example.ui.reports

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.localization.appString
import com.example.core.model.DateUtils
import com.example.core.model.PaymentType
import com.example.core.money.MoneyUtils
import com.example.core.sharing.CsvReportExporter
import com.example.ui.NoolViewModel
import com.example.ui.components.DatePickerFieldRow
import com.example.ui.components.NoolCard
import com.example.ui.components.NoolDatePickerDialog
import com.example.ui.components.NoolEmptyState
import com.example.ui.components.NoolTopBar
import com.example.ui.components.localizedName
import com.example.ui.theme.LocalNoolColors
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class ReportRange { TODAY, WEEK, MONTH, CUSTOM }

@Composable
fun ReportsScreen(
    viewModel: NoolViewModel,
    onBack: () -> Unit
) {
    val allOrders by viewModel.allOrders.collectAsStateWithLifecycle()
    val allPayments by viewModel.allPayments.collectAsStateWithLifecycle()
    val allExpenses by viewModel.allExpenses.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val today = remember { LocalDate.now() }
    var range by rememberSaveable { mutableStateOf(ReportRange.MONTH) }
    var customStartEpoch by rememberSaveable { mutableStateOf(today.minusDays(30).toEpochDay()) }
    var customEndEpoch by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    var pickingCustomStart by remember { mutableStateOf(false) }
    var pickingCustomEnd by remember { mutableStateOf(false) }

    val (fromEpoch, toEpoch) = when (range) {
        ReportRange.TODAY -> today.toEpochDay() to today.toEpochDay()
        ReportRange.WEEK -> today.minusDays(6).toEpochDay() to today.toEpochDay()
        ReportRange.MONTH -> today.withDayOfMonth(1).toEpochDay() to today.toEpochDay()
        ReportRange.CUSTOM -> minOf(customStartEpoch, customEndEpoch) to maxOf(customStartEpoch, customEndEpoch)
    }

    // Aggregate cash received BY PAYMENT DATE (net of refunds & reversals)
    val periodPayments = remember(allPayments, fromEpoch, toEpoch) {
        allPayments.filter { it.paidAtEpochDay in fromEpoch..toEpoch }
    }
    val cashReceivedNetPaise = remember(periodPayments) {
        periodPayments.sumOf { p ->
            when (PaymentType.fromCode(p.type)) {
                PaymentType.RECEIPT -> p.amountPaise
                PaymentType.REFUND, PaymentType.REVERSAL -> -p.amountPaise
            }
        }
    }

    val periodExpenses = remember(allExpenses, fromEpoch, toEpoch) {
        allExpenses.filter { it.expenseDateEpochDay in fromEpoch..toEpoch }
    }
    val totalExpensesPaise = remember(periodExpenses) { periodExpenses.sumOf { it.amountPaise } }
    val cashSurplusPaise = cashReceivedNetPaise - totalExpensesPaise

    // Distinct from cash receipts: new order value booked in this period
    val periodOrders = remember(allOrders, fromEpoch, toEpoch) {
        allOrders.filter { !it.order.isDraft && it.order.receivedDateEpochDay in fromEpoch..toEpoch }
    }
    val newOrderValuePaise = remember(periodOrders) {
        periodOrders.sumOf { it.finance.effectiveTotalPaise }
    }
    val totalOutstandingNowPaise = remember(allOrders) {
        allOrders.filter { !it.order.isDraft }.sumOf { it.finance.outstandingPaise }
    }

    val garmentBreakdown = remember(periodOrders) {
        periodOrders.flatMap { it.items }
            .groupBy { it.garmentType }
            .map { (garment, list) ->
                Triple(garment, list.sumOf { it.item.quantity }, list.sumOf { it.effectiveChargePaise })
            }
            .sortedByDescending { it.third }
    }

    val orderMap = remember(allOrders) { allOrders.associateBy { it.order.id } }
    val csvOk = appString(R.string.reports_export_success)
    val csvFail = appString(R.string.reports_export_failed)

    val csvExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = CsvReportExporter.exportToUri(
                    context = context,
                    uri = uri,
                    fromEpochDay = fromEpoch,
                    toEpochDay = toEpoch,
                    payments = allPayments,
                    expenses = allExpenses,
                    orderMap = orderMap
                )
                snackbarHostState.showSnackbar(if (res.isSuccess) csvOk else csvFail)
            }
        }
    }

    val noolColors = LocalNoolColors.current

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            NoolTopBar(
                title = appString(R.string.reports_title),
                onBack = onBack,
                actions = {
                    OutlinedButton(
                        onClick = {
                            csvExportLauncher.launch("nool_report_${LocalDate.now()}.csv")
                        },
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("export_csv_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(appString(R.string.reports_export_csv))
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        ReportRange.TODAY to appString(R.string.reports_range_today),
                        ReportRange.WEEK to appString(R.string.reports_range_week),
                        ReportRange.MONTH to appString(R.string.reports_range_month),
                        ReportRange.CUSTOM to appString(R.string.reports_range_custom)
                    ).forEach { (r, label) ->
                        FilterChip(
                            selected = range == r,
                            onClick = { range = r },
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (range == ReportRange.CUSTOM) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DatePickerFieldRow(
                            label = "From",
                            dateText = DateUtils.formatDate(fromEpoch),
                            onClick = { pickingCustomStart = true },
                            modifier = Modifier.weight(1f)
                        )
                        DatePickerFieldRow(
                            label = "To",
                            dateText = DateUtils.formatDate(toEpoch),
                            onClick = { pickingCustomEnd = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item {
                NoolCard(containerColor = noolColors.sageTint) {
                    Text(appString(R.string.reports_cash_surplus), style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = MoneyUtils.formatRupees(cashSurplusPaise),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (cashSurplusPaise >= 0L) MaterialTheme.colorScheme.primary else noolColors.overdueText
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(appString(R.string.reports_cash_received), style = MaterialTheme.typography.bodySmall)
                            Text(
                                MoneyUtils.formatRupees(cashReceivedNetPaise),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(appString(R.string.reports_expenses), style = MaterialTheme.typography.bodySmall)
                            Text(
                                MoneyUtils.formatRupees(totalExpensesPaise),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NoolCard(modifier = Modifier.weight(1f), containerColor = noolColors.lavenderTint) {
                        Text(appString(R.string.reports_order_value), style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = MoneyUtils.formatRupees(newOrderValuePaise),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${periodOrders.size} ${appString(R.string.orders_title)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    NoolCard(modifier = Modifier.weight(1f), containerColor = noolColors.sandTint) {
                        Text(appString(R.string.reports_outstanding_now), style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = MoneyUtils.formatRupees(totalOutstandingNowPaise),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (totalOutstandingNowPaise > 0L) noolColors.overdueText else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (periodPayments.isEmpty() && periodExpenses.isEmpty() && periodOrders.isEmpty()) {
                item {
                    NoolEmptyState(
                        icon = Icons.Default.BarChart,
                        title = appString(R.string.reports_empty),
                        subtitle = "${DateUtils.formatDate(fromEpoch)} – ${DateUtils.formatDate(toEpoch)}"
                    )
                }
            } else if (garmentBreakdown.isNotEmpty()) {
                item {
                    val maxValue = garmentBreakdown.maxOf { it.third }.coerceAtLeast(1L)
                    NoolCard {
                        Text(appString(R.string.reports_garment_breakdown), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        garmentBreakdown.forEach { (garment, qty, totalPaise) ->
                            val ratio = (totalPaise.toFloat() / maxValue.toFloat()).coerceIn(0.05f, 1f)
                            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${garment.localizedName()} ($qty)", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        MoneyUtils.formatRupees(totalPaise),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(ratio)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pickingCustomStart) {
        NoolDatePickerDialog(
            initialEpochDay = customStartEpoch,
            onDateSelected = { customStartEpoch = it },
            onDismiss = { pickingCustomStart = false }
        )
    }
    if (pickingCustomEnd) {
        NoolDatePickerDialog(
            initialEpochDay = customEndEpoch,
            onDateSelected = { customEndEpoch = it },
            onDismiss = { pickingCustomEnd = false }
        )
    }
}
