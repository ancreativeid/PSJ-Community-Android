@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community

import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.UserAccount
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val KASBON_DB_URL = "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
private const val KASBON_ADMIN_UID = "UeCyjzZDMfee8abpngslBfnwRev2"
private val KasbonPink = Color(0xFFE6005C)
private val KasbonBg = Color(0xFFFFF4F7)
private val KasbonInk = Color(0xFF262129)
private val KasbonMuted = Color(0xFF625B65)

private data class KasbonEntry(
    val id: String = "",
    val category: String = "",
    val type: String = "",
    val amount: Long = 0L,
    val date: String = "",
    val note: String = "",
    val createdAt: Long = 0L,
    val createdBy: String = "",
    val publicTransactionId: String = ""
)

private fun kasbonRupiah(value: Long): String =
    NumberFormat.getCurrencyInstance(Locale("id", "ID")).format(value).replace(",00", "")

private class KasbonRepository {
    private val root = FirebaseDatabase.getInstance(KASBON_DB_URL).reference

    suspend fun loadPrivateEntries(): List<KasbonEntry> {
        val snap = root.child("kasbon_pribadi").child("transactions").get().await()
        return snap.children.mapNotNull { child ->
            val key = child.key ?: return@mapNotNull null
            child.getValue(KasbonEntry::class.java)?.copy(id = key)
        }.sortedByDescending { it.createdAt }
    }

    suspend fun loadPublicBalance(category: String): Long {
        val snap = root.child("kas").child(category).child("transactions").get().await()
        var income = 0L
        var expense = 0L
        snap.children.forEach { row ->
            val type = row.child("type").getValue(String::class.java).orEmpty()
            val amount = row.child("amount").getValue(Long::class.java)
                ?: row.child("amount").getValue(Double::class.java)?.toLong()
                ?: 0L
            when (type.uppercase(Locale.ROOT)) {
                "PEMASUKAN" -> income += amount
                "PENGELUARAN" -> expense += amount
            }
        }
        return income - expense
    }

    suspend fun addEntry(category: String, type: String, amount: Long, date: String, note: String, uid: String) {
        require(category in setOf("bulanan", "anniversary", "solidaritas")) { "Sumber kas tidak valid." }
        require(type in setOf("PEMASUKAN", "PENGELUARAN")) { "Jenis transaksi tidak valid." }
        require(amount > 0L) { "Nominal harus lebih dari Rp0." }
        if (type == "PENGELUARAN") {
            val balance = loadPublicBalance(category)
            require(amount <= balance) { "Saldo kas tidak mencukupi. Saldo tersedia: ${kasbonRupiah(balance)}" }
        }

        val publicRef = root.child("kas").child(category).child("transactions").push()
        val privateRef = root.child("kasbon_pribadi").child("transactions").push()
        val publicId = publicRef.key ?: error("ID transaksi kas gagal dibuat.")
        val privateId = privateRef.key ?: error("ID catatan KASBON gagal dibuat.")
        val now = System.currentTimeMillis()

        // Transaksi publik hanya mencatat arus kas generik. Tidak ada kata/label KASBON
        // maupun keterangan pribadi yang ditampilkan kepada anggota.
        val publicRow = mapOf(
            "id" to publicId,
            "category" to category,
            "type" to type,
            "amount" to amount,
            "date" to date,
            "note" to if (type == "PENGELUARAN") "Pengeluaran kas" else "Pemasukan kas",
            "proofUrl" to "",
            "proofPath" to "",
            "createdAt" to now,
            "createdBy" to uid,
            "source" to "INTERNAL",
            "payerId" to "",
            "payerName" to ""
        )
        val privateRow = mapOf(
            "id" to privateId,
            "category" to category,
            "type" to type,
            "amount" to amount,
            "date" to date,
            "note" to note,
            "createdAt" to now,
            "createdBy" to uid,
            "publicTransactionId" to publicId
        )

        // Satu multi-location update: transaksi kas dan catatan privat tersimpan bersama.
        root.updateChildren(
            mapOf(
                "kas/$category/transactions/$publicId" to publicRow,
                "kasbon_pribadi/transactions/$privateId" to privateRow
            )
        ).await()
    }
}

