package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.StockMovementEntity
import com.example.data.local.UserEntity
import com.example.domain.SubProductStockSummary
import com.example.ui.DashboardMetrics
import com.example.ui.components.BiText
import com.example.ui.components.DailySalesBarChart
import com.example.ui.components.GlowingKpiCard
import com.example.ui.components.InflowOutflowBarChart
import com.example.ui.components.PremiumCard
import com.example.ui.components.ProductSalesBarList
import com.example.ui.components.SantoorLoveEmblem
import com.example.ui.components.SyncStatusBadge
import com.example.ui.components.SyncVisualState
import com.example.ui.components.formatDateTime
import com.example.ui.components.formatQty
import com.example.ui.components.movementTypeResId
import com.example.ui.theme.AmbienceMode
import com.example.ui.theme.BrandDarkOrange
import com.example.ui.theme.BrandLightOrange
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StockBookTheme

/**
 * Dashboard Screen (100% live Room DB metrics, zero barcode/QR buttons):
 * - 8 KPIs: Total Products, Total Sub-products, Total Available Stock, Today's Total Sales,
 *   Today's New Stock Added, Total Old Stock, Total New Stock, Old + New Stock
 * - Quick button to dedicated Reports page
 * - Sub-product Stock Breakdown (Old, New, Old+New, Sold, Remaining)
 * - Most-Sold Product highlight
 * - Daily Sales (Last 7 Days) bar graph
 * - Product-wise Sales bar graph
 * - Sales & Stock Trend graph
 * - Recent Activity feed with previous -> updated balances
 */
