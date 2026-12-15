package com.example.ui.measurements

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import com.example.core.localization.AppLanguage
import com.example.core.localization.LocalAppLanguage
import com.example.core.localization.appString
import com.example.core.model.DateUtils
import com.example.core.model.MeasurementConverter
import com.example.core.model.MeasurementUnit
import com.example.core.money.MoneyUtils
import com.example.data.entity.GarmentTypeEntity
import com.example.data.entity.MeasurementTemplateFieldEntity
import com.example.data.repository.MeasurementFieldValueInput
import com.example.data.repository.MeasurementSetWithValues
import com.example.ui.NoolViewModel
import com.example.ui.components.NoolCard
import com.example.ui.components.NoolEmptyState
import com.example.ui.components.NoolTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.localizedName
import com.example.ui.theme.LocalNoolColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeasurementBookScreen(
    initialWearerId: String?,
    viewModel: NoolViewModel,
    onBack: () -> Unit,
    onOpenTemplates: () -> Unit
) {
    val customers by viewModel.activeCustomers.collectAsStateWithLifecycle()
    val wearers by viewModel.allWearers.collectAsStateWithLifecycle()
    val garments by viewModel.activeGarmentTypes.collectAsStateWithLifecycle()
    val allFields by viewModel.allTemplateFields.collectAsStateWithLifecycle()
    val allSets by viewModel.allMeasurementSets.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    var selectedWearerId by rememberSaveable { mutableStateOf(initialWearerId ?: wearers.firstOrNull()?.id) }
    var selectedGarmentId by rememberSaveable { mutableStateOf(garments.firstOrNull()?.id ?: "garment_blouse") }
    var displayUnit by rememberSaveable { mutableStateOf(prefs.defaultUnit) }
    var editingBaseSet by remember { mutableStateOf<MeasurementSetWithValues?>(null) }
    var showEditorDialog by rememberSaveable { mutableStateOf(false) }
    var showCompareDialog by rememberSaveable { mutableStateOf(false) }

    val activeWearerId = selectedWearerId ?: wearers.firstOrNull()?.id
    val customerMap = remember(customers) { customers.associateBy { it.id } }
    val matchingSets = remember(allSets, activeWearerId, selectedGarmentId) {
        if (activeWearerId == null) emptyList()
        else allSets.filter { it.set.wearerId == activeWearerId && it.set.garmentTypeId == selectedGarmentId }
            .sortedByDescending { it.set.version }
    }

    val activeFields = remember(allFields, selectedGarmentId) {
        allFields.filter { it.garmentTypeId == selectedGarmentId && it.active }
            .sortedBy { it.sortOrder }
    }

    Scaffold(
        topBar = {
            NoolTopBar(
                title = appString(R.string.measurements_title),
                onBack = onBack,
                actions = {
                    TextButton(onClick = onOpenTemplates) {
                        Text(appString(R.string.action_edit))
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (wearers.isEmpty()) {
                item {
                    NoolEmptyState(
                        icon = Icons.Default.Straighten,
                        title = appString(R.string.customers_empty_title),
                        subtitle = appString(R.string.customers_empty_subtitle)
                    )
                }
                return@LazyColumn
            }

            // Wearer selector
            item {
                NoolCard {
                    Text(appString(R.string.new_order_wearer_label), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        wearers.forEach { w ->
                            val parentName = customerMap[w.customerId]?.name
                            val label = if (w.isSelf || parentName == null) w.name else "${w.name} ($parentName)"
                            FilterChip(
                                selected = activeWearerId == w.id,
                                onClick = { selectedWearerId = w.id },
                                label = { Text(label) }
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(appString(R.string.new_order_garment_label), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        garments.forEach { g ->
                            FilterChip(
                                selected = selectedGarmentId == g.id,
                                onClick = { selectedGarmentId = g.id },
                                label = { Text(g.localizedName()) }
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = displayUnit == MeasurementUnit.INCHES,
                            onClick = { displayUnit = MeasurementUnit.INCHES },
                            label = { Text(appString(R.string.measurements_unit_inches)) }
                        )
                        FilterChip(
                            selected = displayUnit == MeasurementUnit.CM,
                            onClick = { displayUnit = MeasurementUnit.CM },
                            label = { Text(appString(R.string.measurements_unit_cm)) }
                        )
                    }
                }
            }

            // Primary actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            editingBaseSet = matchingSets.firstOrNull()
                            showEditorDialog = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 50.dp)
                            .testTag("add_or_revise_measurement_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (matchingSets.isEmpty()) appString(R.string.measurements_add_new)
                            else appString(R.string.measurements_revise)
                        )
                    }
                    if (matchingSets.size >= 2) {
                        OutlinedButton(
                            onClick = { showCompareDialog = true },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 50.dp)
                                .testTag("compare_measurements_button")
                        ) {
                            Icon(Icons.Default.CompareArrows, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(appString(R.string.measurements_compare))
                        }
                    }
                }
            }

            if (matchingSets.isEmpty()) {
                item {
                    NoolEmptyState(
                        icon = Icons.Default.Straighten,
                        title = appString(R.string.measurements_empty),
                        subtitle = appString(R.string.measurements_add_new),
                        actionLabel = appString(R.string.measurements_add_new),
                        onAction = {
                            editingBaseSet = null
                            showEditorDialog = true
                        }
                    )
                }
            } else {
                items(matchingSets, key = { it.set.id }) { setWithVals ->
                    val measuredDate = Instant.ofEpochMilli(setWithVals.set.measuredAt)
                        .atZone(ZoneId.systemDefault())
                        .toLocalDate()
                    val ageDays = ChronoUnit.DAYS.between(measuredDate, java.time.LocalDate.now())
                    val isOld = ageDays > prefs.oldMeasurementWarningDays

                    NoolCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = appString(R.string.measurements_version_label, setWithVals.set.version),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = appString(R.string.measurements_measured_on, DateUtils.formatDate(measuredDate.toEpochDay())),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isOld) {
                            Spacer(Modifier.height(6.dp))
                            StatusPill(
                                label = appString(R.string.measurements_old_warning, prefs.oldMeasurementWarningDays),
                                containerColor = LocalNoolColors.current.sandTint,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                icon = Icons.Default.Warning
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        setWithVals.values.forEach { v ->
                            val label = if (lang == AppLanguage.MALAYALAM) {
                                v.labelSnapshotMl.ifBlank { v.labelSnapshotEn }
                            } else {
                                v.labelSnapshotEn
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = MeasurementConverter.formatValue(v.canonicalMicrometers, displayUnit),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (!setWithVals.set.notes.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = setWithVals.set.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditorDialog && activeWearerId != null) {
        MeasurementRevisionDialog(
            fields = activeFields,
            baseSet = editingBaseSet,
            initialUnit = displayUnit,
            onDismiss = { showEditorDialog = false },
            onSave = { inputs, notes ->
                scope.launch {
                    viewModel.saveMeasurementRevision(
                        wearerId = activeWearerId,
                        garmentTypeId = selectedGarmentId,
                        values = inputs,
                        notes = notes
                    )
                    showEditorDialog = false
                }
            }
        )
    }

    if (showCompareDialog && matchingSets.size >= 2) {
        val newest = matchingSets[0]
        val previous = matchingSets[1]
        AlertDialog(
            onDismissRequest = { showCompareDialog = false },
            title = { Text(appString(R.string.measurements_compare)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${appString(R.string.measurements_version_label, previous.set.version)} → ${appString(R.string.measurements_version_label, newest.set.version)}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    val prevMap = previous.values.associateBy { it.fieldId }
                    val allKeys = (newest.values.map { it.fieldId } + previous.values.map { it.fieldId }).distinct()
                    allKeys.forEach { fid ->
                        val cur = newest.values.firstOrNull { it.fieldId == fid }
                        val old = prevMap[fid]
                        val label = if (lang == AppLanguage.MALAYALAM) {
                            (cur?.labelSnapshotMl ?: old?.labelSnapshotMl).orEmpty()
                        } else {
                            (cur?.labelSnapshotEn ?: old?.labelSnapshotEn).orEmpty()
                        }
                        val oldStr = old?.let { MeasurementConverter.formatValue(it.canonicalMicrometers, displayUnit) } ?: "—"
                        val curStr = cur?.let { MeasurementConverter.formatValue(it.canonicalMicrometers, displayUnit) } ?: "—"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text("$oldStr → $curStr", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCompareDialog = false }) {
                    Text(appString(R.string.action_close))
                }
            }
        )
    }
}

@Composable
fun MeasurementRevisionDialog(
    fields: List<MeasurementTemplateFieldEntity>,
    baseSet: MeasurementSetWithValues?,
    initialUnit: MeasurementUnit,
    onDismiss: () -> Unit,
    onSave: (values: List<MeasurementFieldValueInput>, notes: String?) -> Unit
) {
    val lang = LocalAppLanguage.current
    var unit by rememberSaveable { mutableStateOf(initialUnit) }
    var notes by rememberSaveable { mutableStateOf(baseSet?.set?.notes ?: "") }
    val fieldTextMap = remember(fields, baseSet, unit) {
        mutableStateMapOf<String, String>().apply {
            val baseValues = baseSet?.values?.associateBy { it.fieldId }.orEmpty()
            fields.forEach { f ->
                val existing = baseValues[f.id]
                put(
                    f.id,
                    existing?.let {
                        MeasurementConverter.formatValue(it.canonicalMicrometers, unit, includeUnitSuffix = false)
                    } ?: ""
                )
            }
        }
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (baseSet == null) appString(R.string.measurements_add_new)
                else appString(R.string.measurements_revise)
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier.height(380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = unit == MeasurementUnit.INCHES,
                            onClick = { unit = MeasurementUnit.INCHES },
                            label = { Text(appString(R.string.measurements_unit_inches)) }
                        )
                        FilterChip(
                            selected = unit == MeasurementUnit.CM,
                            onClick = { unit = MeasurementUnit.CM },
                            label = { Text(appString(R.string.measurements_unit_cm)) }
                        )
                    }
                }
                items(fields, key = { it.id }) { field ->
                    val current = fieldTextMap[field.id].orEmpty()
                    val parsed = if (current.isBlank()) null else MeasurementConverter.parseToMicrometers(current, unit)
                    val isInvalid = current.isNotBlank() && parsed == null
                    val isUnusual = parsed != null && MeasurementConverter.isUnusualValue(parsed)
                    val label = if (lang == AppLanguage.MALAYALAM) field.labelMl.ifBlank { field.labelEn } else field.labelEn

                    Column {
                        OutlinedTextField(
                            value = current,
                            onValueChange = {
                                fieldTextMap[field.id] = it
                                validationError = null
                            },
                            label = { Text(label) },
                            isError = isInvalid,
                            supportingText = when {
                                isInvalid -> ({ Text(appString(R.string.measurements_negative_error)) })
                                isUnusual -> ({ Text(appString(R.string.measurements_unusual_warning)) })
                                else -> null
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("measurement_input_${field.id}")
                        )
                        // Quick fractional shortcuts (¼, ½, ¾)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("¼", "½", "¾").forEach { frac ->
                                AssistChip(
                                    onClick = {
                                        fieldTextMap[field.id] = MeasurementConverter.applyFractionShortcut(current, frac)
                                    },
                                    label = { Text(frac) }
                                )
                            }
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(appString(R.string.measurements_notes_label)) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (validationError != null) {
                    item {
                        Text(
                            text = validationError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val result = mutableListOf<MeasurementFieldValueInput>()
                    for (field in fields) {
                        val raw = fieldTextMap[field.id].orEmpty().trim()
                        if (raw.isEmpty()) continue
                        val micrometers = MeasurementConverter.parseToMicrometers(raw, unit)
                        if (micrometers == null) {
                            validationError = "Invalid value"
                            return@Button
                        }
                        result += MeasurementFieldValueInput(
                            fieldId = field.id,
                            labelSnapshotEn = field.labelEn,
                            labelSnapshotMl = field.labelMl,
                            canonicalMicrometers = micrometers,
                            originalUnit = unit
                        )
                    }
                    onSave(result, notes.trim().ifEmpty { null })
                },
                modifier = Modifier.testTag("save_measurement_revision_button")
            ) {
                Text(appString(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(appString(R.string.action_cancel)) }
        }
    )
}

@Composable
fun GarmentTemplatesScreen(
    viewModel: NoolViewModel,
    onBack: () -> Unit
) {
    val garments by viewModel.allGarmentTypes.collectAsStateWithLifecycle()
    val allFields by viewModel.allTemplateFields.collectAsStateWithLifecycle()
    val lang = LocalAppLanguage.current

    var editingGarment by remember { mutableStateOf<GarmentTypeEntity?>(null) }
    var showNewGarmentDialog by rememberSaveable { mutableStateOf(false) }
    var addingFieldForGarmentId by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            NoolTopBar(
                title = appString(R.string.templates_title),
                onBack = onBack,
                actions = {
                    TextButton(onClick = { showNewGarmentDialog = true }) {
                        Text(appString(R.string.action_add))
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
            items(garments, key = { it.id }) { garment ->
                val fields = allFields.filter { it.garmentTypeId == garment.id }.sortedBy { it.sortOrder }
                NoolCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(garment.localizedName(), style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${MoneyUtils.formatRupees(garment.defaultRatePaise)} • ${garment.estimatedMinutes} min",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { editingGarment = garment }) {
                            Text(appString(R.string.action_edit))
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    fields.forEach { f ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (lang == AppLanguage.MALAYALAM) f.labelMl.ifBlank { f.labelEn } else f.labelEn,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (f.active) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Switch(
                                checked = f.active,
                                onCheckedChange = { viewModel.toggleTemplateFieldActive(f) }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { addingFieldForGarmentId = garment.id },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(appString(R.string.templates_add_field))
                    }
                }
            }
        }
    }

    if (showNewGarmentDialog || editingGarment != null) {
        val g = editingGarment
        var nameEn by rememberSaveable(g?.id) { mutableStateOf(g?.nameEn ?: "") }
        var nameMl by rememberSaveable(g?.id) { mutableStateOf(g?.nameMl ?: "") }
        var rateStr by rememberSaveable(g?.id) {
            mutableStateOf(g?.let { MoneyUtils.formatEditableRupees(it.defaultRatePaise) } ?: "300")
        }
        var minsStr by rememberSaveable(g?.id) { mutableStateOf(g?.estimatedMinutes?.toString() ?: "60") }

        AlertDialog(
            onDismissRequest = {
                showNewGarmentDialog = false
                editingGarment = null
            },
            title = {
                Text(if (g == null) appString(R.string.templates_add_garment) else appString(R.string.action_edit))
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameEn,
                        onValueChange = { nameEn = it },
                        label = { Text("Name (English)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = nameMl,
                        onValueChange = { nameMl = it },
                        label = { Text("പേര് (മലയാളം)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = rateStr,
                        onValueChange = { rateStr = it },
                        label = { Text(appString(R.string.templates_default_rate)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = minsStr,
                        onValueChange = { minsStr = it },
                        label = { Text(appString(R.string.templates_est_minutes)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val paise = MoneyUtils.parseRupeesToPaise(rateStr) ?: 0L
                    val mins = minsStr.toIntOrNull() ?: 60
                    if (nameEn.isNotBlank() || nameMl.isNotBlank()) {
                        viewModel.saveGarmentType(g?.id, nameEn.ifBlank { nameMl }, nameMl.ifBlank { nameEn }, paise, mins)
                    }
                    showNewGarmentDialog = false
                    editingGarment = null
                }) {
                    Text(appString(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showNewGarmentDialog = false
                    editingGarment = null
                }) {
                    Text(appString(R.string.action_cancel))
                }
            }
        )
    }

    if (addingFieldForGarmentId != null) {
        var labelEn by rememberSaveable { mutableStateOf("") }
        var labelMl by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addingFieldForGarmentId = null },
            title = { Text(appString(R.string.templates_add_field)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = labelEn,
                        onValueChange = { labelEn = it },
                        label = { Text(appString(R.string.templates_field_name_en)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = labelMl,
                        onValueChange = { labelMl = it },
                        label = { Text(appString(R.string.templates_field_name_ml)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (labelEn.isNotBlank() || labelMl.isNotBlank()) {
                        viewModel.addTemplateField(
                            addingFieldForGarmentId!!,
                            labelEn.ifBlank { labelMl },
                            labelMl.ifBlank { labelEn }
                        )
                    }
                    addingFieldForGarmentId = null
                }) {
                    Text(appString(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { addingFieldForGarmentId = null }) {
                    Text(appString(R.string.action_cancel))
                }
            }
        )
    }
}
