package com.flashpoint.delivery

import android.app.Application
import android.content.Context
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.flashpoint.delivery.core.*
import com.flashpoint.delivery.data.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppState(
    val checking: Boolean = true,
    val user: UserInfo? = null,
    val profile: DeliveryProfile = DeliveryProfile(),
    val profileLoaded: Boolean = false,
    val orders: List<DOrder> = emptyList(),
    val sellers: Map<String, SellerBrief> = emptyMap(),
    val earning: Double? = null,
    val notifications: List<NotificationInfo> = emptyList(),
    val authLoading: Boolean = false,
    val authError: String? = null,
    val busy: Boolean = false,
    val message: String? = null,
) {
    val unread: Int get() = notifications.count { !it.read }
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val auth = FirebaseAuth.getInstance()
    private val authRepo = AuthRepository()
    private val orderRepo = OrderRepository()
    private val notifRepo = NotificationRepository()

    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state
    private val userJobs = mutableListOf<Job>()
    private var seenOrderIds: Set<String>? = null
    private val listener = FirebaseAuth.AuthStateListener { onUser(it.currentUser) }

    init { auth.addAuthStateListener(listener) }
    override fun onCleared() { auth.removeAuthStateListener(listener) }

    private fun onUser(u: FirebaseUser?) {
        userJobs.forEach { it.cancel() }; userJobs.clear()
        seenOrderIds = null
        if (u == null) { _state.value = AppState(checking = false); return }
        _state.update { it.copy(checking = false, user = UserInfo(u.uid, u.email.orEmpty())) }
        userJobs += viewModelScope.launch {
            authRepo.profile(u.uid).catch { }.collect { p -> _state.update { it.copy(profile = p, profileLoaded = true) } }
        }
        userJobs += viewModelScope.launch {
            orderRepo.orders(u.uid).catch { }.collect { list ->
                _state.update { it.copy(orders = list) }
                val ids = list.map { it.id }.toSet()
                val seen = seenOrderIds
                if (seen != null) (ids - seen).forEach { Notifier.show(getApplication(), "New delivery assigned", "Order #$it has been assigned to you.") }
                seenOrderIds = ids
                val missing = list.map { it.sellerUid }.filter { it.isNotBlank() && it !in _state.value.sellers }.toSet()
                if (missing.isNotEmpty()) {
                    val found = runCatching { orderRepo.sellers(missing) }.getOrDefault(emptyMap())
                    _state.update { it.copy(sellers = it.sellers + found) }
                }
            }
        }
        userJobs += viewModelScope.launch { notifRepo.notifications(u.uid).catch { }.collect { n -> _state.update { it.copy(notifications = n) } } }
        userJobs += viewModelScope.launch {
            runCatching { orderRepo.earningSetting() }.onSuccess { e -> _state.update { it.copy(earning = e) } }
        }
        FirebaseMessaging.getInstance().token.addOnSuccessListener { t ->
            Db.db.getReference("deliveryPartners/${u.uid}/fcmTokens/$t").setValue(true)
        }
    }

    fun toast(msg: String) = _state.update { it.copy(message = msg) }
    fun messageShown() = _state.update { it.copy(message = null) }
    fun clearAuthError() = _state.update { it.copy(authError = null) }

    private fun authAction(block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(authLoading = true, authError = null) }
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: GetCredentialCancellationException) { }
            catch (e: Exception) { _state.update { it.copy(authError = e.toUserMessage()) } }
            finally { _state.update { it.copy(authLoading = false) } }
        }
    }

    fun signIn(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) { _state.update { it.copy(authError = "Please complete all required fields.") }; return }
        authAction { authRepo.signIn(email.trim(), password) }
    }

    fun register(name: String, email: String, phone: String, vehicle: String, password: String) {
        if (name.isBlank() || email.isBlank() || phone.isBlank() || vehicle.isBlank() || password.isBlank()) {
            _state.update { it.copy(authError = "Please complete all required fields.") }; return
        }
        if (password.length < 6) { _state.update { it.copy(authError = "Please choose a stronger password.") }; return }
        authAction { authRepo.register(name.trim(), email.trim(), phone.trim(), vehicle.trim(), password) }
    }

    fun google(ctx: Context) = authAction { authRepo.signInWithGoogle(ctx) }
    fun signOut(ctx: Context) { viewModelScope.launch { authRepo.signOut(ctx) } }

    private fun act(ok: String?, block: suspend (String) -> Unit) {
        val uid = _state.value.user?.uid ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            try { block(uid); if (ok != null) toast(ok) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { toast(e.toUserMessage()) }
            finally { _state.update { it.copy(busy = false) } }
        }
    }

    fun saveProfile(name: String, phone: String, vehicle: String) {
        if (name.isBlank() || phone.isBlank()) { toast("Please complete all required fields."); return }
        act("Profile updated.") { authRepo.updateProfile(it, name.trim(), phone.trim(), vehicle.trim()) }
    }

    fun setOnline(v: Boolean) = act(null) { authRepo.setOnline(it, v) }

    fun advance(o: DOrder) = act(if (nextStatus(o.status) == "DELIVERED") "Delivery completed." else "Status updated.") {
        orderRepo.advance(o, _state.value.earning)
    }

    fun saveLocation(orderId: String, link: String) = act("Location link saved.") { orderRepo.saveLocation(orderId, link.trim()) }

    fun markRead(n: NotificationInfo) {
        val uid = _state.value.user?.uid ?: return
        if (n.read) return
        viewModelScope.launch { runCatching { notifRepo.markRead(uid, n.id) } }
    }
}
