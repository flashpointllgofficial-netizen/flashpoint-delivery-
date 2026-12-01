package com.flashpoint.delivery.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.flashpoint.delivery.AppState
import com.flashpoint.delivery.core.DOrder
import com.flashpoint.delivery.ui.money
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

private const val DAY = 24L * 60 * 60 * 1000

/** Amount earned for one completed delivery: the value stored at completion, else the current setting. */
private fun earned(o: DOrder, s: AppState) = if (o.earning > 0) o.earning else (s.earning ?: 0.0)

private fun startOfToday(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

@Composable
fun DashboardScreen(s: AppState, onOnline: (Boolean) -> Unit) {
    val done = s.orders.filter { it.isDone }
    val today = startOfToday()
    val cards = listOf(
        "Assigned Orders" to "${s.orders.size}",
        "Pending Deliveries" to "${s.orders.count { it.isActive }}",
        "Completed Deliveries" to "${done.size}",
        "Today's Earnings" to money(done.filter { it.deliveredAt >= today }.sumOf { earned(it, s) }),
        "Total Earnings" to money(done.sumOf { earned(it, s) }),
    )
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (s.profile.online) "You are Online" else "You are Offline", style = MaterialTheme.typography.titleMedium)
                        Text(if (s.profile.online) "You can receive deliveries." else "Go online to be assigned deliveries.", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(s.profile.online, onOnline, enabled = !s.busy)
                }
            }
        }
        items(cards.chunked(2)) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (l, v) ->
                    Card(Modifier.weight(1f), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.padding(16.dp)) {
                            Text(v, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                            Text(l, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun EarningsScreen(s: AppState) {
    val done = s.orders.filter { it.isDone }.sortedByDescending { it.deliveredAt }
    val now = System.currentTimeMillis()
    val today = startOfToday()
    fun sum(from: Long) = done.filter { it.deliveredAt >= from }.sumOf { earned(it, s) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Completed deliveries: ${done.size}", style = MaterialTheme.typography.titleMedium)
                    Text("Earning per delivery: ${s.earning?.let { money(it) } ?: "not set by Admin yet"}")
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Text("Today: ${money(sum(today))}")
                    Text("Last 7 days: ${money(sum(today - 6 * DAY))}")
                    Text("Last 30 days: ${money(sum(today - 29 * DAY))}")
                    Text("Total: ${money(done.sumOf { earned(it, s) })}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        item { Text("Delivery history", style = MaterialTheme.typography.titleMedium) }
        if (done.isEmpty()) item { Text("No completed deliveries yet.") }
        items(done, key = { it.id }) { o ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("#${o.id} • ${o.customerName}", style = MaterialTheme.typography.titleSmall)
                        Text(DateFormat.getDateTimeInstance().format(Date(if (o.deliveredAt > 0) o.deliveredAt else now)), style = MaterialTheme.typography.bodySmall)
                    }
                    Text("+${money(earned(o, s))}", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
