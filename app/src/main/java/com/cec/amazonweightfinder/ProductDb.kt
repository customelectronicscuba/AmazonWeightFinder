package com.cec.amazonweightfinder

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Weight(val value: Double, val unit: String) {
    val kg: Double get() = when (unit.lowercase()) {
        "kg" -> value
        "g" -> value / 1000.0
        "oz" -> value * 0.028349523125
        else -> value * 0.45359237 // lb
    }
    fun display(): String {
        val normalized = when (unit.lowercase()) {
            "lbs", "pound", "pounds" -> "lb"
            "ounces" -> "oz"
            else -> unit.lowercase()
        }
        return String.format("%.3f %s", value, normalized)
    }
}

data class Product(
    val asin: String,
    val url: String,
    val title: String,
    val itemWeight: Weight?,
    val shippingWeight: Weight?,
    val source: String,
    val savedAt: Long
)

class ProductDb(context: Context) : SQLiteOpenHelper(context, "products.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE products (
              asin TEXT PRIMARY KEY, url TEXT NOT NULL, title TEXT NOT NULL,
              item_value REAL, item_unit TEXT, ship_value REAL, ship_unit TEXT,
              source TEXT NOT NULL, saved_at INTEGER NOT NULL
            )
        """.trimIndent())
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun save(p: Product) {
        val v = ContentValues().apply {
            put("asin", p.asin); put("url", p.url); put("title", p.title)
            put("item_value", p.itemWeight?.value); put("item_unit", p.itemWeight?.unit)
            put("ship_value", p.shippingWeight?.value); put("ship_unit", p.shippingWeight?.unit)
            put("source", p.source); put("saved_at", p.savedAt)
        }
        writableDatabase.insertWithOnConflict("products", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun get(asin: String): Product? = readableDatabase.query(
        "products", null, "asin=?", arrayOf(asin), null, null, null
    ).use { c -> if (c.moveToFirst()) c.toProduct() else null }

    fun all(): List<Product> = readableDatabase.query(
        "products", null, null, null, null, null, "saved_at DESC"
    ).use { c ->
        buildList { while (c.moveToNext()) add(c.toProduct()) }
    }

    private fun android.database.Cursor.toProduct(): Product {
        fun weight(valueCol: String, unitCol: String): Weight? {
            val vi = getColumnIndexOrThrow(valueCol)
            val ui = getColumnIndexOrThrow(unitCol)
            return if (isNull(vi) || isNull(ui)) null else Weight(getDouble(vi), getString(ui))
        }
        return Product(
            getString(getColumnIndexOrThrow("asin")),
            getString(getColumnIndexOrThrow("url")),
            getString(getColumnIndexOrThrow("title")),
            weight("item_value", "item_unit"),
            weight("ship_value", "ship_unit"),
            getString(getColumnIndexOrThrow("source")),
            getLong(getColumnIndexOrThrow("saved_at"))
        )
    }
}
