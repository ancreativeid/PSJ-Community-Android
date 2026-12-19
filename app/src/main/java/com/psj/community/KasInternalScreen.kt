@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.psj.community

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.auth.FirebaseAuth
import com.psj.community.data.model.UserAccount
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.tasks.await
import java.text.NumberFormat
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val INTERNAL_DB_URL = "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
private const val INTERNAL_TREASURER_UID = "UeCyjzZDMfee8abpngslBfnwRev2"
private const val INTERNAL_SUPER_ADMIN_UID = "3PAhthNZ12V4c3kIIh2fN4DacYF3"
private val InternalPink = Color(0xFFF01868)
private val InternalBg = Color(0xFFFFF5F8)
private val InternalDark = Color(0xFF171317)

private data class InternalMember(val id: String, val name: String)
private data class InternalLoan(
    val id: String, val memberId: String, val memberName: String, val source: String,
    val amount: Long, val remaining: Long, val date: String, val note: String, val status: String
)
private fun isValidInternalDate(value: String): Boolean {
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    val position = ParsePosition(0)
    val parsed = format.parse(value, position)
    return parsed != null && position.index == value.length && format.format(parsed) == value
}

private fun internalMoney(v: Long) = NumberFormat.getCurrencyInstance(Locale("id", "ID")).format(v).replace(",00", "")
private fun sourceLabel(s: String) = when (s) {
    "bulanan" -> "Kas Bulanan"
    "anniversary" -> "Kas Anniversary"
    else -> "Kas Solidaritas"
}
private fun memberField(s: DataSnapshot, vararg keys: String): String {
    keys.forEach { key -> s.child(key).getValue(String::class.java)?.trim()?.takeIf { it.isNotBlank() }?.let { return it } }
    return ""
}

private class InternalFundRepository {
    private val root = FirebaseDatabase.getInstance(INTERNAL_DB_URL).reference
    private val kasRoot = root.child("kas")

    suspend fun members(): List<InternalMember> {
        val s = root.child("members").child("active").get().await()
        return s.children.mapNotNull { c ->
            val id = c.key ?: return@mapNotNull null
            if (!id.matches(Regex("PSJ-\\d{3}"))) return@mapNotNull null
            InternalMember(id, memberField(c, "nama", "namaLengkap", "name").ifBlank { id })
        }.sortedBy { it.id.substringAfter("-").toIntOrNull() ?: Int.MAX_VALUE }
    }

    suspend fun balance(source: String): Long {
        val s = root.child("kas").child(source).child("transactions").get().await()
        var income = 0L
        var expense = 0L
        s.children.forEach { c ->
            val deletedAt = c.child("deletedAt").getValue(Long::class.java)
                ?: c.child("deletedAt").getValue(Double::class.java)?.toLong() ?: 0L
            if (deletedAt > 0L) return@forEach
            val n = c.child("amount").getValue(Long::class.java)
                ?: c.child("amount").getValue(Double::class.java)?.toLong()
                ?: c.child("amount").getValue(String::class.java)?.toLongOrNull() ?: 0L
            when (c.child("type").getValue(String::class.java).orEmpty().uppercase(Locale.ROOT)) {
                "PEMASUKAN" -> income += n
                "PENGELUARAN" -> expense += n
            }
        }
        return income - expense
    }

    suspend fun loans(): List<InternalLoan> {
        val s = root.child("kas").child("dana_internal").child("loans").get().await()
        return s.children.mapNotNull { c ->
            val id = c.key ?: return@mapNotNull null
            fun number(k: String) = c.child(k).getValue(Long::class.java)
                ?: c.child(k).getValue(Double::class.java)?.toLong() ?: 0L
            InternalLoan(id, c.child("memberId").getValue(String::class.java).orEmpty(),
                c.child("memberName").getValue(String::class.java).orEmpty(),
                c.child("source").getValue(String::class.java).orEmpty(), number("amount"),
                number("remainingAmount"), c.child("date").getValue(String::class.java).orEmpty(),
                c.child("note").getValue(String::class.java).orEmpty(),
                c.child("status").getValue(String::class.java).orEmpty())
        }.sortedByDescending { it.date }
    }

