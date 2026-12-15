package com.example.core.sharing

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.example.R
import com.example.core.localization.AppLanguage
import com.example.core.localization.localizedResources
import com.example.core.model.DateUtils
import com.example.core.money.MoneyUtils
import com.example.data.repository.OrderSummaryModel
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class CustomerMessageTemplate {
    RECEIVED,
    READY,
    DATE_CHANGE,
    PAYMENT_REMINDER
}

object WhatsAppHelper {

    /**
     * Generates a localized, customer-friendly message using actual order values.
     * Deliberately excludes private body measurements.
     */
    fun buildOrderMessage(
        context: Context,
        summary: OrderSummaryModel,
        template: CustomerMessageTemplate,
        language: AppLanguage
    ): String {
        val res = context.localizedResources(language)
        val isMl = language == AppLanguage.MALAYALAM
        val customerName = summary.customer?.name ?: ""
        val garmentSummary = summary.items.joinToString(", ") { item ->
            val gName = if (isMl) {
                item.garmentType?.nameMl ?: item.garmentType?.nameEn ?: ""
            } else {
                item.garmentType?.nameEn ?: ""
            }
            if (item.item.quantity > 1) "${item.item.quantity} $gName" else gName
        }
        val dueDateStr = summary.nextOutstandingDueDateEpochDay?.let { DateUtils.formatDate(it) } ?: ""
        val totalStr = MoneyUtils.formatRupees(summary.finance.effectiveTotalPaise)
        val balanceStr = MoneyUtils.formatRupees(summary.finance.outstandingPaise)

        return when (template) {
            CustomerMessageTemplate.RECEIVED -> res.getString(
                R.string.msg_template_received,
                customerName,
                summary.order.orderNumber,
                garmentSummary,
                dueDateStr,
                totalStr,
                balanceStr
            )

            CustomerMessageTemplate.READY -> {
                if (summary.finance.outstandingPaise > 0L) {
                    res.getString(R.string.msg_template_ready, customerName, garmentSummary, balanceStr)
                } else {
                    res.getString(R.string.msg_template_ready_paid, customerName, garmentSummary)
                }
            }

            CustomerMessageTemplate.DATE_CHANGE -> res.getString(
                R.string.msg_template_date_change,
                customerName,
                summary.order.orderNumber,
                garmentSummary,
                dueDateStr
            )

            CustomerMessageTemplate.PAYMENT_REMINDER -> res.getString(
                R.string.msg_template_payment,
                customerName,
                balanceStr,
                summary.order.orderNumber,
                garmentSummary
            )
        }
    }

    fun isWhatsAppInstalled(context: Context): Boolean {
        val pm = context.packageManager
        return isPackageInstalled(pm, "com.whatsapp") || isPackageInstalled(pm, "com.whatsapp.w4b")
    }

    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean = try {
        pm.getPackageInfo(pkg, 0)
        true
    } catch (_: Exception) {
        false
    }

    /**
     * Opens WhatsApp with pre-filled message for user review and manual send. Never sends automatically.
     * Returns false if WhatsApp cannot be launched.
     */
    fun openWhatsApp(context: Context, phone: String?, message: String): Boolean {
        val encoded = URLEncoder.encode(message, StandardCharsets.UTF_8.name())
        val waDigits = DateUtils.toWhatsAppDigits(phone)
        val uri = if (waDigits != null) {
            Uri.parse("https://wa.me/$waDigits?text=$encoded")
        } else {
            Uri.parse("https://wa.me/?text=$encoded")
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openDialer(context: Context, phone: String?): Boolean {
        val norm = DateUtils.normalizePhone(phone)
        if (norm.isEmpty()) return false
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$norm")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareTextSystemSheet(context: Context, title: String, message: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooser = Intent.createChooser(sendIntent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
