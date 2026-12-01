package com.flashpoint.delivery.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.flashpoint.delivery.AppState
import com.flashpoint.delivery.core.DOrder
import com.flashpoint.delivery.core.nextStatus
import com.flashpoint.delivery.ui.EmptyState
import com.flashpoint.delivery.ui.SellerAvatar
import com.flashpoint.delivery.ui.money
import com.flashpoint.delivery.ui.openUrl
import java.text.DateFormat
import java.util.Date

private fun dial(ctx: android.content.Context, phone: String) {
    if (phone.isNotBlank()) runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) }
}

@Composable
fun OrdersScreen(s: AppState, onAdvance: (DOrder) -> Unit, onSaveLocation: (String, String) -> Unit) {
    val ctx = LocalContext.current
    var filter by remember { mutableStateOf("ACTIVE") }
    var confirm by remember { mutableStateOf<DOrder?>(null) }
    var locationFor by remember { mutableStateOf<DOrder?>(null) }
    val list = s.orders.filter { when (filter) { "ACTIVE" -> it.isActive; "DONE" -> it.isDone; else -> true } }
        .sortedWith(compareByDescending<DOrder> { it.isActive }.thenByDescending { it.createdAt })

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ACTIVE" to "Active", "DONE" to "Completed", "ALL" to "All").forEach { (k, l) ->
                FilterChip(filter == k, { filter = k }, { Text(l) })
            }
        }
        if (list.isEmpty()) EmptyState(if (filter == "ACTIVE") "No active deliveries right now." else "Nothing here yet.")
        LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { o ->
                val seller = s.sellers[o.sellerUid]
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Order #${o.id}", style = MaterialTheme.typography.titleMedium)
                        AssistChip({}, { Text(o.status) })
                        Text("Customer: ${o.customerName}", style = MaterialTheme.typography.titleSmall)
                        Text("Phone: ${o.phone}")
                        Text("Address: ${o.address}")
                        if (o.notes.isNotBlank()) Text("Notes: ${o.notes}", style = MaterialTheme.typography.bodySmall)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SellerAvatar(seller?.imageUrl.orEmpty(), seller?.name ?: "Seller", 36.dp)
                            Text("Pickup from: ${seller?.name ?: "Seller"}${seller?.phone?.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (!seller?.address.isNullOrBlank()) Text("Pickup address: ${seller?.address}", style = MaterialTheme.typography.bodySmall)
                        o.items.forEach { Text("• ${it.qty} × ${it.name}${if (it.variant.isNotBlank()) " (${it.variant})" else ""}", style = MaterialTheme.typography.bodySmall) }
                        Text("Order total: ${money(o.total)}")
                        Text(if (o.paymentStatus == "PAID") "COD collected: ${money(o.total)}" else "COD to collect: ${money(o.total)}",
                            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Text(DateFormat.getDateTimeInstance().format(Date(o.createdAt)), style = MaterialTheme.typography.labelSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton({ dial(ctx, o.phone) }) { Text("Call customer") }
                            if (!seller?.phone.isNullOrBlank()) TextButton({ dial(ctx, seller?.phone.orEmpty()) }) { Text("Call seller") }
                        }
                        if (o.locationLink.isNotBlank()) Text("Shared location: ${o.locationLink}", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (o.locationLink.isNotBlank()) OutlinedButton({ openUrl(ctx, o.locationLink) }) { Text("Open location") }
                            if (o.isActive) OutlinedButton({ locationFor = o }) { Text(if (o.locationLink.isBlank()) "Share location link" else "Update link") }
                        }
                        val next = nextStatus(o.status)
                        if (next != null) {
                            Button({ confirm = o }, Modifier.fillMaxWidth(), enabled = !s.busy) {
                                Text(when (next) { "PICKED_UP" -> "Mark picked up"; "OUT_FOR_DELIVERY" -> "Out for delivery"; else -> "Mark delivered" })
                            }
                        } else if (o.isActive) {
                            Text("Waiting for the seller to prepare this order.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    confirm?.let { o ->
        val next = nextStatus(o.status).orEmpty()
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Update order #${o.id}") },
            text = { Text(if (next == "DELIVERED") "Confirm delivery and that you collected ${money(o.total)} in cash?" else "Change the status to ${next.replace('_', ' ')}?") },
            confirmButton = { TextButton({ confirm = null; onAdvance(o) }) { Text("Confirm") } },
            dismissButton = { TextButton({ confirm = null }) { Text("Cancel") } },
        )
    }
    locationFor?.let { o ->
        var link by remember(o.id) { mutableStateOf(o.locationLink) }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { locationFor = null },
            title = { Text("Share live location link") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Paste a location-sharing link (for example from Google Maps). The customer and Admin can open it.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(link, { link = it; err = null }, singleLine = true, label = { Text("https://...") })
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton({
                    if (!link.trim().startsWith("http")) err = "Enter a full link starting with http:// or https://"
                    else { onSaveLocation(o.id, link.trim()); locationFor = null }
                }) { Text("Save") }
            },
            dismissButton = { TextButton({ locationFor = null }) { Text("Cancel") } },
        )
    }
}
