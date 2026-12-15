package com.example.ui.orders

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.core.model.OrderCalculators
import com.example.core.model.OrderItemStatus
import com.example.core.model.PaymentMethod
import com.example.core.money.MoneyUtils
import com.example.data.entity.OrderEntity
import com.example.data.repository.NewOrderItemInput
import com.example.ui.NoolViewModel
import com.example.ui.components.DatePickerFieldRow
import com.example.ui.components.NoolCard
import com.example.ui.components.NoolDatePickerDialog
import com.example.ui.components.NoolTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.localizedLabel
import com.example.ui.components.localizedName
import com.example.ui.customers.CustomerFormDialog
import com.example.ui.measurements.MeasurementRevisionDialog
import com.example.ui.theme.LocalNoolColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private data class DraftGarmentItemState(
    val localId: Int,
    val wearerId: String = "",
    val garmentTypeId: String = "garment_blouse",
    val measurementSetId: String? = null,
    val quantityText: String = "1",
    val unitRateText: String = "450",
    val extrasText: String = "",
    val discountText: String = "",
    val dueDateEpochDay: Long = DateUtils.todayEpochDay() + 3,
    val trialDateEpochDay: Long? = null,
    val instructions: String = ""
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewOrderScreen(
    preselectedCustomerId: String?,
    viewModel: NoolViewModel,
    onBack: () -> Unit,
    onOrderCreated: (orderId: String) -> Unit
) {
    val customers by viewModel.activeCustomers.collectAsStateWithLifecycle()
    val allWearers by viewModel.allWearers.collectAsStateWithLifecycle()
    val garments by viewModel.activeGarmentTypes.collectAsStateWithLifecycle()
    val allFields by viewModel.allTemplateFields.collectAsStateWithLifecycle()
    val allSets by viewModel.allMeasurementSets.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val pendingVoice by viewModel.pendingVoiceOrder.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var selectedCustomerId by rememberSaveable { mutableStateOf(preselectedCustomerId) }
    var customerSearch by rememberSaveable { mutableStateOf("") }
    var receivedDateEpochDay by rememberSaveable { mutableStateOf(DateUtils.todayEpochDay()) }
    var orderNotes by rememberSaveable { mutableStateOf("") }
    var advanceText by rememberSaveable { mutableStateOf("") }
    var advanceMethod by rememberSaveable { mutableStateOf(PaymentMethod.CASH) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val draftItems = remember {
        mutableStateListOf(
            DraftGarmentItemState(
                localId = 1,
                garmentTypeId = garments.firstOrNull()?.id ?: "garment_blouse",
                unitRateText = MoneyUtils.formatEditableRupees(garments.firstOrNull()?.defaultRatePaise ?: 450_00L)
            )
        )
    }

    // Apply optional voice prefill once
    LaunchedEffect(pendingVoice, customers, garments) {
        val voice = pendingVoice ?: return@LaunchedEffect
        val matchedCustomer = voice.suggestedCustomerName?.let { nameHint ->
            customers.firstOrNull { it.name.contains(nameHint, ignoreCase = true) }
        }
        if (matchedCustomer != null) {
            selectedCustomerId = matchedCustomer.id
        } else if (!voice.suggestedCustomerName.isNullOrBlank()) {
            customerSearch = voice.suggestedCustomerName
        }

        val matchedGarment = voice.suggestedGarmentCode?.let { code ->
            garments.firstOrNull { it.code.equals(code, ignoreCase = true) }
        } ?: garments.firstOrNull()

        if (draftItems.isNotEmpty()) {
            val first = draftItems[0]
            draftItems[0] = first.copy(
                garmentTypeId = matchedGarment?.id ?: first.garmentTypeId,
                quantityText = (voice.suggestedQuantity ?: 1).toString(),
                unitRateText = voice.suggestedUnitRatePaise?.let { MoneyUtils.formatEditableRupees(it) }
                    ?: matchedGarment?.let { MoneyUtils.formatEditableRupees(it.defaultRatePaise) }
                    ?: first.unitRateText,
                dueDateEpochDay = voice.suggestedDueDateEpochDay ?: first.dueDateEpochDay,
                instructions = voice.notes
            )
        }
        voice.suggestedAdvancePaise?.let {
            advanceText = MoneyUtils.formatEditableRupees(it)
        }
        orderNotes = voice.notes
        viewModel.setPendingVoiceOrder(null)
    }

    val customerWearers = remember(allWearers, selectedCustomerId) {
        if (selectedCustomerId == null) emptyList()
        else allWearers.filter { it.customerId == selectedCustomerId }
    }

    // Automatically assign default Self wearer and latest measurement when customer changes
    LaunchedEffect(selectedCustomerId, customerWearers) {
        val defaultWearer = customerWearers.firstOrNull { it.isSelf } ?: customerWearers.firstOrNull()
        if (defaultWearer != null) {
            draftItems.forEachIndexed { idx, item ->
                if (item.wearerId.isEmpty() || customerWearers.none { it.id == item.wearerId }) {
                    val latestSet = allSets
                        .filter { it.set.wearerId == defaultWearer.id && it.set.garmentTypeId == item.garmentTypeId }
                        .maxByOrNull { it.set.version }
                    draftItems[idx] = item.copy(
                        wearerId = defaultWearer.id,
                        measurementSetId = latestSet?.set?.id
                    )
                }
            }
        }
    }

    var showCreateCustomerDialog by rememberSaveable { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var pickingDateForItemIndex by remember { mutableStateOf<Pair<Int, Boolean>?>(null) } // index to isTrial
    var recordingMeasurementForIndex by remember { mutableStateOf<Int?>(null) }
    var createdOrderPopup by remember { mutableStateOf<OrderEntity?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val hasUnsavedWork = selectedCustomerId != null || orderNotes.isNotBlank() || advanceText.isNotBlank()

    BackHandler(enabled = hasUnsavedWork && createdOrderPopup == null) {
        showDiscardDialog = true
    }

    val computedTotalPaise = draftItems.sumOf { item ->
        val qty = item.quantityText.toIntOrNull() ?: 0
        val rate = MoneyUtils.parseRupeesToPaise(item.unitRateText) ?: 0L
        val extras = MoneyUtils.parseRupeesToPaise(item.extrasText) ?: 0L
        val discount = MoneyUtils.parseRupeesToPaise(item.discountText) ?: 0L
        OrderCalculators.calculateItemChargePaise(
            quantity = qty,
            unitRatePaise = rate,
            extrasPaise = extras,
            discountPaise = discount,
            status = OrderItemStatus.RECEIVED,
            cancellationSettlementPaise = null
        )
    }
    val advancePaise = MoneyUtils.parseRupeesToPaise(advanceText) ?: 0L
    val remainingPaise = (computedTotalPaise - advancePaise).coerceAtLeast(0L)

    // Workload evaluation for earliest due date among items
    val garmentsById = remember(garments) { garments.associateBy { it.id } }
    val earliestDue = draftItems.minOfOrNull { it.dueDateEpochDay } ?: (DateUtils.todayEpochDay() + 3)
    val proposedMinutes = draftItems.sumOf { item ->
        val qty = (item.quantityText.toIntOrNull() ?: 1).coerceAtLeast(1)
        val est = garmentsById[item.garmentTypeId]?.estimatedMinutes ?: 60
        qty * est
    }
    val workloadEval = remember(earliestDue, proposedMinutes, garmentsById) {
        viewModel.evaluateWorkload(earliestDue, proposedMinutes)
    }

    val errNoCustomer = appString(R.string.new_order_error_no_customer)
    val errNoItems = appString(R.string.new_order_error_no_items)
    val errInvalidQty = appString(R.string.new_order_error_invalid_qty)

    fun attemptSave(isDraft: Boolean) {
        if (isSaving) return
        val custId = selectedCustomerId
        if (custId == null) {
            validationError = errNoCustomer
            return
        }
        if (draftItems.isEmpty()) {
            validationError = errNoItems
            return
        }
        val fallbackWearer = customerWearers.firstOrNull()?.id
        if (fallbackWearer == null) {
            validationError = errNoCustomer
            return
        }

        val itemInputs = mutableListOf<NewOrderItemInput>()
        for (item in draftItems) {
            val qty = item.quantityText.toIntOrNull() ?: 0
            if (qty < 1) {
                validationError = errInvalidQty
                return
            }
            val ratePaise = MoneyUtils.parseRupeesToPaise(item.unitRateText) ?: 0L
            val extrasPaise = MoneyUtils.parseRupeesToPaise(item.extrasText) ?: 0L
            val discountPaise = MoneyUtils.parseRupeesToPaise(item.discountText) ?: 0L
            itemInputs += NewOrderItemInput(
                wearerId = item.wearerId.ifBlank { fallbackWearer },
                garmentTypeId = item.garmentTypeId,
                immutableMeasurementSetId = item.measurementSetId,
                quantity = qty,
                unitRatePaise = ratePaise,
                extrasPaise = extrasPaise,
                discountPaise = discountPaise,
                dueDateEpochDay = item.dueDateEpochDay,
                trialDateEpochDay = item.trialDateEpochDay,
                instructions = item.instructions.trim().ifEmpty { null },
                isPartiallyMeasured = item.measurementSetId == null
            )
        }

        validationError = null
        isSaving = true
        scope.launch {
            try {
                val created = viewModel.createOrder(
                    customerId = custId,
                    receivedDateEpochDay = receivedDateEpochDay,
                    notes = orderNotes,
                    isDraft = isDraft,
                    items = itemInputs,
                    advancePaise = advancePaise,
                    advanceMethod = advanceMethod
                )
                createdOrderPopup = created
            } finally {
                isSaving = false
            }
        }
    }

    Scaffold(
        topBar = {
            NoolTopBar(
                title = appString(R.string.new_order_title),
                onBack = {
                    if (hasUnsavedWork) showDiscardDialog = true else onBack()
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // STEP 1: Customer
            item {
                NoolCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = appString(R.string.new_order_step_customer),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(
                            onClick = { showCreateCustomerDialog = true },
                            modifier = Modifier.testTag("new_order_create_customer_inline")
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(appString(R.string.new_order_create_inline))
                        }
                    }

                    OutlinedTextField(
                        value = customerSearch,
                        onValueChange = { customerSearch = it },
                        placeholder = { Text(appString(R.string.customers_search_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))

                    val visibleCustomers = customers.filter { c ->
                        val q = customerSearch.trim().lowercase()
                        q.isEmpty() || c.name.lowercase().contains(q) || c.phone?.contains(q) == true
                    }.take(8)

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        visibleCustomers.forEach { c ->
                            FilterChip(
                                selected = selectedCustomerId == c.id,
                                onClick = { selectedCustomerId = c.id },
                                label = { Text(c.name) },
                                modifier = Modifier.testTag("select_customer_${c.id}")
                            )
                        }
                    }
                }
            }

            // STEP 2: Garment Items
            item {
                Text(
                    text = appString(R.string.new_order_step_items),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            itemsIndexed(draftItems, key = { _, item -> item.localId }) { idx, item ->
                val garment = garmentsById[item.garmentTypeId]
                val wearerSets = remember(allSets, item.wearerId, item.garmentTypeId) {
                    allSets.filter { it.set.wearerId == item.wearerId && it.set.garmentTypeId == item.garmentTypeId }
                        .sortedByDescending { it.set.version }
                }
                val selectedSet = wearerSets.firstOrNull { it.set.id == item.measurementSetId }
                val isOldMeasurement = selectedSet?.let {
                    val mDate = Instant.ofEpochMilli(it.set.measuredAt).atZone(ZoneId.systemDefault()).toLocalDate()
                    ChronoUnit.DAYS.between(mDate, java.time.LocalDate.now()) > prefs.oldMeasurementWarningDays
                } ?: false

                NoolCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "#${idx + 1} ${garment.localizedName()}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (draftItems.size > 1) {
                            IconButton(onClick = { draftItems.removeAt(idx) }) {
                                Icon(Icons.Default.Delete, contentDescription = appString(R.string.action_delete))
                            }
                        }
                    }

                    // Wearer selection
                    if (customerWearers.size > 1) {
                        Spacer(Modifier.height(6.dp))
                        Text(appString(R.string.new_order_wearer_label), style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            customerWearers.forEach { w ->
                                FilterChip(
                                    selected = item.wearerId == w.id,
                                    onClick = {
                                        val latest = allSets
                                            .filter { it.set.wearerId == w.id && it.set.garmentTypeId == item.garmentTypeId }
                                            .maxByOrNull { it.set.version }
                                        draftItems[idx] = item.copy(wearerId = w.id, measurementSetId = latest?.set?.id)
                                    },
                                    label = { Text(w.name) }
                                )
                            }
                        }
                    }

                    // Garment type selector
                    Spacer(Modifier.height(8.dp))
                    Text(appString(R.string.new_order_garment_label), style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        garments.forEach { g ->
                            FilterChip(
                                selected = item.garmentTypeId == g.id,
                                onClick = {
                                    val latest = allSets
                                        .filter { it.set.wearerId == item.wearerId && it.set.garmentTypeId == g.id }
                                        .maxByOrNull { it.set.version }
                                    draftItems[idx] = item.copy(
                                        garmentTypeId = g.id,
                                        unitRateText = MoneyUtils.formatEditableRupees(g.defaultRatePaise),
                                        measurementSetId = latest?.set?.id
                                    )
                                },
                                label = { Text(g.localizedName()) }
                            )
                        }
                    }

                    // Measurement snapshot chooser
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (wearerSets.isNotEmpty()) {
                            val latest = wearerSets.first()
                            FilterChip(
                                selected = item.measurementSetId == latest.set.id,
                                onClick = { draftItems[idx] = item.copy(measurementSetId = latest.set.id) },
                                label = {
                                    Text(
                                        "${appString(R.string.new_order_measurement_reuse)} (v${latest.set.version})"
                                    )
                                }
                            )
                        }
                        if (item.wearerId.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { recordingMeasurementForIndex = idx },
                                modifier = Modifier.defaultMinSize(minHeight = 42.dp)
                            ) {
                                Text(appString(R.string.new_order_measurement_record))
                            }
                        }
                    }
                    if (item.measurementSetId == null) {
                        Spacer(Modifier.height(4.dp))
                        StatusPill(
                            label = appString(R.string.measurements_partial_badge),
                            containerColor = LocalNoolColors.current.lavenderTint,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    } else if (isOldMeasurement) {
                        Spacer(Modifier.height(4.dp))
                        StatusPill(
                            label = appString(R.string.measurements_old_warning, prefs.oldMeasurementWarningDays),
                            containerColor = LocalNoolColors.current.sandTint,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            icon = Icons.Default.Warning
                        )
                    }

                    // Qty & Rate
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = item.quantityText,
                            onValueChange = { draftItems[idx] = item.copy(quantityText = it.filter(Char::isDigit)) },
                            label = { Text(appString(R.string.new_order_quantity_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("order_item_qty_$idx")
                        )
                        OutlinedTextField(
                            value = item.unitRateText,
                            onValueChange = { draftItems[idx] = item.copy(unitRateText = it) },
                            label = { Text(appString(R.string.new_order_unit_rate_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.5f)
                                .testTag("order_item_rate_$idx")
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = item.extrasText,
                            onValueChange = { draftItems[idx] = item.copy(extrasText = it) },
                            label = { Text(appString(R.string.new_order_extras_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = item.discountText,
                            onValueChange = { draftItems[idx] = item.copy(discountText = it) },
                            label = { Text(appString(R.string.new_order_discount_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DatePickerFieldRow(
                            label = appString(R.string.new_order_due_date_label),
                            dateText = DateUtils.formatDate(item.dueDateEpochDay),
                            onClick = { pickingDateForItemIndex = idx to false },
                            modifier = Modifier.weight(1f),
                            testTag = "order_item_due_date_$idx"
                        )
                        DatePickerFieldRow(
                            label = appString(R.string.new_order_trial_date_label),
                            dateText = item.trialDateEpochDay?.let { DateUtils.formatDate(it) } ?: "—",
                            onClick = { pickingDateForItemIndex = idx to true },
                            modifier = Modifier.weight(1f),
                            testTag = "order_item_trial_date_$idx"
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = item.instructions,
                        onValueChange = { draftItems[idx] = item.copy(instructions = it) },
                        label = { Text(appString(R.string.new_order_instructions_label)) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                OutlinedButton(
                    onClick = {
                        val defaultGarment = garments.firstOrNull()
                        val defaultWearer = customerWearers.firstOrNull()?.id ?: ""
                        val nextId = (draftItems.maxOfOrNull { it.localId } ?: 0) + 1
                        draftItems.add(
                            DraftGarmentItemState(
                                localId = nextId,
                                wearerId = defaultWearer,
                                garmentTypeId = defaultGarment?.id ?: "garment_blouse",
                                unitRateText = MoneyUtils.formatEditableRupees(defaultGarment?.defaultRatePaise ?: 450_00L)
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("add_another_garment_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(appString(R.string.new_order_add_item))
                }
            }

            // Workload warning banner (rule-based transparent warning with manual override allowed)
            if (workloadEval.isOverloaded) {
                item {
                    NoolCard(containerColor = LocalNoolColors.current.sandTint) {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = appString(
                                    R.string.new_order_workload_warning,
                                    (workloadEval.requiredMinutesUntilDeadline + 59) / 60,
                                    DateUtils.formatDate(earliestDue),
                                    (workloadEval.availableMinutesUntilDeadline) / 60,
                                    DateUtils.formatDate(workloadEval.suggestedDueDateEpochDay)
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // STEP 3: Review & Advance Payment
            item {
                NoolCard(containerColor = LocalNoolColors.current.sageTint) {
                    Text(
                        text = appString(R.string.new_order_step_payment),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(appString(R.string.order_detail_total), style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = MoneyUtils.formatRupees(computedTotalPaise),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = advanceText,
                        onValueChange = { advanceText = it },
                        label = { Text(appString(R.string.new_order_advance_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_order_advance_input")
                    )
                    if (advancePaise > 0L) {
                        Spacer(Modifier.height(8.dp))
                        Text(appString(R.string.new_order_payment_method), style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PaymentMethod.entries.forEach { m ->
                                FilterChip(
                                    selected = advanceMethod == m,
                                    onClick = { advanceMethod = m },
                                    label = { Text(m.localizedLabel()) }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(appString(R.string.order_detail_balance), style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = MoneyUtils.formatRupees(remainingPaise),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = orderNotes,
                        onValueChange = { orderNotes = it },
                        label = { Text(appString(R.string.new_order_notes_label)) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (validationError != null) {
                item {
                    Text(
                        text = validationError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { attemptSave(isDraft = false) },
                        enabled = !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 54.dp)
                            .testTag("save_confirm_order_button")
                    ) {
                        Text(appString(R.string.new_order_save_confirm), style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedButton(
                        onClick = { attemptSave(isDraft = true) },
                        enabled = !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("save_draft_order_button")
                    ) {
                        Text(appString(R.string.new_order_save_draft))
                    }
                }
            }
        }
    }

    if (showCreateCustomerDialog) {
        CustomerFormDialog(
            initialCustomer = null,
            viewModel = viewModel,
            onDismiss = { showCreateCustomerDialog = false },
            onSaved = { newId ->
                showCreateCustomerDialog = false
                if (newId != null) selectedCustomerId = newId
            }
        )
    }

    if (pickingDateForItemIndex != null) {
        val (itemIdx, isTrial) = pickingDateForItemIndex!!
        val currentEpoch = if (isTrial) {
            draftItems[itemIdx].trialDateEpochDay ?: (DateUtils.todayEpochDay() + 2)
        } else {
            draftItems[itemIdx].dueDateEpochDay
        }
        NoolDatePickerDialog(
            initialEpochDay = currentEpoch,
            onDateSelected = { chosen ->
                draftItems[itemIdx] = if (isTrial) {
                    draftItems[itemIdx].copy(trialDateEpochDay = chosen)
                } else {
                    draftItems[itemIdx].copy(dueDateEpochDay = chosen)
                }
            },
            onDismiss = { pickingDateForItemIndex = null }
        )
    }

    if (recordingMeasurementForIndex != null) {
        val idx = recordingMeasurementForIndex!!
        val item = draftItems[idx]
        val fields = allFields.filter { it.garmentTypeId == item.garmentTypeId && it.active }.sortedBy { it.sortOrder }
        val baseSet = allSets
            .filter { it.set.wearerId == item.wearerId && it.set.garmentTypeId == item.garmentTypeId }
            .maxByOrNull { it.set.version }
        MeasurementRevisionDialog(
            fields = fields,
            baseSet = baseSet,
            initialUnit = prefs.defaultUnit,
            onDismiss = { recordingMeasurementForIndex = null },
            onSave = { values, notes ->
                scope.launch {
                    val savedSet = viewModel.saveMeasurementRevision(
                        wearerId = item.wearerId,
                        garmentTypeId = item.garmentTypeId,
                        values = values,
                        notes = notes
                    )
                    draftItems[idx] = item.copy(measurementSetId = savedSet.id)
                    recordingMeasurementForIndex = null
                }
            }
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(appString(R.string.unsaved_changes_title)) },
            text = { Text(appString(R.string.unsaved_changes_message)) },
            confirmButton = {
                Button(onClick = {
                    showDiscardDialog = false
                    onBack()
                }) {
                    Text(appString(R.string.action_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(appString(R.string.action_keep_editing))
                }
            }
        )
    }

    if (createdOrderPopup != null) {
        val created = createdOrderPopup!!
        AlertDialog(
            onDismissRequest = {
                createdOrderPopup = null
                onOrderCreated(created.id)
            },
            icon = {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(appString(R.string.new_order_created_title)) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(appString(R.string.new_order_cloth_tag_hint), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = created.orderNumber,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        createdOrderPopup = null
                        onOrderCreated(created.id)
                    },
                    modifier = Modifier.testTag("order_created_ok_button")
                ) {
                    Text(appString(R.string.action_confirm))
                }
            }
        )
    }
}
