package com.cec.amazonweightfinder

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale

object AmazonParser {
    private val asinRegex = Regex("""(?:/dp/|/gp/product/|/product-reviews/)([A-Z0-9]{10})""", RegexOption.IGNORE_CASE)
    private val weightRegex = Regex("""(?i)(\d+(?:[.,]\d+)?)\s*(pounds?|lbs?|lb|ounces?|oz|kilograms?|kgs?|kg|grams?|g)\b""")

    fun cleanUrl(raw: String): String {
        val found = Regex("""https?://\S+""", RegexOption.IGNORE_CASE).find(raw.trim())?.value
            ?: raw.trim()
        return found.trimEnd('.', ',', ')', ']', '>')
    }

    fun extractAsin(url: String): String? {
        val match = asinRegex.find(url)
        if (match != null) return match.groupValues[1].uppercase(Locale.US)
        return try {
            val uri = URI(url)
            if (uri.host?.lowercase()?.endsWith("amazon.com") == true) {
                val asin = uri.path.split("/").firstOrNull { it.matches(Regex("[A-Za-z0-9]{10}")) }
                asin?.uppercase(Locale.US)
            } else null
        } catch (_: Exception) { null }
    }

    fun parseWeight(text: String): Weight? {
        val m = weightRegex.find(text) ?: return null
        val value = m.groupValues[1].replace(",", ".").toDoubleOrNull() ?: return null
        val rawUnit = m.groupValues[2].lowercase()
        val unit = when {
            rawUnit.startsWith("pound") || rawUnit.startsWith("lb") -> "lb"
            rawUnit.startsWith("ounce") || rawUnit == "oz" -> "oz"
            rawUnit.startsWith("kilo") || rawUnit == "kg" || rawUnit == "kgs" -> "kg"
            else -> "g"
        }
        if (value <= 0.0 || value > 100000.0) return null
        return Weight(value, unit)
    }

    fun fetch(url: String, asin: String): Product? {
        return try {
            val doc = Jsoup.connect(url)
                .userAgent("Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
                .header("Accept-Language", "en-US,en;q=0.9")
                .timeout(18000)
                .followRedirects(true)
                .get()

            val title = doc.selectFirst("#productTitle")?.text()?.trim()
                ?: doc.selectFirst("meta[property=og:title]")?.attr("content")
                ?: "Producto Amazon $asin"

            var item: Weight? = null
            var shipping: Weight? = null

            // Prefer product structured data where the weight is explicitly attached to Product.
            val scripts = doc.select("script[type=application/ld+json]")
            for (script in scripts) {
                val parsed = parseJsonLd(script.data())
                if (parsed.first != null) item = item ?: parsed.first
                if (parsed.second != null) shipping = shipping ?: parsed.second
            }

            // Amazon detail sections and bullets. Keep item and shipping labels separate.
            val detailText = buildList {
                doc.select("#detailBullets_feature_div li, #productDetails_detailBullets_sections1 tr, #prodDetails tr, #detailBulletsWrapper_feature_div li").forEach {
                    add(it.text())
                }
            }
            for (line in detailText) {
                val normalized = line.replace(Regex("\\s+"), " ").trim()
                val w = parseWeight(normalized) ?: continue
                when {
                    Regex("(?i)item\\s*weight|product\\s*weight").containsMatchIn(normalized) ->
                        if (item == null) item = w
                    Regex("(?i)shipping\\s*weight|package\\s*weight").containsMatchIn(normalized) ->
                        if (shipping == null) shipping = w
                }
            }

            // Sometimes Amazon puts the label/value in adjacent table cells.
            if (item == null || shipping == null) {
                doc.select("tr").forEach { row ->
                    val cells = row.select("th,td").map { it.text().trim() }
                    if (cells.size >= 2) {
                        val key = cells[0]
                        val w = parseWeight(cells.drop(1).joinToString(" "))
                        if (w != null) {
                            if (item == null && Regex("(?i)item\\s*weight|product\\s*weight").containsMatchIn(key)) item = w
                            if (shipping == null && Regex("(?i)shipping\\s*weight|package\\s*weight").containsMatchIn(key)) shipping = w
                        }
                    }
                }
            }

            Product(asin, doc.location().ifBlank { url }, title, item, shipping,
                "Página pública de Amazon.com (si el dato aparece)", System.currentTimeMillis())
        } catch (_: Exception) {
            null
        }
    }

    private fun parseJsonLd(raw: String): Pair<Weight?, Weight?> {
        return try {
            val text = raw.trim()
            val root = if (text.startsWith("[")) JSONArray(text) else null
            val objects = mutableListOf<JSONObject>()
            if (root != null) {
                for (i in 0 until root.length()) if (root.opt(i) is JSONObject) objects.add(root.getJSONObject(i))
            } else {
                val obj = JSONObject(text)
                objects.add(obj)
                val graph = obj.optJSONArray("@graph")
                if (graph != null) for (i in 0 until graph.length()) if (graph.opt(i) is JSONObject) objects.add(graph.getJSONObject(i))
            }
            var item: Weight? = null
            var ship: Weight? = null
            objects.forEach { obj ->
                val type = obj.opt("@type")?.toString() ?: ""
                if (type.contains("Product", true)) {
                    item = item ?: weightFrom(obj.opt("weight"))
                    val props = obj.optJSONArray("additionalProperty")
                    if (props != null) for (i in 0 until props.length()) {
                        val prop = props.optJSONObject(i) ?: continue
                        val name = prop.optString("name")
                        val value = prop.opt("value")?.toString() ?: ""
                        val parsed = parseWeight(value)
                        if (parsed != null && Regex("(?i)item\\s*weight|product\\s*weight").containsMatchIn(name)) item = item ?: parsed
                        if (parsed != null && Regex("(?i)shipping\\s*weight|package\\s*weight").containsMatchIn(name)) ship = ship ?: parsed
                    }
                }
            }
            item to ship
        } catch (_: Exception) { null to null }
    }

    private fun weightFrom(value: Any?): Weight? {
        if (value == null) return null
        if (value is JSONObject) {
            val amount = value.opt("value")?.toString() ?: return null
            val unit = value.optString("unitText", value.optString("unitCode", ""))
            return parseWeight("$amount $unit")
        }
        return parseWeight(value.toString())
    }
}
