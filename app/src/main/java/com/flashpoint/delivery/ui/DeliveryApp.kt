package com.flashpoint.delivery.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.flashpoint.delivery.AppViewModel
import com.flashpoint.delivery.ui.screens.*

private val TABS = listOf("Orders", "Dashboard", "Earnings", "Profile")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeliveryApp(vm: AppViewModel = viewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val snack = remember { SnackbarHostState() }
    val online by rememberIsOnline()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var registerMode by rememberSaveable { mutableStateOf(false) }
    var showNotifications by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(s.message) { s.message?.let { snack.showSnackbar(it); vm.messageShown() } }
    LaunchedEffect(registerMode) { vm.clearAuthError() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (!online) Text("No internet connection. Please check your network.",
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(8.dp),
                color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall)
            Box(Modifier.weight(1f)) {
                when {
                    s.checking -> Loading()
                    s.user == null -> AuthScreen(registerMode, s, { registerMode = !registerMode }, vm::signIn, vm::register, vm::google)
                    !s.profileLoaded -> Loading()
                    !s.profile.approved -> ApprovalScreen(s) { vm.signOut(ctx) }
                    showNotifications -> {
                        BackHandler { showNotifications = false }
                        NotificationsScreen(s, { showNotifications = false }, vm::markRead)
                    }
                    else -> Scaffold(
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        topBar = {
                            TopAppBar(title = { Text(TABS[tab]) }, actions = {
                                IconButton({ showNotifications = true }) {
                                    BadgedBox(badge = { if (s.unread > 0) Badge { Text("${s.unread}") } }) { Icon(Icons.Default.Notifications, "Notifications") }
                                }
                            })
                        },
                        bottomBar = {
                            NavigationBar {
                                listOf(Icons.Default.LocalShipping, Icons.Default.Dashboard, Icons.Default.Payments, Icons.Default.Person)
                                    .forEachIndexed { i, icon -> NavigationBarItem(tab == i, { tab = i }, { Icon(icon, TABS[i]) }, label = { Text(TABS[i]) }) }
                            }
                        },
                    ) { pad ->
                        Box(Modifier.padding(pad)) {
                            when (tab) {
                                0 -> OrdersScreen(s, vm::advance, vm::saveLocation)
                                1 -> DashboardScreen(s, vm::setOnline)
                                2 -> EarningsScreen(s)
                                else -> ProfileScreen(s, vm::saveProfile, { showNotifications = true }, { vm.signOut(ctx) })
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp))
    }
}
