package id.scanmotor.elm

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

/** Jalur komunikasi ke adaptor ELM327 (Bluetooth Classic atau Wi-Fi). */
interface Link {
    val input: InputStream
    val output: OutputStream
    fun open()
    fun close()
}

@SuppressLint("MissingPermission")
class BtLink(private val dev: BluetoothDevice) : Link {
    private val spp: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private var sock: BluetoothSocket? = null
    override val input: InputStream get() = sock!!.inputStream
    override val output: OutputStream get() = sock!!.outputStream

    override fun open() {
        try {
            sock = dev.createRfcommSocketToServiceRecord(spp).also { it.connect() }
        } catch (e: IOException) {
            // Banyak ELM327 clone hanya mau konek lewat socket insecure
            runCatching { sock?.close() }
            sock = dev.createInsecureRfcommSocketToServiceRecord(spp).also { it.connect() }
        }
    }

    override fun close() { runCatching { sock?.close() } }
}

class WifiLink(private val host: String, private val port: Int) : Link {
    private val s = Socket()
    override val input: InputStream get() = s.getInputStream()
    override val output: OutputStream get() = s.getOutputStream()
    override fun open() { s.connect(InetSocketAddress(host, port), 5000) }
    override fun close() { runCatching { s.close() } }
}

class Elm327(private val link: Link, private val log: (String) -> Unit) {
    private val mutex = Mutex()
    @Volatile var isCan = false

    /** Kirim satu perintah dan tunggu prompt '>' dari ELM327. */
    suspend fun send(cmd: String, timeoutMs: Long = 4000): String = mutex.withLock {
        withContext(Dispatchers.IO) {
            val inp = link.input
            while (inp.available() > 0) inp.read()
            link.output.write((cmd + "\r").toByteArray())
            link.output.flush()
            val sb = StringBuilder()
            val start = System.currentTimeMillis()
            var gotPrompt = false
            while (System.currentTimeMillis() - start < timeoutMs) {
                if (inp.available() > 0) {
                    val c = inp.read()
                    if (c < 0) throw IOException("Koneksi terputus")
                    if (c == '>'.code) { gotPrompt = true; break }
                    sb.append(c.toChar())
                } else delay(10)
            }
            val text = sb.toString().replace('\r', '\n').lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals(cmd, ignoreCase = true) }
                .joinToString("\n")
            log("> $cmd")
            if (text.isNotEmpty()) log(text) else if (!gotPrompt) log("(timeout, tidak ada jawaban)")
            text
        }
    }

    suspend fun detectBus() {
        val r = send("ATDPN", 2000).lines().lastOrNull()?.trim().orEmpty()
        val ch = r.lastOrNull() ?: return
        isCan = ch in '6'..'9' || ch in 'A'..'C'
    }

    fun close() = link.close()
}