    suspend fun publicBalance(): Long? {
        val value = root.child("kas").child("dana_internal").child("public_summary")
            .child("remainingBalance").get().await().value
        return when (value) {
            is Number -> value.toLong()
            is String -> value.toLongOrNull()
            else -> null
        }
    }

    suspend fun syncPublicBalance() {
        // Only PSJ-006 and Super Admin call this. It publishes one aggregate balance,
        // never loan names, amounts, repayments, or the private loan list.
        atomicKasUpdate { /* atomicKasUpdate recalculates public_summary from current ledgers */ }
    }

    private fun MutableData.longValue(key: String): Long {
        return when (val value = child(key).value) {
            is Number -> value.toLong()
            is String -> value.toLongOrNull() ?: 0L
            else -> 0L
        }
    }

    private fun MutableData.activeBalance(source: String): Long {
        val transactions = child(source).child("transactions")
        var income = 0L
        var expense = 0L
        transactions.children.forEach { row ->
            val deletedAt = when (val value = row.child("deletedAt").value) {
                is Number -> value.toLong()
                is String -> value.toLongOrNull() ?: 0L
                else -> 0L
            }
            if (deletedAt > 0L) return@forEach
            val amount = when (val value = row.child("amount").value) {
                is Number -> value.toLong()
                is String -> value.toLongOrNull() ?: 0L
                else -> 0L
            }
            when (row.child("type").value?.toString()?.uppercase(Locale.ROOT)) {
                "PEMASUKAN" -> income += amount
                "PENGELUARAN" -> expense += amount
            }
        }
        return income - expense
    }

    // Run at the shared /kas parent so balance checks and paired ledger writes commit atomically.
    private suspend fun atomicKasUpdate(change: (MutableData) -> Unit) {
        suspendCancellableCoroutine<Unit> { continuation ->
            var validationError: String? = null
            kasRoot.runTransaction(object : Transaction.Handler {
                override fun doTransaction(currentData: MutableData): Transaction.Result {
                    validationError = null
                    return try {
                        change(currentData)
                        val finalBalance = listOf("bulanan", "anniversary", "solidaritas")
                            .sumOf { currentData.activeBalance(it) }
                        currentData.child("dana_internal").child("public_summary").value = mapOf(
                            "remainingBalance" to finalBalance,
                            "updatedAt" to System.currentTimeMillis()
                        )
                        Transaction.success(currentData)
                    } catch (e: Exception) {
                        validationError = e.message
                        Transaction.abort()
                    }
                }

                override fun onComplete(error: DatabaseError?, committed: Boolean, currentData: DataSnapshot?) {
                    if (!continuation.isActive) return
                    when {
                        error != null -> continuation.resumeWithException(error.toException())
                        committed -> continuation.resume(Unit)
                        else -> continuation.resumeWithException(
                            IllegalStateException(validationError ?: "Data berubah atau transaksi dibatalkan. Muat ulang lalu coba kembali.")
                        )
                    }
                }
            }, false)
        }
    }

    suspend fun createLoan(member: InternalMember, source: String, amount: Long, date: String, note: String, uid: String) {
        require(source in listOf("bulanan", "anniversary", "solidaritas")) { "Sumber dana tidak valid." }
        require(amount > 0L) { "Nominal pinjaman harus lebih dari Rp0." }
        val loanId = kasRoot.child("dana_internal").child("loans").push().key ?: error("ID pinjaman gagal dibuat.")
        val txId = kasRoot.child(source).child("transactions").push().key ?: error("ID transaksi gagal dibuat.")
        val now = System.currentTimeMillis()

        atomicKasUpdate { kas ->
            val available = kas.activeBalance(source)
            require(amount <= available) {
                "Saldo " + sourceLabel(source) + " tidak mencukupi. Tersedia " + internalMoney(available)
            }
            val loans = kas.child("dana_internal").child("loans")
            require(loans.child(loanId).value == null) { "ID pinjaman sudah digunakan. Silakan coba kembali." }
            val transactions = kas.child(source).child("transactions")
            require(transactions.child(txId).value == null) { "ID transaksi sudah digunakan. Silakan coba kembali." }

            loans.child(loanId).value = mapOf(
                "id" to loanId, "memberId" to member.id, "memberName" to member.name,
                "source" to source, "amount" to amount, "remainingAmount" to amount,
                "date" to date, "note" to note, "status" to "BELUM LUNAS",
                "createdAt" to now, "createdBy" to uid
            )
            transactions.child(txId).value = mapOf(
                "id" to txId, "category" to source, "type" to "PENGELUARAN", "amount" to amount,
                "date" to date, "note" to ("PEMINJAMAN DANA INTERNAL - " + member.id + " / " + member.name + if (note.isBlank()) "" else " - " + note),
                "createdAt" to now, "createdBy" to uid, "internalLoanId" to loanId
            )
        }
    }

