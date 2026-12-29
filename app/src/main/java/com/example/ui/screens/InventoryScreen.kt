package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ProductEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.SubProductEntity
import com.example.domain.SubProductStockSummary
import com.example.ui.components.BiButtonText
import com.example.ui.components.BiText
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PremiumCard
import com.example.ui.components.formatDateTime
import com.example.ui.components.formatQty
import com.example.ui.components.movementTypeResId
import com.example.ui.theme.BrandDarkOrange
import com.example.ui.theme.BrandLightOrange
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StockBookTheme

/**
 * MY STOCKS (first screen after login, initially empty):
 * - Prominent "Add New Stock" selector card at the top (pick main product, sub-product, qty, weight g/kg)
 * - Unlimited main products & subproducts
 * - Each subproduct displays: Old Stock, New Stock, Old + New Total, Total Sold, Remaining Stock
 * - Actions: New Stock (adds, never overwrites), Continue Old Stock (keeps balance & history), Full History
 * - Stacked Telugu first + English below everywhere
 */
@Composable
fun InventoryScreen(
    products: List<ProductEntity>,
    subProducts: List<SubProductEntity>,
    summaries: List<SubProductStockSummary>,
    movements: List<StockMovementEntity>,
    onSaveMainProduct: (id: String?, name: String, notes: String, reorderLevel: Double) -> Unit,
    onDeleteMainProduct: (productId: String) -> Unit,
    onAddSubProduct: (productId: String, name: String, weightVal: Double, weightUnit: String, initialQty: Double, isOldStock: Boolean, note: String) -> Unit,
    onUpdateSubProduct: (subId: String, name: String, weightVal: Double, weightUnit: String) -> Unit,
    onDeleteSubProduct: (subId: String) -> Unit,
    onAddNewStock: (subId: String, qtyToAdd: Double, note: String, weightValue: Double?, weightUnit: String?) -> Unit,
    onContinueOldStock: (subId: String, qtyToAdd: Double, note: String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val extras = StockBookTheme.extras
    var query by remember { mutableStateOf("") }
    val expandedMap = remember { mutableStateMapOf<String, Boolean>() }

    var showGlobalAddNewStock by remember { mutableStateOf(false) }
    var editingMainProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var showMainDialog by remember { mutableStateOf(false) }
    var deleteConfirmMain by remember { mutableStateOf<ProductEntity?>(null) }

    var addSubForProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var editingSubProduct by remember { mutableStateOf<SubProductEntity?>(null) }
    var newStockTarget by remember { mutableStateOf<SubProductEntity?>(null) }
    var oldStockTarget by remember { mutableStateOf<SubProductEntity?>(null) }
    var historyTarget by remember { mutableStateOf<SubProductEntity?>(null) }

    val subsByProduct = remember(subProducts) { subProducts.groupBy { it.productId } }
    val summaryBySubId = remember(summaries) { summaries.associateBy { it.subProductId } }

    val filteredProducts = remember(products, subsByProduct, query) {
        val q = query.trim().lowercase()
        if (q.isBlank()) products
        else products.filter { p ->
            p.name.lowercase().contains(q) ||
                subsByProduct[p.id].orEmpty().any { it.name.lowercase().contains(q) }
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
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    BiText(
                        resId = R.string.stocks_title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (extras.isDark) MaterialTheme.colorScheme.onBackground else BrandDarkOrange
                    )
                    BiText(
                        resId = R.string.stocks_subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val totalAll = remember(summaries) { summaries.sumOf { it.remainingStock } }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = extras.orange.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, extras.orange.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            BiText(
                                resId = R.string.stocks_remaining,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                color = extras.darkOrange,
                                horizontalAlignment = Alignment.End
                            )
                            Text(
                                text = formatQty(totalAll),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = extras.darkOrange
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("header_settings_button")
                    ) {
                        Icon(
                            Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.nav_settings),
                            tint = if (extras.isDark) MaterialTheme.colorScheme.onSurface else BrandDarkOrange
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Prominent "Add New Stock" action card at the beginning of stock management
            Surface(
                onClick = { showGlobalAddNewStock = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("global_add_new_stock_card"),
                shape = RoundedCornerShape(18.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, extras.peach.copy(alpha = 0.65f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(extras.inStock, extras.inStock.copy(alpha = 0.85f), BrandLightOrange)
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(Color.White.copy(alpha = 0.22f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.AddBox, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        BiText(
                            resId = R.string.stocks_add_new_cta,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            englishColor = Color.White.copy(alpha = 0.90f)
                        )
                        BiText(
                            resId = R.string.stocks_add_new_cta_sub,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.92f),
                            englishColor = Color.White.copy(alpha = 0.82f)
                        )
                    }
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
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
                    .testTag("my_stocks_search_input")
            )

            Spacer(Modifier.height(12.dp))

            if (filteredProducts.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Outlined.Inventory2,
                    titleRes = R.string.stocks_empty_title,
                    subtitleRes = R.string.stocks_empty_body,
                    actionLabelRes = R.string.stocks_add_main,
                    onAction = { editingMainProduct = null; showMainDialog = true }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredProducts, key = { it.id }) { product ->
                        val subs = subsByProduct[product.id].orEmpty()
                        val mainTotal = subs.sumOf { summaryBySubId[it.id]?.remainingStock ?: it.currentQty }
                        val expanded = expandedMap[product.id] ?: true

                        PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(extras.orange.copy(alpha = 0.16f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Outlined.Inventory2,
                                        contentDescription = null,
                                        tint = extras.darkOrange,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = product.name,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    BiText(
                                        resId = R.string.stocks_main_total,
                                        formatQty(mainTotal),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = extras.orange
                                    )
                                }
                                IconButton(
                                    onClick = { editingMainProduct = product; showMainDialog = true },
                                    modifier = Modifier.testTag("edit_main_${product.id}")
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.action_edit), modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = { deleteConfirmMain = product },
                                    modifier = Modifier.testTag("delete_main_${product.id}")
                                ) {
                                    Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { expandedMap[product.id] = !expanded }) {
                                    Icon(
                                        if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                        contentDescription = null
                                    )
                                }
                            }

                            AnimatedVisibility(visible = expanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    HorizontalDivider(color = extras.cardBorder.copy(alpha = 0.5f))

                                    if (subs.isEmpty()) {
                                        BiText(
                                            resId = R.string.stocks_sub_empty,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(vertical = 6.dp)
                                        )
                                    } else {
                                        subs.forEach { sp ->
                                            SubProductStockCard(
                                                sp = sp,
                                                summary = summaryBySubId[sp.id],
                                                onNewStock = { newStockTarget = sp },
                                                onContinueOld = { oldStockTarget = sp },
                                                onHistory = { historyTarget = sp },
                                                onEdit = { editingSubProduct = sp },
                                                onDelete = { onDeleteSubProduct(sp.id) }
                                            )
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = { addSubForProduct = product },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("add_sub_${product.id}"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        BiButtonText(R.string.stocks_add_sub)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { editingMainProduct = null; showMainDialog = true },
            containerColor = BrandOrange,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 18.dp)
                .testTag("add_main_product_fab")
        ) {
            Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.stocks_add_main))
        }
    }

    // ─── Dialogs ───

    if (showGlobalAddNewStock) {
        GlobalAddNewStockDialog(
            products = products,
            subProducts = subProducts,
            onDismiss = { showGlobalAddNewStock = false },
            onAddNewStock = { spId, qty, note, weightVal, weightUnit ->
                onAddNewStock(spId, qty, note, weightVal, weightUnit)
                showGlobalAddNewStock = false
            },
            onCreateMainProductFirst = {
                showGlobalAddNewStock = false
                editingMainProduct = null
                showMainDialog = true
            }
        )
    }

    if (showMainDialog) {
        MainProductDialog(
            existing = editingMainProduct,
            onDismiss = { showMainDialog = false },
            onSave = { name, notes ->
                onSaveMainProduct(editingMainProduct?.id, name, notes, editingMainProduct?.reorderLevel ?: 5.0)
                showMainDialog = false
            }
        )
    }

    deleteConfirmMain?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmMain = null },
            title = { BiText(R.string.stocks_delete_main_title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) },
            text = { BiText(R.string.stocks_delete_main_body, target.name, style = MaterialTheme.typography.bodyMedium, maxLines = 3) },
            confirmButton = {
                Button(
                    onClick = { onDeleteMainProduct(target.id); deleteConfirmMain = null },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    BiButtonText(R.string.action_delete, color = MaterialTheme.colorScheme.onError)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmMain = null }) {
                    BiButtonText(R.string.action_cancel)
                }
            }
        )
    }

    addSubForProduct?.let { parent ->
        SubProductFormDialog(
            parentProductName = parent.name,
            existing = null,
            onDismiss = { addSubForProduct = null },
            onSave = { subName, weightVal, weightUnit, initialQty, isOldStock, note ->
                onAddSubProduct(parent.id, subName, weightVal, weightUnit, initialQty, isOldStock, note)
                expandedMap[parent.id] = true
                addSubForProduct = null
            }
        )
    }

    editingSubProduct?.let { sp ->
        SubProductFormDialog(
            parentProductName = products.firstOrNull { it.id == sp.productId }?.name ?: "",
            existing = sp,
            onDismiss = { editingSubProduct = null },
            onSave = { subName, weightVal, weightUnit, _, _, _ ->
                onUpdateSubProduct(sp.id, subName, weightVal, weightUnit)
                editingSubProduct = null
            }
        )
    }

    newStockTarget?.let { sp ->
        StockAdjustDialog(
            titleRes = R.string.stocks_add_new_title,
            hintRes = R.string.stocks_add_new_hint,
            sp = sp,
            requirePositive = true,
            allowWeightEdit = true,
            onDismiss = { newStockTarget = null },
            onConfirm = { qty, note, weightVal, weightUnit ->
                onAddNewStock(sp.id, qty, note, weightVal, weightUnit)
                newStockTarget = null
            }
        )
    }

    oldStockTarget?.let { sp ->
        StockAdjustDialog(
            titleRes = R.string.stocks_continue_old_title,
            hintRes = R.string.stocks_continue_old_hint,
            sp = sp,
            requirePositive = false,
            allowWeightEdit = false,
            onDismiss = { oldStockTarget = null },
            onConfirm = { qty, note, _, _ ->
                onContinueOldStock(sp.id, qty, note)
                oldStockTarget = null
            }
        )
    }

    historyTarget?.let { sp ->
        val spMovs = remember(movements, sp.id) {
            movements.filter { it.subProductId == sp.id }.sortedByDescending { it.createdAt }
        }
        val parentName = products.firstOrNull { it.id == sp.productId }?.name ?: ""
        SubProductHistoryDialog(
            parentName = parentName,
            sp = sp,
            history = spMovs,
            onDismiss = { historyTarget = null }
        )
    }
}

@Composable
private fun SubProductStockCard(
    sp: SubProductEntity,
    summary: SubProductStockSummary?,
    onNewStock: () -> Unit,
    onContinueOld: () -> Unit,
    onHistory: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val extras = StockBookTheme.extras
    val oldAdded = summary?.oldStockAdded ?: sp.oldStockQty
    val newAdded = summary?.newStockAdded ?: sp.newStockQty
    val totalOldPlusNew = summary?.totalOldPlusNew ?: (oldAdded + newAdded)
    val totalSold = summary?.totalSold ?: 0.0
    val remaining = summary?.remainingStock ?: sp.currentQty

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (extras.isDark) 0.42f else 0.55f),
        border = BorderStroke(1.dp, extras.cardBorder.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = sp.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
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
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.action_edit), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                }
            }

            // Formula Breakdown Grid: Old | New | Total (Old+New) | Sold | Remaining
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MiniBalanceBadge(R.string.stocks_old_stock, formatQty(oldAdded), extras.lowStock, Modifier.weight(1f))
                MiniBalanceBadge(R.string.stocks_new_stock, formatQty(newAdded), extras.inStock, Modifier.weight(1f))
                MiniBalanceBadge(R.string.stocks_old_plus_new, formatQty(totalOldPlusNew), extras.darkOrange, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MiniBalanceBadge(R.string.stocks_total_sold, formatQty(totalSold), extras.orange, Modifier.weight(1f))
                MiniBalanceBadge(R.string.stocks_remaining, formatQty(remaining), if (remaining <= 0.0) extras.outOfStock else extras.inStock, Modifier.weight(1f))
                Spacer(Modifier.weight(1f))
            }

            // Action row: New Stock | Continue Old Stock | History
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = onNewStock,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("new_stock_${sp.id}"),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = extras.inStock)
                ) {
                    Icon(Icons.Outlined.AddBox, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    BiButtonText(R.string.stocks_new_stock, color = Color.White)
                }
                OutlinedButton(
                    onClick = onContinueOld,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("old_stock_${sp.id}"),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    BiButtonText(R.string.stocks_old_stock)
                }
                IconButton(
                    onClick = onHistory,
                    modifier = Modifier.testTag("history_${sp.id}")
                ) {
                    Icon(Icons.Outlined.History, contentDescription = stringResource(R.string.common_history), tint = extras.darkOrange)
                }
            }
        }
    }
}

