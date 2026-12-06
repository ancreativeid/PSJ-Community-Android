@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.psj.community.data.model.PSJDigitalAttendanceRecord
import com.psj.community.data.model.PSJDigitalAttendanceSession
import com.psj.community.data.model.UserAccount
import com.psj.community.data.repository.PSJDigitalAttendanceRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DigitalBlue = Color(0xFF0756A5)
private val DigitalLight = Color(0xFFEAF3FC)

@Composable
fun DigitalAttendanceScreen(
    account: UserAccount,
    onBack: () -> Unit
) {
    val repository = remember { PSJDigitalAttendanceRepository() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val isAdmin = account.role == "admin" || account.role == "super_admin"

    var sessions by remember { mutableStateOf<List<PSJDigitalAttendanceSession>>(emptyList()) }
    var records by remember { mutableStateOf<List<PSJDigitalAttendanceRecord>>(emptyList()) }
    var selectedSession by remember { mutableStateOf<PSJDigitalAttendanceSession?>(null) }
    var myRecord by remember { mutableStateOf<PSJDigitalAttendanceRecord?>(null) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var showForm by remember { mutableStateOf(false) }

    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var bannerUrl by remember { mutableStateOf("") }

    fun loadSessions() {
        scope.launch {
            loading = true
            repository.getSessions().fold(
                onSuccess = { sessions = it; error = "" },
                onFailure = { error = it.message ?: "Gagal mengambil data absensi." }
            )
            loading = false
        }
    }

    LaunchedEffect(Unit) { loadSessions() }

    LaunchedEffect(selectedSession?.id, account.memberId) {
        val session = selectedSession ?: return@LaunchedEffect
        if (isAdmin) {
            repository.getSessionRecords(session.id).fold(
                onSuccess = { records = it; error = "" },
                onFailure = { error = it.message ?: "Gagal mengambil rekap." }
            )
        } else {
            repository.getMemberRecord(session.id, account.memberId).fold(
                onSuccess = { myRecord = it; error = "" },
                onFailure = { error = it.message ?: "Gagal memeriksa absensi Anda." }
            )
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(DigitalLight)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().background(DigitalBlue).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) {
                Text("‹ Kembali", color = Color.White)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("DATA ABSENSI DIGITAL", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                Text("PSJ Community", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
            }
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (isAdmin) "Kelola Absensi" else "Daftar Absensi", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = DigitalBlue)
                    Text(if (isAdmin) "Buat sesi dan pantau kehadiran anggota." else "Pilih kegiatan yang sedang dibuka untuk mengisi kehadiran.", fontSize = 12.sp, color = Color.DarkGray)
                }
                if (isAdmin) {
                    Button(onClick = {
                        title = ""; date = ""; location = ""; bannerUrl = ""; showForm = true
                    }) { Text("+ Buat") }
                }
            }

            Spacer(Modifier.height(12.dp))
            if (error.isNotBlank()) {
                Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
            }

            when {
                loading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DigitalBlue)
                }
                sessions.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text("Belum ada sesi absensi digital.", color = Color.Gray)
                }
                else -> LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(sessions, key = { it.id }) { session ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(session.title, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, color = DigitalBlue)
                                    Surface(
                                        color = if (session.status == "DIBUKA") Color(0xFFE1F4E8) else Color(0xFFFCE8E6),
                                        shape = RoundedCornerShape(20.dp)
                                    ) {
                                        Text(session.status, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Spacer(Modifier.height(5.dp))
                                Text("Tanggal: ${session.date}", fontSize = 12.sp)
                                Text("Lokasi: ${session.location}", fontSize = 12.sp)
                                if (session.bannerUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = session.bannerUrl,
                                        contentDescription = "Banner ${session.title}",
                                        modifier = Modifier.fillMaxWidth().height(130.dp),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { selectedSession = session }) {
                                        Text(if (isAdmin) "Lihat Rekap" else "Detail / Isi")
                                    }
                                    if (isAdmin) {
                                        OutlinedButton(
                                            enabled = !busy,
                                            onClick = {
                                                busy = true
                                                scope.launch {
                                                    val next = if (session.status == "DIBUKA") "DITUTUP" else "DIBUKA"
                                                    repository.setSessionStatus(session.id, next)
                                                        .onSuccess { loadSessions() }
                                                        .onFailure { error = it.message ?: "Gagal mengubah status." }
                                                    busy = false
                                                }
                                            }
                                        ) { Text(if (session.status == "DIBUKA") "Tutup" else "Buka") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedSession?.let { session ->
        AlertDialog(
            onDismissRequest = { selectedSession = null },
            title = { Text(if (isAdmin) "Rekap Absensi" else "Absensi Digital") },
            text = {
                Column(
                    Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())
                ) {
                    Text(session.title, fontWeight = FontWeight.Bold, color = DigitalBlue)
                    Text("${session.date} • ${session.location}", fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    if (isAdmin) {
                        Text("Total mengisi: ${records.size}", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            val csv = buildString {
                                append("ID Anggota,Nama,Status,Waktu Absensi\\n")
                                records.forEach { row ->
                                    val safeName = row.memberName.replace("\"", "\"\"")
                                    val time = if (row.submittedAt > 0L) SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale("id", "ID")).format(Date(row.submittedAt)) else ""
                                    append("${row.memberId},\"$safeName\",${row.status},$time\\n")
                                }
                            }
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_SUBJECT, "Rekap Absensi - ${session.title}")
                                putExtra(Intent.EXTRA_TEXT, csv)
                            }
                            context.startActivity(Intent.createChooser(send, "Bagikan Rekap CSV"))
                        }) {
                            Text("Bagikan Rekap CSV")
                        }
                        Spacer(Modifier.height(8.dp))
                        if (records.isEmpty()) {
                            Text("Belum ada anggota yang mengisi absensi.")
                        } else {
                            records.forEach { record ->
                                ListItem(
                                    headlineContent = { Text(record.memberName, fontWeight = FontWeight.SemiBold) },
                                    supportingContent = {
                                        val time = if (record.submittedAt > 0L) SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID")).format(Date(record.submittedAt)) else "-"
                                        Text("${record.memberId} • ${record.status} • ${time}")
                                    }
                                )
                                HorizontalDivider()
                            }
                        }
                    } else {
                        if (myRecord != null) {
                            Text("Absensi Anda sudah tercatat.", color = Color(0xFF167044), fontWeight = FontWeight.Bold)
                            Text("Status: ${myRecord?.status}")
                            Text("Waktu: " + SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID")).format(Date(myRecord!!.submittedAt)), fontSize = 12.sp)
                        } else if (session.status == "DIBUKA") {
                            Text("Anda belum mengisi absensi untuk sesi ini.")
                            Text("ID Anggota: ${account.memberId}")
                            Text("Nama: ${account.displayName}")
                        } else {
                            Text("Absensi untuk sesi ini sudah ditutup.")
                        }
                    }
                }
            },
            confirmButton = {
                if (!isAdmin && myRecord == null && session.status == "DIBUKA") {
                    Button(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                repository.submitAttendance(session, account.memberId, account.displayName)
                                    .onSuccess {
                                        repository.getMemberRecord(session.id, account.memberId)
                                            .onSuccess { myRecord = it }
                                            .onFailure { error = it.message ?: "Gagal memuat hasil absensi." }
                                    }
                                    .onFailure { error = it.message ?: "Gagal mengirim absensi." }
                                busy = false
                            }
                        }
                    ) { Text(if (busy) "Mengirim..." else "KONFIRMASI HADIR") }
                } else {
                    TextButton(onClick = { selectedSession = null }) { Text("Tutup") }
                }
            },
            dismissButton = {
                if (!isAdmin && myRecord == null && session.status == "DIBUKA") {
                    TextButton(onClick = { selectedSession = null }, enabled = !busy) { Text("Batal") }
                }
            }
        )
    }

    if (showForm) {
        AlertDialog(
            onDismissRequest = { if (!busy) showForm = false },
            title = { Text("Buat Sesi Absensi") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nama Kegiatan") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Tanggal (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Lokasi") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bannerUrl, onValueChange = { bannerUrl = it }, label = { Text("Link Banner (opsional)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            repository.createSession(
                                PSJDigitalAttendanceSession(
                                    title = title.trim(),
                                    date = date.trim(),
                                    location = location.trim(),
                                    bannerUrl = bannerUrl.trim(),
                                    createdBy = account.memberId.ifBlank { account.email }
                                )
                            ).onSuccess {
                                showForm = false
                                loadSessions()
                            }.onFailure {
                                error = it.message ?: "Gagal membuat sesi absensi."
                            }
                            busy = false
                        }
                    }
                ) { Text(if (busy) "Menyimpan..." else "Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showForm = false }, enabled = !busy) { Text("Batal") }
            }
        )
    }
}
