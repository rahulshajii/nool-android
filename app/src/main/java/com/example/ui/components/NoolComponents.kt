package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.localization.AppLanguage
import com.example.core.localization.LocalAppLanguage
import com.example.core.localization.appString
import com.example.core.model.AggregateOrderStatus
import com.example.core.model.DesignImageType
import com.example.core.model.ExpenseCategory
import com.example.core.model.OrderItemStatus
import com.example.core.model.PaymentMethod
import com.example.core.model.PaymentStatus
import com.example.core.model.PaymentType
import com.example.data.entity.GarmentTypeEntity
import com.example.ui.theme.LocalNoolColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

fun GarmentTypeEntity?.localizedName(language: AppLanguage): String {
    if (this == null) return ""
    return if (language == AppLanguage.MALAYALAM) nameMl.ifBlank { nameEn } else nameEn.ifBlank { nameMl }
}

@Composable
fun GarmentTypeEntity?.localizedName(): String {
    return localizedName(LocalAppLanguage.current)
}

@Composable
fun OrderItemStatus.localizedLabel(): String = when (this) {
    OrderItemStatus.RECEIVED -> appString(R.string.status_received)
    OrderItemStatus.CUTTING -> appString(R.string.status_cutting)
    OrderItemStatus.STITCHING -> appString(R.string.status_stitching)
    OrderItemStatus.TRIAL_OR_ALTERATION -> appString(R.string.status_trial)
    OrderItemStatus.READY -> appString(R.string.status_ready)
    OrderItemStatus.DELIVERED -> appString(R.string.status_delivered)
    OrderItemStatus.CANCELLED -> appString(R.string.status_cancelled)
}

@Composable
fun AggregateOrderStatus.localizedLabel(): String = when (this) {
    AggregateOrderStatus.DRAFT -> appString(R.string.status_draft)
    AggregateOrderStatus.PENDING -> appString(R.string.status_pending)
    AggregateOrderStatus.IN_PROGRESS -> appString(R.string.status_in_progress)
    AggregateOrderStatus.READY -> appString(R.string.status_ready)
    AggregateOrderStatus.PARTIALLY_DELIVERED -> appString(R.string.status_partially_delivered)
    AggregateOrderStatus.DELIVERED -> appString(R.string.status_delivered)
    AggregateOrderStatus.CANCELLED -> appString(R.string.status_cancelled)
}

@Composable
fun PaymentStatus.localizedLabel(): String = when (this) {
    PaymentStatus.UNPAID -> appString(R.string.payment_unpaid)
    PaymentStatus.PARTIALLY_PAID -> appString(R.string.payment_partially_paid)
    PaymentStatus.PAID -> appString(R.string.payment_paid)
    PaymentStatus.REFUND_DUE -> appString(R.string.payment_refund_due)
}

@Composable
fun PaymentMethod.localizedLabel(): String = when (this) {
    PaymentMethod.CASH -> appString(R.string.payment_method_cash)
    PaymentMethod.UPI -> appString(R.string.payment_method_upi)
    PaymentMethod.BANK -> appString(R.string.payment_method_bank)
    PaymentMethod.OTHER -> appString(R.string.payment_method_other)
}

@Composable
fun PaymentType.localizedLabel(): String = when (this) {
    PaymentType.RECEIPT -> appString(R.string.payment_type_receipt)
    PaymentType.REFUND -> appString(R.string.payment_type_refund)
    PaymentType.REVERSAL -> appString(R.string.payment_type_reversal)
}

@Composable
fun ExpenseCategory.localizedLabel(): String = when (this) {
    ExpenseCategory.THREAD -> appString(R.string.expense_category_thread)
    ExpenseCategory.NEEDLES -> appString(R.string.expense_category_needles)
    ExpenseCategory.ELECTRICITY -> appString(R.string.expense_category_electricity)
    ExpenseCategory.MAINTENANCE -> appString(R.string.expense_category_maintenance)
    ExpenseCategory.MATERIALS -> appString(R.string.expense_category_materials)
    ExpenseCategory.OTHER -> appString(R.string.expense_category_other)
}

@Composable
fun DesignImageType.localizedLabel(): String = when (this) {
    DesignImageType.CLOTH -> appString(R.string.photo_type_cloth)
    DesignImageType.REFERENCE -> appString(R.string.photo_type_reference)
    DesignImageType.COMPLETED -> appString(R.string.photo_type_completed)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoolTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    TopAppBar(
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("top_bar_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = appString(R.string.action_back)
                    )
                }
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            titleContentColor = MaterialTheme.colorScheme.onBackground
        )
    )
}

