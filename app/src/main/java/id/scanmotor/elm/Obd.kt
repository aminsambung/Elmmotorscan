package id.scanmotor.elm

data class Dtc(val code: String, val desc: String, val kind: String)

object Obd {
    private fun isHex2(t: String) = t.length == 2 && t.all { it.isDigit() || it.uppercaseChar() in 'A'..'F' }

    /** Ubah satu baris jawaban ELM327 menjadi list byte; null jika bukan baris data. */
    private fun lineBytes(raw: String): List<Int>? {
        val line = raw.replace(Regex("^\\d:\\s*"), "").trim()
        val tokens = line.split(" ").filter { it.isNotEmpty() }
        if (tokens.isEmpty() || !tokens.all { isHex2(it) }) return null
        return tokens.map { it.toInt(16) }
    }

    fun parseDtc(resp: String, header: Int, can: Boolean, kind: String): List<Dtc> {
        val data = mutableListOf<Int>()
        for (l in resp.lines()) {
            val b = lineBytes(l) ?: continue
            if (b.isNotEmpty() && b[0] == header) data.addAll(b.drop(1)) else data.addAll(b)
        }
        val bytes = if (can && data.isNotEmpty()) data.drop(1) else data
        val out = mutableListOf<Dtc>()
        var i = 0
        while (i + 1 < bytes.size) {
            val a = bytes[i]; val b = bytes[i + 1]; i += 2
            if (a == 0 && b == 0) continue
            val sys = "PCBU"[(a shr 6) and 3]
            val d1 = (a shr 4) and 3
            val code = "%c%d%X%02X".format(sys, d1, a and 0x0F, b)
            out.add(Dtc(code, DtcDb.describe(code), kind))
        }
        return out.distinctBy { it.code + it.kind }
    }

    fun pidData(resp: String, pid: Int): List<Int>? {
        for (l in resp.lines()) {
            val b = lineBytes(l) ?: continue
            for (k in 0 until b.size - 1) if (b[k] == 0x41 && b[k + 1] == pid) return b.drop(k + 2)
        }
        return null
    }

    fun format(pid: Int, d: List<Int>): String? {
        val a = d.getOrNull(0) ?: return null
        val b = d.getOrNull(1) ?: 0
        return when (pid) {
            0x0C -> "%.0f rpm".format((a * 256 + b) / 4.0)
            0x0D -> "$a km/jam"
            0x05, 0x0F -> "${a - 40} °C"
            0x04, 0x11 -> "%.0f %%".format(a * 100 / 255.0)
            0x0B -> "$a kPa"
            else -> null
        }
    }
}

object DtcDb {
    private val db = mapOf(
        "P0105" to "Sensor tekanan manifold (MAP) - rangkaian bermasalah",
        "P0107" to "Sensor MAP - tegangan terlalu rendah",
        "P0108" to "Sensor MAP - tegangan terlalu tinggi",
        "P0110" to "Sensor suhu udara masuk (IAT) - rangkaian bermasalah",
        "P0115" to "Sensor suhu mesin (ECT) - rangkaian bermasalah",
        "P0117" to "Sensor ECT - tegangan terlalu rendah",
        "P0118" to "Sensor ECT - tegangan terlalu tinggi",
        "P0120" to "Sensor posisi throttle (TPS) - rangkaian bermasalah",
        "P0122" to "Sensor TPS - tegangan terlalu rendah",
        "P0123" to "Sensor TPS - tegangan terlalu tinggi",
        "P0130" to "Sensor oksigen (O2) - rangkaian bermasalah",
        "P0131" to "Sensor O2 - tegangan rendah",
        "P0132" to "Sensor O2 - tegangan tinggi",
        "P0171" to "Campuran udara-bahan bakar terlalu kurus",
        "P0172" to "Campuran udara-bahan bakar terlalu kaya",
        "P0201" to "Injektor - rangkaian bermasalah",
        "P0230" to "Rangkaian pompa bahan bakar bermasalah",
        "P0300" to "Misfire terdeteksi (acak)",
        "P0301" to "Misfire silinder 1",
        "P0335" to "Sensor posisi crankshaft (CKP) - rangkaian bermasalah",
        "P0336" to "Sensor CKP - sinyal di luar jangkauan",
        "P0340" to "Sensor camshaft (CMP) - rangkaian bermasalah",
        "P0351" to "Koil pengapian - rangkaian bermasalah",
        "P0420" to "Efisiensi katalis di bawah batas",
        "P0480" to "Rangkaian kipas pendingin bermasalah",
        "P0500" to "Sensor kecepatan kendaraan (VSS) bermasalah",
        "P0505" to "Sistem kontrol idle bermasalah",
        "P0560" to "Tegangan sistem (aki) bermasalah",
        "P0562" to "Tegangan sistem rendah",
        "P0563" to "Tegangan sistem tinggi",
        "P0601" to "Kesalahan memori ECU",
        "P0605" to "Kesalahan ROM ECU",
        "P1500" to "Kode khusus pabrikan (cek manual servis merek terkait)"
    )

    fun describe(code: String): String =
        db[code] ?: if (code.getOrNull(1) in listOf('1', '3')) "Kode khusus pabrikan - cek manual servis" else "Deskripsi tidak ada di database"
}
