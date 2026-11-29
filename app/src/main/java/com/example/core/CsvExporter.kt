package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.ApprovalStatus
import com.example.data.model.MarketplaceListing
import com.example.data.model.MarketplaceOrder
import com.example.data.model.OrderStatus
import com.example.data.model.UserProfile
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExporter {

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    fun buildSellerReportCsv(
        profile: UserProfile?,
        listings: List<MarketplaceListing>,
        orders: List<MarketplaceOrder>,
        regionSettings: RegionSettings
    ): String {
        val sb = StringBuilder()
        val nowMillis = System.currentTimeMillis()
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

        val approvedCount = listings.count { it.parsedStatus == ApprovalStatus.APPROVED }
        val pendingListingsCount = listings.count { it.parsedStatus == ApprovalStatus.PENDING }
        val rejectedCount = listings.count { it.parsedStatus == ApprovalStatus.REJECTED }
        val pendingOrders = orders.filter { it.parsedStatus == OrderStatus.PENDING }
        val recentSales = orders.filter {
            it.parsedStatus == OrderStatus.CONFIRMED ||
                it.parsedStatus == OrderStatus.SHIPPED ||
                it.parsedStatus == OrderStatus.COMPLETED
        }
        val revenueByCurrency = recentSales.groupBy { it.currency }
            .mapValues { (_, list) -> list.sumOf { it.totalAmount } }

        // Section 1: Executive Summary
        sb.appendLine("VUSANI SELLER PERFORMANCE REPORT")
        sb.appendLine("Generated At,${escapeCsv(dateFormat.format(Date(nowMillis)))}")
        sb.appendLine("Business Name,${escapeCsv(profile?.businessName?.ifBlank { profile.displayName } ?: "Vusani Seller")}")
        sb.appendLine("Region / Currency,${escapeCsv("${regionSettings.country} (${regionSettings.currency})")}")
        sb.appendLine()
        sb.appendLine("SUMMARY METRICS")
        sb.appendLine("Metric,Value")
        sb.appendLine("Total Listings,${listings.size}")
        sb.appendLine("Approved Listings,$approvedCount")
        sb.appendLine("Pending Listings,$pendingListingsCount")
        sb.appendLine("Rejected Listings,$rejectedCount")
        sb.appendLine("Pending Orders,${pendingOrders.size}")
        sb.appendLine("Active & Completed Sales Orders,${recentSales.size}")
        if (revenueByCurrency.isEmpty()) {
            sb.appendLine("Recent Sales Revenue,0.00")
        } else {
            revenueByCurrency.forEach { (curr, total) ->
                sb.appendLine("Recent Sales Revenue ($curr),${String.format(Locale.US, "%.2f", total)}")
            }
        }
        sb.appendLine()

        // Section 2: Total Listings
        sb.appendLine("TOTAL LISTINGS")
        sb.appendLine("Listing ID,Title,Type,Category,Price,Currency,Approval Status,Average Rating,Reviews,Created Date")
        listings.forEach { item ->
            val createdStr = item.createdAt?.toDate()?.let { dateFormat.format(it) } ?: ""
            sb.appendLine(
                listOf(
                    escapeCsv(item.id),
                    escapeCsv(item.title),
                    escapeCsv(item.parsedType.name),
                    escapeCsv(item.category),
                    String.format(Locale.US, "%.2f", item.price),
                    escapeCsv(item.currency),
                    escapeCsv(item.parsedStatus.name),
                    String.format(Locale.US, "%.1f", item.averageRating),
                    item.reviewCount.toString(),
                    escapeCsv(createdStr)
                ).joinToString(",")
            )
        }
        sb.appendLine()

        // Section 3: Pending Orders
        sb.appendLine("PENDING ORDERS")
        sb.appendLine("Order ID,Listing Title,Buyer Name,Quantity,Unit Price,Total Amount,Currency,Status,Note,Created Date")
        pendingOrders.forEach { order ->
            val createdStr = order.createdAt?.toDate()?.let { dateFormat.format(it) } ?: ""
            sb.appendLine(
                listOf(
                    escapeCsv(order.id),
                    escapeCsv(order.listingTitle),
                    escapeCsv(order.buyerName),
                    order.quantity.toString(),
                    String.format(Locale.US, "%.2f", order.unitPrice),
                    String.format(Locale.US, "%.2f", order.totalAmount),
                    escapeCsv(order.currency),
                    escapeCsv(order.parsedStatus.name),
                    escapeCsv(order.note.orEmpty()),
                    escapeCsv(createdStr)
                ).joinToString(",")
            )
        }
        sb.appendLine()

        // Section 4: Recent Sales Performance
        sb.appendLine("RECENT SALES PERFORMANCE")
        sb.appendLine("Order ID,Listing Title,Buyer Name,Quantity,Total Amount,Currency,Order Status,Order Date")
        recentSales.sortedByDescending { it.updatedAt ?: it.createdAt }.forEach { sale ->
            val saleDate = (sale.updatedAt ?: sale.createdAt)?.toDate()?.let { dateFormat.format(it) } ?: ""
            sb.appendLine(
                listOf(
                    escapeCsv(sale.id),
                    escapeCsv(sale.listingTitle),
                    escapeCsv(sale.buyerName),
                    sale.quantity.toString(),
                    String.format(Locale.US, "%.2f", sale.totalAmount),
                    escapeCsv(sale.currency),
                    escapeCsv(sale.parsedStatus.name),
                    escapeCsv(saleDate)
                ).joinToString(",")
            )
        }

        return sb.toString()
    }

    fun writeToUri(context: Context, uri: Uri, content: String): Result<Unit> {
        return try {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(content.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: return Result.failure(IllegalStateException("Could not open destination file."))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareTextFile(
        context: Context,
        fileName: String,
        mimeType: String,
        content: String,
        chooserTitle: String
    ): Result<Unit> {
        return try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, fileName)
            file.writeText(content, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, fileName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
