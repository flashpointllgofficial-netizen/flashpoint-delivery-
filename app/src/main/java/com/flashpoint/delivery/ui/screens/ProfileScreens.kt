package com.flashpoint.delivery.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.flashpoint.delivery.AppState
import com.flashpoint.delivery.core.NotificationInfo
import com.flashpoint.delivery.ui.EmptyState
import com.flashpoint.delivery.ui.openUrl
import java.text.DateFormat
import java.util.Date

@Composable
fun ProfileScreen(s: AppState, onSave: (String, String, String) -> Unit, onNotifications: () -> Unit, onLogout: () -> Unit) {
    val p = s.profile
    var name by remember(p) { mutableStateOf(p.name) }
    var phone by remember(p) { mutableStateOf(p.phone) }
    var vehicle by remember(p) { mutableStateOf(p.vehicle) }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(p.email.ifBlank { s.user?.email.orEmpty() }, style = MaterialTheme.typography.titleMedium)
        AssistChip({}, { Text("Account: ${p.status}") })
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name *") }, singleLine = true)
        OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text("Phone *") }, singleLine = true)
        OutlinedTextField(vehicle, { vehicle = it }, Modifier.fillMaxWidth(), label = { Text("Vehicle") }, singleLine = true)
        Button({ onSave(name, phone, vehicle) }, Modifier.fillMaxWidth(), enabled = !s.busy) { Text("Save profile") }
        OutlinedButton(onNotifications, Modifier.fillMaxWidth()) { Text("Notifications${if (s.unread > 0) " (${s.unread})" else ""}") }
        OutlinedButton({ confirm = true }, Modifier.fillMaxWidth()) { Text("Log out") }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Log out") }, text = { Text("Do you want to log out?") },
        confirmButton = { TextButton({ confirm = false; onLogout() }) { Text("Log out") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(s: AppState, onBack: () -> Unit, onRead: (NotificationInfo) -> Unit) {
    val ctx = LocalContext.current
    Scaffold(topBar = {
        TopAppBar(title = { Text("Notifications") }, navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
    }) { pad ->
        if (s.notifications.isEmpty()) { Box(Modifier.padding(pad)) { EmptyState("No notifications yet.") }; return@Scaffold }
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(s.notifications, key = { it.id }) { n ->
                Card(Modifier.fillMaxWidth().clickable { onRead(n) }) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (n.read) n.title else "● ${n.title}", style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (n.read) FontWeight.Normal else FontWeight.Bold)
                        if (n.imageUrl.isNotBlank()) AsyncImage(n.imageUrl, n.title, Modifier.fillMaxWidth().height(140.dp).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop)
                        Text(n.message)
                        if (n.linkUrl.isNotBlank()) Button({ onRead(n); openUrl(ctx, n.linkUrl) }) { Text(n.buttonText.ifBlank { "Open" }) }
                        Text(DateFormat.getDateTimeInstance().format(Date(n.createdAt)), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
