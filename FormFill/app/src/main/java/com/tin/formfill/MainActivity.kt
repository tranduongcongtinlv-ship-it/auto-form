package com.tin.formfill

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

class MainActivity : Activity() {

    // ===== THÔNG TIN CÁ NHÂN (sửa ở đây) =====
    private val userId = "297790"
    private val userName = "LÊ MINH TUẤN"
    private val storeId = "1629"
    private val regionName = "Vùng Trung Bộ"
    // =========================================

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()

        GmsBarcodeScanning.getClient(this, options).startScan()
            .addOnSuccessListener { barcode ->
                val url = barcode.rawValue
                if (url.isNullOrBlank()) finish() else handle(url)
            }
            .addOnCanceledListener { finish() }
            .addOnFailureListener { e ->
                toast("Lỗi quét: ${e.message}")
                finish()
            }
    }

    private fun handle(scanned: String) {
        thread {
            var target = scanned
            try {
                target = buildPrefilled(scanned)
            } catch (e: Exception) {
                runOnUiThread { toast("Không điền sẵn được: ${e.message}") }
            }
            runOnUiThread {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                } catch (e: Exception) {
                    toast("Không mở được link: ${e.message}")
                }
                finish()
            }
        }
    }

    private fun buildPrefilled(scanned: String): String {
        val conn = URL(scanned).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty(
            "User-Agent",
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
        )
        conn.setRequestProperty("Accept-Language", "vi")
        val html = conn.inputStream.bufferedReader().use { it.readText() }
        val finalUrl = conn.url.toString()

        val key = "FB_PUBLIC_LOAD_DATA_ = "
        val a = html.indexOf(key)
        val b = html.indexOf(";</script>", a)
        if (a < 0 || b < 0) throw Exception("không đọc được form")
        val items = JSONArray(html.substring(a + key.length, b)).getJSONArray(1).getJSONArray(1)

        val texts = ArrayList<Long>()
        val drops = ArrayList<Long>()
        for (i in 0 until items.length()) {
            val item = items.optJSONArray(i) ?: continue
            val answers = item.optJSONArray(4) ?: continue
            val first = answers.optJSONArray(0) ?: continue
            val id = first.optLong(0, -1L)
            if (id < 0) continue
            when (item.optInt(3, -1)) {
                0 -> texts.add(id)
                3 -> drops.add(id)
            }
        }

        val match = Regex("https://docs\\.google\\.com/forms/(?:u/\\d+/)?d/(?:e/)?[A-Za-z0-9_-]+")
            .find(finalUrl) ?: throw Exception("link form lạ")
        val base = match.value + "/viewform"

        val values = listOf(userId, userName, storeId)
        val params = ArrayList<String>()
        for (j in 0 until minOf(3, texts.size)) {
            params.add("entry.${texts[j]}=${enc(values[j])}")
        }
        if (drops.isNotEmpty()) {
            params.add("entry.${drops[0]}=${enc(regionName)}")
        }
        return base + "?usp=pp_url&" + params.joinToString("&")
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }
}
