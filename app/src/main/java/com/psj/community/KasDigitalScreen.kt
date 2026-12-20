@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community

import android.net.Uri
import android.content.ContentResolver
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.repository.PSJNotificationApi
import com.psj.community.data.remote.CloudinaryUploader
import com.psj.community.data.model.UserAccount
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.tasks.await
import java.text.NumberFormat
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale

private const val KAS_DB_URL = "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
private const val KAS_SUPER_ADMIN_UID = "3PAhthNZ12V4c3kIIh2fN4DacYF3"
private const val KAS_ADMIN_UID = "UeCyjzZDMfee8abpngslBfnwRev2"
private val KasBlue = Color(0xFFF01868)
private val KasBg = Color(0xFFFFF5F8)
private val KasDark = Color(0xFF171317)

private data class KasTransaction(
    val id: String = "", val category: String = "", val type: String = "",
    val amount: Long = 0L, val date: String = "", val note: String = "",
    val proofUrl: String = "", val proofPath: String = "",
    val memberId: String = "", val memberName: String = "",
    val createdAt: Long = 0L, val createdBy: String = "",
    val internalLoanId: String = "", val internalRepaymentId: String = ""
)

private fun KasTransaction.isInternalFundTransaction(): Boolean {
    val normalizedNote = note.trim().uppercase(Locale.ROOT)
    return internalLoanId.isNotBlank() || internalRepaymentId.isNotBlank() ||
        normalizedNote.startsWith("PEMINJAMAN DANA INTERNAL") ||
        normalizedNote.startsWith("PENGEMBALIAN DANA INTERNAL")
}

private data class KasMember(val id: String, val name: String)

private class KasRepository {
    private val root = FirebaseDatabase.getInstance(KAS_DB_URL).reference.child("kas")

    suspend fun load(category: String): List<KasTransaction> {
        val snap = root.child(category).child("transactions").get().await()
        return snap.children.mapNotNull { child ->
            val key = child.key ?: return@mapNotNull null
            val deletedAt = child.child("deletedAt").getValue(Long::class.java)
                ?: child.child("deletedAt").getValue(Double::class.java)?.toLong() ?: 0L
            if (deletedAt > 0L) return@mapNotNull null

            // Baca setiap field langsung dari snapshot agar transaksi lama tetap tampil
            // meskipun ada field tambahan atau format nominal yang berbeda di Firebase.
            val amount = child.child("amount").getValue(Long::class.java)
                ?: child.child("amount").getValue(Double::class.java)?.toLong()
                ?: child.child("amount").getValue(String::class.java)?.toLongOrNull()
                ?: 0L
            val createdAt = child.child("createdAt").getValue(Long::class.java)
                ?: child.child("createdAt").getValue(Double::class.java)?.toLong()
                ?: 0L

            KasTransaction(
                id = key,
                category = child.child("category").getValue(String::class.java) ?: category,
                type = child.child("type").getValue(String::class.java).orEmpty().uppercase(Locale.ROOT),
                amount = amount,
                date = child.child("date").getValue(String::class.java).orEmpty(),
                note = child.child("note").getValue(String::class.java).orEmpty(),
                proofUrl = child.child("proofUrl").getValue(String::class.java).orEmpty(),
                proofPath = child.child("proofPath").getValue(String::class.java).orEmpty(),
                memberId = child.child("memberId").getValue(String::class.java).orEmpty(),
                memberName = child.child("memberName").getValue(String::class.java).orEmpty(),
                createdAt = createdAt,
                createdBy = child.child("createdBy").getValue(String::class.java).orEmpty(),
                internalLoanId = child.child("internalLoanId").getValue(String::class.java).orEmpty(),
                internalRepaymentId = child.child("internalRepaymentId").getValue(String::class.java).orEmpty()
            )
        }.sortedWith(compareBy<KasTransaction> { it.date.isBlank() }.thenBy { it.date }.thenBy { it.createdAt })
    }

