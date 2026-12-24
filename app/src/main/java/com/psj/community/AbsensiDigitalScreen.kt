@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community

import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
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
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import com.psj.community.data.model.PSJAttendance
import com.psj.community.data.model.PSJEvent
import com.psj.community.data.model.UserAccount
import com.psj.community.data.repository.MemberRepository
import com.psj.community.data.repository.PSJAttendanceRepository
import com.psj.community.data.repository.PSJEventRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val AttendanceBlue = Color(0xFFF01868)
private val AttendanceDark = Color(0xFF171317)
private val AttendanceMuted = Color(0xFF665D64)
private val AttendanceBg = Color(0xFFFFF5F8)

private data class PSJGuestAttendance(
    val id: String = "",
    val eventId: String = "",
    val guestName: String = "",
    val community: String = "",
    val status: String = "HADIR",
    val submittedAt: Long = 0L
)

private class PSJGuestAttendanceRepository {
    private val ref = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference.child("guest_attendance")

    suspend fun getGuests(eventId: String): Result<List<PSJGuestAttendance>> = try {
        val snap = ref.child(eventId).get().await()
        val rows = snap.children.mapNotNull { child ->
            val id = child.key ?: return@mapNotNull null
            child.getValue(PSJGuestAttendance::class.java)?.copy(
                id = id,
                eventId = eventId
            )
        }.sortedBy { it.guestName.lowercase(Locale.getDefault()) }
        Result.success(rows)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun addGuest(eventId: String, name: String, community: String, status: String): Result<Boolean> = try {
        require(eventId.isNotBlank()) { "Pilih acara terlebih dahulu." }
        require(name.isNotBlank()) { "Nama tamu wajib diisi." }
        require(community.isNotBlank()) { "Asal komunitas wajib diisi." }
        require(status == "HADIR" || status == "TIDAK HADIR") { "Status tidak valid." }
        val child = ref.child(eventId).push()
        val id = child.key ?: error("ID tamu gagal dibuat.")
        child.setValue(
            PSJGuestAttendance(
                id = id,
                eventId = eventId,
                guestName = name.trim(),
                community = community.trim(),
                status = status,
                submittedAt = System.currentTimeMillis()
            )
        ).await()
        Result.success(true)
    } catch (e: Exception) {
        Result.failure(e)
    }
}

private enum class AttendanceTab(val label: String) {
    STATISTIK("Statistik"), ANGGOTA("Anggota"), TAMU("Tamu/Komunitas")
}

@Composable
fun AbsensiDigitalScreen(account: UserAccount, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val eventRepo = remember { PSJEventRepository() }
    val memberRepo = remember { MemberRepository() }
    val attendanceRepo = remember { PSJAttendanceRepository() }
    val guestRepo = remember { PSJGuestAttendanceRepository() }
    val isAdmin = account.role == "admin" || account.role == "super_admin"

    var events by remember { mutableStateOf(emptyList<PSJEvent>()) }
    var selectedEvent by remember { mutableStateOf<PSJEvent?>(null) }
    var members by remember { mutableStateOf(emptyList<com.psj.community.data.model.PSJMemberProfile>()) }
    var attendance by remember { mutableStateOf(emptyList<PSJAttendance>()) }
    var guests by remember { mutableStateOf(emptyList<PSJGuestAttendance>()) }
    var tab by remember { mutableStateOf(AttendanceTab.STATISTIK) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var eventMenu by remember { mutableStateOf(false) }
    var showGuestForm by remember { mutableStateOf(false) }
    var guestName by remember { mutableStateOf("") }
    var guestCommunity by remember { mutableStateOf("") }
    var guestStatus by remember { mutableStateOf("HADIR") }
    var savingGuest by remember { mutableStateOf(false) }

    fun loadSelected(event: PSJEvent?) {
        if (event == null) return
        scope.launch {
            refreshing = true
            error = ""
            if (isAdmin) {
                guestRepo.getGuests(event.id).onSuccess { guests = it }
                    .onFailure { if (error.isBlank()) error = "Data tamu belum dapat dibaca: " + (it.message ?: "akses ditolak") }
            } else {
                guests = emptyList()
            }
            refreshing = false
        }
    }

    LaunchedEffect(Unit) {
        loading = true
        eventRepo.getEvents().onSuccess { list ->
            events = list
            selectedEvent = list.firstOrNull { it.attendanceEnabled } ?: list.firstOrNull()
        }.onFailure { error = it.message ?: "Gagal memuat acara." }
        if (isAdmin) {
            memberRepo.getActiveMembers().onSuccess { members = it }
                .onFailure { if (error.isBlank()) error = it.message ?: "Gagal memuat anggota aktif." }
        } else {
            // Anggota biasa tidak perlu mengunduh seluruh profil anggota lain.
            members = emptyList()
        }
        loading = false
    }

    LaunchedEffect(selectedEvent?.id) {
        selectedEvent?.let { loadSelected(it) }
    }

    // Semua Admin aktif menerima pembaruan absensi langsung dari satu sumber Firebase.
    DisposableEffect(selectedEvent?.id, isAdmin, account.memberId) {
        val eventId = selectedEvent?.id
        if (eventId.isNullOrBlank()) {
            attendance = emptyList()
            onDispose { }
        } else {
            val attendanceRef = FirebaseDatabase.getInstance(
                "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
            ).reference.child("attendance").child(eventId)
            val targetRef = if (isAdmin) attendanceRef else attendanceRef.child(account.memberId)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val rows = if (isAdmin) {
                        snapshot.children.mapNotNull { child ->
                            val memberId = child.key ?: return@mapNotNull null
                            child.getValue(PSJAttendance::class.java)?.copy(
                                eventId = eventId,
                                memberId = memberId
                            )
                        }
                    } else {
                        val item = snapshot.getValue(PSJAttendance::class.java)
                        if (item == null) emptyList() else listOf(
                            item.copy(eventId = eventId, memberId = account.memberId)
                        )
                    }
                    attendance = rows
                    error = ""
                }

                override fun onCancelled(databaseError: DatabaseError) {
                    error = "Sinkronisasi absensi gagal: ${databaseError.message}"
                }
            }
            targetRef.addValueEventListener(listener)
            onDispose { targetRef.removeEventListener(listener) }
        }
    }

