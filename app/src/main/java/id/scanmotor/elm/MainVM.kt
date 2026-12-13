package id.scanmotor.elm

import android.bluetooth.BluetoothDevice
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException

data class BtDev(val name: String, val address: String, val device: BluetoothDevice)

class MainVM : ViewModel() {
    private var link: Link? = null
    private var elm: Elm327? = null
    private var pollJob: Job? = null

    var status by mutableStateOf("Belum terhubung")
    var connected by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var btOn by mutableStateOf(true)
    var wifiHost by mutableStateOf("192.168.0.10")
    var wifiPort by mutableStateOf("35000")

    val devices = mutableStateListOf<BtDev>()
    val log = mutableStateListOf<String>()

    var brandIdx by mutableIntStateOf(0)
    var modelIdx by mutableIntStateOf(0)
    var protoIdx by mutableIntStateOf(0)

    val dtcs = mutableStateListOf<Dtc>()
    var dtcInfo by mutableStateOf("")

    val live = mutableStateMapOf<String, String>()
    var polling by mutableStateOf(false)

    private val pids = listOf(0x0C to "RPM", 0x0D to "Kecepatan", 0x05 to "Suhu mesin",
        0x0F to "Suhu udara masuk", 0x11 to "Throttle", 0x04 to "Beban mesin", 0x0B to "Tekanan MAP")

    fun addLog(s: String) {
        log.add(s)
        while (log.size > 300) log.removeAt(0)
    }

    fun connectBt(d: BtDev) = connect("Bluetooth: ${d.name}") { BtLink(d.device) }

    fun connectWifi() {
        val port = wifiPort.toIntOrNull() ?: 35000
        connect("Wi-Fi: $wifiHost:$port") { WifiLink(wifiHost.trim(), port) }
    }

    private fun connect(label: String, make: () -> Link) {
        if (busy) return
        busy = true
        status = "Menghubungkan ke $label ..."
        viewModelScope.launch(Dispatchers.IO) {
            try {
                disconnectInternal()
                val l = make()
                l.open()
                link = l
                val e = Elm327(l) { addLog(it) }
                elm = e
                e.send("ATZ", 5000)
                e.send("ATE0"); e.send("ATL0"); e.send("ATS1"); e.send("ATH0"); e.send("ATAT1")
                e.send("ATI", 2000)
                e.send("ATRV", 2000)
                connected = true
                status = "Terhubung ke adaptor ($label). Lanjut ke tab Diagnosa."
            } catch (t: Exception) {
                connected = false
                status = "Gagal terhubung: ${t.message ?: t.javaClass.simpleName}. " +
                    "Pastikan adaptor sudah di-pair dan kunci kontak motor ON."
                disconnectInternal()
            } finally {
                busy = false
            }
        }
    }

    fun disconnect() {
        stopPoll()
        viewModelScope.launch(Dispatchers.IO) { disconnectInternal() }
        connected = false
        status = "Belum terhubung"
    }

    private fun disconnectInternal() {
        runCatching { elm?.close() }
        runCatching { link?.close() }
        elm = null; link = null
    }

    private fun op(block: suspend (Elm327) -> Unit) {
        val e = elm
        if (e == null || !connected) { status = "Belum terhubung ke adaptor"; return }
        if (busy) return
        busy = true
        viewModelScope.launch(Dispatchers.IO) {
            try { block(e) } catch (t: Exception) {
                addLog("ERROR: ${t.message}")
                if (t is IOException) { connected = false; status = "Koneksi terputus" }
            } finally { busy = false }
        }
    }

    private suspend fun applyProtocol(e: Elm327): Boolean {
        e.send("ATSP${Protocols.items[protoIdx].first}")
        val r = e.send("0100", 10000)
        e.detectBus()
        val ok = r.contains("41 00") || r.replace(" ", "").contains("4100")
        if (!ok) addLog("ECU tidak menjawab 0100 (mungkin protokol khusus pabrikan).")
        return ok
    }

    fun readDtc() {
        stopPoll()
        op { e ->
            dtcs.clear(); dtcInfo = "Membaca..."
            val ecu = applyProtocol(e)
            val r3 = e.send("03", 8000)
            val r7 = e.send("07", 8000)
            val found = Obd.parseDtc(r3, 0x43, e.isCan, "Tersimpan") + Obd.parseDtc(r7, 0x47, e.isCan, "Pending")
            dtcs.addAll(found)
            val noAnswer = listOf("NO DATA", "UNABLE", "ERROR", "BUS", "CAN ERROR").any { r3.uppercase().contains(it) } || r3.isBlank()
            dtcInfo = when {
                found.isNotEmpty() -> "${found.size} kode kerusakan ditemukan."
                noAnswer && !ecu -> "ECU tidak menjawab. Motor ini kemungkinan memakai protokol khusus pabrikan, " +
                    "atau adaptor/kabel belum cocok. Coba ganti protokol, atau lihat tab Terminal."
                else -> "Tidak ada kode kerusakan tersimpan."
            }
        }
    }

    fun clearDtc() {
        stopPoll()
        op { e ->
            val r = e.send("04", 8000)
            val ok = r.replace(" ", "").contains("44")
            if (ok) { dtcs.clear(); dtcInfo = "Perintah hapus kode diterima ECU. Baca ulang untuk memastikan." }
            else dtcInfo = "ECU tidak mengonfirmasi penghapusan (jawaban: ${r.ifBlank { "kosong" }}). " +
                "Pada banyak motor, kode hanya bisa dihapus saat mesin mati/kontak ON."
        }
    }

    fun rawSend(cmd: String) {
        if (cmd.isBlank()) return
        op { e -> e.send(cmd.trim(), 8000) }
    }

    fun togglePoll() {
        if (polling) { stopPoll(); return }
        val e = elm
        if (e == null || !connected) { status = "Belum terhubung ke adaptor"; return }
        polling = true
        pollJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                while (isActive) {
                    for ((pid, name) in pids) {
                        val r = e.send("01%02X".format(pid), 2500)
                        val d = Obd.pidData(r, pid)
                        live[name] = d?.let { Obd.format(pid, it) } ?: "-"
                    }
                    delay(200)
                }
            } catch (t: Exception) {
                if (t is IOException) { connected = false; status = "Koneksi terputus" }
            } finally { polling = false }
        }
    }

    private fun stopPoll() { pollJob?.cancel(); pollJob = null; polling = false }

    override fun onCleared() { disconnectInternal() }
}