@Composable
fun NoolCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val shape = RoundedCornerShape(18.dp)
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = containerColor),
            border = border,
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                content = content
            )
        }
    } else {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = containerColor),
            border = border,
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                content = content
            )
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(100.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun OrderStatusPill(status: AggregateOrderStatus, isOverdue: Boolean) {
    val noolColors = LocalNoolColors.current
    if (isOverdue && status != AggregateOrderStatus.DELIVERED && status != AggregateOrderStatus.CANCELLED) {
        StatusPill(
            label = appString(R.string.status_overdue),
            containerColor = noolColors.overdueTint,
            contentColor = noolColors.overdueText,
            icon = Icons.Default.ErrorOutline
        )
        return
    }
    val (bg, fg, icon) = when (status) {
        AggregateOrderStatus.READY -> Triple(noolColors.readyTint, noolColors.readyText, Icons.Default.CheckCircle)
        AggregateOrderStatus.DELIVERED -> Triple(noolColors.sageTint, MaterialTheme.colorScheme.primary, Icons.Default.CheckCircle)
        AggregateOrderStatus.IN_PROGRESS, AggregateOrderStatus.PARTIALLY_DELIVERED -> Triple(noolColors.sandTint, MaterialTheme.colorScheme.onSecondaryContainer, Icons.Default.ContentCut)
        AggregateOrderStatus.CANCELLED -> Triple(noolColors.overdueTint, noolColors.overdueText, Icons.Default.ErrorOutline)
        AggregateOrderStatus.DRAFT, AggregateOrderStatus.PENDING -> Triple(noolColors.lavenderTint, MaterialTheme.colorScheme.onTertiaryContainer, Icons.Default.Schedule)
    }
    StatusPill(label = status.localizedLabel(), containerColor = bg, contentColor = fg, icon = icon)
}

@Composable
fun ItemStatusPill(status: OrderItemStatus, isOverdue: Boolean) {
    val noolColors = LocalNoolColors.current
    if (isOverdue && status.isActive()) {
        StatusPill(
            label = "${status.localizedLabel()} • ${appString(R.string.status_overdue)}",
            containerColor = noolColors.overdueTint,
            contentColor = noolColors.overdueText,
            icon = Icons.Default.ErrorOutline
        )
        return
    }
    val (bg, fg) = when (status) {
        OrderItemStatus.READY -> noolColors.readyTint to noolColors.readyText
        OrderItemStatus.DELIVERED -> noolColors.sageTint to MaterialTheme.colorScheme.primary
        OrderItemStatus.CUTTING, OrderItemStatus.STITCHING, OrderItemStatus.TRIAL_OR_ALTERATION ->
            noolColors.sandTint to MaterialTheme.colorScheme.onSecondaryContainer
        OrderItemStatus.CANCELLED -> noolColors.overdueTint to noolColors.overdueText
        OrderItemStatus.RECEIVED -> noolColors.lavenderTint to MaterialTheme.colorScheme.onTertiaryContainer
    }
    StatusPill(label = status.localizedLabel(), containerColor = bg, contentColor = fg)
}

@Composable
fun PaymentStatusPill(status: PaymentStatus) {
    val noolColors = LocalNoolColors.current
    val (bg, fg) = when (status) {
        PaymentStatus.PAID -> noolColors.readyTint to noolColors.readyText
        PaymentStatus.PARTIALLY_PAID -> noolColors.sandTint to MaterialTheme.colorScheme.onSecondaryContainer
        PaymentStatus.UNPAID -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
        PaymentStatus.REFUND_DUE -> noolColors.overdueTint to noolColors.overdueText
    }
    StatusPill(label = status.localizedLabel(), containerColor = bg, contentColor = fg)
}

@Composable
fun NoolEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    NoolCard(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(LocalNoolColors.current.sageTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onAction,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("empty_state_action"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun DatePickerFieldRow(
    label: String,
    dateText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "date_picker_field"
) {
    NoolCard(
        modifier = modifier.testTag(testTag),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.CalendarToday,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoolDatePickerDialog(
    initialEpochDay: Long,
    onDateSelected: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val initialMillis = LocalDate.ofEpochDay(initialEpochDay)
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val selected = state.selectedDateMillis
                    if (selected != null) {
                        val epochDay = Instant.ofEpochMilli(selected)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                            .toEpochDay()
                        onDateSelected(epochDay)
                    }
                    onDismiss()
                }
            ) {
                Text(appString(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(appString(R.string.action_cancel))
            }
        }
    ) {
        DatePicker(state = state)
    }
}
