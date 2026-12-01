package com.flashpoint.delivery.core

data class DeliveryProfile(
    val name: String = "", val email: String = "", val phone: String = "", val vehicle: String = "",
    val approved: Boolean = false, val online: Boolean = false, val status: String = "PENDING",
    val exists: Boolean = false,
)

data class OrderLine(val name: String, val qty: Int, val variant: String, val price: Double)

data class DOrder(
    val id: String, val customerName: String, val customerUid: String, val phone: String, val address: String,
    val notes: String, val sellerUid: String, val items: List<OrderLine>, val total: Double, val deliveryCharge: Double,
    val status: String, val locationLink: String, val createdAt: Long, val deliveredAt: Long,
    val earning: Double, val paymentStatus: String,
) {
    val isDone: Boolean get() = status == "DELIVERED"
    val isActive: Boolean get() = status != "DELIVERED" && status != "CANCELLED"
}

data class SellerBrief(val name: String, val phone: String, val address: String, val imageUrl: String = "")

data class NotificationInfo(
    val id: String, val title: String, val message: String, val imageUrl: String,
    val linkUrl: String, val buttonText: String, val read: Boolean, val createdAt: Long,
)

data class UserInfo(val uid: String, val email: String)

/** Allowed delivery-partner steps. The database rules enforce the same sequence. */
fun nextStatus(s: String): String? = when (s) {
    "READY_FOR_PICKUP" -> "PICKED_UP"
    "PICKED_UP" -> "OUT_FOR_DELIVERY"
    "OUT_FOR_DELIVERY" -> "DELIVERED"
    else -> null
}
