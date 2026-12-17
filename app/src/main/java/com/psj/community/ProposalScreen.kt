package com.psj.community

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.psj.community.data.model.PSJProposal
import com.psj.community.data.model.UserAccount
import com.psj.community.data.repository.PSJProposalRepository
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.text.NumberFormat
import java.util.Locale

private const val PROPOSAL_SUPER_ADMIN = "3PAhthNZ12V4c3kIIh2fN4DacYF3"
private const val PROPOSAL_ADMIN = "UeCyjzZDMfee8abpngslBfnwRev2"
private val ProposalBlue = Color(0xFFF01868)
private val ProposalPale = Color(0xFFFFF5F8)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProposalScreen(account: UserAccount, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { PSJProposalRepository() }
    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    val canManage = account.role.equals("admin", true) || account.role.equals("super_admin", true)

    var proposals by remember { mutableStateOf<List<PSJProposal>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<PSJProposal?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var pendingPdf by remember { mutableStateOf<PSJProposal?>(null) }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val proposal = pendingPdf
        if (uri != null && proposal != null) {
            try {
                val bytes = createProposalPdf(proposal)
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: throw Exception("File PDF tidak dapat dibuat.")
                android.widget.Toast.makeText(context, "PDF proposal berhasil disimpan.", android.widget.Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                android.widget.Toast.makeText(context, e.localizedMessage ?: "Gagal membuat PDF.", android.widget.Toast.LENGTH_LONG).show()
            }
        }
        pendingPdf = null
    }

    fun reload() {
        scope.launch {
            loading = true
            val result = repository.getProposals(canManage)
            result.fold(
                onSuccess = { all -> proposals = if (canManage) all else all.filter { it.status == "published" }; error = "" },
                onFailure = { error = it.localizedMessage ?: "Gagal memuat proposal." }
            )
            loading = false
        }
    }

    LaunchedEffect(uid) { reload() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("PROPOSAL OTOMATIS", fontWeight = FontWeight.ExtraBold, color = Color.White, fontSize = 17.sp) },
                navigationIcon = { TextButton(onClick = onBack) { Text("‹ KEMBALI", color = Color.White) } },
                colors = TopAppBarDefaults.smallTopAppBarColors(containerColor = ProposalBlue)
            )
        },
        containerColor = ProposalPale
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(colors = CardDefaults.cardColors(containerColor = ProposalBlue), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(18.dp)) {
                    Text("DOKUMEN RESMI PSJ", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Buat dan kelola proposal kegiatan komunitas dalam format PDF.", color = Color.White, fontSize = 13.sp)
                    if (canManage) {
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = { editing = null; showForm = true }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = ProposalBlue)) {
                            Text("+ BUAT PROPOSAL", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Spacer(Modifier.height(8.dp))
                        Text("Anggota dapat melihat proposal yang telah diterbitkan.", color = Color.White, fontSize = 12.sp)
                    }
                }
            }

            if (error.isNotBlank()) Text(error, color = Color(0xFFB3261E))
            if (loading) {
                Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = ProposalBlue) }
            } else if (proposals.isEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Text(if (canManage) "Belum ada proposal. Tekan BUAT PROPOSAL untuk memulai." else "Belum ada proposal yang diterbitkan.", Modifier.padding(18.dp), color = Color.DarkGray)
                }
            } else {
                proposals.forEach { proposal ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(proposal.title.ifBlank { proposal.eventName }, color = ProposalBlue, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                            Text("Nomor: " + proposal.proposalNumber.ifBlank { "Belum diberi nomor" }, fontSize = 12.sp, color = Color.Gray)
                            Text("Kegiatan: " + proposal.eventName, fontSize = 13.sp)
                            Text("Tanggal: " + proposal.date + " • Lokasi: " + proposal.location, fontSize = 12.sp)
                            Text("Status: " + if (proposal.status == "published") "DITERBITKAN" else if (proposal.status == "archived") "ARSIP" else "DRAFT", color = if (proposal.status == "published") Color(0xFF167044) else Color(0xFF9A6500), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { pendingPdf = proposal; pdfLauncher.launch("Proposal-PSJ-" + proposal.eventName.replace(" ", "-") + ".pdf") }) { Text("Unduh PDF") }
                                if (canManage) {
                                    OutlinedButton(onClick = { editing = proposal; showForm = true }) { Text("Edit") }
                                    if (proposal.status != "published") {
                                        Button(onClick = {
                                            scope.launch {
                                                repository.updateProposalStatus(proposal.id, "published").fold(
                                                    onSuccess = { reload() },
                                                    onFailure = { error = it.localizedMessage ?: "Gagal menerbitkan." }
                                                )
                                            }
                                        }) { Text("Terbitkan") }
                                    } else {
                                        OutlinedButton(onClick = {
                                            scope.launch {
                                                repository.updateProposalStatus(proposal.id, "draft").fold(onSuccess = { reload() }, onFailure = { error = it.localizedMessage ?: "Gagal mengubah status." })
                                            }
                                        }) { Text("Jadikan Draft") }
                                    }
                                    TextButton(onClick = {
                                        scope.launch {
                                            repository.deleteProposal(proposal.id).fold(onSuccess = { reload() }, onFailure = { error = it.localizedMessage ?: "Gagal menghapus." })
                                        }
                                    }) { Text("Hapus", color = Color(0xFFB3261E)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showForm) {
        ProposalFormDialog(
            initial = editing,
            onDismiss = { showForm = false },
            onSave = { proposal ->
                scope.launch {
                    val result = if (proposal.id.isBlank()) {
                        repository.addProposal(proposal.copy(createdBy = uid))
                    } else {
                        repository.updateProposal(proposal)
                    }
                    result.fold(
                        onSuccess = { showForm = false; reload() },
                        onFailure = { error = it.localizedMessage ?: "Gagal menyimpan proposal." }
                    )
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProposalFormField(label: String, value: String, update: (String) -> Unit, lines: Int = 1) {
    OutlinedTextField(
        value = value,
        onValueChange = update,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        maxLines = if (lines == 1) 1 else lines
    )
}

@Composable
private fun ProposalFormDialog(
    initial: PSJProposal?,
    onDismiss: () -> Unit,
    onSave: (PSJProposal) -> Unit
) {
    var number by remember { mutableStateOf(initial?.proposalNumber.orEmpty()) }
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var event by remember { mutableStateOf(initial?.eventName.orEmpty()) }
    var theme by remember { mutableStateOf(initial?.theme.orEmpty()) }
    var background by remember { mutableStateOf(initial?.background.orEmpty()) }
    var objectives by remember { mutableStateOf(initial?.objectives.orEmpty()) }
    var date by remember { mutableStateOf(initial?.date.orEmpty()) }
    var time by remember { mutableStateOf(initial?.startTime.orEmpty()) }
    var location by remember { mutableStateOf(initial?.location.orEmpty()) }
    var schedule by remember { mutableStateOf(initial?.schedule.orEmpty()) }
    var participants by remember { mutableStateOf(initial?.participants.orEmpty()) }
    var budget by remember { mutableStateOf(initial?.budgetDetails.orEmpty()) }
    var total by remember { mutableStateOf(if (initial == null) "" else initial.totalBudget.toLong().toString()) }
    var funding by remember { mutableStateOf(initial?.fundingSource.orEmpty()) }
    var closing by remember { mutableStateOf(initial?.closing.orEmpty()) }
    var validation by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Buat Proposal" else "Edit Proposal", color = ProposalBlue, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ProposalFormField("Nomor Proposal", number, { number = it }, 1)
                ProposalFormField("Judul Proposal", title, { title = it }, 1)
                ProposalFormField("Nama Kegiatan", event, { event = it }, 1)
                ProposalFormField("Tema", theme, { theme = it }, 1)
                ProposalFormField("Latar Belakang", background, { background = it }, 3)
                ProposalFormField("Tujuan Kegiatan", objectives, { objectives = it }, 3)
                ProposalFormField("Tanggal Pelaksanaan", date, { date = it }, 1)
                ProposalFormField("Waktu", time, { time = it }, 1)
                ProposalFormField("Lokasi", location, { location = it }, 1)
                ProposalFormField("Susunan Acara / Rundown", schedule, { schedule = it }, 4)
                ProposalFormField("Sasaran / Jumlah Peserta", participants, { participants = it }, 2)
                ProposalFormField("Rincian Anggaran (satu item per baris)", budget, { budget = it }, 4)
                ProposalFormField("Total Anggaran (angka)", total, { total = it }, 1)
                ProposalFormField("Sumber Dana", funding, { funding = it }, 1)
                ProposalFormField("Penutup", closing, { closing = it }, 3)
                if (validation.isNotBlank()) Text(validation, color = Color(0xFFB3261E), fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (title.isBlank() || event.isBlank()) {
                    validation = "Judul proposal dan nama kegiatan wajib diisi."
                } else {
                    onSave(PSJProposal(
                        id = initial?.id.orEmpty(), proposalNumber = number, title = title, eventName = event,
                        theme = theme, background = background, objectives = objectives, date = date,
                        startTime = time, location = location, schedule = schedule, participants = participants,
                        budgetDetails = budget, totalBudget = total.toDoubleOrNull() ?: 0.0,
                        fundingSource = funding, closing = closing, status = initial?.status ?: "draft",
                        createdBy = initial?.createdBy.orEmpty(), createdAt = initial?.createdAt ?: 0L
                    ))
                }
            }) { Text("SIMPAN", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("BATAL") } }
    )
}

private fun createProposalPdf(proposal: PSJProposal): ByteArray {
    val document = PdfDocument()
    val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
    val page = document.startPage(pageInfo)
    val canvas = page.canvas
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var y = 58f
    val left = 48f
    val right = 547f

    fun drawLine(text: String, bold: Boolean = false, size: Float = 11f, gap: Float = 19f) {
        paint.typeface = if (bold) android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD) else android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
        paint.textSize = size
        paint.color = android.graphics.Color.BLACK
        val words = text.split(" ")
        var line = ""
        for (word in words) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(candidate) > right - left && line.isNotEmpty()) {
                canvas.drawText(line, left, y, paint)
                y += gap
                line = word
            } else line = candidate
        }
        if (line.isNotEmpty()) { canvas.drawText(line, left, y, paint); y += gap }
    }

    fun section(label: String, value: String) {
        if (value.isNotBlank() && y < 790f) {
            drawLine(label, true, 12f, 20f)
            value.split("\n").forEach { drawLine(it, false, 10.5f, 17f) }
            y += 7f
        }
    }

    paint.color = android.graphics.Color.rgb(240, 24, 104)
    paint.textSize = 18f
    paint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
    canvas.drawText("PSJ COMMUNITY", left, y, paint); y += 25f
    paint.color = android.graphics.Color.BLACK
    paint.textSize = 10f
    paint.typeface = android.graphics.Typeface.DEFAULT
    canvas.drawText("PENCARI SPXINSTANT JABODETABEK", left, y, paint); y += 34f
    paint.textSize = 15f
    paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
    canvas.drawText("PROPOSAL KEGIATAN", left, y, paint); y += 25f

    drawLine("Nomor: " + proposal.proposalNumber, false)
    drawLine(proposal.title.uppercase(Locale("id", "ID")), true, 14f, 23f)
    section("A. NAMA KEGIATAN", proposal.eventName)
    section("B. TEMA", proposal.theme)
    section("C. LATAR BELAKANG", proposal.background)
    section("D. TUJUAN", proposal.objectives)
    section("E. WAKTU DAN TEMPAT", "Tanggal: ${proposal.date}\nWaktu: ${proposal.startTime}\nLokasi: ${proposal.location}")
    section("F. SUSUNAN ACARA", proposal.schedule)
    section("G. PESERTA", proposal.participants)
    section("H. RENCANA ANGGARAN BIAYA", proposal.budgetDetails + "\nTotal Anggaran: Rp " + NumberFormat.getNumberInstance(Locale("id", "ID")).format(proposal.totalBudget))
    section("I. SUMBER DANA", proposal.fundingSource)
    section("J. PENUTUP", proposal.closing)
    if (y < 810f) {
        y += 14f
        paint.textSize = 9f
        paint.typeface = android.graphics.Typeface.DEFAULT
        canvas.drawText("PSJ - Solid • Profesional • Maju", left, y, paint)
    }
    document.finishPage(page)
    val output = ByteArrayOutputStream()
    document.writeTo(output)
    document.close()
    return output.toByteArray()
}