    suspend fun loadActiveMembers(): List<KasMember> {
        val snapshot = FirebaseDatabase.getInstance(KAS_DB_URL).reference
            .child("members").child("active").get().await()
        return snapshot.children.mapNotNull { child ->
            val id = child.key ?: return@mapNotNull null
            if (!id.matches(Regex("PSJ-\\d{3}"))) return@mapNotNull null
            val name = listOf("nama", "namaLengkap", "name")
                .firstNotNullOfOrNull { key -> child.child(key).getValue(String::class.java)?.trim()?.takeIf { it.isNotBlank() } }
                ?: id
            KasMember(id, name)
        }.sortedBy { it.id.substringAfter("-").toIntOrNull() ?: Int.MAX_VALUE }
    }
    private suspend fun notifyKasChange(row: KasTransaction, action: String, eventKey: String) {
        // Catatan kas bersifat terbatas: Admin menerima pemberitahuan administrasi,
        // sedangkan anggota hanya menerima pemberitahuan atas transaksinya sendiri.
        runCatching {
            PSJNotificationApi.dispatch(
                title = "Pembaruan KAS ${row.category.uppercase()}",
                message = "${row.type}: $action.",
                type = "kas", targetMenu = "Kas Digital", audience = "admins",
                eventKey = "$eventKey-admins"
            )
        }
        if (row.memberId.matches(Regex("PSJ-\\d{3}"))) {
            runCatching {
                PSJNotificationApi.dispatch(
                    title = "Pembaruan KAS ${row.category.uppercase()}",
                    message = "Ada $action pada catatan KAS Anda.",
                    type = "kas", targetMenu = "Kas Digital", audience = "member",
                    eventKey = "$eventKey-${row.memberId}", targetMemberId = row.memberId
                )
            }
        }
    }

    suspend fun add(row: KasTransaction, transactionId: String): String {
        require(transactionId.isNotBlank()) { "ID transaksi tidak valid." }
        require(row.category in listOf("bulanan", "anniversary", "solidaritas")) { "Kategori kas tidak valid." }
        val ref = root.child(row.category).child("transactions").child(transactionId)
        // Gunakan ID yang sama saat retry agar transaksi tidak tercatat dua kali.
        ref.setValue(row.copy(id = transactionId)).await()
        notifyKasChange(row, "transaksi baru dicatat", "kas-${row.category}-$transactionId")
        return transactionId
    }

    suspend fun delete(row: KasTransaction) {
        require(row.category in listOf("bulanan", "anniversary", "solidaritas")) { "Kategori kas tidak valid." }
        val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
        require(uid == KAS_ADMIN_UID) { "Hanya Bendahara PSJ-006 yang dapat mengarsipkan transaksi." }
        val now = System.currentTimeMillis()
        val auditId = root.child("audit_log").push().key ?: error("ID audit gagal dibuat.")
        suspendCancellableCoroutine<Unit> { continuation ->
            var validationError: String? = null
            root.runTransaction(object : Transaction.Handler {
                override fun doTransaction(currentData: MutableData): Transaction.Result {
                    validationError = null
                    return try {
                        val transaction = currentData.child(row.category).child("transactions").child(row.id)
                        require(transaction.value != null) { "Transaksi tidak ditemukan." }
                        val deletedAt = when (val value = transaction.child("deletedAt").value) {
                            is Number -> value.toLong()
                            is String -> value.toLongOrNull() ?: 0L
                            else -> 0L
                        }
                        require(deletedAt == 0L) { "Transaksi ini sudah diarsipkan." }
                        val originalData = transaction.value
                        transaction.child("deletedAt").value = now
                        transaction.child("deletedBy").value = uid
                        transaction.child("deletionAction").value = "ARCHIVED"
                        currentData.child("audit_log").child(auditId).value = mapOf(
                            "id" to auditId, "action" to "KAS_TRANSACTION_ARCHIVED",
                            "category" to row.category, "transactionId" to row.id,
                            "type" to row.type, "amount" to row.amount, "date" to row.date,
                            "note" to row.note, "originalCreatedAt" to row.createdAt,
                            "originalCreatedBy" to row.createdBy,
                            "originalData" to originalData,
                            "deletedAt" to now, "deletedBy" to uid
                        )
                        Transaction.success(currentData)
                    } catch (e: Exception) {
                        validationError = e.message
                        Transaction.abort()
                    }
                }

                override fun onComplete(error: DatabaseError?, committed: Boolean, currentData: com.google.firebase.database.DataSnapshot?) {
                    if (!continuation.isActive) return
                    when {
                        error != null -> continuation.resumeWithException(error.toException())
                        committed -> continuation.resume(Unit)
                        else -> continuation.resumeWithException(IllegalStateException(validationError ?: "Arsip transaksi dibatalkan."))
                    }
                }
            }, false)
        }
        notifyKasChange(row, "transaksi diarsipkan", "kas-archived-${row.category}-${row.id}-$now")
    }

