@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import android.webkit.WebView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.psj.community.data.model.PSJMemberProfile
import com.psj.community.data.model.PSJEmergencyReport
import com.psj.community.data.model.UserAccount
import com.psj.community.data.repository.MemberRepository
import com.psj.community.data.repository.PSJEmergencyRepository
import kotlinx.coroutines.launch
import java.util.Locale

private val UrcBlue = Color(0xFFF01868)
private val UrcPale = Color(0xFFFFF5F8)
private val UrcDark = Color(0xFF171317)
private val UrcMuted = Color(0xFF665D64)
private val UrcRed = Color(0xFFB3261E)
private val UrcTypes = listOf("Kecelakaan / insiden di jalan", "Kendaraan mogok", "Ban bocor", "Kerusakan kendaraan", "Kesehatan / pertolongan", "Gangguan keamanan", "Kehilangan barang", "Tersesat / petunjuk lokasi", "Bantuan anggota PSJ", "Lainnya")
private val UrcUrgencies = listOf("Darurat — perlu pertolongan segera", "Mendesak — perlu bantuan secepatnya", "Bantuan biasa — tidak mendesak")
private val UrcStatuses = listOf("Menunggu Respons", "Sedang Ditangani", "Bantuan Selesai", "Dibatalkan")

@Composable
fun URCEmergencyScreen(account: UserAccount, canManage: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { PSJEmergencyRepository() }
    val memberRepository = remember { MemberRepository() }
    var selectedType by remember { mutableStateOf(UrcTypes.first()) }
    var locationText by remember { mutableStateOf("") }
    var locationNote by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var peopleCount by remember { mutableStateOf("1") }
    var selectedUrgency by remember { mutableStateOf(UrcUrgencies[1]) }
    var showUrgencyMenu by remember { mutableStateOf(false) }
    var emergencyContact by remember { mutableStateOf("") }
    var urcContacts by remember { mutableStateOf<List<PSJMemberProfile>>(emptyList()) }
    var contactsLoading by remember { mutableStateOf(true) }
    var reports by remember { mutableStateOf<List<PSJEmergencyReport>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var pageError by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var showConfirm by remember { mutableStateOf(false) }
    var showTypeMenu by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }

    fun loadReports() {
        scope.launch {
            loading = true
            pageError = ""
            repository.getReports(account.memberId, canManage).fold(
                onSuccess = { reports = it },
                onFailure = { pageError = it.localizedMessage ?: "Gagal memuat laporan URC." }
            )
            loading = false
        }
    }

    LaunchedEffect(reloadKey, account.memberId, canManage) {
        loadReports()
        // Direktori URC membaca anggota aktif; profil lain tidak wajib lengkap.
        contactsLoading = true
        memberRepository.getActiveMembers().fold(
            onSuccess = { members ->
                urcContacts = members
                    .filter { member ->
                        member.name.isNotBlank() &&
                            member.position.isNotBlank() &&
                            isUrcDirectoryPosition(member.position) &&
                            !member.status.equals("nonaktif", true) &&
                            !member.status.equals("inactive", true)
                    }
                    .sortedWith(
                        compareBy<PSJMemberProfile> { urcPositionOrder(it.position) }
                            .thenBy { it.name.lowercase(Locale.ROOT) }
                    )
            },
            onFailure = { urcContacts = emptyList() }
        )
        contactsLoading = false
    }

    fun applyLastKnownLocation() {
        val manager = context.getSystemService(LocationManager::class.java)
        val found = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).firstNotNullOfOrNull { provider ->
            try {
                if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null
            } catch (_: SecurityException) { null }
        }
        if (found != null) {
            locationText = String.format(Locale.US, "%.6f, %.6f", found.latitude, found.longitude)
            message = "Lokasi berhasil diambil. Periksa sebelum mengirim."
        } else {
            message = "Lokasi belum tersedia. Aktifkan GPS dan coba lagi, atau isi lokasi manual."
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true || result[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
            applyLastKnownLocation()
        } else {
            message = "Izin lokasi tidak diberikan. Lokasi dapat diisi secara manual."
        }
    }

    fun requestLocation() {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) applyLastKnownLocation()
        else locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    Column(Modifier.fillMaxSize().background(UrcPale)) {
        Row(Modifier.fillMaxWidth().background(UrcBlue).padding(horizontal = 14.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = Color.White, fontSize = 30.sp, modifier = Modifier.clickable { onBack() }.padding(end = 12.dp))
            Column(Modifier.weight(1f)) {
                Text("URC DARURAT", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                Text("UNIT REAKSI CEPAT • PSJ COMMUNITY", color = Color.White.copy(alpha = .88f), fontSize = 12.sp)
            }
            Text("🚨", fontSize = 26.sp)
        }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Surface(color = Color(0xFFFFF3F1), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Text("URC DARURAT PSJ", color = UrcRed, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                        Text("\"Satu Keluarga, Satu Solidaritas\"", color = UrcDark, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Spacer(Modifier.height(5.dp))
                        Text("URC (Unit Reaksi Cepat) PSJ hadir membantu anggota yang mengalami kendala saat bekerja maupun dalam perjalanan.", color = UrcDark, fontSize = 14.sp, lineHeight = 21.sp)
                        Spacer(Modifier.height(10.dp))
                        Text("DAFTAR KONTAK PENGURUS & PETUGAS URC", color = UrcBlue, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Kontak ditampilkan berdasarkan jabatan anggota aktif. Profil tidak harus lengkap.", color = UrcMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        when {
                            contactsLoading -> {
                                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = UrcBlue, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                            }
                            urcContacts.isEmpty() -> {
                                Text("Belum ada anggota aktif dengan jabatan pengurus atau URC yang terdata.", color = UrcMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                            }
                            else -> {
                                urcContacts.forEach { contact ->
                                    val digits = contact.whatsapp.filter { it.isDigit() }
                                    val normalizedPhone = when {
                                        digits.startsWith("0") -> "62" + digits.drop(1)
                                        digits.startsWith("62") -> digits
                                        digits.startsWith("8") -> "62$digits"
                                        else -> digits
                                    }
                                    val validWhatsapp = normalizedPhone.length in 10..15
                                    Surface(
                                        color = Color.White,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                        shadowElevation = 1.dp
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(11.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(contact.name.ifBlank { contact.id }, color = UrcDark, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                                Text(contact.position, color = UrcBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                if (!validWhatsapp) {
                                                    Text("Nomor WhatsApp belum tersedia", color = UrcMuted, fontSize = 11.sp)
                                                }
                                            }
                                            if (validWhatsapp) {
                                                Button(
                                                    onClick = {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$normalizedPhone")))
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF168C4A)),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                                                ) {
                                                    Text("WHATSAPP", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                    Surface(color = Color.White, shape = RoundedCornerShape(16.dp), shadowElevation = 2.dp) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Text("FORMULIR PERMINTAAN BANTUAN DARURAT", color = UrcDark, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                            Spacer(Modifier.height(10.dp))
                            Box {
                                OutlinedButton(onClick = { showTypeMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text(selectedType, modifier = Modifier.weight(1f), textAlign = TextAlign.Start, color = UrcDark)
                                    Text("⌄", color = UrcBlue)
                                }
                                DropdownMenu(expanded = showTypeMenu, onDismissRequest = { showTypeMenu = false }) {
                                    UrcTypes.forEach { type -> DropdownMenuItem(text = { Text(type) }, onClick = { selectedType = type; showTypeMenu = false }) }
                                }
                            }
                            OutlinedTextField(value = locationText, onValueChange = { locationText = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Lokasi kejadian (wajib)") }, placeholder = { Text("Contoh: Jl. Raya Bogor, Bekasi atau koordinat GPS") }, maxLines = 3)
                            OutlinedButton(onClick = { requestLocation() }, modifier = Modifier.fillMaxWidth()) { Text("⌖  GUNAKAN LOKASI GPS", color = UrcBlue, fontWeight = FontWeight.Bold) }
                            OutlinedTextField(value = locationNote, onValueChange = { locationNote = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Patokan / alamat tambahan (opsional)") }, placeholder = { Text("Dekat SPBU, nama gedung, arah jalan, dll.") }, maxLines = 2)
                            Box {
                                OutlinedButton(onClick = { showUrgencyMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Tingkat urgensi: $selectedUrgency", modifier = Modifier.weight(1f), textAlign = TextAlign.Start, color = UrcDark)
                                    Text("⌄", color = UrcBlue)
                                }
                                DropdownMenu(expanded = showUrgencyMenu, onDismissRequest = { showUrgencyMenu = false }) {
                                    UrcUrgencies.forEach { urgency -> DropdownMenuItem(text = { Text(urgency) }, onClick = { selectedUrgency = urgency; showUrgencyMenu = false }) }
                                }
                            }
                            OutlinedTextField(value = peopleCount, onValueChange = { value -> peopleCount = value.filter(Char::isDigit).take(3) }, modifier = Modifier.fillMaxWidth(), label = { Text("Jumlah orang yang membutuhkan bantuan") }, placeholder = { Text("1") }, singleLine = true)
                            OutlinedTextField(value = description, onValueChange = { description = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Keterangan kejadian & bantuan yang dibutuhkan") }, placeholder = { Text("Jelaskan kondisi secara singkat") }, maxLines = 4)
                            OutlinedTextField(value = emergencyContact, onValueChange = { emergencyContact = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Kontak alternatif (opsional)") }, singleLine = true)
                            if (message.isNotBlank()) Text(message, color = UrcBlue, fontSize = 13.sp, modifier = Modifier.padding(top = 7.dp))
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = { showConfirm = true }, enabled = !sending && account.memberId.isNotBlank() && locationText.isNotBlank(), modifier = Modifier.fillMaxWidth().height(48.dp), colors = ButtonDefaults.buttonColors(containerColor = UrcRed), shape = RoundedCornerShape(12.dp)) {
                                if (sending) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                else Text("KIRIM PERMINTAAN BANTUAN", fontWeight = FontWeight.ExtraBold)
                            }
                            Text("Untuk keadaan yang mengancam nyawa, hubungi layanan darurat resmi.", color = UrcMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            if (canManage) {
                item {
                    Surface(color = Color(0xFFE8F5E9), shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.fillMaxWidth().padding(13.dp)) {
                            Text("PANEL PETUGAS URC", color = Color(0xFF176B3A), fontWeight = FontWeight.ExtraBold)
                            Text("Laporan anggota dan pembaruan status penanganan.", color = UrcDark, fontSize = 13.sp)
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (canManage) "DAFTAR LAPORAN MASUK" else "RIWAYAT PERMINTAAN SAYA", color = UrcDark, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { reloadKey++ }) { Text("MUAT ULANG", color = UrcBlue, fontSize = 12.sp) }
                }
            }
            if (loading) {
                item { Box(Modifier.fillMaxWidth().padding(25.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = UrcBlue) } }
            } else if (pageError.isNotBlank()) {
                item { Text(pageError, color = UrcRed, fontSize = 14.sp) }
            } else if (reports.isEmpty()) {
                item { Surface(color = Color.White, shape = RoundedCornerShape(14.dp)) { Text(if (canManage) "Belum ada permintaan bantuan masuk." else "Anda belum memiliki riwayat permintaan bantuan.", color = UrcMuted, modifier = Modifier.fillMaxWidth().padding(18.dp), textAlign = TextAlign.Center, fontSize = 14.sp) } }
            } else {
                items(reports, key = { it.id }) { report ->
                    UrcReportCard(report, canManage,
                        onOpenMap = {
                            val coords = parseUrcCoordinates(report.location)
                            val url = if (coords != null) "https://www.google.com/maps/search/?api=1&query=${coords.first},${coords.second}" else "https://www.google.com/maps/search/?api=1&query=${Uri.encode(report.location)}"
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        },
                        onChangeStatus = { status ->
                            scope.launch {
                                repository.updateReportStatus(report.id, status, FirebaseAuth.getInstance().currentUser?.uid.orEmpty(), account.displayName, "").fold(
                                    onSuccess = { reloadKey++ },
                                    onFailure = { message = it.localizedMessage ?: "Gagal memperbarui status." }
                                )
                            }
                        }
                    )
                }
            }
        }
    }

    if (showConfirm) {
        AlertDialog(onDismissRequest = { if (!sending) showConfirm = false },
            title = { Text("Konfirmasi bantuan darurat") },
            text = { Text("Jenis: $selectedType\nLokasi: $locationText\nUrgensi: $selectedUrgency\nJumlah orang: ${peopleCount.ifBlank { "1" }}\n\nPastikan informasi sudah benar sebelum dikirim ke petugas URC.") },
            confirmButton = {
                TextButton(enabled = !sending, onClick = {
                    showConfirm = false
                    scope.launch {
                        sending = true
                        val memberPhone = memberRepository.getActiveMember(account.memberId).getOrNull()?.whatsapp.orEmpty()
                        val parsedCoords = parseUrcCoordinates(locationText)
                        val reportLat = parsedCoords?.first ?: 0.0
                        val reportLng = parsedCoords?.second ?: 0.0
                        val report = PSJEmergencyReport(memberId = account.memberId, memberName = account.displayName, whatsapp = memberPhone, emergencyType = selectedType, location = locationText.trim(), latitude = reportLat, longitude = reportLng, locationNote = locationNote.trim(), urgency = selectedUrgency, peopleCount = peopleCount.toIntOrNull()?.coerceAtLeast(1) ?: 1, description = description.trim(), emergencyContact = emergencyContact.trim())
                        repository.submitReport(report).fold(
                            onSuccess = { reportId ->
                                message = "Laporan berhasil disimpan. Bagikan ke grup WhatsApp URC PSJ untuk mempercepat respons."
                                val shareText = """🚨 LAPORAN URC DARURAT PSJ
ID: ${reportId.takeLast(8).uppercase(Locale.ROOT)}
Pelapor: ${account.displayName} (${account.memberId})
Jenis bantuan: $selectedType
Lokasi: ${locationText.trim()}
${if (reportLat != 0.0 && reportLng != 0.0) "Buka peta: https://www.google.com/maps/search/?api=1&query=${reportLat},${reportLng}" else "Cari lokasi: https://www.google.com/maps/search/?api=1&query=${Uri.encode(locationText.trim())}"}
Patokan: ${locationNote.ifBlank { "-" }}
Urgensi: $selectedUrgency
Jumlah orang: ${peopleCount.ifBlank { "1" }}
Keterangan: ${description.ifBlank { "-" }}
Kontak alternatif: ${emergencyContact.ifBlank { "-" }}
Status: MENUNGGU RESPONS

Mohon bantuan anggota URC terdekat.\nPSJ COMMUNITY"""
                                try {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, shareText) }
                                    context.startActivity(Intent.createChooser(shareIntent, "Bagikan laporan ke grup WhatsApp URC PSJ"))
                                } catch (_: Exception) {
                                    message = "Laporan tersimpan. WhatsApp tidak dapat dibuka; bagikan dari riwayat laporan."
                                }
                                locationText = ""; locationNote = ""; description = ""; emergencyContact = ""; peopleCount = "1"; selectedUrgency = UrcUrgencies[1]
                                reloadKey++
                            },
                            onFailure = { message = it.localizedMessage ?: "Gagal mengirim permintaan." }
                        )
                        sending = false
                    }
                }) { Text("YA, KIRIM", color = UrcRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showConfirm = false }, enabled = !sending) { Text("PERIKSA LAGI") } }
        )
    }
}

@Composable
private fun UrcReportCard(report: PSJEmergencyReport, canManage: Boolean, onOpenMap: () -> Unit, onChangeStatus: (String) -> Unit) {
    var statusMenu by remember(report.id) { mutableStateOf(false) }
    Surface(color = Color.White, shape = RoundedCornerShape(15.dp), shadowElevation = 2.dp) {
        Column(Modifier.fillMaxWidth().padding(13.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(report.emergencyType.uppercase(), color = UrcRed, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Text(report.memberName + " • " + report.memberId, color = UrcDark, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(report.location, color = UrcMuted, fontSize = 13.sp)
            reportCoordinates(report)?.let { point -> UrcMapPreview(point.first, point.second) }
            if (report.locationNote.isNotBlank()) Text("Patokan: " + report.locationNote, color = UrcMuted, fontSize = 12.sp)
            Text("Urgensi: " + report.urgency, color = UrcRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("Jumlah orang: " + report.peopleCount, color = UrcMuted, fontSize = 12.sp)
                }
                Surface(color = when (report.status) {
                    "Bantuan Selesai" -> Color(0xFFE8F5E9)
                    "Sedang Ditangani" -> Color(0xFFFFF3E0)
                    "Dibatalkan" -> Color(0xFFFFEBEE)
                    else -> UrcPale
                }, shape = RoundedCornerShape(20.dp)) {
                    Text(report.status, color = UrcDark, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                }
            }
            if (report.description.isNotBlank()) Text(report.description, color = UrcDark, fontSize = 14.sp, modifier = Modifier.padding(top = 7.dp))
            if (report.emergencyContact.isNotBlank()) Text("Kontak alternatif: " + report.emergencyContact, color = UrcMuted, fontSize = 12.sp)
            if (report.responseNote.isNotBlank()) Text("Catatan petugas: " + report.responseNote, color = UrcBlue, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(onClick = onOpenMap, contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp)) { Text("LIHAT PETA", fontSize = 12.sp) }
                if (canManage) {
                    Box {
                        OutlinedButton(onClick = { statusMenu = true }, contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp)) { Text("UBAH STATUS ▾", fontSize = 12.sp) }
                        DropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                            UrcStatuses.forEach { status -> DropdownMenuItem(text = { Text(status, fontSize = 14.sp) }, onClick = { statusMenu = false; onChangeStatus(status) }) }
                        }
                    }
                }
            }
            if (canManage && report.handlerName.isNotBlank()) Text("Ditangani: " + report.handlerName, color = UrcMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
        }
    }
}


private fun parseUrcCoordinates(value: String): Pair<Double, Double>? {
    val match = Regex("(-?\\d{1,2}\\.\\d+)\\s*[,; ]\\s*(-?\\d{1,3}\\.\\d+)").find(value) ?: return null
    val lat = match.groupValues[1].toDoubleOrNull() ?: return null
    val lon = match.groupValues[2].toDoubleOrNull() ?: return null
    return if (lat in -90.0..90.0 && lon in -180.0..180.0) lat to lon else null
}

private fun reportCoordinates(report: PSJEmergencyReport): Pair<Double, Double>? {
    if (report.latitude in -90.0..90.0 && report.longitude in -180.0..180.0 && (report.latitude != 0.0 || report.longitude != 0.0)) return report.latitude to report.longitude
    return parseUrcCoordinates(report.location)
}

@Composable
private fun UrcMapPreview(latitude: Double, longitude: Double) {
    val mapUrl = remember(latitude, longitude) {
        val west = longitude - 0.005
        val east = longitude + 0.005
        val south = latitude - 0.005
        val north = latitude + 0.005
        "https://www.openstreetmap.org/export/embed.html?bbox=$west,$south,$east,$north&layer=mapnik&marker=$latitude,$longitude"
    }
    AndroidView(
        modifier = Modifier.fillMaxWidth().height(185.dp),
        factory = { ctx -> WebView(ctx).apply { settings.javaScriptEnabled = false; loadUrl(mapUrl) } },
        update = { view -> if (view.url != mapUrl) view.loadUrl(mapUrl) }
    )
}

private fun isUrcDirectoryPosition(position: String): Boolean {
    val normalized = position.trim().lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
    return normalized in setOf(
        "pembina",
        "ketua umum",
        "wakil ketua umum",
        "bendahara",
        "ketua urc",
        "wakil urc"
    ) || normalized.contains("urc") || normalized.contains("unit reaksi cepat")
}

private fun urcPositionOrder(position: String): Int {
    val normalized = position.trim().lowercase(Locale.ROOT)
    return when {
        normalized == "pembina" -> 0
        normalized == "ketua umum" -> 1
        normalized == "wakil ketua umum" -> 2
        normalized == "bendahara" -> 3
        normalized == "ketua urc" -> 4
        normalized == "wakil urc" -> 5
        normalized.contains("urc") || normalized.contains("unit reaksi cepat") -> 6
        else -> 7
    }
}
