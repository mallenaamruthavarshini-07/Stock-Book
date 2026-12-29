package com.example.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.ProductSaleStat
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StockBookTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

/**
 * Premium warm frosted card with realistic soft orange-tinted shadow and crisp hairline border.
 */
@Composable
fun PremiumCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: androidx.compose.ui.unit.Dp = 16.dp,
    containerColor: Color = MaterialTheme.colorScheme.surface.copy(alpha = if (StockBookTheme.extras.isDark) 0.88f else 0.91f),
    borderColor: Color = StockBookTheme.extras.cardBorder.copy(alpha = if (StockBookTheme.extras.isDark) 0.72f else 0.68f),
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    val extras = StockBookTheme.extras
    val cardMod = modifier
        .shadow(
            elevation = if (extras.isDark) 8.dp else 10.dp,
            shape = shape,
            ambientColor = extras.orange.copy(alpha = if (extras.isDark) 0.25f else 0.16f),
            spotColor = extras.darkOrange.copy(alpha = if (extras.isDark) 0.30f else 0.18f)
        )
        .clip(shape)
        .background(containerColor)
        .border(BorderStroke(1.dp, borderColor), shape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(contentPadding)

    Column(modifier = cardMod, content = content)
}

@Composable
fun GlowingKpiCard(
    @StringRes labelRes: Int,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val extras = StockBookTheme.extras
    PremiumCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = 14.dp,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (extras.isDark) 0.88f else 0.92f),
        borderColor = accentColor.copy(alpha = if (extras.isDark) 0.48f else 0.32f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            BiText(
                resId = labelRes,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1
            )
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(
                        Brush.radialGradient(listOf(accentColor.copy(alpha = 0.28f), accentColor.copy(alpha = 0.10f))),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        contentColor = color,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(13.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }
    }
}

enum class SyncVisualState { SYNCED, PENDING, SYNCING, OFFLINE, CONFLICT }

@Composable
fun SyncStatusBadge(
    state: SyncVisualState,
    @StringRes labelRes: Int,
    countPrefix: Int? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = StockBookTheme.extras
    val (color, icon) = when (state) {
        SyncVisualState.SYNCED -> extras.inStock to Icons.Outlined.CloudDone
        SyncVisualState.PENDING -> extras.lowStock to Icons.Outlined.Schedule
        SyncVisualState.SYNCING -> extras.info to Icons.Outlined.CloudSync
        SyncVisualState.OFFLINE -> MaterialTheme.colorScheme.onSurfaceVariant to Icons.Outlined.CloudOff
        SyncVisualState.CONFLICT -> extras.outOfStock to Icons.Outlined.ErrorOutline
    }
    val pair = rememberBiPair(labelRes)
    Surface(
        onClick = onClick,
        modifier = modifier.minimumInteractiveComponentSize(),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = pair.en, tint = color, modifier = Modifier.size(16.dp))
            BiPairText(
                telugu = if (countPrefix != null) "$countPrefix ${pair.te}" else pair.te,
                english = if (countPrefix != null) "$countPrefix ${pair.en}" else pair.en,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.sp),
                color = color
            )
        }
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    @StringRes titleRes: Int,
    @StringRes subtitleRes: Int,
    modifier: Modifier = Modifier,
    @StringRes actionLabelRes: Int? = null,
    onAction: (() -> Unit)? = null
) {
    val extras = StockBookTheme.extras
    PremiumCard(modifier = modifier.fillMaxWidth(), contentPadding = 24.dp) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(
                        Brush.radialGradient(listOf(extras.peach, extras.orange.copy(alpha = 0.18f))),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = extras.darkOrange, modifier = Modifier.size(30.dp))
            }
            BiText(
                resId = titleRes,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            BiText(
                resId = subtitleRes,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 3
            )
            if (actionLabelRes != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                Button(onClick = onAction) {
                    BiButtonText(actionLabelRes, color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}

data class BarChartPoint(val label: String, val inflow: Double, val outflow: Double)

@Composable
fun DailySalesBarChart(
    points: List<BarChartPoint>,
    modifier: Modifier = Modifier
) {
    val extras = StockBookTheme.extras
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val maxVal = max(1.0, points.maxOfOrNull { it.outflow } ?: 1.0)
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
        ) {
            val count = max(1, points.size)
            val groupW = size.width / count
            val barW = (groupW * 0.48f).coerceAtMost(38f)
            val baseY = size.height - 8f
            val chartH = baseY - 12f
            drawLine(
                color = labelColor.copy(alpha = 0.2f),
                start = Offset(0f, baseY),
                end = Offset(size.width, baseY),
                strokeWidth = 2f
            )
            points.forEachIndexed { idx, p ->
                val centerX = groupW * idx + groupW / 2f
                val h = ((p.outflow / maxVal) * chartH).toFloat().coerceAtLeast(if (p.outflow > 0) 8f else 0f)
                if (h > 0f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(extras.orange, extras.lightOrange)),
                        topLeft = Offset(centerX - barW / 2f, baseY - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            points.forEach {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (it.outflow > 0) formatQty(it.outflow) else "0",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                        color = if (it.outflow > 0) extras.orange else labelColor.copy(alpha = 0.5f)
                    )
                    Text(
                        text = it.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
                        color = labelColor
                    )
                }
            }
        }
    }
}

@Composable
fun InflowOutflowBarChart(
    points: List<BarChartPoint>,
    modifier: Modifier = Modifier
) {
    val extras = StockBookTheme.extras
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val maxVal = max(1.0, points.maxOfOrNull { max(it.inflow, it.outflow) } ?: 1.0)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BiLegendDot(R.string.chart_in, extras.inStock)
            BiLegendDot(R.string.chart_out, extras.orange)
        }
        Spacer(Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
        ) {
            val count = max(1, points.size)
            val groupW = size.width / count
            val barW = (groupW * 0.28f).coerceAtMost(28f)
            val baseY = size.height - 8f
            val chartH = baseY - 12f
            drawLine(
                color = labelColor.copy(alpha = 0.2f),
                start = Offset(0f, baseY),
                end = Offset(size.width, baseY),
                strokeWidth = 2f
            )
            points.forEachIndexed { idx, p ->
                val centerX = groupW * idx + groupW / 2f
                val inH = ((p.inflow / maxVal) * chartH).toFloat().coerceAtLeast(if (p.inflow > 0) 6f else 0f)
                val outH = ((p.outflow / maxVal) * chartH).toFloat().coerceAtLeast(if (p.outflow > 0) 6f else 0f)
                if (inH > 0f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(extras.inStock, extras.inStock.copy(alpha = 0.55f))),
                        topLeft = Offset(centerX - barW - 3f, baseY - inH),
                        size = Size(barW, inH),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
                if (outH > 0f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(extras.orange, extras.lightOrange)),
                        topLeft = Offset(centerX + 3f, baseY - outH),
                        size = Size(barW, outH),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            points.forEach {
                Text(
                    text = it.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
                    color = labelColor
                )
            }
        }
    }
}

