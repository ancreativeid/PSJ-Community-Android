@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community

import android.net.Uri
import android.content.ContentResolver
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.remote.CloudinaryUploader
import com.psj.community.data.model.UserAccount
import kotlinx.coroutines.launch
import com.psj.community.data.model.PSJMemberProfile
import com.psj.community.data.repository.MemberRepository
import kotlinx.coroutines.tasks.await
import java.text.NumberFormat
import java.util.Locale

private const val KAS_DB_URL = "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
private const val KAS_SUPER_ADMIN_UID = "3PAhthNZ12V4c3kIIh2fN4DacYF3"
private const val KAS_ADMIN_UID = "UeCyjzZDMfee8abpngslBfnwRev2"
private val KasBlue = Color(0xFF0756A5)
private val KasBg = Color(0xFFEAF3FC)
private val KasDark = Color(0xFF172B4D)

private data class KasTransaction(
    val id: String = "", val category: String = "", val type: String = "",
    val amount: Long = 0L, val date: String = "", val note: String = "",
    val proofUrl: String = "", val proofPath: String = "",
    val createdAt: Long = 0L, val createdBy: String = "",
    val source: String = "INTERNAL", val payerId: String = "", val payerName: String = ""
)

private class KasRepository {
    private val root = FirebaseDatabase.getInstance(KAS_DB_URL).reference.child("kas")

    suspend fun load(category: String): List<KasTransaction> {
        val snap = root.child(category).child("transactions").get().await()
        return snap.children.mapNotNull { child ->
            val key = child.key ?: return@mapNotNull null
            child.getValue(KasTransaction::class.java)?.copy(id = key)
        }.sortedWith(compareBy<KasTransaction> { it.date.isBlank() }.thenBy { it.date }.thenBy { it.createdAt })
    }

    suspend fun add(row: KasTransaction): String {
        val ref = root.child(row.category).child("transactions").push()
        val id = ref.key ?: error("ID transaksi gagal dibuat.")
        ref.setValue(row.copy(id = id)).await()
        return id
    }

    suspend fun delete(row: KasTransaction) {
        root.child(row.category).child("transactions").child(row.id).removeValue().await()
    }

    suspend fun uploadProof(contentResolver: ContentResolver, uri: Uri): String {
        return CloudinaryUploader.uploadImage(contentResolver, uri)
    }

    suspend fun attachProof(row: KasTransaction, url: String) {
        root.child(row.category).child("transactions").child(row.id)
            .updateChildren(mapOf("proofUrl" to url, "proofPath" to "")).await()
    }

    suspend fun seedInitialData() {
        val anniversary = root.child("anniversary").child("transactions")
        val solidarity = root.child("solidaritas").child("transactions")
        if (!anniversary.get().await().exists()) {
            val i = anniversary.push()
            i.setValue(KasTransaction(id = i.key.orEmpty(), category = "anniversary", type = "PEMASUKAN", amount = 339050L, createdAt = System.currentTimeMillis())).await()
            val o = anniversary.push()
            o.setValue(KasTransaction(id = o.key.orEmpty(), category = "anniversary", type = "PENGELUARAN", amount = 50000L, date = "2026-11-19", note = "BERPATISIPASI PARA OJOL", createdAt = System.currentTimeMillis())).await()
        }
        if (!solidarity.get().await().exists()) {
            val i = solidarity.push()
            i.setValue(KasTransaction(id = i.key.orEmpty(), category = "solidaritas", type = "PEMASUKAN", amount = 800000L, createdAt = System.currentTimeMillis())).await()
            val o = solidarity.push()
            o.setValue(KasTransaction(id = o.key.orEmpty(), category = "solidaritas", type = "PENGELUARAN", amount = 500000L, note = "bantuan dari solidaritas", createdAt = System.currentTimeMillis())).await()
        }
    }
}

private fun kasRupiah(value: Long): String =
    NumberFormat.getCurrencyInstance(Locale("id", "ID")).format(value).replace(",00", "")

