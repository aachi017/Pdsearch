package com.example.salesquotation.model

data class InventoryItem(
    val sku: String,
    val name: String,
    val category: String,
    val unit: String,
    val unitPrice: Double,
    val stock: Int
)

data class QuoteLineItem(
    val item: InventoryItem,
    val quantity: Int
) {
    val lineTotal: Double get() = item.unitPrice * quantity
}

data class QuoteHeader(
    val customerName: String = "",
    val quoteRef: String = "",
    val quoteDateMillis: Long = System.currentTimeMillis(),
    val vatPercent: Double = 15.0,
    val notes: String = ""
)
