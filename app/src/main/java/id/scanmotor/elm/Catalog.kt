package id.scanmotor.elm

data class Brand(val name: String, val models: List<String>, val note: String)

object Protocols {
    val items = listOf(
        "0" to "Auto",
        "3" to "ISO 9141-2",
        "4" to "ISO 14230 KWP (5 baud init)",
        "5" to "ISO 14230 KWP (fast init)",
        "6" to "CAN 11bit 500k",
        "7" to "CAN 29bit 500k",
        "8" to "CAN 11bit 250k"
    )
}

object Catalog {
    private const val NOTE_PROP =
        "Motor merek ini umumnya memakai konektor diagnosa dan protokol KHUSUS pabrikan, bukan OBD2 standar. " +
        "ELM327 biasa belum tentu bisa berbicara dengan ECU-nya; biasanya perlu kabel adapter konektor khusus ke OBD2/K-line. " +
        "Coba protokol Auto lalu KWP/ISO; gunakan tab Terminal untuk uji perintah manual."

    private const val NOTE_OBD2 =
        "Model baru (Euro 4/5) sebagian mendukung OBD2 standar lewat adapter konektor. Hasil bervariasi per model."

    val brands = listOf(
        Brand("Honda", listOf(
            "Beat", "Beat Street", "Vario 125", "Vario 150", "Vario 160", "Scoopy", "Genio",
            "ADV 150", "ADV 160", "PCX 160", "Stylo 160", "Supra X 125", "Revo", "Sonic 150R",
            "CB150R", "CB150 Verza", "CB150X", "CBR150R", "CBR250RR", "CRF150L", "Forza 250"
        ), "$NOTE_PROP Honda: konektor diagnosa 2/3-pin di bawah jok/cover. Cadangan: baca kode kedip lampu MIL dengan menyambung konektor SCS."),
        Brand("Yamaha", listOf(
            "Mio", "Fino", "Fazzio", "Gear 125", "Lexi", "Freego", "Aerox 155", "NMAX", "XMAX",
            "Grand Filano", "Jupiter Z", "MX King", "Vixion", "R15", "MT-15", "XSR 155", "WR 155R", "Byson"
        ), NOTE_PROP),
        Brand("Suzuki", listOf(
            "Address", "Nex II", "Avenis", "Burgman Street", "Satria F150", "GSX-R150", "GSX-S150",
            "Smash", "Shogun", "V-Strom 250"
        ), NOTE_PROP),
        Brand("Kawasaki", listOf(
            "Ninja 250", "Ninja ZX-25R", "Ninja 650", "Z250", "Z900", "W175", "KLX 150", "KLX 230",
            "Versys 250", "Versys 650"
        ), "Motor besar Kawasaki banyak memakai konektor diagnosa khusus (KDS) dan sebagian CAN/OBD2. Hasil bervariasi."),
        Brand("TVS", listOf("Apache RTR 160", "Apache RR 310", "Ntorq 125", "Callisto"), NOTE_PROP),
        Brand("Vespa / Piaggio", listOf("Primavera", "Sprint", "LX", "GTS Super", "S"), NOTE_PROP),
        Brand("Benelli", listOf("TNT 25", "TNT 249S", "Leoncino 250", "Leoncino 500", "TRK 502"), NOTE_OBD2),
        Brand("KTM", listOf("Duke 200", "Duke 250", "Duke 390", "RC 200", "RC 390"), NOTE_OBD2),
        Brand("Triumph", listOf("Speed 400", "Scrambler 400X", "Street Triple", "Tiger"), NOTE_OBD2),
        Brand("Royal Enfield", listOf("Classic 350", "Hunter 350", "Himalayan", "Interceptor 650"), NOTE_OBD2),
        Brand("Universal OBD2", listOf("Motor OBD2 standar (SAE J1979)"), "Untuk motor/mobil yang mendukung OBD2 standar.")
    )
}
