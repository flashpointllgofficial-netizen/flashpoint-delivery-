package com.flashpoint.delivery.data

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.FirebaseDatabase

object Db {
    val db: FirebaseDatabase by lazy {
        FirebaseDatabase.getInstance("https://flashpoint-57a82-default-rtdb.firebaseio.com")
    }
}

internal fun DataSnapshot.s(k: String) = child(k).value?.toString().orEmpty()
internal fun DataSnapshot.n(k: String) = (child(k).value as? Number)?.toLong() ?: 0L
internal fun DataSnapshot.d(k: String) = (child(k).value as? Number)?.toDouble() ?: 0.0