    val attendanceByMember = attendance.associateBy { it.memberId }
    val present = members.count { attendanceByMember[it.id]?.status == "HADIR" }
    val absent = members.count { attendanceByMember[it.id]?.status == "TIDAK HADIR" }
    val notFilled = (members.size - present - absent).coerceAtLeast(0)
    val percentage = if (members.isEmpty()) 0 else (present * 100 / members.size)

    fun makeSummary(): String {
        val event = selectedEvent ?: return "Belum ada acara yang dipilih."
        val memberLines = members.map { m ->
            val status = attendanceByMember[m.id]?.status ?: "BELUM ISI"
            "${m.id} - ${m.name}: $status"
        }
        val guestLines = guests.map { "Tamu: ${it.guestName} | ${it.community} | ${it.status}" }
        return buildString {
            appendLine("REKAP ABSENSI DIGITAL PSJ")
            appendLine("Acara: ${event.title}")
            appendLine("Tanggal: ${event.date} | ${event.startTime}")
            appendLine("Lokasi: ${event.location}")
            appendLine()
            appendLine("ANGGOTA PSJ")
            appendLine("Total: ${members.size} | Hadir: $present | Tidak hadir: $absent | Belum isi: $notFilled")
            memberLines.forEach { appendLine(it) }
            appendLine()
            appendLine("TAMU/KOMUNITAS")
            appendLine("Total tamu: ${guests.size} | Hadir: ${guests.count { it.status == "HADIR" }} | Tidak hadir: ${guests.count { it.status == "TIDAK HADIR" }}")
            guestLines.forEach { appendLine(it) }
        }
    }

    fun shareText(text: String, chooserTitle: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun exportCsv() {
        val event = selectedEvent ?: return
        val rows = mutableListOf(
            listOf("Kategori", "ID", "Nama", "Asal Komunitas", "Status"),
            listOf("Acara", "", event.title, event.location, event.date)
        )
        members.forEach { m ->
            rows.add(listOf("Anggota PSJ", m.id, m.name, "", attendanceByMember[m.id]?.status ?: "BELUM ISI"))
        }
        guests.forEach { g ->
            rows.add(listOf("Tamu/Komunitas", g.id, g.guestName, g.community, g.status))
        }
        val csv = rows.joinToString("\n") { row ->
            row.joinToString(",") { value -> "\"${value.replace("\"", "\"\"")}\"" }
        }
        try {
            val file = File(context.cacheDir, "Rekap_Absensi_PSJ_${event.date}.csv")
            file.writeText("\uFEFF" + csv, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Bagikan rekap Excel/CSV"))
        } catch (e: Exception) {
            error = "Gagal membuat file Excel/CSV: ${e.localizedMessage ?: "kesalahan"}"
        }
    }

