package com.flashpoint.delivery.data

import com.flashpoint.delivery.core.*
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class OrderRepository {
    private val db = Db.db

    fun orders(uid: String): Flow<List<DOrder>> = callbackFlow {
        val q = db.getReference("orders").orderByChild("deliveryUid").equalTo(uid)
        val l = object : ValueEventListener {
            override fun onDataChange(snap: DataSnapshot) {
                trySend(snap.children.map { o ->
                    DOrder(o.key.orEmpty(), o.s("customerName"), o.s("customerUid"), o.s("phone"), o.s("address"), o.s("notes"),
                        o.s("sellerUid"),
                        o.child("items").children.map { i -> OrderLine(i.s("productName"), i.n("quantity").toInt(), i.s("selectedVariant"), i.d("price")) },
                        o.d("totalAmount"), o.d("deliveryCharge"), o.s("status"), o.s("locationLink"),
                        o.n("createdAt"), o.n("deliveredAt"), o.d("deliveryEarning"), o.s("paymentStatus"))
                }.sortedByDescending { it.createdAt })
            }
            override fun onCancelled(e: DatabaseError) { close(e.toException()) }
        }
        q.addValueEventListener(l)
        awaitClose { q.removeEventListener(l) }
    }

    /** Pickup point details. Approved sellers are readable by signed-in users. */
    suspend fun sellers(uids: Set<String>): Map<String, SellerBrief> =
        uids.mapNotNull { id ->
            runCatching {
                val s = db.getReference("sellers/$id").get().await()
                id to SellerBrief(s.s("name"), s.s("phone"), s.s("address"), s.s("profileImage"))
            }.getOrNull()
        }.toMap()

    /** earning: the configured per-delivery amount; the rules only accept the exact configured value. */
    suspend fun advance(o: DOrder, earning: Double?) {
        val next = nextStatus(o.status) ?: throw ValidationException("This order cannot be updated yet.")
        val u = HashMap<String, Any>()
        u["orders/${o.id}/status"] = next
        u["orders/${o.id}/updatedAt"] = ServerValue.TIMESTAMP
        if (next == "DELIVERED") {
            u["orders/${o.id}/deliveredAt"] = ServerValue.TIMESTAMP
            u["orders/${o.id}/paymentStatus"] = "PAID"
            if (earning != null) u["orders/${o.id}/deliveryEarning"] = earning
        }
        db.reference.updateChildren(u).await()
    }

    suspend fun saveLocation(orderId: String, link: String) {
        if (!link.startsWith("http")) throw ValidationException("Enter a full link starting with http:// or https://")
        db.reference.updateChildren(mapOf(
            "orders/$orderId/locationLink" to link, "orders/$orderId/updatedAt" to ServerValue.TIMESTAMP)).await()
    }

    /** Per-delivery earning set by Admin in Settings; null if Admin has not saved it yet. */
    suspend fun earningSetting(): Double? =
        (db.getReference("appConfig/earningPerDelivery").get().await().value as? Number)?.toDouble()
}
