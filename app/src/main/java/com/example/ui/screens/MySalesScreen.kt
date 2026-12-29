package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.domain.StockAnalytics
import com.example.ui.ProductSaleStat
import com.example.ui.StockBookViewModel
import com.example.ui.components.BiButtonText
import com.example.ui.components.BiText
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PremiumCard
import com.example.ui.components.ProductSalesBarList
import com.example.ui.components.formatDateOnly
import com.example.ui.components.formatQty
import com.example.ui.components.formatTimeOnly
import com.example.ui.theme.BrandDarkOrange
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StockBookTheme
import java.util.Calendar
import java.util.TimeZone

private data class SaleHistoryRow(
    val sale: SaleEntity,
    val item: SaleItemEntity
)

/**
 * MY SALES Screen:
 * - Initially empty until sales are recorded
 * - Complete sales history showing main product, subproduct, weight, qty sold, exact date & time
 * - Date-wise & Year-wise filters
 * - Daily Total & Product-wise Sales breakdown
 * - Edit sale quantity & Cancel sale (atomically updates stock & movement history)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MySalesScreen(
    sales: List<SaleEntity>,
    saleItems: List<SaleItemEntity>,
    onEditSaleQty: (saleItemId: String, saleId: String, newQty: Double) -> Unit,
    onCancelSale: (saleId: String) -> Unit
) {
    val extras = StockBookTheme.extras
    var selectedDateMillis by remember { mutableStateOf<Long?>(null) }
    var todayOnly by remember { mutableStateOf(false) }
    var selectedYear by remember { mutableStateOf<Int?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    var editTarget by remember { mutableStateOf<SaleHistoryRow?>(null) }
    var cancelTarget by remember { mutableStateOf<SaleHistoryRow?>(null) }

    val rows = remember(sales, saleItems) {
        val activeSales = sales.filter { it.deletedAt == null }.associateBy { it.id }
        saleItems.mapNotNull { item ->
            val sale = activeSales[item.saleId] ?: return@mapNotNull null
            SaleHistoryRow(sale, item)
        }.sortedByDescending { it.sale.saleDate }
    }

    val availableYears = remember(rows) {
        val cal = Calendar.getInstance()
        rows.map {
            cal.timeInMillis = it.sale.saleDate
            cal.get(Calendar.YEAR)
        }.distinct().sortedDescending()
    }

    val filteredRows = remember(rows, selectedDateMillis, todayOnly, selectedYear) {
        val todayStart = StockBookViewModel.startOfDayMillis(System.currentTimeMillis())
        val cal = Calendar.getInstance()
        rows.filter { row ->
            val ts = row.sale.saleDate
            val matchesToday = if (todayOnly) ts in todayStart until (todayStart + StockBookViewModel.DAY_MS) else true
            val matchesDate = if (selectedDateMillis != null) {
                val start = StockBookViewModel.startOfDayMillis(selectedDateMillis!!)
                ts in start until (start + StockBookViewModel.DAY_MS)
            } else true
            val matchesYear = if (selectedYear != null) {
                cal.timeInMillis = ts
                cal.get(Calendar.YEAR) == selectedYear
            } else true
            matchesToday && matchesDate && matchesYear
        }
    }

    val filteredTotalQty = remember(filteredRows) { filteredRows.sumOf { it.item.quantity } }
    val groupedSales = remember(filteredRows) {
        StockAnalytics.groupSaleItemsByProductAndSub(filteredRows.map { it.item })
    }
    val productWiseStats = remember(groupedSales) {
        groupedSales.map { ProductSaleStat(it.productId, it.productName, it.totalSoldQty) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            BiText(
                resId = R.string.my_sales_title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = if (extras.isDark) MaterialTheme.colorScheme.onBackground else BrandDarkOrange
            )
            BiText(
                resId = R.string.my_sales_subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(10.dp))

            // Date-wise & Year-wise filters
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !todayOnly && selectedDateMillis == null && selectedYear == null,
                    onClick = { todayOnly = false; selectedDateMillis = null; selectedYear = null },
                    label = { BiText(R.string.common_all, style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = todayOnly,
                    onClick = {
                        todayOnly = !todayOnly
                        if (todayOnly) { selectedDateMillis = null; selectedYear = null }
                    },
                    label = { BiText(R.string.common_today, style = MaterialTheme.typography.labelSmall) }
                )
                FilterChip(
                    selected = selectedDateMillis != null,
                    onClick = { showDatePicker = true },
                    leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = {
                        val dateMs = selectedDateMillis
                        if (dateMs != null) {
                            Text(formatDateOnly(dateMs), style = MaterialTheme.typography.labelSmall)
                        } else {
                            BiText(R.string.common_pick_date, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                )
                availableYears.forEach { yr ->
                    FilterChip(
                        selected = selectedYear == yr,
                        onClick = {
                            selectedYear = if (selectedYear == yr) null else yr
                            if (selectedYear != null) { todayOnly = false; selectedDateMillis = null }
                        },
                        label = { Text(yr.toString(), style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily)) }
                    )
                }
                if (todayOnly || selectedDateMillis != null || selectedYear != null) {
                    IconButton(onClick = { todayOnly = false; selectedDateMillis = null; selectedYear = null }) {
                        Icon(Icons.Outlined.Clear, contentDescription = stringResource(R.string.common_clear))
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (rows.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                    titleRes = R.string.my_sales_empty_title,
                    subtitleRes = R.string.my_sales_empty_body
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Summary Total Card
                    item(key = "summary_card") {
                        PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BiText(
                                    resId = R.string.my_sales_daily_total,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatQty(filteredTotalQty),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = extras.orange
                                )
                            }
                        }
                    }

                    // Product-wise Sales Summary Bar Chart
                    if (productWiseStats.isNotEmpty()) {
                        item(key = "product_wise_card") {
                            PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                                BiText(
                                    resId = R.string.my_sales_product_wise,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(Modifier.height(10.dp))
                                ProductSalesBarList(stats = productWiseStats)
                            }
                        }
                    }

                    // Grouped Product & Sub-product Breakdown
                    if (groupedSales.isNotEmpty()) {
                        item(key = "grouped_breakdown_card") {
                            PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                                BiText(
                                    resId = R.string.reports_grouped_summary,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(Modifier.height(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    groupedSales.forEach { group ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = extras.orange.copy(alpha = 0.08f),
                                            border = BorderStroke(1.dp, extras.orange.copy(alpha = 0.22f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = group.productName,
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = if (extras.isDark) MaterialTheme.colorScheme.onSurface else BrandDarkOrange,
                                                        modifier = Modifier.weight(1f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = formatQty(group.totalSoldQty),
                                                        style = MaterialTheme.typography.labelLarge.copy(
                                                            fontFamily = MonoFontFamily,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        color = extras.darkOrange
                                                    )
                                                }
                                                group.subProducts.forEach { sub ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = buildString {
                                                                append("• ")
                                                                append(sub.subProductName)
                                                                if (sub.weightLabel.isNotBlank()) append(" (${sub.weightLabel})")
                                                            },
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.weight(1f),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Spacer(Modifier.width(8.dp))
                                                        BiText(
                                                            resId = R.string.my_sales_sold_qty,
                                                            formatQty(sub.soldQty),
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                            color = extras.orange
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

                    if (filteredRows.isEmpty()) {
                        item(key = "no_match") {
                            PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18.dp) {
                                BiText(R.string.my_sales_no_match, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    } else {
                        items(filteredRows, key = { it.item.id }) { row ->
                            PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = row.item.productNameSnapshot,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = extras.orange,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = row.item.subProductNameSnapshot.ifBlank { row.item.productNameSnapshot },
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (row.item.weightLabelSnapshot.isNotBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = extras.orange.copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        text = row.item.weightLabelSnapshot,
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                        color = extras.darkOrange,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        BiText(
                                            resId = R.string.my_sales_sold_qty,
                                            formatQty(row.item.quantity),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${formatDateOnly(row.sale.saleDate)} • ${formatTimeOnly(row.sale.saleDate)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Row {
                                        IconButton(
                                            onClick = { editTarget = row },
                                            modifier = Modifier.testTag("edit_sale_${row.item.id}")
                                        ) {
                                            Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.action_edit), modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(
                                            onClick = { cancelTarget = row },
                                            modifier = Modifier.testTag("cancel_sale_${row.item.id}")
                                        ) {
                                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = selectedDateMillis ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val utcMillis = state.selectedDateMillis
                    if (utcMillis != null) {
                        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
                        utcCal.timeInMillis = utcMillis
                        val localCal = Calendar.getInstance()
                        localCal.set(utcCal.get(Calendar.YEAR), utcCal.get(Calendar.MONTH), utcCal.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
                        localCal.set(Calendar.MILLISECOND, 0)
                        selectedDateMillis = localCal.timeInMillis
                        todayOnly = false
                        selectedYear = null
                    }
                    showDatePicker = false
                }) {
                    BiButtonText(R.string.action_confirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { BiButtonText(R.string.action_cancel) }
            }
        ) {
            DatePicker(state = state)
        }
    }

    editTarget?.let { row ->
        var qtyText by remember(row.item.id) { mutableStateOf(formatQty(row.item.quantity)) }
        AlertDialog(
            onDismissRequest = { editTarget = null },
            title = {
                Column {
                    BiText(R.string.my_sales_edit_title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(
                        text = "${row.item.productNameSnapshot} • ${row.item.subProductNameSnapshot} ${row.item.weightLabelSnapshot}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            text = {
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { BiText(R.string.stocks_qty, style = MaterialTheme.typography.labelMedium) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_sale_qty_input")
                )
            },
            confirmButton = {
                val parsed = qtyText.toDoubleOrNull() ?: 0.0
                Button(
                    onClick = {
                        onEditSaleQty(row.item.id, row.sale.id, parsed)
                        editTarget = null
                    },
                    enabled = parsed > 0.0,
                    modifier = Modifier.testTag("edit_sale_save_button")
                ) {
                    BiButtonText(R.string.action_save, color = MaterialTheme.colorScheme.onPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { editTarget = null }) { BiButtonText(R.string.action_cancel) }
            }
        )
    }

    cancelTarget?.let { row ->
        AlertDialog(
            onDismissRequest = { cancelTarget = null },
            title = { BiText(R.string.my_sales_cancel_title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) },
            text = { BiText(R.string.my_sales_cancel_body, style = MaterialTheme.typography.bodyMedium, maxLines = 3) },
            confirmButton = {
                Button(
                    onClick = {
                        onCancelSale(row.sale.id)
                        cancelTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_cancel_sale_button")
                ) {
                    BiButtonText(R.string.action_confirm, color = MaterialTheme.colorScheme.onError)
                }
            },
            dismissButton = {
                TextButton(onClick = { cancelTarget = null }) { BiButtonText(R.string.action_cancel) }
            }
        )
    }
}
