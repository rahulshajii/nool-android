package com.example.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.localization.appString
import com.example.core.model.DateUtils
import com.example.data.repository.OrderItemDetail
import com.example.data.repository.OrderSummaryModel
import com.example.ui.NoolViewModel
import com.example.ui.components.ItemStatusPill
import com.example.ui.components.NoolCard
import com.example.ui.components.NoolTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.localizedName
import com.example.ui.theme.LocalNoolColors
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private data class CalendarEvent(
    val epochDay: Long,
    val isTrial: Boolean,
    val order: OrderSummaryModel,
    val item: OrderItemDetail
)

@Composable
fun CalendarScreen(
    viewModel: NoolViewModel,
    onOpenOrder: (String) -> Unit
) {
    val allOrders by viewModel.allOrders.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }
    var currentYear by rememberSaveable { mutableStateOf(today.year) }
    var currentMonth by rememberSaveable { mutableStateOf(today.monthValue) }
    var selectedEpochDay by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    var agendaMode by rememberSaveable { mutableStateOf(false) }

    val eventsByDay = remember(allOrders) {
        val list = mutableListOf<CalendarEvent>()
        for (order in allOrders) {
            if (order.order.isDraft) continue
            for (item in order.items) {
                list += CalendarEvent(
                    epochDay = item.item.dueDateEpochDay,
                    isTrial = false,
                    order = order,
                    item = item
                )
                item.item.trialDateEpochDay?.let { trialDay ->
                    list += CalendarEvent(
                        epochDay = trialDay,
                        isTrial = true,
                        order = order,
                        item = item
                    )
                }
            }
        }
        list.groupBy { it.epochDay }
    }

    val yearMonth = YearMonth.of(currentYear, currentMonth)
    val selectedDayEvents = eventsByDay[selectedEpochDay].orEmpty()
    val agendaEvents = remember(eventsByDay) {
        eventsByDay.entries
            .sortedBy { it.key }
            .flatMap { (_, evs) -> evs }
    }

    Scaffold(
        topBar = {
            NoolTopBar(
                title = appString(R.string.calendar_title),
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        FilterChip(
                            selected = !agendaMode,
                            onClick = { agendaMode = false },
                            label = { Text(appString(R.string.calendar_view_month)) },
                            modifier = Modifier.testTag("calendar_month_tab")
                        )
                        FilterChip(
                            selected = agendaMode,
                            onClick = { agendaMode = true },
                            label = { Text(appString(R.string.calendar_view_agenda)) },
                            modifier = Modifier.testTag("calendar_agenda_tab")
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 90.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!agendaMode) {
                item {
                    MonthGridCard(
                        yearMonth = yearMonth,
                        selectedEpochDay = selectedEpochDay,
                        todayEpochDay = today.toEpochDay(),
                        eventsByDay = eventsByDay,
                        onPrevMonth = {
                            val prev = yearMonth.minusMonths(1)
                            currentYear = prev.year
                            currentMonth = prev.monthValue
                        },
                        onNextMonth = {
                            val next = yearMonth.plusMonths(1)
                            currentYear = next.year
                            currentMonth = next.monthValue
                        },
                        onSelectDay = { selectedEpochDay = it }
                    )
                }
                item {
                    Text(
                        text = DateUtils.formatDate(selectedEpochDay),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (selectedDayEvents.isEmpty()) {
                    item {
                        NoolCard {
                            Text(
                                text = appString(R.string.calendar_no_items_date),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(selectedDayEvents, key = { "${it.item.item.id}_${it.isTrial}" }) { ev ->
                        CalendarEventCard(event = ev, onClick = { onOpenOrder(ev.order.order.id) })
                    }
                }
            } else {
                if (agendaEvents.isEmpty()) {
                    item {
                        NoolCard {
                            Text(appString(R.string.calendar_no_items_date))
                        }
                    }
                } else {
                    items(agendaEvents, key = { "ag_${it.epochDay}_${it.item.item.id}_${it.isTrial}" }) { ev ->
                        CalendarEventCard(event = ev, showDate = true, onClick = { onOpenOrder(ev.order.order.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthGridCard(
    yearMonth: YearMonth,
    selectedEpochDay: Long,
    todayEpochDay: Long,
    eventsByDay: Map<Long, List<CalendarEvent>>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (Long) -> Unit
) {
    val noolColors = LocalNoolColors.current
    val firstOfMonth = yearMonth.atDay(1)
    val startOffset = (firstOfMonth.dayOfWeek.value % 7) // Sun=0..Sat=6
    val totalDays = yearMonth.lengthOfMonth()
    val cells = List(startOffset) { null } + (1..totalDays).map { yearMonth.atDay(it) }
    val weeks = cells.chunked(7)

    NoolCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevMonth) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
            }
            Text(
                text = "${yearMonth.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${yearMonth.year}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onNextMonth) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                Text(
                    text = d,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        weeks.forEach { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    val date = week.getOrNull(i)
                    if (date == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val epoch = date.toEpochDay()
                        val events = eventsByDay[epoch].orEmpty()
                        val isSelected = epoch == selectedEpochDay
                        val isToday = epoch == todayEpochDay
                        val hasOverdue = events.any { it.item.isOverdue }
                        val hasActive = events.any { it.item.statusEnum.isActive() }

                        val bg = when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            isToday -> noolColors.sageTint
                            else -> Color.Transparent
                        }
                        val textColor = when {
                            isSelected -> MaterialTheme.colorScheme.onPrimary
                            else -> MaterialTheme.colorScheme.onSurface
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .padding(2.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(bg)
                                .clickable { onSelectDay(epoch) }
                                .defaultMinSize(minHeight = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = date.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                    color = textColor
                                )
                                if (events.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                                    hasOverdue -> noolColors.overdueText
                                                    hasActive -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.outline
                                                }
                                            )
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

@Composable
private fun CalendarEventCard(
    event: CalendarEvent,
    showDate: Boolean = false,
    onClick: () -> Unit
) {
    val noolColors = LocalNoolColors.current
    NoolCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${event.order.customer?.name ?: ""} • ${event.item.item.quantity} × ${event.item.garmentType.localizedName()}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = buildString {
                        append(event.order.order.orderNumber)
                        if (showDate) append(" • ${DateUtils.formatDate(event.epochDay)}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusPill(
                label = if (event.isTrial) appString(R.string.calendar_trial_badge)
                else appString(R.string.calendar_delivery_badge),
                containerColor = if (event.isTrial) noolColors.lavenderTint else noolColors.sageTint,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(6.dp))
        ItemStatusPill(event.item.statusEnum, event.item.isOverdue)
    }
}
