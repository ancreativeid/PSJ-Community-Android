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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ValueEventListener
import com.psj.community.data.model.PSJEmergencyReport
import com.psj.community.data.model.UserAccount
import com.psj.community.data.repository.PSJEmergencyRepository
import com.psj.community.data.repository.UrcChatMessage
import com.psj.community.data.repository.UrcOfficer
import kotlinx.coroutines.launch
import java.util.Locale

private val UrcNavy = Color(0xFFFFF4F7)
private val UrcPanel = Color(0xFFFFFFFF)
private val UrcRed = Color(0xFFB3261E)
private val UrcOrange = Color(0xFFFF9A2E)
private val UrcGreen = Color(0xFF17834A)
private val UrcBlue = Color(0xFFE6005C)
private val UrcWhite = Color(0xFF262129)
private val UrcMuted = Color(0xFF625B65)
private val UrcRegions = listOf("Semua", "All Jakarta", "All Tangerang", "Bekasi", "Depok", "Bogor")
private val UrcStatuses = listOf("Menunggu Petugas", "Petugas Ditemukan", "Dalam Perjalanan", "Sedang Ditangani", "Selesai")

@Composable
fun URCEmergencyScreen(account: UserAccount, canManage: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { PSJEmergencyRepository() }
    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    val role = account.role.ifBlank { "anggota" }
    var selectedTab by remember { mutableStateOf("Bantuan") }
    var category by remember { mutableStateOf("PRIORITAS") }
    var location by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var reports by remember { mutableStateOf(emptyList<PSJEmergencyReport>()) }
    var officers by remember { mutableStateOf(emptyList<UrcOfficer>()) }
    var regionFilter by remember { mutableStateOf("Semua") }
    var statusFilter by remember { mutableStateOf("Semua") }
    var search by remember { mutableStateOf("") }
    var selectedReport by remember { mutableStateOf<PSJEmergencyReport?>(null) }
    var loading by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var listener by remember { mutableStateOf<ValueEventListener?>(null) }
    var showCategory by remember { mutableStateOf(false) }
    var showRegion by remember { mutableStateOf(false) }
    var showStatus by remember { mutableStateOf(false) }

    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true || result[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
            val manager = context.getSystemService(LocationManager::class.java)
            val found = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).firstNotNullOfOrNull { provider ->
                try { if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null } catch (_: SecurityException) { null }
            }
            if (found != null) location = String.format(Locale.US, "%.6f, %.6f", found.latitude, found.longitude)
            else notice = "Lokasi belum tersedia. Aktifkan GPS atau isi manual."
        } else notice = "Izin lokasi ditolak. Silakan isi lokasi secara manual."
    }

    DisposableEffect(account.memberId, canManage) {
        val activeListener = repository.observeReports(account.memberId, canManage, { rows ->
            reports = rows
            loading = false
        }, { error ->
            notice = "Gagal memuat laporan: $error"
            loading = false
        })
        listener = activeListener
        onDispose { repository.removeReportsListener(account.memberId, canManage, activeListener) }
    }

    LaunchedEffect(Unit) {
        repository.getOfficers().onSuccess { officers = it }
            .onFailure { notice = "Data petugas belum dapat dimuat: ${it.localizedMessage}" }
    }

    val activeReports = reports.filter { it.status != "Selesai" }
    val displayedReports = if (selectedTab == "Riwayat") reports else activeReports

    Column(Modifier.fillMaxSize().background(UrcNavy)) {
        Row(
            Modifier.fillMaxWidth().background(UrcPanel).padding(horizontal = 15.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("‹", color = UrcWhite, fontSize = 34.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clickable { onBack() }.padding(end = 13.dp))
            Column(Modifier.weight(1f)) {
                Text("URC DARURAT", color = UrcWhite, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("UNIT REAKSI CEPAT • PSJ COMMUNITY", color = UrcMuted, fontSize = 12.sp)
            }
            Text("🛡️", fontSize = 25.sp)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Bantuan", "Monitoring", "Riwayat").forEach { tab ->
                val allowed = tab != "Monitoring" || canManage
                if (allowed) {
                    Surface(
                        modifier = Modifier.weight(1f).clickable { selectedTab = tab },
                        color = if (selectedTab == tab) UrcBlue else UrcPanel,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(tab, color = UrcWhite, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 12.dp), fontSize = 15.sp)
                    }
                }
            }
        }

        when (selectedTab) {
            "Bantuan" -> {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        UrcCard(borderColor = UrcBlue) {
                            Text("URC DARURAT PSJ", color = UrcWhite, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                            Text("Satu Keluarga, Satu Solidaritas", color = UrcOrange, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("Pusat bantuan anggota saat bekerja maupun dalam perjalanan. Pilih kategori respons dan kirim lokasi agar petugas dapat membantu.", color = UrcMuted, fontSize = 15.sp, lineHeight = 19.sp)
                        }
                    }
                    item {
                        Button(onClick = { selectedTab = "Bantuan" }, modifier = Modifier.fillMaxWidth().height(54.dp), colors = ButtonDefaults.buttonColors(containerColor = UrcRed), shape = RoundedCornerShape(14.dp)) {
                            Text("MINTA BANTUAN SEKARANG", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        }
                    }
                    item {
                        UrcCard(borderColor = UrcOrange) {
                            Text("FORMULIR PERMINTAAN BANTUAN", color = UrcWhite, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                            Text("Nama: ${account.displayName}   •   ID: ${account.memberId}", color = UrcMuted, fontSize = 14.sp)
                            ExposedDropdownMenuBox(expanded = showCategory, onExpandedChange = { showCategory = it }) {
                                OutlinedTextField(value = category, onValueChange = {}, readOnly = true, label = { Text("Kategori bantuan") }, modifier = Modifier.fillMaxWidth().menuAnchor())
                                ExposedDropdownMenu(expanded = showCategory, onDismissRequest = { showCategory = false }) {
                                    listOf("DARURAT", "PRIORITAS", "BIASA").forEach { item ->
                                        DropdownMenuItem(text = { Text(item) }, onClick = { category = item; showCategory = false })
                                    }
                                }
                            }
                            OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Nomor telepon / WhatsApp") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Lokasi kejadian") }, modifier = Modifier.fillMaxWidth(), maxLines = 4)
                            OutlinedButton(onClick = {
                                val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                if (fine || coarse) {
                                    val manager = context.getSystemService(LocationManager::class.java)
                                    val found = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).firstNotNullOfOrNull { p -> try { if (manager.isProviderEnabled(p)) manager.getLastKnownLocation(p) else null } catch (_: SecurityException) { null } }
                                    if (found != null) location = String.format(Locale.US, "%.6f, %.6f", found.latitude, found.longitude) else notice = "GPS belum mendapatkan posisi."
                                } else locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            }, modifier = Modifier.fillMaxWidth()) { Text("BAGIKAN / AMBIL LOKASI GPS") }
                            OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Keterangan / kronologi") }, modifier = Modifier.fillMaxWidth(), maxLines = 6)
                            Text("Unggah foto laporan sementara belum tersedia. Fitur ini akan diaktifkan setelah Firebase Storage tersedia.", color = UrcMuted, fontSize = 13.sp)
                            Button(
                                onClick = {
                                    scope.launch {
                                        sending = true
                                        notice = ""
                                        val report = PSJEmergencyReport(
                                            memberUid = uid, memberId = account.memberId, memberName = account.displayName,
                                            whatsapp = phone, emergencyType = category, incidentType = description.take(80),
                                            location = location.trim(), description = description.trim()
                                        )
                                        repository.submitReport(report).fold(
                                            onSuccess = { ticket ->
                                                notice = "Laporan terkirim. Nomor tiket: $ticket"
                                                location = ""; description = ""; phone = ""
                                                selectedTab = "Riwayat"
                                            },
                                            onFailure = { notice = it.localizedMessage ?: "Gagal mengirim laporan." }
                                        )
                                        sending = false
                                    }
                                },
                                enabled = !sending && account.memberId.isNotBlank() && location.isNotBlank() && description.isNotBlank(),
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = UrcRed)
                            ) {
                                if (sending) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                else Text("KIRIM PERMINTAAN", fontWeight = FontWeight.ExtraBold)
                            }
                            if (notice.isNotBlank()) Text(notice, color = UrcOrange, fontSize = 14.sp)
                        }
                    }
                    item {
                        UrcCard(borderColor = UrcGreen) {
                            Text("KONTAK CEPAT URC", color = UrcWhite, fontWeight = FontWeight.ExtraBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    val coords = location.ifBlank { "Lokasi belum diisi" }
                                    val text = "Saya membutuhkan bantuan URC PSJ. Lokasi: $coords"
                                    context.startActivity(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text); setPackage("com.whatsapp") })
                                }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = UrcGreen)) { Text("WA LOKASI", fontSize = 13.sp) }
                                OutlinedButton(onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${officers.firstOrNull { it.onDuty }?.phone ?: ""}"))) }, modifier = Modifier.weight(1f)) { Text("TELP PETUGAS", fontSize = 13.sp) }
                            }
                        }
                    }
                    item {
                        UrcCard(borderColor = UrcBlue) {
                            Text("TIM URC PSJ • ${officers.size} PERSONEL", color = UrcWhite, fontWeight = FontWeight.ExtraBold)
                            ExposedDropdownMenuBox(expanded = showRegion, onExpandedChange = { showRegion = it }) {
                                OutlinedTextField(value = regionFilter, onValueChange = {}, readOnly = true, label = { Text("Filter wilayah") }, modifier = Modifier.fillMaxWidth().menuAnchor())
                                ExposedDropdownMenu(expanded = showRegion, onDismissRequest = { showRegion = false }) {
                                    UrcRegions.forEach { item -> DropdownMenuItem(text = { Text(item) }, onClick = { regionFilter = item; showRegion = false }) }
                                }
                            }
                            val visibleOfficers = officers.filter {
                                regionFilter == "Semua" || it.region.equals(regionFilter, true)
                            }
                            val positionOrder = listOf(
                                "PEMBINA", "KETUA", "WAKIL KETUA",
                                "KETUA URC", "WAKIL URC", "TEAM URC"
                            )
                            if (visibleOfficers.isEmpty()) {
                                Text(
                                    "Belum ada anggota aktif yang mengisi jabatan URC dan melengkapi WhatsApp di profil.",
                                    color = UrcMuted,
                                    fontSize = 14.sp
                                )
                            }
                            positionOrder.forEach { position ->
                                val positionMembers = visibleOfficers.filter { it.position == position }
                                if (positionMembers.isNotEmpty()) {
                                    Text(
                                        position,
                                        color = UrcOrange,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 5.dp)
                                    )
                                    val groupedMembers = if (position == "TEAM URC") {
                                        positionMembers.groupBy { it.region }.toSortedMap(
                                            compareBy { listOf("All Jakarta", "All Tangerang", "Bekasi", "Depok", "Bogor").indexOf(it).let { n -> if (n < 0) 99 else n } }
                                        )
                                    } else {
                                        mapOf("" to positionMembers)
                                    }
                                    groupedMembers.forEach { (region, rows) ->
                                        if (position == "TEAM URC") {
                                            Text(region.uppercase(Locale.ROOT), color = UrcMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        rows.forEach { officer ->
                                            Row(
                                                Modifier.fillMaxWidth().padding(vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    officer.name,
                                                    color = UrcWhite,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 14.sp,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    "WhatsApp",
                                                    color = UrcGreen,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.clickable {
                                                        openUrcWhatsApp(context, officer.whatsapp)
                                                    }.padding(8.dp)
                                                )
                                            }
                                            Divider(color = UrcMuted.copy(alpha = .18f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            "Monitoring" -> {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        UrcCard(borderColor = UrcRed) {
                            Text("MONITORING URC PSJ", color = UrcWhite, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Hak akses: Pengurus / Koordinator / Admin / Petugas berwenang", color = UrcMuted, fontSize = 13.sp)
                            Text("LIVE MONITOR • DATA FIREBASE REALTIME", color = UrcGreen, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            UrcStat("DARURAT", activeReports.count { it.emergencyType == "DARURAT" }, UrcRed, Modifier.weight(1f))
                            UrcStat("PRIORITAS", activeReports.count { it.emergencyType == "PRIORITAS" }, UrcOrange, Modifier.weight(1f))
                            UrcStat("BIASA", activeReports.count { it.emergencyType == "BIASA" }, UrcGreen, Modifier.weight(1f))
                        }
                    }
                    item { Text("PERMINTAAN AKTIF (${activeReports.size})", color = UrcWhite, fontWeight = FontWeight.ExtraBold) }
                    if (loading) item { CircularProgressIndicator(color = UrcBlue) }
                    items(activeReports, key = { it.id }) { report ->
                        UrcReportItem(report, canManage, onStatus = { status ->
                            scope.launch {
                                repository.updateStatus(report, status, uid, account.displayName).onSuccess { notice = "Status diperbarui." }.onFailure { notice = it.localizedMessage ?: "Gagal memperbarui." }
                            }
                        }, onChat = { selectedReport = report }, onMap = { openUrcMap(context, report.location) })
                    }
                }
            }
            else -> {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        UrcCard(borderColor = UrcBlue) {
                            Text("RIWAYAT PERMINTAAN URC", color = UrcWhite, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                            OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Cari nama / nomor tiket") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            ExposedDropdownMenuBox(expanded = showStatus, onExpandedChange = { showStatus = it }) {
                                OutlinedTextField(value = statusFilter, onValueChange = {}, readOnly = true, label = { Text("Filter status") }, modifier = Modifier.fillMaxWidth().menuAnchor())
                                ExposedDropdownMenu(expanded = showStatus, onDismissRequest = { showStatus = false }) {
                                    (listOf("Semua") + UrcStatuses).forEach { item -> DropdownMenuItem(text = { Text(item) }, onClick = { statusFilter = item; showStatus = false }) }
                                }
                            }
                        }
                    }
                    items(reports.filter {
                        (statusFilter == "Semua" || it.status == statusFilter) &&
                        (search.isBlank() || it.memberName.contains(search, true) || it.ticketNumber.contains(search, true))
                    }, key = { it.id }) { report ->
                        UrcReportItem(report, canManage, onStatus = { status ->
                            scope.launch { repository.updateStatus(report, status, uid, account.displayName).onFailure { notice = it.localizedMessage ?: "Gagal memperbarui." } }
                        }, onChat = { selectedReport = report }, onMap = { openUrcMap(context, report.location) })
                    }
                }
            }
        }
    }

    if (selectedReport != null) {
        UrcChatDialog(account, role, selectedReport!!, repository, onClose = { selectedReport = null })
    }
}

@Composable
private fun UrcCard(borderColor: Color, content: @Composable ColumnScope.() -> Unit) {
    Surface(color = UrcPanel, shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.dp, borderColor), shadowElevation = 2.dp) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun UrcStat(label: String, count: Int, color: Color, modifier: Modifier = Modifier) {
    Surface(modifier, color = UrcPanel, shape = RoundedCornerShape(13.dp), border = androidx.compose.foundation.BorderStroke(1.dp, color)) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(count.toString(), color = color, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Text(label, color = UrcWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun UrcReportItem(report: PSJEmergencyReport, canManage: Boolean, onStatus: (String) -> Unit, onChat: () -> Unit, onMap: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    UrcCard(borderColor = when (report.emergencyType) { "DARURAT" -> UrcRed; "PRIORITAS" -> UrcOrange; else -> UrcGreen }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(report.emergencyType, color = when (report.emergencyType) { "DARURAT" -> UrcRed; "PRIORITAS" -> UrcOrange; else -> UrcGreen }, fontWeight = FontWeight.ExtraBold)
                Text(report.ticketNumber, color = UrcMuted, fontSize = 13.sp)
            }
            Text(report.status, color = UrcWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Text("${report.memberName} • ${report.memberId}", color = UrcWhite, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(report.location, color = UrcMuted, fontSize = 14.sp)
        if (report.description.isNotBlank()) Text(report.description, color = UrcWhite, fontSize = 14.sp)
        Text("Petugas: ${report.handlerName.ifBlank { "Belum ditugaskan" }}", color = UrcMuted, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = onMap, modifier = Modifier.weight(1f)) { Text("PETA", fontSize = 13.sp) }
            Button(onClick = onChat, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = UrcBlue)) { Text("MONITOR CHAT", fontSize = 13.sp) }
            if (canManage) {
                Box {
                    OutlinedButton(onClick = { expanded = true }) { Text("STATUS ▾", fontSize = 12.sp) }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        UrcStatuses.forEach { status -> DropdownMenuItem(text = { Text(status) }, onClick = { expanded = false; onStatus(status) }) }
                    }
                }
            }
        }
    }
}

@Composable
private fun UrcChatDialog(account: UserAccount, role: String, report: PSJEmergencyReport, repository: PSJEmergencyRepository, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var messages by remember { mutableStateOf(emptyList<UrcChatMessage>()) }
    var draft by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val key = report.id
    DisposableEffect(key) {
        val listener = repository.observeChat(key, { messages = it }, { error = it })
        onDispose { repository.removeChatListener(key, listener) }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("LIVE CHAT • ${report.ticketNumber}") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("${report.memberName} • ${report.status}", fontSize = 13.sp)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(messages, key = { it.id }) { msg ->
                        Surface(color = if (msg.senderUid == FirebaseAuth.getInstance().currentUser?.uid) Color(0xFFFFE0EB) else Color(0xFFF7E9EF), shape = RoundedCornerShape(10.dp)) {
                            Column(Modifier.fillMaxWidth().padding(9.dp)) {
                                Text(msg.senderName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(msg.message, fontSize = 15.sp)
                            }
                        }
                    }
                }
                if (error.isNotBlank()) Text(error, color = UrcRed, fontSize = 13.sp)
                OutlinedTextField(value = draft, onValueChange = { draft = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Tulis pesan") })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val text = draft.trim()
                if (text.isNotBlank()) scope.launch {
                    repository.sendChat(key, account.memberId, account.displayName, role, text).onSuccess { draft = "" }.onFailure { error = it.localizedMessage ?: "Pesan gagal dikirim." }
                }
            }) { Text("KIRIM") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("TUTUP") } }
    )
}

private fun openUrcMap(context: android.content.Context, location: String) {
    val query = Uri.encode(location)
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$query")))
}

private fun openUrcWhatsApp(context: android.content.Context, phone: String) {
    val normalized = phone.filter { it.isDigit() }.let { if (it.startsWith("0")) "62" + it.drop(1) else it }
    if (normalized.isNotBlank()) context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$normalized")))
}
