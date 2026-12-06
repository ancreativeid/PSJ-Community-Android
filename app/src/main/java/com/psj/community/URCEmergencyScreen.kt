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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.psj.community.data.model.PSJEmergencyReport
import com.psj.community.data.model.UserAccount
import com.psj.community.data.repository.MemberRepository
import com.psj.community.data.repository.PSJEmergencyRepository
import kotlinx.coroutines.launch
import java.util.Locale

private val UrcBlue = Color(0xFF0756A5)
private val UrcPale = Color(0xFFEAF3FC)
private val UrcDark = Color(0xFF172B4D)
private val UrcMuted = Color(0xFF52657D)
private val UrcRed = Color(0xFFB3261E)
private val UrcTypes = listOf("Kecelakaan", "Kendaraan mogok", "Ban bocor", "Gangguan keamanan", "Kesehatan", "Kehilangan barang", "Darurat lainnya")
private val UrcStatuses = listOf("Menunggu Respons", "Sedang Ditangani", "Bantuan Selesai", "Dibatalkan")

@Composable
fun URCEmergencyScreen(account: UserAccount, canManage: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { PSJEmergencyRepository() }
    val memberRepository = remember { MemberRepository() }
    var selectedType by remember { mutableStateOf(UrcTypes.first()) }
    var locationText by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var emergencyContact by remember { mutableStateOf("") }
    var memberWhatsapp by remember { mutableStateOf("") }
    var adminWhatsapp by remember { mutableStateOf("") }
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
        if (account.memberId.isNotBlank()) {
            memberRepository.getActiveMember(account.memberId).fold(
                onSuccess = { memberWhatsapp = it?.whatsapp.orEmpty() },
                onFailure = { memberWhatsapp = "" }
            )
        }
        // Kontak sementara URC diambil dari data anggota PSJ-006.
        memberRepository.getActiveMember("PSJ-006").fold(
            onSuccess = { adminWhatsapp = it?.whatsapp.orEmpty() },
            onFailure = { adminWhatsapp = "" }
        )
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
                Text("URC DARURAT", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text("UNIT REAKSI CEPAT • PSJ COMMUNITY", color = Color.White.copy(alpha = .88f), fontSize = 10.sp)
            }
            Text("🚨", fontSize = 26.sp)
        }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Surface(color = Color(0xFFFFF3F1), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Text("URC DARURAT PSJ", color = UrcRed, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        Text("\"Satu Keluarga, Satu Solidaritas\"", color = UrcDark, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        Spacer(Modifier.height(5.dp))
                        Text("URC (Unit Reaksi Cepat) PSJ hadir membantu anggota yang mengalami kendala saat bekerja maupun dalam perjalanan.", color = UrcDark, fontSize = 12.sp, lineHeight = 18.sp)
                        Spacer(Modifier.height(10.dp))
                        Text("KONTAK PETUGAS SEMENTARA • ADMIN PSJ-006", color = UrcBlue, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        if (adminWhatsapp.isBlank()) {
                            Text("Nomor WhatsApp PSJ-006 belum tersedia pada data anggota.", color = UrcMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
                        } else {
                            val normalizedPhone = adminWhatsapp.filter { it.isDigit() }.let { if (it.startsWith("0")) "62" + it.drop(1) else it }
                            Row(Modifier.fillMaxWidth().padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + normalizedPhone))) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF168C4A))) { Text("WHATSAPP", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                OutlinedButton(onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + normalizedPhone))) }, modifier = Modifier.weight(1f)) { Text("TELEPON", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }
            if (!canManage) {
                item {
                    Surface(color = Color.White, shape = RoundedCornerShape(16.dp), shadowElevation = 2.dp) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Text("PANGGIL BANTUAN DARURAT", color = UrcDark, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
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
                            OutlinedTextField(value = locationText, onValueChange = { locationText = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Lokasi kejadian / koordinat") }, placeholder = { Text("Contoh: Jl. Raya Bogor atau -6.123456, 106.123456") }, maxLines = 3)
                            OutlinedButton(onClick = { requestLocation() }, modifier = Modifier.fillMaxWidth()) { Text("⌖  AMBIL LOKASI SAYA", color = UrcBlue, fontWeight = FontWeight.Bold) }
                            OutlinedTextField(value = description, onValueChange = { description = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Keterangan kejadian") }, placeholder = { Text("Jelaskan kondisi dan bantuan yang dibutuhkan") }, maxLines = 4)
                            OutlinedTextField(value = emergencyContact, onValueChange = { emergencyContact = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Kontak alternatif (opsional)") }, singleLine = true)
                            if (message.isNotBlank()) Text(message, color = UrcBlue, fontSize = 11.sp, modifier = Modifier.padding(top = 7.dp))
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = { showConfirm = true }, enabled = !sending && account.memberId.isNotBlank() && locationText.isNotBlank(), modifier = Modifier.fillMaxWidth().height(48.dp), colors = ButtonDefaults.buttonColors(containerColor = UrcRed), shape = RoundedCornerShape(12.dp)) {
                                if (sending) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                else Text("KIRIM PERMINTAAN BANTUAN", fontWeight = FontWeight.ExtraBold)
                            }
                            Text("Untuk keadaan yang mengancam nyawa, hubungi layanan darurat resmi.", color = UrcMuted, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            } else {
                item {
                    Surface(color = Color(0xFFE8F5E9), shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.fillMaxWidth().padding(13.dp)) {
                            Text("PANEL PETUGAS URC", color = Color(0xFF176B3A), fontWeight = FontWeight.ExtraBold)
                            Text("Laporan anggota dan pembaruan status penanganan.", color = UrcDark, fontSize = 11.sp)
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (canManage) "DAFTAR LAPORAN MASUK" else "RIWAYAT PERMINTAAN SAYA", color = UrcDark, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { reloadKey++ }) { Text("MUAT ULANG", color = UrcBlue, fontSize = 10.sp) }
                }
            }
            if (loading) {
                item { Box(Modifier.fillMaxWidth().padding(25.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = UrcBlue) } }
            } else if (pageError.isNotBlank()) {
                item { Text(pageError, color = UrcRed, fontSize = 12.sp) }
            } else if (reports.isEmpty()) {
                item { Surface(color = Color.White, shape = RoundedCornerShape(14.dp)) { Text(if (canManage) "Belum ada permintaan bantuan masuk." else "Anda belum memiliki riwayat permintaan bantuan.", color = UrcMuted, modifier = Modifier.fillMaxWidth().padding(18.dp), textAlign = TextAlign.Center, fontSize = 12.sp) } }
            } else {
                items(reports, key = { it.id }) { report ->
                    UrcReportCard(report, canManage,
                        onOpenMap = {
                            val query = Uri.encode(report.location)
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + query)))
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
            text = { Text("Kirim laporan " + selectedType + " dengan lokasi:\n" + locationText + "\n\nLokasi akan dibagikan kepada petugas URC untuk penanganan.") },
            confirmButton = {
                TextButton(enabled = !sending, onClick = {
                    showConfirm = false
                    scope.launch {
                        sending = true
                        val report = PSJEmergencyReport(memberId = account.memberId, memberName = account.displayName, whatsapp = memberWhatsapp, emergencyType = selectedType, location = locationText.trim(), description = description.trim(), emergencyContact = emergencyContact.trim())
                        repository.submitReport(report).fold(
                            onSuccess = {
                                message = "Permintaan bantuan berhasil dikirim ke URC."
                                locationText = ""; description = ""; emergencyContact = ""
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
                    Text(report.emergencyType.uppercase(), color = UrcRed, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Text(report.memberName + " • " + report.memberId, color = UrcDark, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(report.location, color = UrcMuted, fontSize = 11.sp)
                }
                Surface(color = when (report.status) {
                    "Bantuan Selesai" -> Color(0xFFE8F5E9)
                    "Sedang Ditangani" -> Color(0xFFFFF3E0)
                    "Dibatalkan" -> Color(0xFFFFEBEE)
                    else -> UrcPale
                }, shape = RoundedCornerShape(20.dp)) {
                    Text(report.status, color = UrcDark, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                }
            }
            if (report.description.isNotBlank()) Text(report.description, color = UrcDark, fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp))
            if (report.emergencyContact.isNotBlank()) Text("Kontak alternatif: " + report.emergencyContact, color = UrcMuted, fontSize = 10.sp)
            if (report.responseNote.isNotBlank()) Text("Catatan petugas: " + report.responseNote, color = UrcBlue, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(onClick = onOpenMap, contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp)) { Text("LIHAT PETA", fontSize = 10.sp) }
                if (canManage) {
                    Box {
                        OutlinedButton(onClick = { statusMenu = true }, contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp)) { Text("UBAH STATUS ▾", fontSize = 10.sp) }
                        DropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                            UrcStatuses.forEach { status -> DropdownMenuItem(text = { Text(status, fontSize = 12.sp) }, onClick = { statusMenu = false; onChangeStatus(status) }) }
                        }
                    }
                }
            }
            if (canManage && report.handlerName.isNotBlank()) Text("Ditangani: " + report.handlerName, color = UrcMuted, fontSize = 10.sp, modifier = Modifier.padding(top = 5.dp))
        }
    }
}
