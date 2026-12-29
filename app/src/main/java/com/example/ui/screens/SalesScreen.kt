package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.SubProductEntity
import com.example.ui.StockBookViewModel
import com.example.ui.components.BiText
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PremiumCard
import com.example.ui.components.formatQty
import com.example.ui.theme.BrandDarkOrange
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StockBookTheme

/**
 * SALES Screen:
 * - Each subproduct has Minus (-), editable quantity input, and Plus (+) button
 * - Enter quantity sold and press (+) to immediately record the sale
 * - Deducts stock FIFO (old first, then new), never allows negative stock
 * - Shows Today's Sales separately for each subproduct
 * - Automatically updates main product totals
 */
@Composable
fun SalesScreen(
    products: List<ProductEntity>,
    subProducts: List<SubProductEntity>,
    sales: List<SaleEntity>,
    saleItems: List<SaleItemEntity>,
    onRecordSale: (subProductId: String, qtySold: Double) -> Unit
) {
    val extras = StockBookTheme.extras
    var query by remember { mutableStateOf("") }
    val qtyDrafts = remember { mutableStateMapOf<String, String>() }

    val productsById = remember(products) { products.associateBy { it.id } }
    val todaySalesBySub = remember(sales, saleItems) {
        val todayStart = StockBookViewModel.startOfDayMillis(System.currentTimeMillis())
        val tomorrowStart = todayStart + StockBookViewModel.DAY_MS
        val todaySaleIds = sales.filter { it.deletedAt == null && it.saleDate in todayStart until tomorrowStart }
            .map { it.id }.toSet()
        saleItems.filter { it.saleId in todaySaleIds && it.subProductId != null }
            .groupBy { it.subProductId!! }
            .mapValues { (_, list) -> list.sumOf { it.quantity } }
    }
    val todayTotalAll = remember(todaySalesBySub) { todaySalesBySub.values.sum() }

    val filteredSubs = remember(subProducts, productsById, query) {
        val q = query.trim().lowercase()
        subProducts.filter { sp ->
            if (q.isBlank()) true
            else {
                val pName = productsById[sp.productId]?.name?.lowercase().orEmpty()
                sp.name.lowercase().contains(q) || pName.contains(q)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    BiText(
                        resId = R.string.sales_title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (extras.isDark) MaterialTheme.colorScheme.onBackground else BrandDarkOrange
                    )
                    BiText(
                        resId = R.string.sales_subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = extras.orange.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, extras.orange.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        BiText(
                            resId = R.string.sales_today_badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = extras.darkOrange,
                            horizontalAlignment = Alignment.End
                        )
                        Text(
                            text = formatQty(todayTotalAll),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                            color = extras.darkOrange
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { BiText(R.string.action_search, style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sales_search_input")
            )

            Spacer(Modifier.height(12.dp))

            if (filteredSubs.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Outlined.ShoppingBag,
                    titleRes = R.string.sales_empty_title,
                    subtitleRes = R.string.sales_empty_body
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredSubs, key = { it.id }) { sp ->
                        val parentName = productsById[sp.productId]?.name ?: ""
                        val todaySold = todaySalesBySub[sp.id] ?: 0.0
                        val draftText = qtyDrafts[sp.id] ?: "1"
                        val outOfStock = sp.currentQty <= 0.0

                        PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = parentName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = extras.orange,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = sp.name,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (sp.weightLabel().isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = extras.orange.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = sp.weightLabel(),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
                                                    color = extras.darkOrange,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        Column {
                                            BiText(R.string.stocks_qty_available, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = formatQty(sp.currentQty),
                                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                                color = if (outOfStock) extras.outOfStock else extras.inStock
                                            )
                                        }
                                        Column {
                                            BiText(R.string.sales_today_badge, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = formatQty(todaySold),
                                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                                color = extras.orange
                                            )
                                        }
                                    }
                                }
                                if (outOfStock) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = extras.outOfStock.copy(alpha = 0.14f)
                                    ) {
                                        BiText(
                                            resId = R.string.sales_out_of_stock,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                                            color = extras.outOfStock,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            // Inline Minus (-) | Editable Quantity Input | Plus (+) Record Sale
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledIconButton(
                                    onClick = {
                                        val current = draftText.toDoubleOrNull() ?: 1.0
                                        val next = (current - 1.0).coerceAtLeast(1.0)
                                        qtyDrafts[sp.id] = formatQty(next)
                                    },
                                    enabled = !outOfStock,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("sale_minus_${sp.id}")
                                ) {
                                    Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.action_decrease))
                                }

                                OutlinedTextField(
                                    value = draftText,
                                    onValueChange = { raw ->
                                        if (raw.isEmpty() || raw.matches(Regex("^\\d*\\.?\\d*$"))) {
                                            qtyDrafts[sp.id] = raw
                                        }
                                    },
                                    label = { BiText(R.string.sales_qty_sold, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)) },
                                    singleLine = true,
                                    enabled = !outOfStock,
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    ),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sale_qty_input_${sp.id}")
                                )

                                FilledIconButton(
                                    onClick = {
                                        val qtyToSell = draftText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0
                                        onRecordSale(sp.id, qtyToSell)
                                        qtyDrafts[sp.id] = "1"
                                    },
                                    enabled = !outOfStock,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = extras.orange,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("sale_plus_${sp.id}")
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.sales_record_plus))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
