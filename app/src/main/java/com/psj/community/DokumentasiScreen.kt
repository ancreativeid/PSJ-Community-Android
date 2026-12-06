package com.psj.community

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.psj.community.data.model.PSJDocumentation
import com.psj.community.data.remote.CloudinaryUploader
import com.psj.community.data.repository.PSJDocumentationRepository
import kotlinx.coroutines.launch

private val DocumentationBlue = Color(0xFF0756A5)
private val DocumentationPale = Color(0xFFEAF3FC)
private val DocumentationDark = Color(0xFF172B4D)
private val DocumentationMuted = Color(0xFF52657D)

@Composable
fun DokumentasiScreen(
    canManage: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val repository = remember { PSJDocumentationRepository() }
    val scope = rememberCoroutineScope()

    var records by remember { mutableStateOf<List<PSJDocumentation>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var pageError by remember { mutableStateOf("") }
    var editorItem by remember { mutableStateOf<PSJDocumentation?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<PSJDocumentation?>(null) }
    var previewUrl by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            loading = true
            pageError = ""
            repository.getDocumentations().fold(
                onSuccess = { records = it },
                onFailure = { pageError = it.localizedMessage ?: "Gagal memuat dokumentasi." }
            )
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Column(
        modifier = Modifier.fillMaxSize().background(DocumentationPale)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().background(DocumentationBlue).padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "‹",
                color = Color.White,
                fontSize = 30.sp,
                modifier = Modifier.clickable { onBack() }.padding(end = 14.dp)
            )
            Column(Modifier.weight(1f)) {
                Text("DOKUMENTASI PSJ", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text("Galeri foto kegiatan keluarga besar PSJ", color = Color.White.copy(alpha = .88f), fontSize = 11.sp)
            }
            if (canManage) {
                Button(
                    onClick = { editorItem = null; showEditor = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = DocumentationBlue),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("+ Album", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Spacer(Modifier.height(14.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.White,
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 2.dp
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("📸", fontSize = 30.sp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Momen kebersamaan PSJ", color = DocumentationDark, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Tiga foto pilihan untuk setiap kegiatan.", color = DocumentationMuted, fontSize = 11.sp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DocumentationBlue)
                }
                pageError.isNotBlank() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(pageError, color = Color(0xFFB3261E), fontSize = 12.sp)
                        TextButton(onClick = { refresh() }) { Text("Coba Lagi") }
                    }
                }
                records.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🖼️", fontSize = 48.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Belum ada dokumentasi", color = DocumentationDark, fontWeight = FontWeight.Bold)
                        Text("Album kegiatan PSJ akan tampil di sini.", color = DocumentationMuted, fontSize = 12.sp)
                    }
                }
                else -> androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 22.dp)
                ) {
                    items(records.size) { index ->
                        val item = records[index]
                        val photoUrls = listOf(item.photo1Url, item.photo2Url, item.photo3Url).filter { it.isNotBlank() }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(17.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Column(Modifier.weight(1f)) {
                                        Text(item.eventName.ifBlank { item.title }, color = DocumentationDark, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                        if (item.title.isNotBlank() && item.eventName.isNotBlank() && item.title != item.eventName) {
                                            Text(item.title, color = DocumentationMuted, fontSize = 11.sp)
                                        }
                                        Spacer(Modifier.height(5.dp))
                                        Text("📅  ${item.date}", color = DocumentationMuted, fontSize = 10.sp)
                                        Text("📍  ${item.location}", color = DocumentationMuted, fontSize = 10.sp)
                                    }
                                    if (canManage) {
                                        Column(horizontalAlignment = Alignment.End) {
                                            TextButton(onClick = { editorItem = item; showEditor = true }, contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)) {
                                                Text("EDIT", color = DocumentationBlue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                            TextButton(onClick = { deleteTarget = item }, contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)) {
                                                Text("HAPUS", color = Color(0xFFB3261E), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }

                                if (item.description.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(item.description, color = DocumentationMuted, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                }

                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    val slots = listOf(item.photo1Url, item.photo2Url, item.photo3Url)
                                    slots.forEachIndexed { photoIndex, url ->
                                        Box(
                                            modifier = Modifier.weight(1f).height(112.dp)
                                                .background(DocumentationPale, RoundedCornerShape(10.dp))
                                                .clickable { if (url.isNotBlank()) previewUrl = url },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (url.isNotBlank()) {
                                                AsyncImage(
                                                    model = url,
                                                    contentDescription = "Foto ${photoIndex + 1} ${item.eventName}",
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            } else {
                                                Text("Foto ${photoIndex + 1}", color = DocumentationMuted, fontSize = 10.sp)
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(7.dp))
                                Text("${photoUrls.size}/3 FOTO", color = DocumentationBlue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        DocumentationEditorDialog(
            initial = editorItem,
            busy = saving,
            onDismiss = { if (!saving) showEditor = false },
            onSave = { title, eventName, date, location, description, newUris ->
                scope.launch {
                    saving = true
                    try {
                        val old = editorItem
                        val oldUrls = listOf(
                            old?.photo1Url.orEmpty(),
                            old?.photo2Url.orEmpty(),
                            old?.photo3Url.orEmpty()
                        )
                        val newUrls = oldUrls.toMutableList()
                        newUris.forEachIndexed { index, uri ->
                            if (uri != null) {
                                newUrls[index] = CloudinaryUploader.uploadImage(context.contentResolver, uri)
                            }
                        }

                        if (newUrls.any { it.isBlank() }) {
                            throw Exception("Lengkapi ketiga foto sebelum menyimpan album.")
                        }

                        val data = PSJDocumentation(
                            id = old?.id.orEmpty(),
                            title = title.trim(),
                            eventName = eventName.trim(),
                            date = date.trim(),
                            location = location.trim(),
                            photo1Url = newUrls[0],
                            photo2Url = newUrls[1],
                            photo3Url = newUrls[2],
                            description = description.trim(),
                            createdBy = old?.createdBy ?: FirebaseAuth.getInstance().currentUser?.uid.orEmpty(),
                            createdAt = old?.createdAt ?: System.currentTimeMillis()
                        )

                        val result = if (old == null) {
                            repository.addDocumentation(data)
                        } else {
                            repository.updateDocumentation(data).map { old.id }
                        }

                        result.fold(
                            onSuccess = {
                                showEditor = false
                                Toast.makeText(context, "Dokumentasi berhasil disimpan.", Toast.LENGTH_SHORT).show()
                                refresh()
                            },
                            onFailure = {
                                Toast.makeText(context, it.localizedMessage ?: "Gagal menyimpan dokumentasi.", Toast.LENGTH_LONG).show()
                            }
                        )
                    } catch (e: Exception) {
                        Toast.makeText(context, e.localizedMessage ?: "Upload foto gagal.", Toast.LENGTH_LONG).show()
                    } finally {
                        saving = false
                    }
                }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus dokumentasi?") },
            text = { Text("Album \"${target.eventName.ifBlank { target.title }}\" akan dihapus dari Firebase. File foto di Cloudinary tidak ikut terhapus.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        repository.deleteDocumentation(target.id).fold(
                            onSuccess = {
                                deleteTarget = null
                                Toast.makeText(context, "Album dihapus.", Toast.LENGTH_SHORT).show()
                                refresh()
                            },
                            onFailure = { Toast.makeText(context, it.localizedMessage ?: "Gagal menghapus album.", Toast.LENGTH_LONG).show() }
                        )
                    }
                }) { Text("Hapus", color = Color(0xFFB3261E)) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Batal") } }
        )
    }

    previewUrl?.let { url ->
        Dialog(onDismissRequest = { previewUrl = null }) {
            Surface(shape = RoundedCornerShape(16.dp), color = Color.Black) {
                Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { previewUrl = null }) { Text("TUTUP", color = Color.White) }
                    AsyncImage(
                        model = url,
                        contentDescription = "Foto dokumentasi PSJ",
                        modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DocumentationEditorDialog(
    initial: PSJDocumentation?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, List<Uri?>) -> Unit
) {
    var title by remember(initial?.id) { mutableStateOf(initial?.title.orEmpty()) }
    var eventName by remember(initial?.id) { mutableStateOf(initial?.eventName.orEmpty()) }
    var date by remember(initial?.id) { mutableStateOf(initial?.date.orEmpty()) }
    var location by remember(initial?.id) { mutableStateOf(initial?.location.orEmpty()) }
    var description by remember(initial?.id) { mutableStateOf(initial?.description.orEmpty()) }

    var photo1 by remember(initial?.id) { mutableStateOf<Uri?>(null) }
    var photo2 by remember(initial?.id) { mutableStateOf<Uri?>(null) }
    var photo3 by remember(initial?.id) { mutableStateOf<Uri?>(null) }

    val picker1 = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { photo1 = it }
    val picker2 = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { photo2 = it }
    val picker3 = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { photo3 = it }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Dokumentasi" else "Edit Dokumentasi") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nama album") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(7.dp))
                OutlinedTextField(value = eventName, onValueChange = { eventName = it }, label = { Text("Nama acara") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(7.dp))
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Tanggal kegiatan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(7.dp))
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Lokasi kegiatan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(7.dp))
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Keterangan") }, maxLines = 4, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Text("PILIH 3 FOTO KEGIATAN", color = DocumentationBlue, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(7.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    PhotoPickerSlot(1, photo1, initial?.photo1Url.orEmpty(), Modifier.weight(1f)) { picker1.launch("image/*") }
                    PhotoPickerSlot(2, photo2, initial?.photo2Url.orEmpty(), Modifier.weight(1f)) { picker2.launch("image/*") }
                    PhotoPickerSlot(3, photo3, initial?.photo3Url.orEmpty(), Modifier.weight(1f)) { picker3.launch("image/*") }
                }
                Text("Ketuk setiap kotak untuk memilih atau mengganti foto.", color = DocumentationMuted, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, eventName, date, location, description, listOf(photo1, photo2, photo3)) },
                enabled = !busy && title.isNotBlank() && eventName.isNotBlank() && date.isNotBlank() && location.isNotBlank() &&
                    (initial != null || (photo1 != null && photo2 != null && photo3 != null))
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else Text(if (initial == null) "UPLOAD & SIMPAN" else "SIMPAN PERUBAHAN")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Batal") } }
    )
}

@Composable
private fun PhotoPickerSlot(
    number: Int,
    selectedUri: Uri?,
    existingUrl: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.fillMaxWidth().height(92.dp)
                .background(DocumentationPale, RoundedCornerShape(9.dp))
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {
            when {
                selectedUri != null -> AsyncImage(model = selectedUri, contentDescription = "Foto $number dipilih", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                existingUrl.isNotBlank() -> AsyncImage(model = existingUrl, contentDescription = "Foto $number saat ini", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else -> Text("+", color = DocumentationBlue, fontSize = 28.sp)
            }
        }
        Text("FOTO $number", color = DocumentationMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
    }
}