@Composable
fun DanaInternalPSJScreen(account: UserAccount, onBack: () -> Unit) {
    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    val authorized = uid == KASBON_ADMIN_UID &&
        account.memberId.equals("PSJ-006", ignoreCase = true) &&
        account.role.equals("admin", ignoreCase = true) &&
        account.status.equals("active", ignoreCase = true)
    if (!authorized) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val scope = rememberCoroutineScope()
    val repo = remember { KasbonRepository() }
    val categories = listOf("bulanan" to "Bulanan", "anniversary" to "Anniversary", "solidaritas" to "Solidaritas")
    var category by remember { mutableStateOf("bulanan") }
    var entries by remember { mutableStateOf<List<KasbonEntry>>(emptyList()) }
    var publicBalance by remember { mutableStateOf(0L) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            loading = true
            error = ""
            try {
                entries = repo.loadPrivateEntries()
                publicBalance = repo.loadPublicBalance(category)
            } catch (e: Exception) {
                error = e.localizedMessage ?: "Gagal memuat data dana."
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(category) { refresh() }
    val categoryEntries = entries.filter { it.category == category }
    val taken = categoryEntries.filter { it.type == "PENGELUARAN" }.sumOf { it.amount }
    val returned = categoryEntries.filter { it.type == "PEMASUKAN" }.sumOf { it.amount }
    val outstanding = (taken - returned).coerceAtLeast(0L)

    Column(Modifier.fillMaxSize().background(KasbonBg)) {
        Row(
            Modifier.fillMaxWidth().background(KasbonPink).padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("‹", color = Color.White, fontSize = 30.sp, modifier = Modifier.padding(end = 12.dp))
            Column(Modifier.weight(1f)) {
                Text("DANA INTERNAL PSJ", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("Pengelolaan dana khusus PSJ-006", color = Color.White, fontSize = 12.sp)
            }
            TextButton(onClick = onBack) { Text("KEMBALI", color = Color.White, fontWeight = FontWeight.Bold) }
        }

        Column(Modifier.weight(1f).padding(14.dp)) {
            Text("PILIH SUMBER DANA", color = KasbonInk, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                categories.forEach { (key, label) ->
                    FilterChip(
                        selected = category == key,
                        onClick = { category = key },
                        label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("SALDO KAS TERSEDIA", color = KasbonMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(kasbonRupiah(publicBalance), color = KasbonPink, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Total pengeluaran", color = KasbonMuted, fontSize = 11.sp)
                            Text(kasbonRupiah(taken), color = Color(0xFFB3261E), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Total pemasukan", color = KasbonMuted, fontSize = 11.sp)
                            Text(kasbonRupiah(returned), color = Color(0xFF167044), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Divider()
                    Spacer(Modifier.height(8.dp))
                    Text("SALDO BERSIH DANA", color = KasbonInk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(kasbonRupiah(outstanding), color = KasbonPink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { showAdd = true },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = KasbonPink),
                shape = RoundedCornerShape(14.dp)
            ) { Text("＋ TAMBAH PEMASUKAN / PENGELUARAN", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(12.dp))
            Text("RIWAYAT TRANSAKSI", color = KasbonInk, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            if (loading) Box(Modifier.fillMaxWidth().padding(22.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = KasbonPink) }
            if (error.isNotBlank()) Text(error, color = Color(0xFFB3261E), fontSize = 12.sp)
            if (!loading && categoryEntries.isEmpty()) Text("Belum ada transaksi untuk sumber dana ini.", color = KasbonMuted, modifier = Modifier.padding(vertical = 18.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(categoryEntries, key = { it.id }) { entry ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(13.dp)) {
                        Column(Modifier.fillMaxWidth().padding(13.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(entry.type, color = if (entry.type == "PENGELUARAN") Color(0xFFB3261E) else Color(0xFF167044), fontWeight = FontWeight.ExtraBold)
                                Text(kasbonRupiah(entry.amount), color = if (entry.type == "PENGELUARAN") Color(0xFFB3261E) else Color(0xFF167044), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                            }
                            Text(entry.date, color = KasbonMuted, fontSize = 12.sp)
                            if (entry.note.isNotBlank()) Text(entry.note, color = KasbonInk, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var type by remember { mutableStateOf("PENGELUARAN") }
        var amount by remember { mutableStateOf("") }
        var date by remember { mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())) }
        var note by remember { mutableStateOf("") }
        var dialogError by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!saving) showAdd = false },
            title = { Text("Catat Transaksi Dana", color = KasbonPink, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sumber: ${categories.first { it.first == category }.second}", color = KasbonInk, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = type == "PENGELUARAN", onClick = { type = "PENGELUARAN" }, label = { Text("PENGELUARAN") })
                        FilterChip(selected = type == "PEMASUKAN", onClick = { type = "PEMASUKAN" }, label = { Text("PEMASUKAN") })
                    }
                    OutlinedTextField(
                        value = amount, onValueChange = { amount = it.filter(Char::isDigit) },
                        label = { Text("Nominal (Rp)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true
                    )
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Tanggal (YYYY-MM-DD)") }, singleLine = true)
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Keterangan internal") }, minLines = 2)
                    if (dialogError.isNotBlank()) Text(dialogError, color = Color(0xFFB3261E), fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(enabled = !saving, onClick = {
                    val value = amount.toLongOrNull()
                    when {
                        value == null || value <= 0L -> dialogError = "Nominal harus lebih dari Rp0."
                        !date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) -> dialogError = "Format tanggal harus YYYY-MM-DD."
                        else -> scope.launch {
                            saving = true
                            try {
                                repo.addEntry(category, type, value, date, note.trim(), uid)
                                showAdd = false
                                refresh()
                            } catch (e: Exception) {
                                dialogError = e.localizedMessage ?: "Gagal menyimpan transaksi."
                            } finally { saving = false }
                        }
                    }
                }) { Text(if (saving) "Menyimpan..." else "Simpan") }
            },
            dismissButton = { TextButton(enabled = !saving, onClick = { showAdd = false }) { Text("Batal") } }
        )
    }
}