    suspend fun repay(loan: InternalLoan, amount: Long, date: String, uid: String) {
        require(amount > 0L) { "Nominal pengembalian harus lebih dari Rp0." }
        val loanRef = kasRoot.child("dana_internal").child("loans").child(loan.id)
        val repaymentId = loanRef.child("repayments").push().key ?: error("ID pengembalian gagal dibuat.")
        val txId = kasRoot.child(loan.source).child("transactions").push().key ?: error("ID transaksi gagal dibuat.")
        val now = System.currentTimeMillis()

        atomicKasUpdate { kas ->
            val currentLoan = kas.child("dana_internal").child("loans").child(loan.id)
            require(currentLoan.value != null) { "Data pinjaman tidak ditemukan." }
            val source = currentLoan.child("source").value?.toString().orEmpty()
            require(source in listOf("bulanan", "anniversary", "solidaritas")) { "Sumber dana pinjaman tidak valid." }
            val latestRemaining = currentLoan.longValue("remainingAmount")
            require(latestRemaining > 0L) { "Pinjaman ini sudah lunas." }
            require(amount <= latestRemaining) {
                "Sisa pinjaman berubah. Sisa terbaru: " + internalMoney(latestRemaining) + ". Muat ulang data."
            }
            val remaining = latestRemaining - amount
            val transactions = kas.child(source).child("transactions")
            require(transactions.child(txId).value == null) { "ID transaksi sudah digunakan. Silakan coba kembali." }
            require(currentLoan.child("repayments").child(repaymentId).value == null) { "ID pengembalian sudah digunakan. Silakan coba kembali." }

            currentLoan.child("remainingAmount").value = remaining
            currentLoan.child("status").value = if (remaining == 0L) "LUNAS" else "BELUM LUNAS"
            currentLoan.child("updatedAt").value = now
            currentLoan.child("repayments").child(repaymentId).value = mapOf(
                "id" to repaymentId, "amount" to amount, "date" to date, "createdAt" to now, "createdBy" to uid
            )
            transactions.child(txId).value = mapOf(
                "id" to txId, "category" to source, "type" to "PEMASUKAN", "amount" to amount,
                "date" to date, "note" to ("PENGEMBALIAN DANA INTERNAL - " + loan.memberId + " / " + loan.memberName),
                "createdAt" to now, "createdBy" to uid, "internalLoanId" to loan.id, "internalRepaymentId" to repaymentId
            )
        }
    }
}