@Composable
fun KasDigitalScreen(account: UserAccount, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { KasRepository() }
    val memberRepo = remember { MemberRepository() }
    var members by remember { mutableStateOf<List<PSJMemberProfile>>(emptyList()) }
    var selectedPayerId by remember { mutableStateOf("") }
    var selectedPayerName by remember { mutableStateOf("") }
    var selectedSource by remember { mutableStateOf("INTERNAL") }
    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    // Pengelolaan Kas hanya untuk Super Admin dan Bendahara PSJ-006.
    // Admin lain dan anggota tetap memiliki akses baca sesuai Firebase Rules.
    val isSuperAdmin = uid == KAS_SUPER_ADMIN_UID ||
        account.role.trim().equals("super_admin", ignoreCase = true)
    val isTreasurer = account.memberId.equals("PSJ-006", ignoreCase = true) &&
        uid == KAS_ADMIN_UID
    val canManage = isSuperAdmin || isTreasurer
    val categories = listOf("bulanan" to "Bulanan", "anniversary" to "Anniversary", "solidaritas" to "Solidaritas")
    var category by remember { mutableStateOf("anniversary") }
    var rows by remember { mutableStateOf<List<KasTransaction>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var showSeedConfirm by remember { mutableStateOf(false) }
    var pendingProof by remember { mutableStateOf<KasTransaction?>(null) }
    var uploadingId by remember { mutableStateOf("") }
    var newProofUri by remember { mutableStateOf<Uri?>(null) }
    var savingNewTransaction by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            loading = true
            error = ""
            try { rows = repo.load(category) }
            catch (e: Exception) { error = e.localizedMessage ?: "Gagal membaca data Kas." }
            finally { loading = false }
        }
    }

    val addProofPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> newProofUri = uri }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val row = pendingProof
        if (uri != null && row != null) scope.launch {
            uploadingId = row.id
            try {
                val url = repo.uploadProof(context.contentResolver, uri)
                repo.attachProof(row, url)
                refresh()
            } catch (e: Exception) { error = "Unggah bukti gagal: ${e.localizedMessage}" }
            finally { uploadingId = ""; pendingProof = null }
        } else pendingProof = null
    }

    LaunchedEffect(category) { refresh() }
    LaunchedEffect(Unit) { memberRepo.getActiveMembers().onSuccess { members = it }.onFailure { error = it.localizedMessage ?: "Gagal memuat anggota." } }
    val income = rows.filter { it.type == "PEMASUKAN" }.sumOf { it.amount }
    val expense = rows.filter { it.type == "PENGELUARAN" }.sumOf { it.amount }
    val balance = income - expense

    Column(Modifier.fillMaxSize().background(KasBg)) {
        Row(Modifier.fillMaxWidth().background(KasBlue).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = Color.White, fontSize = 30.sp, modifier = Modifier.clickable { onBack() })
            Spacer(Modifier.width(12.dp))
            Column {
                Text("KAS DIGITAL PSJ", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text("Laporan pemasukan dan pengeluaran", color = Color.White, fontSize = 14.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.forEach { (key, title) ->
                FilterChip(selected = category == key, onClick = { category = key }, label = { Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) })
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("SALDO AKHIR " + categories.first { it.first == category }.second.uppercase(), color = KasDark, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(kasRupiah(balance), color = KasBlue, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column { Text("Pemasukan", color = Color(0xFF167044), fontSize = 14.sp, fontWeight = FontWeight.SemiBold); Text(kasRupiah(income), color = Color(0xFF12643D), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                        Column { Text("Pengeluaran", color = Color(0xFFB3261E), fontSize = 14.sp, fontWeight = FontWeight.SemiBold); Text(kasRupiah(expense), color = Color(0xFFB3261E), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("DAFTAR ANGGOTA PSJ", color = KasDark, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            LazyColumn(Modifier.heightIn(max = 240.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                items(members, key = { it.id }) { member ->
                    val paid = rows.filter { it.type == "PEMASUKAN" && it.payerId == member.id }.sumOf { it.amount }
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp)) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${member.id} • ${member.name}", color = KasDark, fontWeight = FontWeight.Bold)
                                Text("Terbayar: ${kasRupiah(paid)}", color = Color(0xFF12643D), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            }
                            if (canManage) Button(onClick = { selectedPayerId = member.id; selectedPayerName = member.name; selectedSource = "INTERNAL"; showAdd = true }) { Text("Isi Kas") }
                        }
                    }
                }
            }
            if (category != "bulanan") TextButton(onClick = { selectedPayerId = ""; selectedPayerName = ""; selectedSource = "EXTERNAL"; showAdd = true }) { Text("+ Tambah Donatur") }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("RIWAYAT TRANSAKSI", color = KasDark, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                if (canManage) TextButton(onClick = { showAdd = true }) { Text("+ Transaksi") }
            }
            if (canManage && category != "bulanan" && rows.isEmpty() && !loading) {
                OutlinedButton(onClick = { showSeedConfirm = true }, modifier = Modifier.fillMaxWidth()) { Text("Muat Data Awal PSJ") }
            }
            if (loading) Box(Modifier.fillMaxWidth().padding(25.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            if (error.isNotBlank()) Text(error, color = Color(0xFFB3261E), fontSize = 12.sp)
            if (!loading && rows.isEmpty()) Text("Belum ada data pemasukan atau pengeluaran.", color = KasDark, modifier = Modifier.padding(vertical = 18.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
                items(rows, key = { it.id }) { row ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(13.dp)) {
                        Column(Modifier.fillMaxWidth().padding(13.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(row.type, color = if (row.type == "PEMASUKAN") Color(0xFF12643D) else Color(0xFFD00000), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                Text(kasRupiah(row.amount), color = if (row.type == "PENGELUARAN") Color(0xFFD00000) else Color(0xFF12643D), fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                            }
                            Text(if (row.date.isBlank()) "Tanggal belum dicantumkan" else row.date, color = Color(0xFF344054), fontSize = 14.sp)
                            if (row.note.isNotBlank()) Text(row.note, color = Color(0xFF263238), fontSize = 15.sp)
                            if (row.proofUrl.isNotBlank()) {
                                TextButton(onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(row.proofUrl)))
                                    }.onFailure { error = "Tidak dapat membuka bukti transaksi." }
                                }) { Text("Lihat bukti transaksi", color = KasBlue, fontSize = 11.sp) }
                            } else if (row.type == "PENGELUARAN") {
                                Text("⚠ Bukti transaksi belum diunggah", color = Color(0xFFD00000), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            if (canManage) Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { pendingProof = row; picker.launch("image/*") }) { Text(if (uploadingId == row.id) "Mengunggah..." else "Pilih bukti galeri") }
                                TextButton(onClick = {
                                    scope.launch {
                                        try { repo.delete(row); refresh() }
                                        catch (e: Exception) { error = e.localizedMessage ?: "Gagal menghapus transaksi." }
                                    }
                                }) { Text("Hapus", color = Color(0xFFB3261E)) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var type by remember { mutableStateOf("PEMASUKAN") }
        var amount by remember { mutableStateOf("") }
        var date by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var dialogError by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!savingNewTransaction) { showAdd = false; newProofUri = null } },
            title = { Text("Tambah Transaksi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(type == "PEMASUKAN", { type = "PEMASUKAN" }, label = { Text("Pemasukan") })
                        FilterChip(type == "PENGELUARAN", { type = "PENGELUARAN" }, label = { Text("Pengeluaran") })
                    }
                    OutlinedTextField(amount, { amount = it.filter(Char::isDigit) }, label = { Text("Nominal (Rp)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(date, { date = it }, label = { Text("Tanggal (YYYY-MM-DD)") }, placeholder = { Text("Contoh: 2026-12-07") }, singleLine = true)
                    if (selectedSource == "EXTERNAL" && type == "PEMASUKAN") OutlinedTextField(note.substringBefore("|"), { note = it + "|" + note.substringAfter("|", "") }, label = { Text("Nama donatur") }, singleLine = true)
                    OutlinedTextField(if (selectedSource == "EXTERNAL" && type == "PEMASUKAN") note.substringAfter("|", "") else note, { value -> note = if (selectedSource == "EXTERNAL" && type == "PEMASUKAN") note.substringBefore("|") + "|" + value else value }, label = { Text("Keterangan") })
                    if (type == "PENGELUARAN") {
                        OutlinedButton(onClick = { addProofPicker.launch("image/*") }, modifier = Modifier.fillMaxWidth(), enabled = !savingNewTransaction) {
                            Text(if (newProofUri == null) "PILIH FOTO BUKTI TRANSAKSI *" else "GANTI FOTO BUKTI TRANSAKSI")
                        }
                        Text(if (newProofUri == null) "Wajib melampirkan foto bukti sebelum menyimpan pengeluaran." else "Foto bukti sudah dipilih.", color = if (newProofUri == null) Color(0xFFB3261E) else Color(0xFF167044), fontSize = 11.sp)
                    }
                    if (dialogError.isNotBlank()) Text(dialogError, color = Color.Red, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = amount.toLongOrNull()
                    if (value == null || value <= 0L) dialogError = "Nominal harus lebih dari Rp0."
                    else if (!date.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) dialogError = "Tanggal wajib diisi dengan format YYYY-MM-DD."
                    else if (type == "PENGELUARAN" && newProofUri == null) dialogError = "Bukti transaksi wajib diunggah untuk setiap pengeluaran."
                    else scope.launch {
                        savingNewTransaction = true
                        dialogError = ""
                        try {
                            val proofUrl = if (type == "PENGELUARAN") {
                                repo.uploadProof(context.contentResolver, newProofUri ?: error("Pilih foto bukti transaksi."))
                            } else ""
                            val donorName = if (selectedSource == "EXTERNAL") note.substringBefore("|").trim() else ""
                            val description = if (selectedSource == "EXTERNAL") note.substringAfter("|", "").trim() else note.trim()
                            repo.add(KasTransaction(category = category, type = type, amount = value, date = date, note = description, proofUrl = proofUrl, createdAt = System.currentTimeMillis(), createdBy = uid, source = selectedSource, payerId = selectedPayerId.ifBlank { if (donorName.isNotBlank()) "DONATUR-${System.currentTimeMillis()}" else "" }, payerName = if (selectedSource == "EXTERNAL") donorName else selectedPayerName))
                            showAdd = false
                            newProofUri = null
                            refresh()
                        } catch (e: Exception) { dialogError = e.localizedMessage ?: "Gagal menyimpan transaksi." }
                        finally { savingNewTransaction = false }
                    }
                }, enabled = !savingNewTransaction) { Text(if (savingNewTransaction) "Mengunggah..." else "Simpan") }
            },
            dismissButton = { TextButton(onClick = { if (!savingNewTransaction) { showAdd = false; newProofUri = null } }, enabled = !savingNewTransaction) { Text("Batal") } }
        )
    }

    if (showSeedConfirm) AlertDialog(
        onDismissRequest = { showSeedConfirm = false },
        title = { Text("Muat Data Awal") },
        text = { Text("Sistem akan menambahkan transaksi awal Anniversary dan Solidaritas sesuai data yang telah dikonfirmasi. Lanjutkan?") },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    try { repo.seedInitialData(); showSeedConfirm = false; refresh() }
                    catch (e: Exception) { error = e.localizedMessage ?: "Gagal memuat data awal."; showSeedConfirm = false }
                }
            }) { Text("Ya, Muat Data") }
        },
        dismissButton = { TextButton(onClick = { showSeedConfirm = false }) { Text("Batal") } }
    )
}
