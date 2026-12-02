package com.zemachat

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

class ZemaFlashShareActivity : Activity() {
    companion object {
        private const val REQ_PICK_FILE = 9201
    }

    private val pool = Executors.newCachedThreadPool()
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var selectedUri: Uri? = null
    @Volatile private var selectedName: String = ""
    @Volatile private var selectedSize: Long = 0L
    @Volatile private var serverPort: Int = 8988

    private lateinit var statusTv: TextView
    private lateinit var urlTv: TextView
    private lateinit var qrIv: ImageView
    private lateinit var recvStatusTv: TextView
    private lateinit var addrEt: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0D0D0D")) }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(28))
        }

        body.addView(TextView(this).apply {
            text = "⚡ Zema FlashShare"
            setTextColor(Color.parseColor("#D4AF37"))
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
        })
        body.addView(TextView(this).apply {
            text = "Offline Nearby File Sharing (Wi-Fi / Hotspot • No Internet Needed)"
            setTextColor(Color.parseColor("#BBBBBB"))
            textSize = 13f
            setPadding(0, dp(4), 0, dp(16))
        })

        // SEND CARD
        val sendCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#1A1A1A"))
            setPadding(dp(14), dp(14), dp(14), dp(14))
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(16)
            layoutParams = lp
        }
        sendCard.addView(TextView(this).apply {
            text = "1. Send File (ፋይል ላክ)"
            setTextColor(Color.parseColor("#D4AF37"))
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(6))
        })
        sendCard.addView(TextView(this).apply {
            text = "Turn on Mobile Hotspot (or connect both phones to the same Wi-Fi), then pick any photo, video, or file."
            setTextColor(Color.parseColor("#CCCCCC"))
            textSize = 12f
            setPadding(0, 0, 0, dp(10))
        })
        sendCard.addView(Button(this).apply {
            text = "Pick File & Start Sharing"
            setBackgroundColor(Color.parseColor("#D4AF37"))
            setTextColor(Color.BLACK)
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                startActivityForResult(intent, REQ_PICK_FILE)
            }
        })
        statusTv = TextView(this).apply {
            text = "No file selected yet."
            setTextColor(Color.parseColor("#AAAAAA"))
            textSize = 13f
            setPadding(0, dp(10), 0, dp(4))
        }
        sendCard.addView(statusTv)

        urlTv = TextView(this).apply {
            text = ""
            setTextColor(Color.parseColor("#D4AF37"))
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextIsSelectable(true)
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(8))
            visibility = View.GONE
        }
        sendCard.addView(urlTv)

        qrIv = ImageView(this).apply {
            val lp = LinearLayout.LayoutParams(dp(200), dp(200))
            lp.gravity = Gravity.CENTER_HORIZONTAL
            lp.bottomMargin = dp(6)
            layoutParams = lp
            visibility = View.GONE
        }
        sendCard.addView(qrIv)
        body.addView(sendCard)

        // RECEIVE CARD
        val recvCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#1A1A1A"))
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        recvCard.addView(TextView(this).apply {
            text = "2. Receive File (ፋይል ተቀበል)"
            setTextColor(Color.parseColor("#D4AF37"))
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(6))
        })
        recvCard.addView(TextView(this).apply {
            text = "Connect to the sender's Hotspot/Wi-Fi, then enter the address shown on the sender's screen (or scan the QR with any camera/browser)."
            setTextColor(Color.parseColor("#CCCCCC"))
            textSize = 12f
            setPadding(0, 0, 0, dp(10))
        })
        addrEt = EditText(this).apply {
            hint = "e.g. 192.168.43.1:8988"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#777777"))
            setBackgroundColor(Color.parseColor("#2A2A2A"))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(10)
            layoutParams = lp
        }
        recvCard.addView(addrEt)
        recvCard.addView(Button(this).apply {
            text = "Receive & Save to Downloads"
            setBackgroundColor(Color.parseColor("#2A2412"))
            setTextColor(Color.parseColor("#D4AF37"))
            setOnClickListener { startReceive() }
        })
        recvStatusTv = TextView(this).apply {
            text = ""
            setTextColor(Color.parseColor("#BBBBBB"))
            textSize = 13f
            setPadding(0, dp(8), 0, 0)
        }
        recvCard.addView(recvStatusTv)
        body.addView(recvCard)

        root.addView(body)
        setContentView(root)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_FILE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            selectedUri = uri
            val info = queryFileMeta(uri)
            selectedName = info.first
            selectedSize = info.second
            startLocalServer()
        }
    }

    private fun queryFileMeta(uri: Uri): Pair<String, Long> {
        var name = "zema_file_${System.currentTimeMillis()}"
        var size = -1L
        try {
            contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nIdx >= 0 && !c.isNull(nIdx)) name = c.getString(nIdx)
                    if (sIdx >= 0 && !c.isNull(sIdx)) size = c.getLong(sIdx)
                }
            }
        } catch (_: Throwable) {
        }
        return name to size
    }

    private fun getLocalIp(): String {
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return "192.168.43.1"
            var fallback: String? = null
            while (ifaces.hasMoreElements()) {
                val nif = ifaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (ip.startsWith("192.168.") || ip.startsWith("10.")) return ip
                        fallback = ip
                    }
                }
            }
            if (fallback != null) return fallback
        } catch (_: Throwable) {
        }
        return "192.168.43.1"
    }

    private fun startLocalServer() {
        stopServer()
        pool.execute {
            var ss: ServerSocket? = null
            for (p in 8988..8998) {
                try {
                    ss = ServerSocket(p)
                    serverPort = p
                    break
                } catch (_: Throwable) {
                }
            }
            if (ss == null) {
                runOnUiThread { statusTv.text = "Could not start local server." }
                return@execute
            }
            serverSocket = ss
            val url = "http://${getLocalIp()}:$serverPort"
            val qrBmp = makeQrBitmap(url, 480)
            val sizeMb = if (selectedSize > 0) String.format("%.2f MB", selectedSize / 1048576.0) else "Ready"
            runOnUiThread {
                statusTv.text = "Sharing: $selectedName ($sizeMb)\nOpen this link or scan QR on the receiving phone:"
                urlTv.text = url
                urlTv.visibility = View.VISIBLE
                if (qrBmp != null) {
                    qrIv.setImageBitmap(qrBmp)
                    qrIv.visibility = View.VISIBLE
                }
            }
            while (!ss.isClosed) {
                try {
                    val client = ss.accept()
                    pool.execute { handleClient(client) }
                } catch (_: Throwable) {
                    break
                }
            }
        }
    }

    private fun handleClient(sock: Socket) {
        try {
            sock.use { s ->
                val br = BufferedReader(InputStreamReader(s.getInputStream()))
                val reqLine = br.readLine() ?: return
                while (true) {
                    val h = br.readLine() ?: break
                    if (h.isEmpty()) break
                }
                val path = reqLine.split(" ").getOrNull(1) ?: "/"
                val out = s.getOutputStream()
                when {
                    path.startsWith("/meta") -> {
                        val json = JSONObject().apply {
                            put("name", selectedName)
                            put("size", selectedSize)
                        }.toString().toByteArray(Charsets.UTF_8)
                        writeHeaders(out, "200 OK", "application/json", json.size.toLong(), null)
                        out.write(json)
                        out.flush()
                    }
                    path.startsWith("/download") -> {
                        val uri = selectedUri ?: return
                        val safeName = selectedName.replace("\"", "_")
                        writeHeaders(out, "200 OK", "application/octet-stream", selectedSize, safeName)
                        contentResolver.openInputStream(uri)?.use { inp ->
                            val buf = ByteArray(65536)
                            while (true) {
                                val r = inp.read(buf)
                                if (r <= 0) break
                                out.write(buf, 0, r)
                            }
                        }
                        out.flush()
                    }
                    else -> {
                        val safeHtmlName = selectedName.replace("<", "&lt;").replace(">", "&gt;")
                        val sizeStr = if (selectedSize > 0) String.format("%.2f MB", selectedSize / 1048576.0) else ""
                        val html = """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Zema FlashShare</title><style>body{background:#0d0d0d;color:#fff;font-family:sans-serif;text-align:center;padding:40px 20px}.card{background:#1a1a1a;border:1px solid #d4af37;border-radius:16px;padding:24px;max-width:420px;margin:auto}h2{color:#d4af37}a.btn{display:inline-block;background:#d4af37;color:#000;font-weight:bold;padding:14px 28px;border-radius:12px;text-decoration:none;margin-top:16px}</style></head><body><div class="card"><h2>⚡ Zema FlashShare</h2><p>$safeHtmlName</p><p style="color:#aaa">$sizeStr</p><a class="btn" href="/download">Download File</a></div></body></html>""".toByteArray(Charsets.UTF_8)
                        writeHeaders(out, "200 OK", "text/html; charset=utf-8", html.size.toLong(), null)
                        out.write(html)
                        out.flush()
                    }
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun writeHeaders(out: OutputStream, status: String, mime: String, len: Long, attachName: String?) {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(status).append("\r\n")
        sb.append("Content-Type: ").append(mime).append("\r\n")
        if (len >= 0) sb.append("Content-Length: ").append(len).append("\r\n")
        if (attachName != null) {
            val enc = URLEncoder.encode(attachName, "UTF-8").replace("+", "%20")
            sb.append("Content-Disposition: attachment; filename=\"").append(attachName).append("\"; filename*=UTF-8''").append(enc).append("\r\n")
        }
        sb.append("Connection: close\r\n\r\n")
        out.write(sb.toString().toByteArray(Charsets.UTF_8))
    }

    private fun startReceive() {
        var raw = addrEt.text.toString().trim()
        if (raw.isEmpty()) {
            Toast.makeText(this, "Enter sender address first", Toast.LENGTH_SHORT).show()
            return
        }
        if (!raw.startsWith("http://") && !raw.startsWith("https://")) raw = "http://$raw"
        val base = raw.trimEnd('/')
        recvStatusTv.text = "Connecting to $base ..."
        pool.execute {
            try {
                val metaConn = (URL("$base/meta").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                val metaText = metaConn.inputStream.bufferedReader().use { it.readText() }
                metaConn.disconnect()
                val obj = JSONObject(metaText)
                val fname = obj.optString("name", "zema_received_${System.currentTimeMillis()}")
                val total = obj.optLong("size", -1L)

                val dlConn = (URL("$base/download").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 30000
                }
                val outStream: OutputStream = if (Build.VERSION.SDK_INT >= 29) {
                    val cv = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fname)
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ZemaFlashShare")
                    }
                    val itemUri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                        ?: throw IllegalStateException("Cannot create download file")
                    contentResolver.openOutputStream(itemUri)
                        ?: throw IllegalStateException("Cannot open output stream")
                } else {
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "ZemaFlashShare").apply { mkdirs() }
                    FileOutputStream(File(dir, fname))
                }

                var received = 0L
                var lastUi = 0L
                outStream.use { os ->
                    dlConn.inputStream.use { inp ->
                        val buf = ByteArray(65536)
                        while (true) {
                            val r = inp.read(buf)
                            if (r <= 0) break
                            os.write(buf, 0, r)
                            received += r
                            val now = System.currentTimeMillis()
                            if (now - lastUi > 300) {
                                lastUi = now
                                val pct = if (total > 0) "${(received * 100 / total)}%" else "${received / 1024} KB"
                                runOnUiThread { recvStatusTv.text = "Receiving $fname ($pct)..." }
                            }
                        }
                    }
                }
                dlConn.disconnect()
                runOnUiThread {
                    recvStatusTv.text = "Saved to Downloads/ZemaFlashShare/$fname"
                    Toast.makeText(this, "Received: $fname", Toast.LENGTH_LONG).show()
                }
            } catch (e: Throwable) {
                runOnUiThread { recvStatusTv.text = "Failed: ${e.message ?: "Check Hotspot/Wi-Fi and IP"}" }
            }
        }
    }

    private fun makeQrBitmap(text: String, size: Int): Bitmap? {
        return try {
            val writerCls = Class.forName("com.google.zxing.qrcode.QRCodeWriter")
            val formatCls = Class.forName("com.google.zxing.BarcodeFormat")
            val qrFormat = formatCls.getField("QR_CODE").get(null)
            val writer = writerCls.getDeclaredConstructor().newInstance()
            val encode = writerCls.getMethod("encode", String::class.java, formatCls, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
            val matrix = encode.invoke(writer, text, qrFormat, size, size)
            val getM = matrix.javaClass.getMethod("get", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
            val pixels = IntArray(size * size)
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val on = getM.invoke(matrix, x, y) as Boolean
                    pixels[y * size + x] = if (on) Color.BLACK else Color.WHITE
                }
            }
            bmp.setPixels(pixels, 0, size, 0, 0, size, size)
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    private fun stopServer() {
        try { serverSocket?.close() } catch (_: Throwable) {}
        serverSocket = null
    }

    override fun onDestroy() {
        stopServer()
        pool.shutdownNow()
        super.onDestroy()
    }
}