    suspend fun uploadProof(contentResolver: ContentResolver, uri: Uri): String {
        return CloudinaryUploader.uploadImage(contentResolver, uri)
    }

    suspend fun attachProof(row: KasTransaction, url: String) {
        root.child(row.category).child("transactions").child(row.id)
            .updateChildren(mapOf("proofUrl" to url, "proofPath" to "")).await()
        notifyKasChange(row, "bukti transaksi diperbarui", "kas-proof-${row.category}-${row.id}-${url.hashCode()}")
    }


}

private fun isValidKasDate(value: String): Boolean {
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    val position = ParsePosition(0)
    val parsed = format.parse(value, position)
    return parsed != null && position.index == value.length && format.format(parsed) == value
}

private fun kasRupiah(value: Long): String =
    NumberFormat.getCurrencyInstance(Locale("id", "ID")).format(value).replace(",00", "")

@Composable
fun KasDigitalScreen(account: UserAccount, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { KasRepository() }
    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    // Hak tambah, edit, hapus, dan unggah bukti hanya untuk Bendahara PSJ-006.
    // Super Admin, admin lain, dan anggota lainnya hanya dapat melihat data.
    val isTreasurer = account.memberId.equals("PSJ-006", ignoreCase = true) &&
        uid == KAS_ADMIN_UID
    val canManage = isTreasurer
    // Super Admin and PSJ-006 may see Dana Internal-linked Kas transactions.
    // Other accounts retain normal Kas totals but do not receive private ledger rows.
    val canViewInternalTransactions = isTreasurer || uid == KAS_SUPER_ADMIN_UID
    var showInternal by remember { mutableStateOf(false) }
    if (showInternal) {
        KasInternalScreen(account = account, onBack = { showInternal = false })
        return
    }
    val categories = listOf("bulanan" to "Bulanan", "anniversary" to "Anniversary", "solidaritas" to "Solidaritas")
    var category by remember { mutableStateOf("anniversary") }
    var rows by remember { mutableStateOf<List<KasTransaction>>(emptyList()) }
    var activeMembers by remember { mutableStateOf<List<KasMember>>(emptyList()) }
    var memberLoadError by remember { mutableStateOf("") }
    var showMemberPicker by remember { mutableStateOf(false) }
    var selectedMember by remember { mutableStateOf<KasMember?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var pendingProof by remember { mutableStateOf<KasTransaction?>(null) }
    var uploadingId by remember { mutableStateOf("") }
    var newProofUri by remember { mutableStateOf<Uri?>(null) }
    var savingNewTransaction by remember { mutableStateOf(false) }
    var pendingKasTransactionId by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<KasTransaction?>(null) }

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

    LaunchedEffect(Unit) {
        try { activeMembers = repo.loadActiveMembers() }
        catch (e: Exception) { memberLoadError = e.localizedMessage ?: "Gagal memuat data anggota aktif." }
    }

    // Jangan pernah menghapus riwayat transaksi secara otomatis saat layar dibuka.
    // Riwayat kas yang sudah ada harus tetap utuh; reset hanya boleh melalui
    // prosedur migrasi manual yang disetujui dan diverifikasi terpisah.
    LaunchedEffect(category) {
        refresh()
    }
    val income = rows.filter { it.type == "PEMASUKAN" }.sumOf { it.amount }
    val expense = rows.filter { it.type == "PENGELUARAN" }.sumOf { it.amount }
    val balance = income - expense
    val visibleRows = if (canViewInternalTransactions) rows else rows.filterNot { it.isInternalFundTransaction() }

    Column(Modifier.fillMaxSize().background(KasBg)) {
        Row(Modifier.fillMaxWidth().background(KasBlue).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = Color.White, fontSize = 30.sp, modifier = Modifier.clickable { onBack() })
            Spacer(Modifier.width(12.dp))
            Column {
                Text("KAS DIGITAL PSJ", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                Text("Laporan pemasukan dan pengeluaran", color = Color.White, fontSize = 11.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.forEach { (key, title) ->
                FilterChip(selected = category == key, onClick = { category = key }, label = { Text(title, fontSize = 11.sp) })
            }
            if (isTreasurer) {
                FilterChip(
                    selected = false,
                    onClick = { showInternal = true },
                    label = { Text("Dana Internal", fontSize = 11.sp) }
                )
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("SALDO AKHIR " + categories.first { it.first == category }.second.uppercase(), color = KasDark, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(kasRupiah(balance), color = KasBlue, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column { Text("Pemasukan", color = Color(0xFF167044), fontSize = 11.sp); Text(kasRupiah(income), color = KasDark, fontWeight = FontWeight.Bold) }
                        Column { Text("Pengeluaran", color = Color(0xFFB3261E), fontSize = 11.sp); Text(kasRupiah(expense), color = KasDark, fontWeight = FontWeight.Bold) }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("RIWAYAT TRANSAKSI", color = KasDark, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                if (canManage) TextButton(onClick = { showAdd = true }) { Text("+ Transaksi") }
            }
            if (loading) Box(Modifier.fillMaxWidth().padding(25.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            if (error.isNotBlank()) Text(error, color = Color(0xFFB3261E), fontSize = 12.sp)
            if (!loading && visibleRows.isEmpty()) Text("Belum ada riwayat transaksi yang dapat ditampilkan.", color = KasDark, modifier = Modifier.padding(vertical = 18.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
                items(visibleRows, key = { it.id }) { row ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(13.dp)) {
                        Column(Modifier.fillMaxWidth().padding(13.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(row.type, color = if (row.type == "PEMASUKAN") Color(0xFF167044) else Color(0xFFB3261E), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(kasRupiah(row.amount), color = KasDark, fontWeight = FontWeight.ExtraBold)
                            }
                            Text(if (row.date.isBlank()) "Tanggal belum dicantumkan" else row.date, color = KasDark, fontSize = 12.sp)
                            Text(if (row.memberName.isNotBlank()) "Anggota: " + row.memberName + if (row.memberId.isNotBlank()) " (" + row.memberId + ")" else "" else "Anggota: belum dicatat", color = KasDark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            if (row.note.isNotBlank()) Text(row.note, color = KasDark, fontSize = 13.sp)
                            if (row.proofUrl.isNotBlank()) {
                                TextButton(onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(row.proofUrl)))
                                    }.onFailure { error = "Tidak dapat membuka bukti transaksi." }
                                }) { Text("Lihat bukti transaksi", color = KasBlue, fontSize = 11.sp) }
                            } else if (row.type == "PENGELUARAN") {
                                Text("⚠ Bukti transaksi belum diunggah", color = Color(0xFFB3261E), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            if (canManage) Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { pendingProof = row; picker.launch("image/*") }) { Text(if (uploadingId == row.id) "Mengunggah..." else "Pilih bukti galeri") }
                                TextButton(onClick = { pendingDelete = row }) { Text("Hapus", color = Color(0xFFB3261E)) }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { row ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Konfirmasi Hapus Transaksi") },
            text = { Text("Transaksi ${row.type.lowercase(Locale.ROOT)} sebesar ${kasRupiah(row.amount)} pada ${row.date} akan diarsipkan dan tidak lagi dihitung pada saldo. Riwayat aslinya tetap disimpan untuk audit.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try { repo.delete(row); pendingDelete = null; refresh() }
                        catch (e: Exception) { error = e.localizedMessage ?: "Gagal menghapus transaksi."; pendingDelete = null }
                    }
                }) { Text("Ya, Arsipkan", color = Color(0xFFB3261E)) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Batal") } }
        )
    }

    if (showAdd) {
        var type by remember { mutableStateOf("PEMASUKAN") }
        var amount by remember { mutableStateOf("") }
        var date by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var allFriendMode by remember { mutableStateOf(false) }
        var friendName by remember { mutableStateOf("") }
        var dialogError by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!savingNewTransaction) { showAdd = false; newProofUri = null; pendingKasTransactionId = "" } },
            title = { Text("Tambah Transaksi") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(type == "PEMASUKAN", { type = "PEMASUKAN" }, label = { Text("Pemasukan") })
                        FilterChip(type == "PENGELUARAN", { type = "PENGELUARAN" }, label = { Text("Pengeluaran") })
                    }
                    if (type == "PEMASUKAN") {
                        if (category == "anniversary" || category == "solidaritas") {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(selected = !allFriendMode, onClick = { allFriendMode = false; friendName = "" }, label = { Text("Anggota PSJ") })
                                FilterChip(selected = allFriendMode, onClick = { allFriendMode = true; selectedMember = null }, label = { Text("All Friends PSJ") })
                            }
                        }
                        if (allFriendMode && (category == "anniversary" || category == "solidaritas")) {
                            OutlinedTextField(friendName, { friendName = it }, label = { Text("Nama penyumbang All Friends PSJ") }, singleLine = true)
                        } else {
                            OutlinedButton(onClick = { showMemberPicker = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(selectedMember?.let { "Anggota: " + it.name + " (" + it.id + ")" } ?: "PILIH NAMA ANGGOTA *")
                            }
                            if (memberLoadError.isNotBlank()) Text(memberLoadError, color = Color(0xFFB3261E), fontSize = 11.sp)
                            else Text("Data diambil dari anggota aktif PSJ.", color = KasDark, fontSize = 11.sp)
                        }
                    }
                    OutlinedTextField(amount, { amount = it.filter(Char::isDigit) }, label = { Text("Nominal (Rp)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(date, { date = it }, label = { Text("Tanggal (YYYY-MM-DD)") }, placeholder = { Text("Contoh: 2026-12-07") }, singleLine = true)
                    OutlinedTextField(note, { note = it }, label = { Text("Catatan") })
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
                    else if (!isValidKasDate(date)) dialogError = "Tanggal tidak valid. Gunakan tanggal kalender yang benar dengan format YYYY-MM-DD."
                    else if (type == "PEMASUKAN" && !allFriendMode && selectedMember == null) dialogError = "Pilih nama anggota terlebih dahulu."
                    else if (type == "PEMASUKAN" && allFriendMode && friendName.isBlank()) dialogError = "Nama penyumbang All Friends PSJ wajib diisi."
                    else if (type == "PENGELUARAN" && newProofUri == null) dialogError = "Bukti transaksi wajib diunggah untuk setiap pengeluaran."
                    else scope.launch {
                        savingNewTransaction = true
                        dialogError = ""
                        try {
                            val proofUrl = if (type == "PENGELUARAN") {
                                repo.uploadProof(context.contentResolver, newProofUri ?: error("Pilih foto bukti transaksi."))
                            } else ""
                            if (pendingKasTransactionId.isBlank()) {
                                pendingKasTransactionId = FirebaseDatabase.getInstance(KAS_DB_URL).reference
                                    .child("kas").child(category).child("transactions").push().key
                                    ?: error("ID transaksi gagal dibuat.")
                            }
                            repo.add(
                                KasTransaction(
                                    category = category, type = type, amount = value, date = date,
                                    note = note.trim(), proofUrl = proofUrl,
                                    memberId = selectedMember?.id.orEmpty(),
                                    memberName = selectedMember?.name ?: if (allFriendMode) friendName.trim() else "",
                                    createdAt = System.currentTimeMillis(), createdBy = uid
                                ),
                                pendingKasTransactionId
                            )
                            pendingKasTransactionId = ""
                            showAdd = false
                            newProofUri = null
                            refresh()
                        } catch (e: Exception) { dialogError = e.localizedMessage ?: "Gagal menyimpan transaksi." }
                        finally { savingNewTransaction = false }
                    }
                }, enabled = !savingNewTransaction) { Text(if (savingNewTransaction) "Mengunggah..." else "Simpan") }
            },
            dismissButton = { TextButton(onClick = { if (!savingNewTransaction) { showAdd = false; newProofUri = null; pendingKasTransactionId = "" } }, enabled = !savingNewTransaction) { Text("Batal") } }
        )
    }
    if (showMemberPicker) {
        AlertDialog(
            onDismissRequest = { showMemberPicker = false },
            title = { Text("Pilih Anggota Aktif PSJ") },
            text = {
                if (activeMembers.isEmpty()) {
                    Text(if (memberLoadError.isNotBlank()) memberLoadError else "Memuat data anggota aktif...")
                } else {
                    LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(activeMembers, key = { it.id }) { member ->
                            TextButton(onClick = { selectedMember = member; showMemberPicker = false }, modifier = Modifier.fillMaxWidth()) {
                                Text(member.id + " • " + member.name, modifier = Modifier.fillMaxWidth(), color = KasDark)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMemberPicker = false }) { Text("Tutup") } }
        )
    }
}
