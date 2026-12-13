package id.scanmotor.elm

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private val vm: MainVM by viewModels()

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refreshDevices() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 31 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            permLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
        }
        refreshDevices()
        setContent {
            MaterialTheme { App(vm, onRefresh = { refreshDevices() }) }
        }
    }

    @SuppressLint("MissingPermission")
    private fun refreshDevices() {
        val granted = Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        val adapter = (getSystemService(BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        vm.btOn = adapter?.isEnabled == true
        vm.devices.clear()
        if (granted && adapter != null && adapter.isEnabled) {
            adapter.bondedDevices.forEach { vm.devices.add(BtDev(it.name ?: "Tanpa nama", it.address, it)) }
        }
    }
}

@Composable
fun App(vm: MainVM, onRefresh: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val titles = listOf("Koneksi", "Diagnosa", "Live", "Terminal")
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text(
            "Scan Motor ELM327",
            fontSize = 20.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp)
        )
        Text(
            vm.status,
            fontSize = 13.sp,
            modifier = Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp)
        )
        TabRow(selectedTabIndex = tab) {
            titles.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
        }
        when (tab) {
            0 -> ConnectTab(vm, onRefresh)
            1 -> DiagTab(vm)
            2 -> LiveTab(vm)
            else -> TerminalTab(vm)
        }
    }
}

@Composable
fun Picker(label: String, value: String, options: List<String>, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text("$label: $value") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, o ->
                DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onPick(i) })
            }
        }
    }
}

@Composable
fun ConnectTab(vm: MainVM, onRefresh: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("1. Colok adaptor ELM327 ke konektor diagnosa motor, nyalakan kontak (ON).")
        Text("2. Pair adaptor di pengaturan Bluetooth HP (PIN umum: 1234 atau 0000).")
        Text("3. Pilih adaptor di bawah ini.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRefresh) { Text("Segarkan daftar") }
            if (vm.connected) OutlinedButton(onClick = { vm.disconnect() }) { Text("Putuskan") }
        }
        if (!vm.btOn) Text("Bluetooth mati. Nyalakan Bluetooth lalu tekan Segarkan.", color = MaterialTheme.colorScheme.error)
        Text("Perangkat Bluetooth ter-pair:", fontWeight = FontWeight.Bold)
        if (vm.devices.isEmpty()) Text("(belum ada / izin Bluetooth belum diberikan)")
        vm.devices.forEach { d ->
            Button(onClick = { vm.connectBt(d) }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) {
                Text("${d.name}  (${d.address})")
            }
        }
        Text("Atau adaptor Wi-Fi:", fontWeight = FontWeight.Bold)
        OutlinedTextField(vm.wifiHost, { vm.wifiHost = it }, label = { Text("IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(vm.wifiPort, { vm.wifiPort = it }, label = { Text("Port") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(onClick = { vm.connectWifi() }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) { Text("Hubungkan Wi-Fi") }
        Text("Catatan: ELM327 tipe BLE (Bluetooth 4.0 LE) belum didukung; gunakan tipe Bluetooth Classic atau Wi-Fi.", fontSize = 12.sp)
    }
}

@Composable
fun DiagTab(vm: MainVM) {
    val brand = Catalog.brands[vm.brandIdx]
    var confirm by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Picker("Merek", brand.name, Catalog.brands.map { it.name }) { vm.brandIdx = it; vm.modelIdx = 0 }
        Picker("Model", brand.models.getOrElse(vm.modelIdx) { brand.models[0] }, brand.models) { vm.modelIdx = it }
        Picker("Protokol", Protocols.items[vm.protoIdx].second, Protocols.items.map { it.second }) { vm.protoIdx = it }
        Card(Modifier.fillMaxWidth()) { Text(brand.note, fontSize = 12.sp, modifier = Modifier.padding(12.dp)) }
        Button(onClick = { vm.readDtc() }, enabled = vm.connected && !vm.busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (vm.busy) "Memproses..." else "Baca kode kerusakan")
        }
        OutlinedButton(onClick = { confirm = true }, enabled = vm.connected && !vm.busy, modifier = Modifier.fillMaxWidth()) {
            Text("Hapus kode / reset problem")
        }
        if (vm.dtcInfo.isNotEmpty()) Text(vm.dtcInfo, fontWeight = FontWeight.Bold)
        vm.dtcs.forEach { d ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("${d.code}  (${d.kind})", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(d.desc)
                }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Hapus kode kerusakan?") },
            text = { Text("Kode kerusakan dan data freeze-frame di ECU akan dihapus. Penyebab masalahnya tidak ikut diperbaiki dan kode bisa muncul lagi. Lanjutkan?") },
            confirmButton = { TextButton(onClick = { confirm = false; vm.clearDtc() }) { Text("Hapus") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Batal") } }
        )
    }
}

@Composable
fun LiveTab(vm: MainVM) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Switch(checked = vm.polling, onCheckedChange = { vm.togglePoll() }, enabled = vm.connected)
            Text(if (vm.polling) "Membaca data..." else "Mulai baca data live")
        }
        Text("Hanya parameter OBD2 standar yang didukung ECU yang akan muncul (selain itu tampil \"-\").", fontSize = 12.sp)
        listOf("RPM", "Kecepatan", "Suhu mesin", "Suhu udara masuk", "Throttle", "Beban mesin", "Tekanan MAP").forEach { k ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(k)
                    Text(vm.live[k] ?: "-", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            }
        }
    }
}

@Composable
fun TerminalTab(vm: MainVM) {
    var cmd by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            OutlinedTextField(
                cmd, { cmd = it }, singleLine = true, label = { Text("Perintah (mis. ATZ, 0100, 03)") },
                modifier = Modifier.weight(1f)
            )
            Button(onClick = { vm.rawSend(cmd); cmd = "" }, enabled = vm.connected && !vm.busy) { Text("Kirim") }
        }
        TextButton(onClick = { vm.log.clear() }) { Text("Bersihkan log") }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState(), reverseScrolling = true)) {
            vm.log.forEach { Text(it, fontFamily = FontFamily.Monospace, fontSize = 12.sp) }
        }
    }
}