@Composable
private fun BiLegendDot(@StringRes labelRes: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(10.dp).background(color, CircleShape))
        BiText(labelRes, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
fun ProductSalesBarList(
    stats: List<ProductSaleStat>,
    modifier: Modifier = Modifier
) {
    val extras = StockBookTheme.extras
    val maxVal = max(1.0, stats.maxOfOrNull { it.totalSoldQty } ?: 1.0)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        stats.take(8).forEachIndexed { idx, stat ->
            val fraction = (stat.totalSoldQty / maxVal).toFloat().coerceIn(0.03f, 1f)
            val barColor = if (idx == 0) extras.darkOrange else if (idx % 2 == 0) extras.orange else extras.lightOrange
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stat.productName,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatQty(stat.totalSoldQty),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                        color = barColor
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Brush.horizontalGradient(listOf(barColor, extras.lightOrange)))
                    )
                }
            }
        }
    }
}

fun formatQty(qty: Double): String =
    if (qty % 1.0 == 0.0) qty.toLong().toString()
    else String.format(Locale.US, "%.2f", qty).trimEnd('0').trimEnd('.')

fun formatDateTime(epochMillis: Long): String =
    SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date(epochMillis))

fun formatDateOnly(epochMillis: Long): String =
    SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(epochMillis))

fun formatTimeOnly(epochMillis: Long): String =
    SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(epochMillis))

@StringRes
fun movementTypeResId(type: String): Int = when (type.uppercase()) {
    "NEW_STOCK" -> R.string.stocks_type_new
    "OLD_STOCK" -> R.string.stocks_type_old
    "SALE" -> R.string.stocks_type_sale
    "SALE_EDIT" -> R.string.stocks_type_sale_edit
    "SALE_CANCEL" -> R.string.stocks_type_sale_cancel
    "IN" -> R.string.stocks_type_in
    "OUT" -> R.string.stocks_type_out
    "ADJUST" -> R.string.stocks_type_adjust
    else -> R.string.stocks_type_in
}

@StringRes
fun syncOpStatusResId(status: String): Int = when (status.uppercase()) {
    "PENDING" -> R.string.status_pending
    "RETRY" -> R.string.status_retry
    "FAILED" -> R.string.status_failed
    "CONFLICT" -> R.string.status_conflict
    "SYNCED" -> R.string.status_synced
    else -> R.string.status_pending
}

@StringRes
fun syncOperationResId(operation: String): Int = when (operation.uppercase()) {
    "CREATE" -> R.string.sync_op_create
    "UPDATE" -> R.string.sync_op_update
    "DELETE" -> R.string.sync_op_delete
    else -> R.string.sync_op_update
}

@StringRes
fun syncEntityResId(entityType: String): Int = when (entityType.lowercase()) {
    "product" -> R.string.sync_entity_product
    "sub_product" -> R.string.sync_entity_sub_product
    "category" -> R.string.sync_entity_category
    "supplier" -> R.string.sync_entity_supplier
    "movement" -> R.string.sync_entity_movement
    "sale" -> R.string.sync_entity_sale
    "sale_item" -> R.string.sync_entity_sale_item
    else -> R.string.sync_entity_product
}