@Composable
private fun MiniBalanceBadge(labelRes: Int, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        BiText(
            resId = labelRes,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = color
        )
    }
}

@Composable
private fun GlobalAddNewStockDialog(
    products: List<ProductEntity>,
    subProducts: List<SubProductEntity>,
    onDismiss: () -> Unit,
    onAddNewStock: (subId: String, qtyToAdd: Double, note: String, weightValue: Double?, weightUnit: String?) -> Unit,
    onCreateMainProductFirst: () -> Unit
) {
    var selectedProductId by remember { mutableStateOf(products.firstOrNull()?.id) }
    val matchingSubs = remember(selectedProductId, subProducts) {
        subProducts.filter { it.productId == selectedProductId }
    }
    var selectedSubId by remember(selectedProductId, matchingSubs) {
        mutableStateOf(matchingSubs.firstOrNull()?.id)
    }
    val selectedSub = matchingSubs.firstOrNull { it.id == selectedSubId }

    var qtyText by remember { mutableStateOf("") }
    var weightText by remember(selectedSubId) {
        mutableStateOf(if (selectedSub != null && selectedSub.weightValue > 0) formatQty(selectedSub.weightValue) else "")
    }
    var weightUnit by remember(selectedSubId) {
        mutableStateOf(selectedSub?.weightUnit ?: "g")
    }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            BiText(R.string.stocks_add_new_cta, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        },
        text = {
            if (products.isEmpty()) {
                BiText(R.string.stocks_no_products_first, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BiText(R.string.stocks_select_main, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        products.forEach { p ->
                            FilterChip(
                                selected = selectedProductId == p.id,
                                onClick = { selectedProductId = p.id },
                                label = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }

                    BiText(R.string.stocks_select_sub, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (matchingSubs.isEmpty()) {
                        BiText(R.string.stocks_sub_empty, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            matchingSubs.forEach { sp ->
                                FilterChip(
                                    selected = selectedSubId == sp.id,
                                    onClick = { selectedSubId = sp.id },
                                    label = {
                                        val w = sp.weightLabel()
                                        Text(if (w.isNotBlank()) "${sp.name} ($w)" else sp.name, maxLines = 1)
                                    }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { BiText(R.string.stocks_qty, style = MaterialTheme.typography.labelMedium) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("global_new_stock_qty_input")
                        )

                        OutlinedTextField(
                            value = weightText,
                            onValueChange = { weightText = it },
                            label = { BiText(R.string.stocks_weight_optional, style = MaterialTheme.typography.labelMedium) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("global_new_stock_weight_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = weightUnit == "g",
                                onClick = { weightUnit = "g" },
                                label = { BiText(R.string.stocks_weight_g, style = MaterialTheme.typography.labelSmall) }
                            )
                            FilterChip(
                                selected = weightUnit == "kg",
                                onClick = { weightUnit = "kg" },
                                label = { BiText(R.string.stocks_weight_kg, style = MaterialTheme.typography.labelSmall) }
                            )
                        }

                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { BiText(R.string.common_notes, style = MaterialTheme.typography.labelMedium) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (products.isEmpty()) {
                Button(onClick = onCreateMainProductFirst) {
                    BiButtonText(R.string.stocks_add_main, color = MaterialTheme.colorScheme.onPrimary)
                }
            } else {
                val parsedQty = qtyText.toDoubleOrNull() ?: 0.0
                val parsedWeight = weightText.toDoubleOrNull()
                Button(
                    onClick = {
                        val subId = selectedSubId ?: return@Button
                        onAddNewStock(subId, parsedQty, note, parsedWeight, weightUnit)
                    },
                    enabled = selectedSubId != null && parsedQty > 0.0,
                    modifier = Modifier.testTag("global_new_stock_save_button")
                ) {
                    BiButtonText(R.string.action_save, color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { BiButtonText(R.string.action_cancel) }
        }
    )
}

@Composable
private fun MainProductDialog(
    existing: ProductEntity?,
    onDismiss: () -> Unit,
    onSave: (name: String, notes: String) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            BiText(
                resId = if (existing == null) R.string.stocks_add_main else R.string.stocks_edit_main,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { BiText(R.string.stocks_main_name, style = MaterialTheme.typography.labelMedium) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("main_product_name_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { BiText(R.string.common_notes, style = MaterialTheme.typography.labelMedium) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, notes) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("main_product_save_button")
            ) {
                BiButtonText(R.string.action_save, color = MaterialTheme.colorScheme.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { BiButtonText(R.string.action_cancel) }
        }
    )
}

@Composable
private fun SubProductFormDialog(
    parentProductName: String,
    existing: SubProductEntity?,
    onDismiss: () -> Unit,
    onSave: (subName: String, weightVal: Double, weightUnit: String, initialQty: Double, isOldStock: Boolean, note: String) -> Unit
) {
    var subName by remember { mutableStateOf(existing?.name ?: "") }
    var weightText by remember { mutableStateOf(if (existing != null && existing.weightValue > 0) formatQty(existing.weightValue) else "") }
    var weightUnit by remember { mutableStateOf(existing?.weightUnit ?: "g") }
    var qtyText by remember { mutableStateOf("") }
    var isOldStock by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                BiText(
                    resId = if (existing == null) R.string.stocks_add_sub else R.string.stocks_edit_sub,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                if (parentProductName.isNotBlank()) {
                    Text(
                        text = parentProductName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = subName,
                    onValueChange = { subName = it },
                    label = { BiText(R.string.stocks_sub_name, style = MaterialTheme.typography.labelMedium) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("subproduct_name_input")
                )
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it },
                    label = { BiText(R.string.stocks_weight, style = MaterialTheme.typography.labelMedium) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("subproduct_weight_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = weightUnit == "g",
                        onClick = { weightUnit = "g" },
                        label = { BiText(R.string.stocks_weight_g, style = MaterialTheme.typography.labelSmall) }
                    )
                    FilterChip(
                        selected = weightUnit == "kg",
                        onClick = { weightUnit = "kg" },
                        label = { BiText(R.string.stocks_weight_kg, style = MaterialTheme.typography.labelSmall) }
                    )
                }
                if (existing == null) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { BiText(R.string.stocks_qty, style = MaterialTheme.typography.labelMedium) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subproduct_qty_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isOldStock,
                            onClick = { isOldStock = false },
                            label = { BiText(R.string.stocks_new_stock, style = MaterialTheme.typography.labelSmall) }
                        )
                        FilterChip(
                            selected = isOldStock,
                            onClick = { isOldStock = true },
                            label = { BiText(R.string.stocks_old_stock, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { BiText(R.string.common_notes, style = MaterialTheme.typography.labelMedium) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val w = weightText.toDoubleOrNull() ?: 0.0
                    val q = qtyText.toDoubleOrNull() ?: 0.0
                    onSave(subName, w, weightUnit, q, isOldStock, note)
                },
                enabled = subName.isNotBlank(),
                modifier = Modifier.testTag("subproduct_save_button")
            ) {
                BiButtonText(R.string.action_save, color = MaterialTheme.colorScheme.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { BiButtonText(R.string.action_cancel) }
        }
    )
}

@Composable
private fun StockAdjustDialog(
    titleRes: Int,
    hintRes: Int,
    sp: SubProductEntity,
    requirePositive: Boolean,
    allowWeightEdit: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (qtyToAdd: Double, note: String, weightValue: Double?, weightUnit: String?) -> Unit
) {
    var qtyText by remember { mutableStateOf("") }
    var weightText by remember { mutableStateOf(if (sp.weightValue > 0) formatQty(sp.weightValue) else "") }
    var weightUnit by remember { mutableStateOf(sp.weightUnit) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                BiText(titleRes, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(
                    text = "${sp.name} ${sp.weightLabel()} • ${formatQty(sp.currentQty)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BiText(hintRes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { BiText(R.string.stocks_qty, style = MaterialTheme.typography.labelMedium) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stock_adjust_qty_input")
                )
                if (allowWeightEdit) {
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { weightText = it },
                        label = { BiText(R.string.stocks_weight_optional, style = MaterialTheme.typography.labelMedium) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = weightUnit == "g",
                            onClick = { weightUnit = "g" },
                            label = { BiText(R.string.stocks_weight_g, style = MaterialTheme.typography.labelSmall) }
                        )
                        FilterChip(
                            selected = weightUnit == "kg",
                            onClick = { weightUnit = "kg" },
                            label = { BiText(R.string.stocks_weight_kg, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { BiText(R.string.common_notes, style = MaterialTheme.typography.labelMedium) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val parsed = qtyText.toDoubleOrNull() ?: 0.0
            val w = if (allowWeightEdit) weightText.toDoubleOrNull() else null
            Button(
                onClick = { onConfirm(parsed, note, w, if (allowWeightEdit) weightUnit else null) },
                enabled = if (requirePositive) parsed > 0.0 else parsed >= 0.0,
                modifier = Modifier.testTag("stock_adjust_confirm_button")
            ) {
                BiButtonText(R.string.action_confirm, color = MaterialTheme.colorScheme.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { BiButtonText(R.string.action_cancel) }
        }
    )
}

@Composable
private fun SubProductHistoryDialog(
    parentName: String,
    sp: SubProductEntity,
    history: List<StockMovementEntity>,
    onDismiss: () -> Unit
) {
    val extras = StockBookTheme.extras
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                BiText(R.string.stocks_history_full, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(
                    text = listOf(parentName, sp.name, sp.weightLabel()).filter { it.isNotBlank() }.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            if (history.isEmpty()) {
                BiText(R.string.stocks_no_history, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(history, key = { it.id }) { mov ->
                        val deltaColor = if (mov.qtyDelta >= 0) extras.inStock else extras.outOfStock
                        val deltaPrefix = if (mov.qtyDelta >= 0) "+" else ""
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    BiText(
                                        resId = movementTypeResId(mov.movementType),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = deltaColor
                                    )
                                    Text(
                                        text = "$deltaPrefix${formatQty(mov.qtyDelta)}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                                        color = deltaColor
                                    )
                                }
                                Text(
                                    text = listOf(mov.productNameSnapshot, mov.subProductName, mov.weightLabel)
                                        .filter { it.isNotBlank() }.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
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
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (mov.note.isNotBlank()) {
                                    Text(text = mov.note, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { BiButtonText(R.string.action_close, color = MaterialTheme.colorScheme.onPrimary) }
        }
    )
}
