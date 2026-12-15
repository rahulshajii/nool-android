package com.example.core.sharing

import android.content.Context
import android.net.Uri
import com.example.core.model.DateUtils
import com.example.core.model.PaymentType
import com.example.core.money.MoneyUtils
import com.example.data.entity.ExpenseEntity
import com.example.data.entity.PaymentEntity
import com.example.data.repository.OrderSummaryModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

object CsvReportExporter {

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        fromEpochDay: Long,
        toEpochDay: Long,
        payments: List<PaymentEntity>,
        expenses: List<ExpenseEntity>,
        orderMap: Map<String, OrderSummaryModel>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val csv = buildCsvContent(fromEpochDay, toEpochDay, payments, expenses, orderMap)
            val stream = context.contentResolver.openOutputStream(uri)
                ?: error("Cannot open destination URI")
            stream.use { out ->
                // UTF-8 BOM helps Excel/Sheets display Malayalam text cleanly
                out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                out.write(csv.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            }
        }
    }

    fun buildCsvContent(
        fromEpochDay: Long,
        toEpochDay: Long,
        payments: List<PaymentEntity>,
        expenses: List<ExpenseEntity>,
        orderMap: Map<String, OrderSummaryModel>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Nool Financial Report,${DateUtils.formatDate(fromEpochDay)} to ${DateUtils.formatDate(toEpochDay)}")
        sb.appendLine()
        sb.appendLine("PAYMENTS (by payment date)")
        sb.appendLine("Date,Order Number,Customer,Type,Method,Amount (INR),Notes")
        payments
            .filter { it.paidAtEpochDay in fromEpochDay..toEpochDay }
            .sortedBy { it.paidAtEpochDay }
            .forEach { p ->
                val summary = orderMap[p.orderId]
                val signedPaise = if (PaymentType.fromCode(p.type) == PaymentType.RECEIPT) {
                    p.amountPaise
                } else {
                    -p.amountPaise
                }
                sb.appendLine(
                    listOf(
                        DateUtils.formatDate(p.paidAtEpochDay),
                        summary?.order?.orderNumber.orEmpty(),
                        summary?.customer?.name.orEmpty(),
                        p.type,
                        p.method,
                        MoneyUtils.formatRupees(signedPaise, includeSymbol = false),
                        p.notes.orEmpty()
                    ).joinToString(",") { escapeCsv(it) }
                )
            }

        sb.appendLine()
        sb.appendLine("EXPENSES")
        sb.appendLine("Date,Category,Amount (INR),Notes")
        expenses
            .filter { it.expenseDateEpochDay in fromEpochDay..toEpochDay }
            .sortedBy { it.expenseDateEpochDay }
            .forEach { e ->
                sb.appendLine(
                    listOf(
                        DateUtils.formatDate(e.expenseDateEpochDay),
                        e.category,
                        MoneyUtils.formatRupees(e.amountPaise, includeSymbol = false),
                        e.notes.orEmpty()
                    ).joinToString(",") { escapeCsv(it) }
                )
            }

        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        val safe = if (value.startsWith("=") || value.startsWith("+") || value.startsWith("-") || value.startsWith("@")) {
            "'$value"
        } else {
            value
        }
        return if (safe.contains(",") || safe.contains("\"") || safe.contains("\n")) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else {
            safe
        }
    }
}
