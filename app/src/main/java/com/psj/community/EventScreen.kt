
package com.psj.community

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.psj.community.data.model.PSJEvent
import com.psj.community.data.model.PSJAttendance
import com.psj.community.data.model.UserAccount
import com.psj.community.data.repository.PSJEventRepository
import com.psj.community.data.repository.PSJAttendanceRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventScreen(
    account: UserAccount,
    onBack: () -> Unit
) {
    val eventRepo = remember { PSJEventRepository() }
    val attendanceRepo = remember { PSJAttendanceRepository() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val isAdmin = account.role == "admin" ||
            account.role == "super_admin"

    var events by remember { mutableStateOf(listOf<PSJEvent>()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }

    var showForm by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<PSJEvent?>(null) }
    var deleteEvent by remember { mutableStateOf<PSJEvent?>(null) }
    var detailEvent by remember { mutableStateOf<PSJEvent?>(null) }

    var saving by remember { mutableStateOf(false) }

    // Form acara
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var startTime by remember { mutableStateOf("") }
    var endTime by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var flyerUrl by remember { mutableStateOf("") }
    var selectedFlyerUri by remember { mutableStateOf<Uri?>(null) }
    val flyerPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> selectedFlyerUri = uri }
    var attendanceEnabled by remember { mutableStateOf(true) }

    // Form absensi
    var attendanceEvent by remember { mutableStateOf<PSJEvent?>(null) }
    var attendanceStatus by remember { mutableStateOf("HADIR") }
    var attendanceReason by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var attendanceError by remember { mutableStateOf("") }

    // Rekap absensi
    var recapEvent by remember { mutableStateOf<PSJEvent?>(null) }
    var attendanceList by remember {
        mutableStateOf(listOf<PSJAttendance>())
    }
    var loadingRecap by remember { mutableStateOf(false) }
    var recapError by remember { mutableStateOf("") }

    fun loadEvents() {
        scope.launch {
            loading = true
            error = ""

            eventRepo.getEvents()
                .onSuccess { events = it }
                .onFailure {
                    error = it.message ?: "Gagal mengambil data acara."
                }

            loading = false
        }
    }

    fun resetForm(event: PSJEvent? = null) {
        editingEvent = event
        title = event?.title ?: ""
        description = event?.description ?: ""
        date = event?.date ?: ""
        startTime = event?.startTime ?: ""
        endTime = event?.endTime ?: ""
        location = event?.location ?: ""
        flyerUrl = event?.flyerUrl ?: ""
        selectedFlyerUri = null
        attendanceEnabled = event?.attendanceEnabled ?: true
        showForm = true
    }

    fun loadRecap(event: PSJEvent) {
        if (!isAdmin) return

        recapEvent = event
        attendanceList = emptyList()
        recapError = ""

        scope.launch {
            loadingRecap = true

            attendanceRepo.getEventAttendance(event.id)
                .onSuccess {
                    attendanceList = it.sortedByDescending { row ->
                        row.submittedAt
                    }
                }
                .onFailure {
                    recapError = it.message ?: "Gagal memuat data absensi."
                }

            loadingRecap = false
        }
    }

    LaunchedEffect(Unit) {
        loadEvents()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFFF5F8))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {

        // HEADER
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) {
                Text("‹ Kembali")
            }

            Text(
                "ACARA KOMUNITAS",
                color = Color(0xFFF01868),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Spacer(Modifier.height(8.dp))

        Text(
            "Kelola jadwal dan kegiatan PSJ Community.",
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(Modifier.height(14.dp))

        if (isAdmin) {
            Button(
                onClick = { resetForm() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF01868))
            ) {
                Text("+ TAMBAH ACARA")
            }
            Spacer(Modifier.height(12.dp))
        }

        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { loadEvents() }) {
                Text("Coba lagi")
            }
        }

        if (loading) {
            Box(
                Modifier.fillMaxWidth().padding(30.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (events.isEmpty()) {
            Text(
                "Belum ada acara komunitas.",
                modifier = Modifier.padding(16.dp)
            )
        } else {

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(events, key = { it.id }) { event ->

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        elevation = CardDefaults.cardElevation(4.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF7DCE7))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp)
                        ) {

                            // FLYER
                            if (event.flyerUrl.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(175.dp)
                                        .background(
                                            MaterialTheme.colorScheme.surfaceVariant,
                                            RoundedCornerShape(10.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = event.flyerUrl,
                                        contentDescription = "Flyer ${event.title}",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(175.dp),
                                        contentScale = ContentScale.Fit
                                    )
                                }

                                Spacer(Modifier.height(12.dp))
                            }

                            Text(
                                event.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(Modifier.height(8.dp))

                            Text("Tanggal: ${event.date}")
                            Text("Waktu: ${event.startTime} - ${event.endTime}")
                            Text("Lokasi: ${event.location}")

                            if (event.description.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    event.description,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }

                            Spacer(Modifier.height(10.dp))

                            Text(
                                if (event.attendanceEnabled)
                                    "Absensi: DIBUKA"
                                else
                                    "Absensi: DITUTUP",
                                color = if (event.attendanceEnabled)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(Modifier.height(12.dp))

                            // DETAIL UNTUK SEMUA ANGGOTA
                            OutlinedButton(
                                onClick = { detailEvent = event },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("DETAIL ACARA")
                            }

                            Spacer(Modifier.height(6.dp))

                            // ABSENSI UNTUK ANGGOTA
                            Button(
                                onClick = {
                                    attendanceEvent = event
                                    attendanceStatus = "HADIR"
                                    attendanceReason = ""
                                    attendanceError = ""
                                },
                                enabled = event.attendanceEnabled &&
                                        account.memberId.isNotBlank(),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF01868))
                            ) {
                                Text("ISI ABSENSI")
                            }

                            if (account.memberId.isBlank()) {
                                Text(
                                    "ID anggota belum tersedia pada akun.",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            // KHUSUS ADMIN DAN SUPER ADMIN
                            if (isAdmin) {
                                Spacer(Modifier.height(10.dp))
                               Divider()
                                Spacer(Modifier.height(8.dp))

                                Button(
                                    onClick = { loadRecap(event) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF242024))
                                ) {
                                    Text("DATA ABSENSI ANGGOTA")
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    TextButton(
                                        onClick = { resetForm(event) }
                                    ) {
                                        Text("Edit")
                                    }

                                    TextButton(
                                        onClick = { deleteEvent = event }
                                    ) {
                                        Text(
                                            "Hapus",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // DETAIL ACARA
    detailEvent?.let { event ->
        AlertDialog(
            onDismissRequest = { detailEvent = null },
            title = { Text("Detail Acara") },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 430.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (event.flyerUrl.isNotBlank()) {
                        AsyncImage(
                            model = event.flyerUrl,
                            contentDescription = "Flyer acara",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(170.dp),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(Modifier.height(10.dp))
                    }

                    Text(
                        event.title,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Tanggal: ${event.date}")
                    Text("Waktu: ${event.startTime} - ${event.endTime}")
                    Text("Lokasi: ${event.location}")
                    Spacer(Modifier.height(10.dp))
                    Text("Deskripsi", fontWeight = FontWeight.Bold)
                    Text(event.description.ifBlank { "Tidak ada deskripsi." })
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (event.attendanceEnabled)
                            "Absensi: DIBUKA"
                        else
                            "Absensi: DITUTUP"
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { detailEvent = null }) {
                    Text("Tutup")
                }
            }
        )
    }

    // FORM ABSENSI
    attendanceEvent?.let { event ->
        AlertDialog(
            onDismissRequest = {
                if (!submitting) attendanceEvent = null
            },
            title = { Text("Isi Absensi") },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        event.title,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("ID Anggota: ${account.memberId}")
                    Text("Nama: ${account.displayName}")

                    Spacer(Modifier.height(14.dp))
                    Text("Status Kehadiran", fontWeight = FontWeight.Bold)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = attendanceStatus == "HADIR",
                            onClick = {
                                attendanceStatus = "HADIR"
                                attendanceReason = ""
                            }
                        )
                        Text("HADIR")
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = attendanceStatus == "TIDAK HADIR",
                            onClick = {
                                attendanceStatus = "TIDAK HADIR"
                            }
                        )
                        Text("TIDAK HADIR")
                    }

                    if (attendanceStatus == "TIDAK HADIR") {
                        OutlinedTextField(
                            value = attendanceReason,
                            onValueChange = { attendanceReason = it },
                            label = { Text("Alasan Tidak Hadir") },
                            modifier = Modifier.fillMaxWidth(),
                          maxLines = 4
                        )
                    }

                    if (attendanceError.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            attendanceError,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !submitting,
                    onClick = {
                        if (
                            attendanceStatus == "TIDAK HADIR" &&
                            attendanceReason.isBlank()
                        ) {
                            attendanceError = "Alasan tidak hadir wajib diisi."
                            return@Button
                        }

                        submitting = true
                        attendanceError = ""

                        val data = PSJAttendance(
                            eventId = event.id,
                            memberId = account.memberId,
                            memberName = account.displayName,
                            status = attendanceStatus,
                            reason = attendanceReason.trim()
                        )

                        scope.launch {
                            attendanceRepo.submitAttendance(data)
                                .onSuccess {
                                    attendanceEvent = null
                                }
                                .onFailure {
                                    attendanceError =
                                        it.message ?: "Gagal mengirim absensi."
                                }

                            submitting = false
                        }
                    }
                ) {
                    Text(if (submitting) "Mengirim..." else "KIRIM ABSENSI")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { attendanceEvent = null },
                    enabled = !submitting
                ) {
                    Text("Batal")
                }
            }
        )
    }

    // REKAP ABSENSI KHUSUS ADMIN
    recapEvent?.let { event ->

        val totalHadir = attendanceList.count { it.status == "HADIR" }
        val totalTidakHadir =
            attendanceList.count { it.status == "TIDAK HADIR" }

        AlertDialog(
            onDismissRequest = { recapEvent = null },
            title = { Text("DATA ABSENSI") },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 500.dp)
                        .fillMaxWidth()
                ) {
                    Text(
                        event.title,
                        fontWeight = FontWeight.Bold
                    )
                    Text("Tanggal: ${event.date}")

                    Spacer(Modifier.height(10.dp))

                    if (loadingRecap) {
                        Box(
                            Modifier.fillMaxWidth().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    } else if (recapError.isNotBlank()) {
                        Text(
                            recapError,
                            color = MaterialTheme.colorScheme.error
                        )
                        TextButton(onClick = { loadRecap(event) }) {
                            Text("Coba lagi")
                        }
                    } else {

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor =
                                    MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(
                                    "RINGKASAN ABSENSI",
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(6.dp))
                                Text("Total mengisi: ${attendanceList.size}")
                                Text(
                                    "HADIR: $totalHadir",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "TIDAK HADIR: $totalTidakHadir",
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Text("DAFTAR ANGGOTA", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))

                        if (attendanceList.isEmpty()) {
                            Text("Belum ada data absensi.")
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                verticalArrangement =
                                    Arrangement.spacedBy(8.dp)
                            ) {
                                items(
                                    attendanceList,
                                    key = { it.memberId }
                                ) { item ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(Modifier.padding(10.dp)) {
                                            Text(
                                                item.memberName.ifBlank {
                                                    "Nama tidak tersedia"
                                                },
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text("ID: ${item.memberId}")
                                            Text(
                                                "Status: ${item.status}",
                                                color = if (
                                                    item.status == "HADIR"
                                                ) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.error
                                                },
                                                fontWeight = FontWeight.Bold
                                            )

                                            if (
                                                item.status == "TIDAK HADIR" &&
                                                item.reason.isNotBlank()
                                            ) {
                                                Text("Alasan: ${item.reason}")
                                            }

                                            val waktu =
                                                if (item.submittedAt > 0L) {
                                                    SimpleDateFormat(
                                                        "dd MMM yyyy, HH:mm",
                                                        Locale("id", "ID")
                                                    ).format(
                                                        Date(item.submittedAt)
                                                    )
                                                } else {
                                                    "Tidak tersedia"
                                                }

                                            Text(
                                                "Waktu isi: $waktu",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { recapEvent = null }) {
                    Text("Tutup")
                }
            }
        )
    }

    // FORM TAMBAH / EDIT ACARA
    if (showForm) {
        AlertDialog(
            onDismissRequest = {
                if (!saving) showForm = false
            },
            title = {
                Text(if (editingEvent == null) "Tambah Acara" else "Edit Acara")
            },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Nama Acara") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Deskripsi") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it },
                        label = { Text("Tanggal (YYYY-MM-DD)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = { startTime = it },
                        label = { Text("Jam Mulai (HH:mm)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { endTime = it },
                        label = { Text("Jam Selesai (HH:mm)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = { Text("Lokasi") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("BANNER / POSTER ACARA", fontWeight = FontWeight.Bold)
                    Text(
                        "Pilih gambar langsung dari galeri HP. URL gambar tidak perlu diisi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val flyerPreview: Any? = selectedFlyerUri ?: flyerUrl.takeIf { it.isNotBlank() }
                    if (flyerPreview != null) {
                        AsyncImage(
                            model = flyerPreview,
                            contentDescription = "Preview banner acara",
                            modifier = Modifier.fillMaxWidth().height(160.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { flyerPicker.launch("image/*") },
                            modifier = Modifier.weight(1f),
                            enabled = !saving,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF01868))
                        ) {
                            Text(if (selectedFlyerUri != null || flyerUrl.isNotBlank()) "GANTI GAMBAR" else "PILIH DARI GALERI")
                        }
                        if (selectedFlyerUri != null || flyerUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = { selectedFlyerUri = null; flyerUrl = "" },
                                enabled = !saving
                            ) { Text("HAPUS") }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Buka Absensi",
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = attendanceEnabled,
                            onCheckedChange = { attendanceEnabled = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !saving,
                    onClick = {
                        if (
                            title.isBlank() ||
                            date.isBlank() ||
                            startTime.isBlank() ||
                            location.isBlank()
                        ) {
                            error =
                                "Nama, tanggal, jam mulai, dan lokasi wajib diisi."
                            return@Button
                        }

                        saving = true
                        val old = editingEvent
                        scope.launch {
                            try {
                                val finalFlyerUrl = selectedFlyerUri?.let { uri ->
                                    uploadEventFlyerToCloudinary(context, uri)
                                } ?: flyerUrl.trim()

                                val event = PSJEvent(
                                    id = old?.id ?: "",
                                    title = title.trim(),
                                    description = description.trim(),
                                    date = date.trim(),
                                    startTime = startTime.trim(),
                                    endTime = endTime.trim(),
                                    location = location.trim(),
                                    flyerUrl = finalFlyerUrl,
                                    attendanceEnabled = attendanceEnabled,
                                    createdBy = old?.createdBy
                                        ?: account.memberId.ifBlank { account.email }
                                )
                                val result = if (old == null) eventRepo.addEvent(event)
                                    else eventRepo.updateEvent(event)

                                result.onSuccess {
                                    flyerUrl = finalFlyerUrl
                                    selectedFlyerUri = null
                                    showForm = false
                                    error = ""
                                    loadEvents()
                                }.onFailure {
                                    error = it.message ?: "Gagal menyimpan acara."
                                }
                            } catch (e: Exception) {
                                error = e.localizedMessage ?: "Gagal mengunggah banner acara."
                            } finally {
                                saving = false
                            }
                        }
                    }
                ) {
                    Text(if (saving) "Menyimpan..." else "Simpan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showForm = false },
                    enabled = !saving
                ) {
                    Text("Batal")
                }
            }
        )
    }

    // HAPUS ACARA
    deleteEvent?.let { event ->
        AlertDialog(
            onDismissRequest = { deleteEvent = null },
            title = { Text("Hapus Acara?") },
            text = { Text("Acara '${event.title}' akan dihapus.") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            eventRepo.deleteEvent(event.id)
                                .onSuccess {
                                    deleteEvent = null
                                    loadEvents()
                                }
                                .onFailure {
                                    error =
                                        it.message ?: "Gagal menghapus acara."
                                    deleteEvent = null
                                }
                        }
                    }
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteEvent = null }) {
                    Text("Batal")
                }
            }
        )
    }
}


private suspend fun uploadEventFlyerToCloudinary(
    context: Context,
    imageUri: Uri
): String = withContext(Dispatchers.IO) {
    val cloudName = "c87qsnqe"
    val uploadPreset = "psj_flyer_unsigned"
    val boundary = "PSJUploadBoundary" + System.currentTimeMillis()
    val connection = (URL("https://api.cloudinary.com/v1_1/" + cloudName + "/image/upload")
        .openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        connectTimeout = 30000
        readTimeout = 60000
        setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary)
    }
    try {
        connection.outputStream.buffered().use { output ->
            fun writeText(name: String, value: String) {
                output.write(("--" + boundary + "\r\n").toByteArray())
                output.write(("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n").toByteArray())
                output.write(value.toByteArray())
                output.write("\r\n".toByteArray())
            }
            writeText("upload_preset", uploadPreset)
            val mimeType = context.contentResolver.getType(imageUri) ?: "image/jpeg"
            output.write(("--" + boundary + "\r\n").toByteArray())
            output.write("Content-Disposition: form-data; name=\"file\"; filename=\"psj_event_banner\"\r\n".toByteArray())
            output.write(("Content-Type: " + mimeType + "\r\n\r\n").toByteArray())
            context.contentResolver.openInputStream(imageUri)?.use { input ->
                input.copyTo(output)
            } ?: throw Exception("Gambar dari galeri tidak dapat dibaca.")
            output.write(("\r\n--" + boundary + "--\r\n").toByteArray())
        }
        val status = connection.responseCode
        val response = (if (status in 200..299) connection.inputStream else connection.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (status !in 200..299) {
            val detail = runCatching { JSONObject(response).optJSONObject("error")?.optString("message") }.getOrNull()
            throw Exception(detail?.takeIf { it.isNotBlank() } ?: "Upload banner gagal (HTTP " + status + ").")
        }
        JSONObject(response).optString("secure_url").takeIf { it.isNotBlank() }
            ?: throw Exception("Cloudinary tidak mengembalikan alamat gambar.")
    } finally {
        connection.disconnect()
    }
}
