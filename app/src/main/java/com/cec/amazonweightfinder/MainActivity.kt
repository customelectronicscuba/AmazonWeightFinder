package com.cec.amazonweightfinder

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import android.graphics.Typeface
import android.content.Intent
import android.text.InputType
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var urlInput: EditText
    private lateinit var output: TextView
    private lateinit var status: TextView
    private lateinit var historyBox: LinearLayout
    private val db by lazy { ProductDb(this) }
    private val executor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        handleIntent(intent)
        refreshHistory()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun buildUi() {
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
            setBackgroundColor(0xFFF6F7F9.toInt())
        }
        scroll.addView(root)
        setContentView(scroll)

        val title = TextView(this).apply {
            text = "Amazon Weight Finder"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF172B4D.toInt())
        }
        root.addView(title)
        root.addView(label("Consulta pesos de productos de Amazon.com"))
        root.addView(space(16))

        urlInput = EditText(this).apply {
            hint = "Pega aquí el enlace de Amazon"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            textSize = 14f
            setSingleLine(false)
            minLines = 2
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        root.addView(urlInput, matchWrap())

        val lookup = Button(this).apply {
            text = "Consultar peso"
            setOnClickListener { lookupProduct() }
        }
        root.addView(lookup, matchWrap())

        val manual = Button(this).apply {
            text = "Introducir peso manualmente"
            setOnClickListener { manualEntry() }
        }
        root.addView(manual, matchWrap())

        status = label("Primera consulta: requiere Internet. Los productos guardados estarán disponibles sin conexión.")
        root.addView(status)
        root.addView(space(12))

        val resultTitle = label("RESULTADO")
        resultTitle.setTypeface(null, Typeface.BOLD)
        root.addView(resultTitle)

        output = TextView(this).apply {
            text = "Comparte un producto desde Amazon o pega su URL."
            textSize = 16f
            setTextColor(0xFF202124.toInt())
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        root.addView(output, matchWrap())

        root.addView(space(22))
        val historyTitle = label("HISTORIAL LOCAL")
        historyTitle.setTypeface(null, Typeface.BOLD)
        root.addView(historyTitle)
        historyBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(historyBox, matchWrap())
    }

    private fun handleIntent(intent: Intent?) {
        val shared = when (intent?.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        }
        if (!shared.isNullOrBlank()) {
            val extracted = AmazonParser.cleanUrl(shared)
            urlInput.setText(extracted)
            status.text = "Enlace recibido desde otra aplicación."
            // Do not trigger a network request without the user tapping Consultar.
        }
    }

    private fun lookupProduct() {
        val url = AmazonParser.cleanUrl(urlInput.text.toString())
        val asin = AmazonParser.extractAsin(url)
        if (asin == null) {
            status.text = "No reconozco un enlace válido de Amazon.com."
            return
        }

        val cached = db.get(asin)
        if (cached != null) {
            showProduct(cached, "Resultado recuperado del teléfono (sin Internet).")
            return
        }

        status.text = "Producto no guardado. Intentando consultar Amazon.com…"
        output.text = "Consultando…"
        executor.execute {
            val product = AmazonParser.fetch(url, asin)
            runOnUiThread {
                if (product != null && (product.itemWeight != null || product.shippingWeight != null)) {
                    db.save(product)
                    showProduct(product, "Peso encontrado en la página pública de Amazon y guardado localmente.")
                } else {
                    val title = product?.title ?: "No se pudo leer la ficha"
                    status.text = "Amazon no entregó un peso legible. Puede bloquear consultas automatizadas o exigir verificación. Puedes reintentar más tarde o introducir el peso manualmente."
                    output.text = "$title\nASIN: $asin\nNo se obtuvo un peso verificable.\nEste intento no se guardó como consulta válida."
                }
            }
        }
    }

    private fun manualEntry() {
        val url = AmazonParser.cleanUrl(urlInput.text.toString())
        val asin = AmazonParser.extractAsin(url)
        if (asin == null) {
            status.text = "Primero introduce un enlace válido de Amazon para asociar el peso."
            return
        }
        val item = EditText(this).apply {
            hint = "Peso del producto (ej. 2.35 lb)"
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val shipping = EditText(this).apply {
            hint = "Peso de envío (opcional, ej. 2.80 lb)"
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
            addView(item)
            addView(shipping)
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Guardar pesos manualmente")
            .setView(layout)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar") { _, _ ->
                val iw = AmazonParser.parseWeight(item.text.toString())
                val sw = AmazonParser.parseWeight(shipping.text.toString())
                if (iw == null && sw == null) {
                    status.text = "Introduce al menos un peso válido, por ejemplo 2.35 lb o 1.2 kg."
                } else {
                    val p = Product(asin, url, "Producto Amazon $asin", iw, sw, "Introducido manualmente", System.currentTimeMillis())
                    db.save(p)
                    showProduct(p, "Pesos manuales guardados en el teléfono.")
                }
            }.show()
    }

    private fun showProduct(p: Product, message: String) {
        status.text = message
        output.text = buildString {
            append(p.title).append("\n")
            append("ASIN: ").append(p.asin).append("\n\n")
            append("Peso del producto: ").append(p.itemWeight?.display() ?: "No disponible").append("\n")
            append("Peso de envío: ").append(p.shippingWeight?.display() ?: "No disponible").append("\n")
            append("\nFuente: ").append(p.source)
            if (p.itemWeight != null) {
                append("\n\nEquivalencia del producto: ")
                append(String.format("%.3f kg", p.itemWeight!!.kg))
            }
            append("\n\n").append(p.url)
        }
        refreshHistory()
    }

    private fun refreshHistory() {
        historyBox.removeAllViews()
        val products = db.all()
        if (products.isEmpty()) {
            historyBox.addView(label("Todavía no hay productos guardados."))
            return
        }
        products.forEach { p ->
            val row = TextView(this).apply {
                text = "${p.title}\n${p.asin} · Producto: ${p.itemWeight?.display() ?: "—"} · Envío: ${p.shippingWeight?.display() ?: "—"}"
                textSize = 14f
                setPadding(dp(12), dp(12), dp(12), dp(12))
                setBackgroundColor(0xFFFFFFFF.toInt())
                setOnClickListener {
                    urlInput.setText(p.url)
                    showProduct(p, "Consulta recuperada del historial local.")
                }
            }
            val params = matchWrap()
            params.bottomMargin = dp(6)
            historyBox.addView(row, params)
        }
    }

    private fun label(textValue: String) = TextView(this).apply {
        text = textValue
        textSize = 14f
        setTextColor(0xFF4B5563.toInt())
        setPadding(0, dp(8), 0, dp(8))
    }

    private fun space(h: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(h)) }
    private fun matchWrap() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