@Composable
fun KasInternalScreen(account: UserAccount, onBack: () -> Unit) {
    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    val isAuthorized = (uid == INTERNAL_TREASURER_UID && account.memberId.equals("PSJ-006", true)) ||
        uid == INTERNAL_SUPER_ADMIN_UID
    val repo = remember { InternalFundRepository() }
    val scope = rememberCoroutineScope()
    var members by remember { mutableStateOf<List<InternalMember>>(emptyList()) }
    var loans by remember { mutableStateOf<List<InternalLoan>>(emptyList()) }
    var balances by remember { mutableStateOf(mapOf("bulanan" to 0L, "anniversary" to 0L, "solidaritas" to 0L)) }
    var publicBalance by remember { mutableStateOf<Long?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var addOpen by remember { mutableStateOf(false) }
    var memberPicker by remember { mutableStateOf(false) }
    var selectedMember by remember { mutableStateOf<InternalMember?>(null) }
    var repayLoan by remember { mutableStateOf<InternalLoan?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            loading = true
            error = ""
            try {
                if (isAuthorized) {
                    repo.syncPublicBalance()
                    members = repo.members()
                    loans = repo.loans()
                    balances = listOf("bulanan", "anniversary", "solidaritas").associateWith { repo.balance(it) }
                    publicBalance = balances.values.sum()
                } else {
                    // Public accounts read only one aggregate value, never the private ledger.
                    publicBalance = repo.publicBalance()
                }
            } catch (e: Exception) { error = e.localizedMessage ?: "Gagal memuat data Dana Internal." }
            finally { loading = false }
        }
    }
    LaunchedEffect(Unit) { refresh() }

    Column(Modifier.fillMaxSize().background(InternalBg)) {
        Row(Modifier.fillMaxWidth().background(InternalPink).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = Color.White, fontSize = 30.sp, modifier = Modifier.clickable { onBack() })
            Spacer(Modifier.width(12.dp))
            Column {
                Text("DANA INTERNAL PSJ", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text(if (isAuthorized) "Pengelolaan khusus Bendahara dan Super Admin" else "Informasi saldo akhir Dana Internal", color = Color.White, fontSize = 11.sp)
            }
        }
        if (!isAuthorized) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Top) {
                Spacer(Modifier.height(28.dp))
                Text("SISA SALDO AKHIR DANA INTERNAL", color = InternalDark, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(12.dp))
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("TOTAL SALDO TERSEDIA", color = Color(0xFF665D64), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        when {
                            loading -> CircularProgressIndicator(color = InternalPink)
                            error.isNotBlank() -> Text(error, color = Color(0xFFB3261E), fontSize = 12.sp)
                            publicBalance == null -> Text("Saldo akhir sedang disiapkan Bendahara.", color = InternalDark, fontSize = 12.sp)
                            else -> Text(internalMoney(publicBalance ?: 0L), color = InternalPink, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Rincian transaksi dan peminjaman hanya dapat diakses Bendahara PSJ-006 dan Super Admin.", color = Color(0xFF665D64), fontSize = 11.sp)
            }
        } else {
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Spacer(Modifier.height(12.dp))
                Text("SALDO TERSEDIA PER SUMBER", color = InternalDark, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                listOf("bulanan", "anniversary", "solidaritas").forEach { source ->
                    Card(Modifier.fillMaxWidth().padding(top = 7.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(sourceLabel(source), color = InternalDark, fontWeight = FontWeight.SemiBold)
                            Text(internalMoney(balances[source] ?: 0L), color = InternalPink, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
                Card(Modifier.fillMaxWidth().padding(top = 8.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFFFE6EE))) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("SISA SALDO AKHIR", color = InternalDark, fontWeight = FontWeight.ExtraBold)
                        Text(internalMoney(publicBalance ?: 0L), color = InternalPink, fontWeight = FontWeight.ExtraBold)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 15.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("RIWAYAT PEMINJAMAN", color = InternalDark, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    Button(onClick = { selectedMember = null; addOpen = true }, colors = ButtonDefaults.buttonColors(containerColor = InternalPink)) { Text("+ Pinjam") }
                }
                if (loading) Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = InternalPink) }
                if (error.isNotBlank()) Text(error, color = Color(0xFFB3261E), fontSize = 12.sp)
                if (!loading && loans.isEmpty()) Text("Belum ada catatan peminjaman Dana Internal.", color = InternalDark, modifier = Modifier.padding(vertical = 15.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
                    items(loans, key = { it.id }) { loan ->
                        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(13.dp)) {
                            Column(Modifier.fillMaxWidth().padding(13.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(loan.memberName, color = InternalDark, fontWeight = FontWeight.Bold)
                                    Text(loan.status, color = if (loan.remaining == 0L) Color(0xFF167044) else Color(0xFFB7791F), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(loan.memberId + " • " + sourceLabel(loan.source) + " • " + loan.date, color = Color(0xFF665D64), fontSize = 11.sp)
                                Text("Pinjaman: " + internalMoney(loan.amount), color = InternalDark, fontSize = 12.sp)
                                Text("Sisa: " + internalMoney(loan.remaining), color = InternalPink, fontWeight = FontWeight.ExtraBold)
                                if (loan.note.isNotBlank()) Text(loan.note, color = InternalDark, fontSize = 12.sp)
                                if (loan.remaining > 0L) TextButton(onClick = { repayLoan = loan }) { Text("Catat Pengembalian", color = InternalPink) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (addOpen) {
        var source by remember { mutableStateOf("bulanan") }
        var sourceMenu by remember { mutableStateOf(false) }
        var amount by remember { mutableStateOf("") }
        var date by remember { mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())) }
        var note by remember { mutableStateOf("") }
        var formError by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!busy) addOpen = false },
            title = { Text("Peminjaman Dana Internal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { memberPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(selectedMember?.let { it.id + " - " + it.name } ?: "Pilih anggota")
                    }
                    Box {
                        OutlinedButton(onClick = { sourceMenu = true }, modifier = Modifier.fillMaxWidth()) { Text(sourceLabel(source)) }
                        DropdownMenu(expanded = sourceMenu, onDismissRequest = { sourceMenu = false }) {
                            listOf("bulanan", "anniversary", "solidaritas").forEach { s ->
                                DropdownMenuItem(text = { Text(sourceLabel(s)) }, onClick = { source = s; sourceMenu = false })
                            }
                        }
                    }
                    Text("Saldo tersedia: " + internalMoney(balances[source] ?: 0L), color = InternalPink, fontSize = 11.sp)
                    OutlinedTextField(amount, { amount = it.filter(Char::isDigit) }, label = { Text("Nominal pinjaman (Rp)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(date, { date = it }, label = { Text("Tanggal (YYYY-MM-DD)") }, singleLine = true)
                    OutlinedTextField(note, { note = it }, label = { Text("Keperluan / keterangan") })
                    if (formError.isNotBlank()) Text(formError, color = Color.Red, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    val value = amount.toLongOrNull()
                    when {
                        selectedMember == null -> formError = "Pilih anggota terlebih dahulu."
                        value == null || value <= 0L -> formError = "Nominal harus lebih dari Rp0."
                        !isValidInternalDate(date) -> formError = "Tanggal tidak valid. Gunakan tanggal kalender yang benar dengan format YYYY-MM-DD."
                        else -> scope.launch {
                            busy = true
                            try { repo.createLoan(selectedMember!!, source, value, date, note.trim(), uid); addOpen = false; refresh() }
                            catch (e: Exception) { formError = e.localizedMessage ?: "Gagal menyimpan pinjaman." }
                            finally { busy = false }
                        }
                    }
                }) { Text(if (busy) "Menyimpan..." else "Simpan Pinjaman") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { addOpen = false }) { Text("Batal") } }
        )
    }

    if (memberPicker) AlertDialog(
        onDismissRequest = { memberPicker = false },
        title = { Text("Pilih Anggota Aktif") },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(members, key = { it.id }) { m ->
                    Column(Modifier.fillMaxWidth().clickable { selectedMember = m; memberPicker = false }.padding(10.dp)) {
                        Text(m.name, color = InternalDark, fontWeight = FontWeight.Bold)
                        Text(m.id, color = Color(0xFF665D64), fontSize = 11.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { memberPicker = false }) { Text("Tutup") } }
    )

    repayLoan?.let { loan ->
        var amount by remember(loan.id) { mutableStateOf("") }
        var date by remember(loan.id) { mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())) }
        var formError by remember(loan.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!busy) repayLoan = null },
            title = { Text("Pengembalian Dana Internal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(loan.memberName + " • " + loan.memberId, color = InternalDark)
                    Text("Sisa pinjaman: " + internalMoney(loan.remaining), color = InternalPink, fontWeight = FontWeight.Bold)
                    OutlinedTextField(amount, { amount = it.filter(Char::isDigit) }, label = { Text("Nominal pengembalian (Rp)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(date, { date = it }, label = { Text("Tanggal (YYYY-MM-DD)") }, singleLine = true)
                    if (formError.isNotBlank()) Text(formError, color = Color.Red, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    val value = amount.toLongOrNull()
                    if (value == null || value <= 0L || value > loan.remaining) formError = "Masukkan nominal maksimal " + internalMoney(loan.remaining)
                    else if (!isValidInternalDate(date)) formError = "Tanggal tidak valid. Gunakan tanggal kalender yang benar dengan format YYYY-MM-DD."
                    else scope.launch {
                        busy = true
                        try { repo.repay(loan, value, date, uid); repayLoan = null; refresh() }
                        catch (e: Exception) { formError = e.localizedMessage ?: "Gagal mencatat pengembalian." }
                        finally { busy = false }
                    }
                }) { Text(if (busy) "Menyimpan..." else "Simpan Pengembalian") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { repayLoan = null }) { Text("Batal") } }
        )
    }
}
