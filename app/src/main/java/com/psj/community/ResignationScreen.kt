@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.psj.community.data.model.PSJResignation
import com.psj.community.data.model.UserAccount
import com.psj.community.data.repository.PSJResignationRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val RESIGN_SUPER_ADMIN_UID = "3PAhthNZ12V4c3kIIh2fN4DacYF3"

@Composable
fun ResignationScreen(
    account: UserAccount,
    onBack: () -> Unit
) {
    val repository = remember { PSJResignationRepository() }
    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    val isSuperAdmin = account.role.equals("super_admin", true) || uid == RESIGN_SUPER_ADMIN_UID
    val isAdmin = isSuperAdmin || account.role.equals("admin", true)
    val scope = rememberCoroutineScope()

    var requests by remember { mutableStateOf<List<PSJResignation>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var resignationDate by remember {
        mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()))
    }
    var noteTarget by remember { mutableStateOf<PSJResignation?>(null) }
    var reviewNote by remember { mutableStateOf("") }
    var reviewAction by remember { mutableStateOf("") }

    suspend fun reload() {
        loading = true
        repository.getResignations(account.memberId).fold(
            onSuccess = { items -> requests = items },
            onFailure = { message = "Gagal memuat data: ${it.message}" }
        )
        loading = false
    }

    LaunchedEffect(account.memberId, uid) { reload() }

    fun submit() {
        if (busy) return
        if (!isValidResignationDate(resignationDate)) {
            message = "Tanggal efektif tidak valid. Gunakan YYYY-MM-DD dan pilih hari ini atau tanggal mendatang."
            return
        }
        if (reason.trim().length < 5) {
            message = "Alasan pengunduran diri minimal 5 karakter."
            return
        }
        scope.launch {
            busy = true
            message = ""
            val item = PSJResignation(
                memberId = account.memberId,
                memberName = account.displayName,
                email = account.email,
                resignationDate = resignationDate.trim(),
                reason = reason.trim(),
                description = description.trim()
            )
            repository.submitResignation(item).fold(
                onSuccess = {
                    message = "Pengajuan berhasil dikirim dan menunggu verifikasi Admin PSJ."
                    reason = ""
                    description = ""
                    reload()
                },
                onFailure = { message = it.message ?: "Pengajuan gagal dikirim." }
            )
            busy = false
        }
    }

    fun process(item: PSJResignation, action: String, note: String) {
        if (busy) return
        scope.launch {
            busy = true
            message = ""
            val result = when (action) {
                "verify" -> repository.verifyByAdmin(item.id, true, note)
                "reject_admin" -> repository.verifyByAdmin(item.id, false, note)
                "approve_final" -> repository.decideBySuperAdmin(item.id, true, note)
                else -> repository.decideBySuperAdmin(item.id, false, note)
            }
            result.fold(
                onSuccess = {
                    message = when (action) {
                        "verify" -> "Pengajuan diteruskan kepada Super Admin."
                        "reject_admin" -> "Pengajuan ditolak oleh Admin."
                        "approve_final" -> "Pengunduran diri disetujui. Akun dinonaktifkan dan data anggota aktif dikeluarkan."
                        else -> "Pengajuan pengunduran diri ditolak."
                    }
                    reload()
                },
                onFailure = { message = it.message ?: "Gagal memproses pengajuan." }
            )
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onBack) { Text("← KEMBALI") }
            TextButton(enabled = !loading && !busy, onClick = { scope.launch { reload() } }) {
                Text("MUAT ULANG")
            }
        }
        Text("PENGUNDURAN DIRI", style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary)
        Text(
            if (isAdmin) "Verifikasi dan keputusan pengajuan anggota."
            else "Ajukan pengunduran diri dari keanggotaan PSJ.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(12.dp))
        if (!isAdmin) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("FORMULIR PENGUNDURAN DIRI", style = MaterialTheme.typography.titleMedium)
                    Text("ID Anggota: ${account.memberId}")
                    Text("Nama: ${account.displayName}")
                    OutlinedTextField(
                        value = resignationDate, onValueChange = { resignationDate = it },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Tanggal efektif (YYYY-MM-DD)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = reason, onValueChange = { reason = it },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Alasan pengunduran diri") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = description, onValueChange = { description = it },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Keterangan tambahan (opsional)") },
                        maxLines = 5
                    )
                    Button(
                        onClick = { submit() }, enabled = !busy && reason.trim().length >= 5 && isValidResignationDate(resignationDate),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (busy) "MENGIRIM..." else "KIRIM PENGAJUAN") }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (message.isNotBlank()) {
            Text(message, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
        }
        Text(if (isAdmin) "DAFTAR PENGAJUAN" else "RIWAYAT PENGAJUAN",
            style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        when {
            loading -> CircularProgressIndicator()
            requests.isEmpty() -> Text("Belum ada pengajuan pengunduran diri.")
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(requests, key = { it.id }) { item ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${item.memberId} • ${item.memberName}", style = MaterialTheme.typography.titleMedium)
                            Text("Tanggal efektif: ${item.resignationDate}")
                            Text("Alasan: ${item.reason}")
                            if (item.description.isNotBlank()) Text("Keterangan: ${item.description}")
                            Text("Status: ${statusLabel(item.status)}",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.titleSmall)
                            if (item.adminNote.isNotBlank()) Text("Catatan Admin: ${item.adminNote}")
                            if (item.superAdminNote.isNotBlank()) Text("Catatan Super Admin: ${item.superAdminNote}")
                            if (isAdmin && item.status == "pending_admin") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(enabled = !busy, onClick = {
                                        noteTarget = item; reviewAction = "verify"; reviewNote = ""
                                    }, modifier = Modifier.weight(1f)) { Text("TERUSKAN") }
                                    OutlinedButton(enabled = !busy, onClick = {
                                        noteTarget = item; reviewAction = "reject_admin"; reviewNote = ""
                                    }, modifier = Modifier.weight(1f)) { Text("TOLAK") }
                                }
                            }
                            if (isSuperAdmin && item.status == "pending_superadmin") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(enabled = !busy, onClick = {
                                        noteTarget = item; reviewAction = "approve_final"; reviewNote = ""
                                    }, modifier = Modifier.weight(1f)) { Text("SETUJUI AKHIR") }
                                    OutlinedButton(enabled = !busy, onClick = {
                                        noteTarget = item; reviewAction = "reject_final"; reviewNote = ""
                                    }, modifier = Modifier.weight(1f)) { Text("TOLAK") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val selected = noteTarget
    if (selected != null) {
        AlertDialog(
            onDismissRequest = { if (!busy) noteTarget = null },
            title = { Text("Konfirmasi proses pengajuan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Anggota: ${selected.memberId} • ${selected.memberName}")
                    OutlinedTextField(
                        value = reviewNote, onValueChange = { reviewNote = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Catatan (opsional)") }, maxLines = 4
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    val target = selected
                    val action = reviewAction
                    noteTarget = null
                    process(target, action, reviewNote.trim())
                }) { Text("KONFIRMASI") }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { noteTarget = null }) { Text("BATAL") }
            }
        )
    }
}

private fun isValidResignationDate(value: String): Boolean {
    return try {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val parsed = format.parse(value)
        parsed != null &&
            format.format(parsed) == value &&
            value >= SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    } catch (_: Exception) {
        false
    }
}

private fun statusLabel(status: String): String = when (status) {
    "pending_admin" -> "Menunggu Verifikasi Admin"
    "pending_superadmin" -> "Menunggu Keputusan Super Admin"
    "approved" -> "Disetujui"
    "rejected" -> "Ditolak"
    else -> status
}
