package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.DateSalesReport
import com.example.domain.ProductSaleReportGroup
import com.example.domain.StockAnalytics
import com.example.domain.SubProductStockSummary
import com.example.ui.ProductSaleStat
import com.example.ui.components.BarChartPoint
import com.example.ui.components.BiButtonText
import com.example.ui.components.BiText
import com.example.ui.components.DailySalesBarChart
import com.example.ui.components.PremiumCard
import com.example.ui.components.ProductSalesBarList
import com.example.ui.components.formatDateOnly
import com.example.ui.components.formatQty
import com.example.ui.theme.BrandDarkOrange
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StockBookTheme
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.max

/**
 * Dedicated live REPORTS Screen (100% database-driven, zero dummy data):
 * A. Today's / Selected Date Sales Report (grouped product-wise & sub-product-wise)
 * B. Product-wise Sales Graph (units sold per main product on selected date)
 * C. Sub-product-wise Sales Graph (grouped under each main product)
 * D. Date-wise Daily Sales Graph (7 days anchored on selected date)
 * E. Stock Report (aggregate & per-subproduct Old, New, Old+New, Total Sold, Remaining)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    selectedDateMillis: Long,
    dateReport: DateSalesReport,
    subProductSummaries: List<SubProductStockSummary>,
    onSelectDate: (Long) -> Unit,
    onOpenSettings: () -> Unit
) {
    val extras = StockBookTheme.extras
    var showDatePicker by remember { mutableStateOf(false) }

    val todayStart = remember { StockAnalytics.startOfDayMillis(System.currentTimeMillis()) }
    val isToday = StockAnalytics.startOfDayMillis(selectedDateMillis) == todayStart

    val productChartStats = remember(dateReport.productGroups) {
        dateReport.productGroups.map {
            ProductSaleStat(it.productId, it.productName, it.totalSoldQty)
        }
    }

    val dailyChartPoints = remember(dateReport.dailySeries7d) {
        dateReport.dailySeries7d.map {
            BarChartPoint(label = it.label, inflow = it.newStockQty, outflow = it.soldQty)
        }
    }

    val aggOld = remember(subProductSummaries) { subProductSummaries.sumOf { it.oldStockAdded } }
    val aggNew = remember(subProductSummaries) { subProductSummaries.sumOf { it.newStockAdded } }
    val aggTotal = remember(subProductSummaries) { subProductSummaries.sumOf { it.totalOldPlusNew } }
    val aggSold = remember(subProductSummaries) { subProductSummaries.sumOf { it.totalSold } }
    val aggRemaining = remember(subProductSummaries) { subProductSummaries.sumOf { it.remainingStock } }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        BiText(
                            resId = R.string.reports_title,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (extras.isDark) MaterialTheme.colorScheme.onBackground else BrandDarkOrange
                        )
                        BiText(
                            resId = R.string.reports_subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("reports_settings_button")
                    ) {
                        Icon(
                            Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.nav_settings),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Date selector bar
            item(key = "date_selector") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = isToday,
                        onClick = { onSelectDate(System.currentTimeMillis()) },
                        leadingIcon = { Icon(Icons.Outlined.Today, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { BiText(R.string.common_today, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("reports_today_chip")
                    )
                    FilterChip(
                        selected = !isToday,
                        onClick = { showDatePicker = true },
                        leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = {
                            if (!isToday) {
                                Text(formatDateOnly(selectedDateMillis), style = MaterialTheme.typography.labelSmall)
                            } else {
                                BiText(R.string.common_pick_date, style = MaterialTheme.typography.labelSmall)
                            }
                        },
                        modifier = Modifier.testTag("reports_pick_date_chip")
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = extras.orange.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = formatDateOnly(selectedDateMillis),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = extras.darkOrange,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Section A: Today's / Date-wise Sales Report Total & Grouped Breakdown
            item(key = "section_a_summary") {
                PremiumCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = 16.dp,
                    borderColor = extras.orange.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Assessment, contentDescription = null, tint = extras.orange, modifier = Modifier.size(22.dp))
                            Column {
                                BiText(
                                    resId = if (isToday) R.string.reports_today_sales_title else R.string.reports_date_sales_title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = formatDateOnly(selectedDateMillis),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = extras.orange.copy(alpha = 0.16f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.End
                            ) {
                                BiText(
                                    resId = R.string.common_total,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = extras.darkOrange
                                )
                                Text(
                                    text = formatQty(dateReport.totalSoldQty),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = extras.darkOrange
                                )
                            }
                        }
                    }

                    if (dateReport.productGroups.isEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        BiText(
                            resId = R.string.reports_no_sales_on_date,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Spacer(Modifier.height(12.dp))
                        BiText(
                            resId = R.string.reports_grouped_summary,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            dateReport.productGroups.forEach { group ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = extras.orange.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, extras.orange.copy(alpha = 0.22f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = group.productName,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = if (extras.isDark) MaterialTheme.colorScheme.onSurface else BrandDarkOrange
                                            )
                                            BiText(
                                                resId = R.string.reports_units_sold,
                                                formatQty(group.totalSoldQty),
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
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
                                                    modifier = Modifier.weight(1f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = formatQty(sub.soldQty),
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontFamily = MonoFontFamily,
                                                        fontWeight = FontWeight.Bold
                                                    ),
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

            // Section B: Product-wise Sales Graph
            item(key = "section_b_product_graph") {
                PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.BarChart, contentDescription = null, tint = extras.orange, modifier = Modifier.size(20.dp))
                        BiText(
                            resId = R.string.reports_product_graph_title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    if (productChartStats.isEmpty()) {
                        BiText(
                            resId = R.string.reports_no_sales_on_date,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        ProductSalesBarList(stats = productChartStats)
                    }
                }
            }

            // Section C: Sub-product-wise Sales Graph (grouped under each main product)
            item(key = "section_c_subproduct_graph") {
                PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.TrendingUp, contentDescription = null, tint = extras.darkOrange, modifier = Modifier.size(20.dp))
                        BiText(
                            resId = R.string.reports_subproduct_graph_title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    if (dateReport.productGroups.isEmpty()) {
                        BiText(
                            resId = R.string.reports_no_sales_on_date,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            dateReport.productGroups.forEach { group ->
                                SubProductGroupBarChart(group = group)
                            }
                        }
                    }
                }
            }

            // Section D: Daily Sales Graph (7 Days anchored on selected date)
            item(key = "section_d_daily_graph") {
                PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                    BiText(
                        resId = R.string.reports_daily_sales_graph,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(Modifier.height(10.dp))
                    DailySalesBarChart(points = dailyChartPoints)
                }
            }

            // Section E: Stock Report (Aggregate + per-subproduct)
            item(key = "section_e_stock_header") {
                PremiumCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = 16.dp,
                    borderColor = extras.inStock.copy(alpha = 0.4f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Inventory2, contentDescription = null, tint = extras.inStock, modifier = Modifier.size(20.dp))
                        BiText(
                            resId = R.string.reports_stock_report_title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    if (subProductSummaries.isEmpty()) {
                        BiText(
                            resId = R.string.reports_no_stock_data,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val maxAgg = max(1.0, aggTotal)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StockRatioRow(R.string.stocks_old_stock, aggOld, maxAgg, extras.lowStock)
                            StockRatioRow(R.string.stocks_new_stock, aggNew, maxAgg, extras.info)
                            StockRatioRow(R.string.stocks_old_plus_new, aggTotal, maxAgg, extras.darkOrange)
                            StockRatioRow(R.string.stocks_total_sold, aggSold, maxAgg, extras.orange)
                            StockRatioRow(R.string.stocks_remaining, aggRemaining, maxAgg, extras.inStock)
                        }
                    }
                }
            }

            if (subProductSummaries.isNotEmpty()) {
                items(subProductSummaries, key = { "rep_sub_${it.subProductId}" }) { summary ->
                    val maxSub = max(1.0, summary.totalOldPlusNew)
                    PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = summary.productName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.orange,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(summary.subProductName)
                                        if (summary.weightLabel.isNotBlank()) append(" (${summary.weightLabel})")
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (summary.remainingStock <= 0.0) extras.outOfStock.copy(alpha = 0.14f) else extras.inStock.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = formatQty(summary.remainingStock),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (summary.remainingStock <= 0.0) extras.outOfStock else extras.inStock,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StockRatioRow(R.string.stocks_old_stock, summary.oldStockAdded, maxSub, extras.lowStock)
                            StockRatioRow(R.string.stocks_new_stock, summary.newStockAdded, maxSub, extras.info)
                            StockRatioRow(R.string.stocks_old_plus_new, summary.totalOldPlusNew, maxSub, extras.darkOrange)
                            StockRatioRow(R.string.stocks_total_sold, summary.totalSold, maxSub, extras.orange)
                            StockRatioRow(R.string.stocks_remaining, summary.remainingStock, maxSub, extras.inStock)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = selectedDateMillis)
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
                        onSelectDate(localCal.timeInMillis)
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
}

@Composable
private fun SubProductGroupBarChart(group: ProductSaleReportGroup) {
    val extras = StockBookTheme.extras
    val maxQty = max(1.0, group.subProducts.maxOfOrNull { it.soldQty } ?: 1.0)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = group.productName,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (extras.isDark) MaterialTheme.colorScheme.onSurface else BrandDarkOrange
            )
            BiText(
                resId = R.string.reports_units_sold,
                formatQty(group.totalSoldQty),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = extras.darkOrange
            )
        }
        group.subProducts.forEachIndexed { idx, sub ->
            val fraction = (sub.soldQty / maxQty).toFloat().coerceIn(0.04f, 1f)
            val color = if (idx % 2 == 0) extras.orange else extras.lightOrange
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildString {
                            append(sub.subProductName)
                            if (sub.weightLabel.isNotBlank()) append(" (${sub.weightLabel})")
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatQty(sub.soldQty),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                        color = color
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Brush.horizontalGradient(listOf(color, extras.peach)))
                    )
                }
            }
        }
    }
}

@Composable
private fun StockRatioRow(
    labelRes: Int,
    value: Double,
    maxVal: Double,
    color: Color
) {
    val fraction = if (value <= 0.0) 0f else (value / maxVal).toFloat().coerceIn(0.04f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BiText(
                resId = labelRes,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1
            )
            Text(
                text = formatQty(value),
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                color = color
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(color)
                )
            }
        }
    }
}