@Composable
fun DashboardScreen(
    user: UserEntity,
    metrics: DashboardMetrics,
    recentMovements: List<StockMovementEntity>,
    alertCount: Int,
    ambienceMode: AmbienceMode,
    syncState: SyncVisualState,
    syncLabelRes: Int,
    syncCountPrefix: Int?,
    onOpenSync: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenMyStocks: () -> Unit,
    onOpenSales: () -> Unit,
    onOpenMySales: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val extras = StockBookTheme.extras

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Magical Santoor Hero Banner
            item(key = "hero") {
                PremiumCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = 16.dp,
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (extras.isDark) 0.90f else 0.92f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            SantoorLoveEmblem(size = 52.dp, ambienceMode = ambienceMode)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                BiText(
                                    resId = R.string.dash_greeting,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extras.orange
                                )
                                Text(
                                    text = user.fullName,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (extras.isDark) MaterialTheme.colorScheme.onSurface else BrandDarkOrange,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (alertCount > 0) {
                                IconButton(
                                    onClick = onOpenAlerts,
                                    modifier = Modifier.testTag("dashboard_alerts_button")
                                ) {
                                    Icon(
                                        Icons.Outlined.NotificationsActive,
                                        contentDescription = stringResource(R.string.alerts_title),
                                        tint = extras.outOfStock
                                    )
                                }
                            }
                            SyncStatusBadge(
                                state = syncState,
                                labelRes = syncLabelRes,
                                countPrefix = syncCountPrefix,
                                onClick = onOpenSync
                            )
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("dashboard_settings_button")
                            ) {
                                Icon(
                                    Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.nav_settings),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 8 Live KPI Cards (4 rows x 2 columns)
            item(key = "kpis") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlowingKpiCard(
                            labelRes = R.string.dash_total_products,
                            value = metrics.totalProducts.toString(),
                            icon = Icons.Outlined.Category,
                            accentColor = BrandDarkOrange,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenMyStocks
                        )
                        GlowingKpiCard(
                            labelRes = R.string.dash_total_subproducts,
                            value = metrics.totalSubProducts.toString(),
                            icon = Icons.Outlined.Layers,
                            accentColor = BrandOrange,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenMyStocks
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlowingKpiCard(
                            labelRes = R.string.dash_total_stock,
                            value = formatQty(metrics.totalStock),
                            icon = Icons.Outlined.Inventory2,
                            accentColor = BrandOrange,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenMyStocks
                        )
                        GlowingKpiCard(
                            labelRes = R.string.dash_today_sales,
                            value = formatQty(metrics.todaySales),
                            icon = Icons.Outlined.Today,
                            accentColor = extras.inStock,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenSales
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlowingKpiCard(
                            labelRes = R.string.dash_today_new_stock,
                            value = formatQty(metrics.todayNewStockAdded),
                            icon = Icons.Outlined.LibraryAdd,
                            accentColor = extras.info,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenMyStocks
                        )
                        GlowingKpiCard(
                            labelRes = R.string.dash_old_stock,
                            value = formatQty(metrics.oldStock),
                            icon = Icons.Outlined.History,
                            accentColor = extras.lowStock,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenMyStocks
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlowingKpiCard(
                            labelRes = R.string.dash_total_new_stock,
                            value = formatQty(metrics.newStock),
                            icon = Icons.Outlined.TrendingUp,
                            accentColor = BrandLightOrange,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenMyStocks
                        )
                        GlowingKpiCard(
                            labelRes = R.string.dash_total_old_new,
                            value = formatQty(metrics.totalOldPlusNewStock),
                            icon = Icons.Outlined.Summarize,
                            accentColor = extras.darkOrange,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenMyStocks
                        )
                    }
                }
            }

            // Prominent Open Reports Card
            item(key = "open_reports_cta") {
                PremiumCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_open_reports_button"),
                    onClick = onOpenReports,
                    contentPadding = 14.dp,
                    borderColor = extras.orange.copy(alpha = 0.55f),
                    containerColor = extras.orange.copy(alpha = if (extras.isDark) 0.18f else 0.12f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(
                                    Brush.linearGradient(listOf(extras.orange, extras.darkOrange)),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Assessment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            BiText(
                                resId = R.string.dash_open_reports,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (extras.isDark) MaterialTheme.colorScheme.onSurface else BrandDarkOrange
                            )
                            BiText(
                                resId = R.string.reports_subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = extras.orange.copy(alpha = 0.18f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Outlined.PointOfSale, null, modifier = Modifier.size(14.dp), tint = extras.darkOrange)
                                Text(
                                    text = formatQty(metrics.totalSales),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = extras.darkOrange
                                )
                            }
                        }
                    }
                }
            }

            // Most-Sold Product Highlight
            item(key = "most_sold") {
                val top = metrics.mostSoldProduct
                PremiumCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = 16.dp,
                    borderColor = extras.orange.copy(alpha = 0.42f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(
                                    Brush.radialGradient(listOf(extras.peach, extras.orange.copy(alpha = 0.28f))),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.EmojiEvents, contentDescription = null, tint = extras.darkOrange, modifier = Modifier.size(26.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            BiText(
                                resId = R.string.dash_most_sold,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = extras.orange
                            )
                            if (top != null) {
                                Text(
                                    text = top.productName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            } else {
                                BiText(
                                    resId = R.string.dash_no_sales_data,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (top != null) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = extras.orange.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = formatQty(top.totalSoldQty),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                    color = extras.darkOrange,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Daily Sales (Last 7 Days)
            item(key = "daily_sales_chart") {
                PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.TrendingUp, contentDescription = null, tint = extras.orange, modifier = Modifier.size(20.dp))
                        BiText(
                            resId = R.string.dash_daily_graph,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    DailySalesBarChart(points = metrics.dailySales7d)
                }
            }

            // Product-wise Sales Graph
            item(key = "product_sales_chart") {
                PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                    BiText(
                        resId = R.string.dash_product_graph,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(Modifier.height(12.dp))
                    if (metrics.productSales.isEmpty()) {
                        BiText(
                            resId = R.string.dash_no_sales_data,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        ProductSalesBarList(stats = metrics.productSales)
                    }
                }
            }

            // Sales & Stock Trend (7 Days)
            item(key = "trend_chart") {
                PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                    BiText(
                        resId = R.string.dash_trend_title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(Modifier.height(10.dp))
                    InflowOutflowBarChart(points = metrics.weeklyTrend)
                }
            }

            // Sub-product Stock Breakdown
            if (metrics.subProductSummaries.isNotEmpty()) {
                item(key = "sub_breakdown_header") {
                    BiText(
                        resId = R.string.dash_sub_breakdown,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(metrics.subProductSummaries, key = { "sum_${it.subProductId}" }) { summary ->
                    DashboardSubProductBreakdownCard(summary = summary, onClick = onOpenMyStocks)
                }
            }

            // Recent Activity
            item(key = "recent_header") {
                BiText(
                    resId = R.string.dash_recent_activity,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (recentMovements.isEmpty()) {
                item(key = "recent_empty") {
                    PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 18.dp) {
                        BiText(
                            resId = R.string.dash_empty_activity,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3
                        )
                    }
                }
            } else {
                items(recentMovements.take(15), key = { it.id }) { mov ->
                    val isPos = mov.qtyDelta >= 0
                    val color = if (isPos) extras.inStock else extras.orange
                    PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = buildString {
                                        append(mov.productNameSnapshot)
                                        if (mov.subProductName.isNotBlank()) append(" • ${mov.subProductName}")
                                        if (mov.weightLabel.isNotBlank()) append(" (${mov.weightLabel})")
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                BiText(
                                    resId = movementTypeResId(mov.movementType),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = color
                                )
                                BiText(
                                    resId = R.string.stocks_before_after,
                                    formatQty(mov.qtyBefore),
                                    formatQty(mov.qtyAfter),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatDateTime(mov.createdAt),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${if (isPos) "+" else ""}${formatQty(mov.qtyDelta)}",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                color = color
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun DashboardSubProductBreakdownCard(
    summary: SubProductStockSummary,
    onClick: () -> Unit
) {
    val extras = StockBookTheme.extras
    PremiumCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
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
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                    color = if (summary.remainingStock <= 0.0) extras.outOfStock else extras.inStock,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MetricMiniTile(R.string.stocks_old_stock, formatQty(summary.oldStockAdded), extras.lowStock, Modifier.weight(1f))
            MetricMiniTile(R.string.stocks_new_stock, formatQty(summary.newStockAdded), extras.info, Modifier.weight(1f))
            MetricMiniTile(R.string.stocks_old_plus_new, formatQty(summary.totalOldPlusNew), extras.darkOrange, Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MetricMiniTile(R.string.stocks_total_sold, formatQty(summary.totalSold), extras.orange, Modifier.weight(1f))
            MetricMiniTile(R.string.stocks_remaining, formatQty(summary.remainingStock), extras.inStock, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MetricMiniTile(
    labelRes: Int,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.10f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            BiText(
                resId = labelRes,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1
            )
        }
    }
}

