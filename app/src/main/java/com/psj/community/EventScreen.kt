package com.psj.community

import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.psj.community.data.model.PSJEvent
import com.psj.community.data.model.UserAccount
import com.psj.community.data.repository.PSJEventRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventScreen(
    account: UserAccount,
    onBack: () -> Unit
) {
    val repository = remember { PSJEventRepository() }
    val scope = rememberCoroutineScope()

    val isAdmin = account.role == "admin" ||
            account.role == "super_admin"

    var events by remember { mutableStateOf(listOf<PSJEvent>()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }

    var showForm by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<PSJEvent?>(null) }
    var deleteEvent by remember { mutableStateOf<PSJEvent?>(null) }
    var saving by remember { mutableStateOf(false) }

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var startTime by remember { mutableStateOf("") }
    var endTime by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var flyerUrl by remember { mutableStateOf("") }
    var attendanceEnabled by remember { mutableStateOf(true) }

    fun loadEvents() {
        scope.launch {
            loading = true
            error = ""

            val result = repository.getEvents()

            result.onSuccess {
                events = it
            }.onFailure {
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
        attendanceEnabled = event?.attendanceEnabled ?: true
        showForm = true
    }

    LaunchedEffect(Unit) {
        loadEvents()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) {
                Text("‹ Kembali")
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = "ACARA KOMUNITAS",
                style = MaterialTheme.typography.titleLarge
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Kelola jadwal dan kegiatan PSJ Community.",
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (isAdmin) {
            Button(
                onClick = { resetForm() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("+ TAMBAH ACARA")
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        if (error.isNotBlank()) {
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error
            )

            TextButton(onClick = { loadEvents() }) {
                Text("Coba lagi")
            }
        }

        if (loading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(30.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (events.isEmpty()) {
            Text(
                text = "Belum ada acara komunitas.",
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(events, key = { it.id }) { event ->

                    Card(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
    modifier = Modifier.padding(16.dp)
) {

    if (event.flyerUrl.isNotBlank()) {
        AsyncImage(
            model = event.flyerUrl,
            contentDescription = "Flyer ${event.title}",
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp),
            contentScale = ContentScale.Fit
        )

        Spacer(modifier = Modifier.height(12.dp))
    }

    Text(
        text = event.title,
                                style = MaterialTheme.typography.titleMedium
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Text("Tanggal: ${event.date}")
                            Text(
                                "Waktu: ${event.startTime} - ${event.endTime}"
                            )
                            Text("Lokasi: ${event.location}")

                            if (event.description.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(event.description)
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = if (event.attendanceEnabled)
                                    "Absensi: Dibuka"
                                else
                                    "Absensi: Ditutup"
                            )

                            if (isAdmin) {
                                Spacer(modifier = Modifier.height(12.dp))

                                Row {
                                    TextButton(
                                        onClick = {
                                            resetForm(event)
                                        }
                                    ) {
                                        Text("Edit")
                                    }

                                    TextButton(
                                        onClick = {
                                            deleteEvent = event
                                        }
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

    if (showForm) {
        AlertDialog(
            onDismissRequest = {
                if (!saving) showForm = false
            },
            title = {
                Text(
                    if (editingEvent == null)
                        "Tambah Acara"
                    else
                        "Edit Acara"
                )
            },
            text = {
                Column(
    modifier = Modifier
        .heightIn(max = 480.dp)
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

                    OutlinedTextField(
                        value = flyerUrl,
                        onValueChange = { flyerUrl = it },
                        label = { Text("Link Flyer (opsional)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Buka Absensi",
                            modifier = Modifier.weight(1f)
                        )

                        Switch(
                            checked = attendanceEnabled,
                            onCheckedChange = {
                                attendanceEnabled = it
                            }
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
                            error = "Nama, tanggal, jam mulai, dan lokasi wajib diisi."
                            return@Button
                        }

                        saving = true

                        val old = editingEvent

                        val event = PSJEvent(
                            id = old?.id ?: "",
                            title = title.trim(),
                            description = description.trim(),
                            date = date.trim(),
                            startTime = startTime.trim(),
                            endTime = endTime.trim(),
                            location = location.trim(),
                            flyerUrl = flyerUrl.trim(),
                            attendanceEnabled = attendanceEnabled,
                            createdBy = old?.createdBy
                                ?: account.memberId.ifBlank { account.email }
                        )

                        scope.launch {
                            val result = if (old == null) {
                                repository.addEvent(event)
                            } else {
                                repository.updateEvent(event)
                            }

                            result.onSuccess {
                                showForm = false
                                error = ""
                                loadEvents()
                            }.onFailure {
                                error = it.message ?: "Gagal menyimpan acara."
                            }

                            saving = false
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

    deleteEvent?.let { event ->
        AlertDialog(
            onDismissRequest = { deleteEvent = null },
            title = { Text("Hapus Acara?") },
            text = {
                Text("Acara '${event.title}' akan dihapus.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val result = repository.deleteEvent(event.id)

                            result.onSuccess {
                                deleteEvent = null
                                loadEvents()
                            }.onFailure {
                                error = it.message ?: "Gagal menghapus acara."
                                deleteEvent = null
                            }
                        }
                    }
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteEvent = null }
                ) {
                    Text("Batal")
                }
            }
        )
    }
}
