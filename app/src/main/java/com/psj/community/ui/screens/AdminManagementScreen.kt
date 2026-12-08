@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.psj.community.data.model.UserAccount
import com.psj.community.data.repository.AdminManagementRepository
import kotlinx.coroutines.launch

private const val ADMIN_PANEL_SUPER_UID = "3PAhthNZ12V4c3kIIh2fN4DacYF3"
private val AdminBlue = Color(0xFF0756A5)
private val AdminLight = Color(0xFFEAF3FC)
private val AdminDark = Color(0xFF172B4D)

@Composable
fun AdminManagementScreen(account: UserAccount, onBack: () -> Unit) {
    val repository = remember { AdminManagementRepository() }
    val scope = rememberCoroutineScope()
    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    var members by remember { mutableStateOf(emptyList<com.psj.community.data.model.AdminManagedMember>()) }
    var loading by remember { mutableStateOf(true) }
    var workingId by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }
    var confirmMember by remember { mutableStateOf<com.psj.community.data.model.AdminManagedMember?>(null) }

    fun load() {
        scope.launch {
            loading = true
            error = ""
            repository.getMembers().fold(
                onSuccess = { members = it },
                onFailure = { error = it.message ?: "Gagal memuat daftar anggota." }
            )
            loading = false
        }
    }

    LaunchedEffect(uid) {
        if (uid == ADMIN_PANEL_SUPER_UID) load()
        else {
            error = "Akses hanya untuk akun Super Admin PSJ."
            loading = false
        }
    }

    // PSJ-006 adalah Admin khusus dan selalu dihitung dalam kuota,
    // tetapi hak Admin-nya tidak boleh dicabut dari layar ini.
    val adminCount = members.count { it.role.equals("admin", true) }
    Column(Modifier.fillMaxSize().background(AdminLight)) {
        Column(Modifier.fillMaxWidth().background(AdminBlue).padding(18.dp)) {
            Text("KELOLA ADMIN", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(5.dp))
            Text("Pengaturan hak akses pengurus • Maksimal 5 Admin", color = Color.White, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Text("Admin aktif: $adminCount / 5", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("KEMBALI") }
            Button(onClick = { load() }, enabled = !loading, modifier = Modifier.weight(1f)) { Text("MUAT ULANG") }
        }
        if (error.isNotBlank()) Text(error, color = Color(0xFFB3261E), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), textAlign = TextAlign.Center)
        if (info.isNotBlank()) Text(info, color = Color(0xFF167044), modifier = Modifier.fillMaxWidth().padding(12.dp), textAlign = TextAlign.Center)

        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            members.isEmpty() -> Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                Text("Belum ada data anggota aktif.", color = AdminDark, textAlign = TextAlign.Center)
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                items(members, key = { it.memberId }) { member ->
                    val isAdmin = member.role.equals("admin", true)
                    val isSuperAdmin = member.role.equals("super_admin", true)
                    val isProtectedAdmin = member.memberId.equals("PSJ-006", true)
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(member.name.ifBlank { "Nama belum tersedia" }, color = AdminDark, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(member.memberId, color = AdminBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    when {
                                        isSuperAdmin -> "SUPER ADMIN"
                                        isProtectedAdmin -> "ADMIN KHUSUS • TIDAK DAPAT DICABUT"
                                        isAdmin -> "ADMIN"
                                        else -> "ANGGOTA"
                                    },
                                    color = if (isAdmin || isSuperAdmin) Color(0xFF167044) else Color(0xFF52657D),
                                    fontSize = 11.sp
                                )
                            }
                            if (!isSuperAdmin && !isProtectedAdmin && member.active) {
                                if (isAdmin) {
                                    OutlinedButton(
                                        onClick = { confirmMember = member },
                                        enabled = workingId.isBlank()
                                    ) { Text("CABUT") }
                                } else {
                                    Button(
                                        onClick = { confirmMember = member },
                                        enabled = workingId.isBlank() && adminCount < 5
                                    ) { Text("JADIKAN ADMIN") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmMember?.let { selected ->
        val revoke = selected.role.equals("admin", true)
        AlertDialog(
            onDismissRequest = { if (workingId.isBlank()) confirmMember = null },
            title = { Text(if (revoke) "Cabut Hak Admin?" else "Jadikan Admin?") },
            text = { Text(if (revoke) "Hak Admin ${selected.memberId} akan dicabut. Akun dan data anggotanya tetap ada."
                else "${selected.name} (${selected.memberId}) akan diberi hak Admin. Login tetap menggunakan ID anggota dan password yang sama.") },
            confirmButton = {
                TextButton(enabled = workingId.isBlank(), onClick = {
                    scope.launch {
                        workingId = selected.memberId
                        error = ""
                        info = ""
                        repository.setAdmin(selected.memberId, !revoke).fold(
                            onSuccess = {
                                info = if (revoke) "Hak Admin ${selected.memberId} berhasil dicabut." else "${selected.memberId} berhasil dijadikan Admin."
                                confirmMember = null
                                load()
                            },
                            onFailure = { error = it.message ?: "Gagal memperbarui hak Admin." }
                        )
                        workingId = ""
                    }
                }) { Text(if (revoke) "CABUT HAK" else "SETUJUI") }
            },
            dismissButton = { TextButton(onClick = { confirmMember = null }, enabled = workingId.isBlank()) { Text("BATAL") }
            }
        )
    }
}
