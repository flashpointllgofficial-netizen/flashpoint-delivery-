package com.flashpoint.delivery.data

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.flashpoint.delivery.core.DeliveryProfile
import com.flashpoint.delivery.core.ValidationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class AuthRepository(private val auth: FirebaseAuth = FirebaseAuth.getInstance()) {
    private val db = Db.db

    suspend fun signIn(email: String, password: String) { auth.signInWithEmailAndPassword(email, password).await() }

    suspend fun register(name: String, email: String, phone: String, vehicle: String, password: String) {
        val user = auth.createUserWithEmailAndPassword(email, password).await().user
            ?: throw ValidationException("Could not create the account.")
        createProfile(user.uid, name, email, phone, vehicle)
    }

    /** New partners start unapproved and offline. Only Admin can approve them. */
    private suspend fun createProfile(uid: String, name: String, email: String, phone: String, vehicle: String) {
        db.getReference("deliveryPartners/$uid").setValue(mapOf(
            "name" to name, "email" to email, "phone" to phone, "vehicle" to vehicle,
            "approved" to false, "online" to false, "status" to "PENDING",
            "createdAt" to ServerValue.TIMESTAMP, "updatedAt" to ServerValue.TIMESTAMP,
        )).await()
    }

    suspend fun signInWithGoogle(ctx: Context) {
        val id = ctx.resources.getIdentifier("default_web_client_id", "string", ctx.packageName)
        if (id == 0) throw ValidationException("Google Sign-In is not configured for this app yet.")
        val option = GetGoogleIdOption.Builder().setFilterByAuthorizedAccounts(false).setServerClientId(ctx.getString(id)).build()
        val result = CredentialManager.create(ctx).getCredential(ctx, GetCredentialRequest.Builder().addCredentialOption(option).build())
        val cred = result.credential
        if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val g = GoogleIdTokenCredential.createFrom(cred.data)
            val user = auth.signInWithCredential(GoogleAuthProvider.getCredential(g.idToken, null)).await().user
                ?: throw ValidationException("Google sign-in failed.")
            ensureProfile(user)
        } else throw ValidationException("Google sign-in failed.")
    }

    private suspend fun ensureProfile(user: FirebaseUser) {
        if (!db.getReference("deliveryPartners/${user.uid}").get().await().exists())
            createProfile(user.uid, user.displayName.orEmpty(), user.email.orEmpty(), user.phoneNumber.orEmpty(), "")
    }

    suspend fun signOut(ctx: Context) {
        auth.signOut()
        runCatching { CredentialManager.create(ctx).clearCredentialState(ClearCredentialStateRequest()) }
    }

    fun profile(uid: String): Flow<DeliveryProfile> = callbackFlow {
        val ref = db.getReference("deliveryPartners/$uid")
        val l = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                trySend(DeliveryProfile(s.s("name"), s.s("email"), s.s("phone"), s.s("vehicle"),
                    s.child("approved").value == true, s.child("online").value == true,
                    s.s("status").ifBlank { "PENDING" }, s.exists()))
            }
            override fun onCancelled(e: DatabaseError) { close(e.toException()) }
        }
        ref.addValueEventListener(l)
        awaitClose { ref.removeEventListener(l) }
    }

    suspend fun updateProfile(uid: String, name: String, phone: String, vehicle: String) {
        db.getReference("deliveryPartners/$uid").updateChildren(mapOf(
            "name" to name, "phone" to phone, "vehicle" to vehicle, "updatedAt" to ServerValue.TIMESTAMP)).await()
    }

    suspend fun setOnline(uid: String, online: Boolean) {
        db.getReference("deliveryPartners/$uid").updateChildren(mapOf("online" to online, "updatedAt" to ServerValue.TIMESTAMP)).await()
    }
}