    fun exportPdf() {
        val event = selectedEvent ?: return
        val pdf = PdfDocument()
        val paint = Paint().apply { textSize = 11f; color = android.graphics.Color.BLACK }
        val titlePaint = Paint().apply { textSize = 16f; isFakeBoldText = true; color = android.graphics.Color.rgb(240, 24, 104) }
        val lines = makeSummary().lines()
        try {
            val pageWidth = 595
            val pageHeight = 842
            val perPage = 58
            lines.chunked(perPage).forEachIndexed { pageIndex, pageLines ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create())
                var y = 44f
                page.canvas.drawText("REKAP ABSENSI DIGITAL PSJ", 36f, y, titlePaint)
                y += 26f
                pageLines.forEach { line ->
                    if (line.isNotBlank()) page.canvas.drawText(line.take(92), 36f, y, paint)
                    y += 13f
                }
                pdf.finishPage(page)
            }
            val file = File(context.cacheDir, "Rekap_Absensi_PSJ_${event.date}.pdf")
            FileOutputStream(file).use { pdf.writeTo(it) }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Bagikan rekap PDF"))
        } catch (e: Exception) {
            error = "Gagal membuat PDF: ${e.localizedMessage ?: "kesalahan"}"
        } finally {
            pdf.close()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(AttendanceBg)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().background(AttendanceBlue).padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("‹", color = Color.White, fontSize = 30.sp, modifier = Modifier.clickable { onBack() }.padding(end = 14.dp))
            Column(Modifier.weight(1f)) {
                Text("ABSENSI DIGITAL", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                Text("PSJ Community", color = Color.White.copy(alpha = .9f), fontSize = 13.sp)
            }
            if (refreshing) CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
        }

        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp)) {
            Spacer(Modifier.height(14.dp))
            Text("Pilih Acara", color = AttendanceDark, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Box {
                OutlinedButton(onClick = { eventMenu = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text(selectedEvent?.let { "${it.title} • ${it.date}" } ?: "Pilih acara", modifier = Modifier.weight(1f), textAlign = TextAlign.Start, color = AttendanceDark)
                    Text("▾", color = AttendanceBlue)
                }
                DropdownMenu(expanded = eventMenu, onDismissRequest = { eventMenu = false }) {
                    events.forEach { event ->
                        DropdownMenuItem(
                            text = { Text("${event.title} • ${event.date}") },
                            onClick = { selectedEvent = event; eventMenu = false }
                        )
                    }
                }
            }

            selectedEvent?.let { event ->
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = if (event.attendanceEnabled) Color(0xFFE2F5EA) else Color(0xFFFFE9E7), shape = RoundedCornerShape(20.dp)) {
                        Text(if (event.attendanceEnabled) "ABSENSI AKTIF" else "ABSENSI DITUTUP", color = if (event.attendanceEnabled) Color(0xFF176B3A) else Color(0xFFAD3028), fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("${event.location} • ${event.startTime}", color = AttendanceMuted, fontSize = 12.sp)
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AttendanceTab.values().forEach { item ->
                    if (item != AttendanceTab.TAMU || isAdmin) {
                        val selected = tab == item
                        Surface(
                            modifier = Modifier.weight(1f).clickable { tab = item },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) AttendanceBlue else Color.White,
                            shadowElevation = if (selected) 2.dp else 0.dp
                        ) {
                            Text(item.label, color = if (selected) Color.White else AttendanceDark, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            if (loading) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AttendanceBlue) }
            } else if (events.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text("Belum ada acara. Buat acara terlebih dahulu melalui menu Acara Komunitas.", color = AttendanceMuted, textAlign = TextAlign.Center)
                }
            } else {
                when (tab) {
                    AttendanceTab.STATISTIK -> {
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 14.dp)) {
                            if (isAdmin) {
                                item {
                                    AttendanceStatCard("Persentase Kehadiran", "$percentage%", "Berdasarkan $present anggota hadir dari ${members.size} anggota aktif")
                                }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AttendanceStatCard("Total Anggota", members.size.toString(), "Anggota aktif", Modifier.weight(1f))
                                        AttendanceStatCard("Hadir", present.toString(), "Sudah mengisi", Modifier.weight(1f))
                                    }
                                }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AttendanceStatCard("Tidak Hadir", absent.toString(), "Mengisi tidak hadir", Modifier.weight(1f))
                                        AttendanceStatCard("Belum Isi", notFilled.toString(), "Belum mengirim", Modifier.weight(1f))
                                    }
                                }
                                item {
                                    Text("Ekspor dan Bagikan Rekap", color = AttendanceDark, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                                    Spacer(Modifier.height(8.dp))
                                    Button(onClick = { exportCsv() }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp)) {
                                        Text("REKAP EXCEL (CSV)", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(onClick = { exportPdf() }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp)) {
                                        Text("REKAP PDF", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Button(onClick = { shareText(makeSummary(), "Bagikan rekap ke WhatsApp Grup") }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16834A))) {
                                        Text("BAGIKAN WHATSAPP KE GRUP", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                item {
                                    val ownStatus = attendanceByMember[account.memberId]?.status ?: "BELUM ISI"
                                    AttendanceStatCard("Status Kehadiran Anda", ownStatus, "Untuk acara yang sedang dipilih")
                                }
                            }
                        }
                    }
                    AttendanceTab.ANGGOTA -> {
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 14.dp)) {
                            if (isAdmin) {
                                item { Text("Daftar seluruh anggota aktif PSJ", color = AttendanceMuted, fontSize = 13.sp) }
                                items(members) { member ->
                                    val status = attendanceByMember[member.id]?.status ?: "BELUM ISI"
                                    AttendancePersonRow(member.id, member.name, status)
                                }
                            } else {
                                item { Text("Status absensi pribadi", color = AttendanceMuted, fontSize = 13.sp) }
                                if (account.memberId.isNotBlank()) {
                                    item {
                                        AttendancePersonRow(
                                            account.memberId,
                                            account.displayName.ifBlank { account.memberId },
                                            attendanceByMember[account.memberId]?.status ?: "BELUM ISI"
                                        )
                                    }
                                } else {
                                    item { Text("ID anggota pada akun tidak ditemukan.", color = AttendanceMuted) }
                                }
                            }
                        }
                    }
                    AttendanceTab.TAMU -> {
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 14.dp)) {
                            item {
                                Text("Data tamu disimpan terpisah dari 42 anggota PSJ.", color = AttendanceMuted, fontSize = 13.sp)
                                Spacer(Modifier.height(6.dp))
                                Button(onClick = { showGuestForm = true }, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(12.dp)) {
                                    Text("+ TAMBAH TAMU / KOMUNITAS", fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.height(6.dp))
                                Text("Total tamu: ${guests.size} • Hadir: ${guests.count { it.status == "HADIR" }} • Tidak hadir: ${guests.count { it.status == "TIDAK HADIR" }}", color = AttendanceDark, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            items(guests) { guest ->
                                AttendancePersonRow("TAMU", guest.guestName, guest.status, guest.community)
                            }
                        }
                    }
                }
            }
            if (error.isNotBlank()) {
                Text(error, color = Color(0xFFB3261E), fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
            }
        }
    }

    if (showGuestForm) {
        AlertDialog(
            onDismissRequest = { if (!savingGuest) showGuestForm = false },
            title = { Text("Tambah Tamu / Komunitas", color = AttendanceDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(guestName, { guestName = it }, label = { Text("Nama Tamu") }, singleLine = true)
                    OutlinedTextField(guestCommunity, { guestCommunity = it }, label = { Text("Asal Komunitas") }, singleLine = true)
                    Text("Status Kehadiran", fontWeight = FontWeight.Bold, color = AttendanceDark)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("HADIR", "TIDAK HADIR").forEach { status ->
                            FilterChip(selected = guestStatus == status, onClick = { guestStatus = status }, label = { Text(status) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = !savingGuest, onClick = {
                    val event = selectedEvent ?: return@Button
                    savingGuest = true
                    scope.launch {
                        guestRepo.addGuest(event.id, guestName, guestCommunity, guestStatus)
                            .onSuccess {
                                guestName = ""; guestCommunity = ""; guestStatus = "HADIR"; showGuestForm = false
                                loadSelected(event)
                            }
                            .onFailure { error = it.message ?: "Gagal menyimpan tamu." }
                        savingGuest = false
                    }
                }) { Text(if (savingGuest) "Menyimpan..." else "Simpan Tamu") }
            },
            dismissButton = { TextButton(onClick = { showGuestForm = false }, enabled = !savingGuest) { Text("Batal") } }
        )
    }
}

@Composable
private fun AttendanceStatCard(title: String, value: String, subtitle: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxWidth(), color = Color.White, shape = RoundedCornerShape(14.dp), shadowElevation = 2.dp) {
        Column(Modifier.padding(14.dp)) {
            Text(title, color = AttendanceMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(5.dp))
            Text(value, color = AttendanceBlue, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, color = AttendanceMuted, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun AttendancePersonRow(id: String, name: String, status: String, detail: String = "") {
    val color = when (status) {
        "HADIR" -> Color(0xFF176B3A)
        "TIDAK HADIR" -> Color(0xFFAD3028)
        else -> Color(0xFF8A5A00)
    }
    Surface(color = Color.White, shape = RoundedCornerShape(12.dp), shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, color = AttendanceDark, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(if (detail.isBlank()) id else "$id • $detail", color = AttendanceMuted, fontSize = 12.sp)
            }
            Surface(color = color.copy(alpha = .10f), shape = RoundedCornerShape(20.dp)) {
                Text(status, color = color, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp))
            }
        }
    }
}
