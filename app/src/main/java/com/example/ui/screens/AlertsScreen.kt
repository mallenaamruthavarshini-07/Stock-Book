package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.StockAlertEntity
import com.example.ui.components.BiButtonText
import com.example.ui.components.BiText
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.PremiumCard
import com.example.ui.components.formatQty
import com.example.ui.theme.BrandDarkOrange
import com.example.ui.theme.StockBookTheme

@Composable
fun AlertsScreen(
    alerts: List<StockAlertEntity>,
    onAcknowledge: (String) -> Unit,
    onGoToMyStocks: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val extras = StockBookTheme.extras

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
                BiText(
                    resId = R.string.alerts_title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (extras.isDark) MaterialTheme.colorScheme.onBackground else BrandDarkOrange
                )
            }

            Spacer(Modifier.height(10.dp))

            if (alerts.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Outlined.CheckCircle,
                    titleRes = R.string.alerts_empty,
                    subtitleRes = R.string.stocks_subtitle
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(alerts, key = { it.id }) { alert ->
                        val color = if (alert.alertType == "OUT_OF_STOCK") extras.outOfStock else extras.lowStock
                        PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp, borderColor = color.copy(alpha = 0.45f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = color)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(alert.productNameSnapshot, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    BiText(
                                        R.string.alerts_qty_meta,
                                        formatQty(alert.currentQty),
                                        formatQty(alert.thresholdQty),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = color
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onGoToMyStocks, modifier = Modifier.weight(1f)) {
                                    BiButtonText(R.string.stocks_new_stock, color = MaterialTheme.colorScheme.onPrimary)
                                }
                                OutlinedButton(onClick = { onAcknowledge(alert.id) }, modifier = Modifier.weight(1f)) {
                                    BiButtonText(R.string.alerts_ack)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
