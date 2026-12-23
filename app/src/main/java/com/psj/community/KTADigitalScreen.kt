package com.psj.community

import android.content.ContentValues
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.android.gms.tasks.Task
import com.psj.community.data.remote.CloudinaryUploader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import java.net.URL
import java.util.UUID

private const val KTA_DATABASE_URL =
    "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"

private val KtaBlue = Color(0xFF123B70)
private val KtaBackground = Color(0xFFF2F5FA)

@Composable
fun KTADigitalScreen(
    account: com.psj.community.data.model.UserAccount,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val database = remember {
        FirebaseDatabase.getInstance(KTA_DATABASE_URL).reference
    }

    var officialPhoto by remember {
        mutableStateOf<Bitmap?>(null)
    }

    var selectedPhoto by remember {
        mutableStateOf<Bitmap?>(null)
    }

    var selectedUri by remember {
        mutableStateOf<Uri?>(null)
    }

    var loadingPhoto by remember {
        mutableStateOf(false)
    }

    var submitting by remember {
        mutableStateOf(false)
    }

    var sharing by remember {
        mutableStateOf(false)
    }

    var savingPdf by remember {
        mutableStateOf(false)
    }

    var submissionSent by remember {
        mutableStateOf(false)
    }

    var message by remember {
        mutableStateOf("")
    }

    // MEMUAT FOTO RESMI DARI FIREBASE
    LaunchedEffect(account.memberId) {

        if (account.memberId.isBlank()) {
            message = "ID anggota tidak ditemukan."
            return@LaunchedEffect
        }

        loadingPhoto = true

        try {
            val snapshot = database
                .child("members")
                .child("active")
                .child(account.memberId)
                .child("photoUrl")
                .get()
                .awaitKta()

            val photoUrl =
                snapshot.getValue(String::class.java).orEmpty()

            officialPhoto = if (photoUrl.isNotBlank()) {
                withContext(Dispatchers.IO) {
                    try {
                        URL(photoUrl).openConnection().apply {
                            connectTimeout = 15000
                            readTimeout = 15000
                        }.getInputStream().use {
                            BitmapFactory.decodeStream(it)
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
            } else {
                null
            }

            message = if (officialPhoto == null) {
                "Belum ada foto KTA resmi."
            } else {
                ""
            }

        } catch (e: Exception) {
            message = "Gagal memuat foto: ${e.message}"
        }

        loadingPhoto = false
    }

    // PILIH FOTO DARI GALLERY
    val galleryLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri: Uri? ->

            if (uri != null) {
                scope.launch {
                    loadingPhoto = true
                    selectedPhoto = null
                    selectedUri = null
                    submissionSent = false
                    message = "Memuat foto pilihan..."

                    val bitmap = withContext(Dispatchers.IO) {
                        try {
                            context.contentResolver
                                .openInputStream(uri)
                                ?.use {
                                    BitmapFactory.decodeStream(it)
                                }
                        } catch (_: Exception) {
                            null
                        }
                    }

                    if (bitmap != null) {
                        selectedPhoto = bitmap
                        selectedUri = uri
                        message = "Foto berhasil dipilih. Periksa pratinjau, lalu tekan KIRIM PENGAJUAN."
                    } else {
                        message = "Foto tidak dapat dibuka."
                    }

                    loadingPhoto = false
                }
            }
        }

    // PILIH LOKASI PDF UNTUK MASING-MASING SISI KTA
    var pendingPdfSide by remember { mutableStateOf("depan") }
    var exportBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val pdfLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/pdf")
        ) { uri: Uri? ->
            val bitmap = exportBitmap
            if (uri != null && bitmap != null) {
                scope.launch {
                    savingPdf = true
                    message = "Membuat PDF KTA..."
                    try {
                        withContext(Dispatchers.IO) {
                            saveKtaPdf(uri, bitmap, context)
                        }
                        message = "PDF KTA sisi ${pendingPdfSide} berhasil disimpan."
                    } catch (e: Exception) {
                        message = "Gagal membuat PDF: ${e.message}"
                    }
                    savingPdf = false
                }
            }
            exportBitmap = null
        }

    fun currentCardBitmap(front: Boolean): Bitmap {
        return renderKtaCard(
            front = front,
            memberId = account.memberId,
            displayName = account.displayName,
            role = account.role,
            photo = selectedPhoto ?: officialPhoto
        )
    }

    fun saveCardToGallery(front: Boolean) {
        scope.launch {
            sharing = true
            message = "Menyimpan KTA sisi ${if (front) "depan" else "belakang"} ke Galeri..."
            try {
                val bitmap = withContext(Dispatchers.IO) { currentCardBitmap(front) }
                withContext(Dispatchers.IO) {
                    saveKtaImageForSharing(context, bitmap, account.memberId + if (front) "_DEPAN" else "_BELAKANG")
                }
                message = "KTA sisi ${if (front) "depan" else "belakang"} berhasil disimpan di Galeri HP (Pictures/PSJ)."
            } catch (e: Exception) {
                message = "Gagal menyimpan ke Galeri: ${e.message}"
            }
            sharing = false
        }
    }

    fun shareCardWhatsApp(front: Boolean) {
        scope.launch {
            sharing = true
            message = "Menyiapkan KTA untuk dibagikan..."
            try {
                val bitmap = withContext(Dispatchers.IO) { currentCardBitmap(front) }
                val imageUri = withContext(Dispatchers.IO) {
                    saveKtaImageForSharing(context, bitmap, account.memberId + if (front) "_DEPAN" else "_BELAKANG")
                }
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    putExtra(Intent.EXTRA_STREAM, imageUri)
                    clipData = ClipData.newUri(context.contentResolver, "KTA PSJ", imageUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Kirim KTA melalui"))
                message = "Pilih WhatsApp untuk mengirim KTA sisi ${if (front) "depan" else "belakang"}."
            } catch (e: Exception) {
                message = "Gagal membagikan KTA: ${e.message}"
            }
            sharing = false
        }
    }

    fun exportCardPdf(front: Boolean) {
        exportBitmap = currentCardBitmap(front)
        pendingPdfSide = if (front) "depan" else "belakang"
        pdfLauncher.launch("KTA_PSJ_${account.memberId}_${if (front) "DEPAN" else "BELAKANG"}.pdf")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KtaBackground)
    ) {

        // HEADER
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(KtaBlue)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) {
                Text(
                    "‹",
                    color = Color.White,
                    fontSize = 30.sp
                )
            }

            Column {
                Text(
                    "KTA DIGITAL PSJ",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Text(
                    "Kartu Tanda Anggota",
                    color = Color.White,
                    fontSize = 12.sp
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Spacer(Modifier.height(12.dp))

            Text(
                "TAMPILAN KTA",
                color = Color(0xFF171317),
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Spacer(Modifier.height(18.dp))

            // DUA SISI KTA BERUKURAN PROPORSIONAL 55 x 85 MM
            val displayPhoto = selectedPhoto ?: officialPhoto
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("TAMPAK DEPAN", color = KtaBlue, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(6.dp))
                    KtaFrontPreview(
                        modifier = Modifier.fillMaxWidth().aspectRatio(55f / 85f),
                        photo = displayPhoto,
                        memberId = account.memberId,
                        displayName = account.displayName,
                        role = account.role
                    )
                    Spacer(Modifier.height(8.dp))
                    KtaExportButtons(
                        enabled = !loadingPhoto && !submitting && !sharing && !savingPdf,
                        onGallery = { saveCardToGallery(true) },
                        onWhatsApp = { shareCardWhatsApp(true) },
                        onPdf = { exportCardPdf(true) }
                    )
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("TAMPAK BELAKANG", color = KtaBlue, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(6.dp))
                    KtaBackPreview(
                        modifier = Modifier.fillMaxWidth().aspectRatio(55f / 85f),
                        memberId = account.memberId,
                        displayName = account.displayName
                    )
                    Spacer(Modifier.height(8.dp))
                    KtaExportButtons(
                        enabled = !loadingPhoto && !submitting && !sharing && !savingPdf,
                        onGallery = { saveCardToGallery(false) },
                        onWhatsApp = { shareCardWhatsApp(false) },
                        onPdf = { exportCardPdf(false) }
                    )
                }
            }

            // INFORMASI FOTO PILIHAN
            if (selectedPhoto != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFFFFF3CD),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        if (submissionSent) {
                            "PENGAJUAN MENUNGGU PERSETUJUAN SUPER ADMIN"
                        } else {
                            "PRATINJAU FOTO BARU — BELUM RESMI"
                        },
                        modifier = Modifier.padding(12.dp),
                        color = Color(0xFF805900),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.height(12.dp))
            }

            if (loadingPhoto || submitting || sharing || savingPdf) {
                CircularProgressIndicator(
                    modifier = Modifier.size(25.dp),
                    color = KtaBlue
                )

                Spacer(Modifier.height(8.dp))
            }

            if (message.isNotBlank()) {
                Text(
                    message,
                    color = Color(0xFF665D64),
                    fontSize = 12.sp
                )

                Spacer(Modifier.height(12.dp))
            }


            // TOMBOL KIRIM PENGAJUAN
            if (selectedPhoto != null && !submissionSent) {

                Spacer(Modifier.height(14.dp))

                Button(
                    onClick = {

                        val photoUri = selectedUri

                        if (photoUri == null) {
                            message = "Pilih foto terlebih dahulu."
                            return@Button
                        }

                        scope.launch {
                            submitting = true
                            message = "Mengunggah foto dan mengirim pengajuan..."

                            try {
                                val uid = FirebaseAuth
                                    .getInstance()
                                    .currentUser
                                    ?.uid
                                    ?: throw Exception(
                                        "Sesi login tidak ditemukan. Silakan login kembali."
                                    )

                                if (account.memberId.isBlank()) {
                                    throw Exception(
                                        "ID anggota tidak ditemukan."
                                    )
                                }

                                // UPLOAD FOTO KE CLOUDINARY
                                val uploadedUrl =
                                    CloudinaryUploader.uploadImage(
                                        context.contentResolver,
                                        photoUri
                                    )

                                if (uploadedUrl.isBlank()) {
                                    throw Exception(
                                        "URL foto dari Cloudinary kosong."
                                    )
                                }

                                // DATA PENGAJUAN
                                val requestId =
                                    UUID.randomUUID().toString()

                                val requestData = mapOf(
                                    "requestedBy" to uid,
                                    "requestedAt" to ServerValue.TIMESTAMP,
                                    "status" to "pending",
                                    "changes" to mapOf(
                                        "photoUrl" to uploadedUrl
                                    )
                                )

                                // SIMPAN PENGAJUAN KE FIREBASE
                                database
                                    .child("profileChanges")
                                    .child(account.memberId)
                                    .child(requestId)
                                    .setValue(requestData)
                                    .awaitKta()

                                submissionSent = true

                                message =
                                    "Pengajuan foto berhasil dikirim. Menunggu persetujuan Super Admin."

                            } catch (e: Exception) {
                                message =
                                    "Pengajuan gagal dikirim: ${e.message}"
                            }

                            submitting = false
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    enabled = !submitting &&
                        !loadingPhoto &&
                        !sharing &&
                        !savingPdf,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF168653)
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        "KIRIM PENGAJUAN",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}


@Composable
private fun KtaExportButtons(
    enabled: Boolean,
    onGallery: () -> Unit,
    onWhatsApp: () -> Unit,
    onPdf: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Button(onClick = onGallery, enabled = enabled, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 3.dp), colors = ButtonDefaults.buttonColors(containerColor = KtaBlue)) {
            Text("GALERI", fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
        Button(onClick = onWhatsApp, enabled = enabled, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 3.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF168653))) {
            Text("KIRIM WA", fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
        Button(onClick = onPdf, enabled = enabled, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 3.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB3261E))) {
            Text("PDF", fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun KtaFrontPreview(
    modifier: Modifier,
    photo: Bitmap?,
    memberId: String,
    displayName: String,
    role: String
) {
    Surface(modifier = modifier, shape = RoundedCornerShape(9.dp), color = Color.White, shadowElevation = 5.dp) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().background(KtaBlue).padding(vertical = 9.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("PSJ", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black)
                Text("COMMUNITY", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                Text("KARTU TANDA ANGGOTA", color = Color(0xFFFFD66B), fontSize = 7.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f).fillMaxWidth().padding(7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Surface(Modifier.fillMaxWidth(0.78f).weight(1f), shape = RoundedCornerShape(5.dp), color = Color(0xFFEAF0F7)) {
                    if (photo != null) Image(photo.asImageBitmap(), "Foto anggota", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("FOTO", color = Color.Gray, fontSize = 10.sp) }
                }
                Spacer(Modifier.height(6.dp))
                Text(memberId.ifBlank { "-" }, color = KtaBlue, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                Text(displayName.ifBlank { "ANGGOTA PSJ" }, color = Color(0xFF202A38), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                Text(role.replace("_", " ").uppercase().ifBlank { "ANGGOTA" }, color = Color(0xFFB3261E), fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 2)
            }
            Box(Modifier.fillMaxWidth().background(Color(0xFFB3261E)).padding(vertical = 5.dp), contentAlignment = Alignment.Center) {
                Text("SOLID • PROFESIONAL • MAJU", color = Color.White, fontSize = 6.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun KtaBackPreview(modifier: Modifier, memberId: String, displayName: String) {
    Surface(modifier = modifier, shape = RoundedCornerShape(9.dp), color = Color(0xFFF8FAFD), shadowElevation = 5.dp) {
        Column(Modifier.fillMaxSize().border(1.dp, Color(0xFFD7E0EC), RoundedCornerShape(9.dp)).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("PSJ COMMUNITY", color = KtaBlue, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(5.dp))
            Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFFB3261E)))
            Spacer(Modifier.height(12.dp))
            Text("IDENTITAS KEANGGOTAAN", color = Color(0xFFB3261E), fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(10.dp))
            Text("NAMA", color = Color.Gray, fontSize = 7.sp)
            Text(displayName.ifBlank { "ANGGOTA PSJ" }, color = Color(0xFF26364A), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(7.dp))
            Text("ID ANGGOTA", color = Color.Gray, fontSize = 7.sp)
            Text(memberId.ifBlank { "-" }, color = KtaBlue, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(12.dp))
            Text("Kartu ini merupakan tanda pengenal anggota PSJ Community.", color = Color(0xFF26364A), fontSize = 7.sp, lineHeight = 9.sp)
            Spacer(Modifier.height(8.dp))
            Text("Gunakan untuk kegiatan dan koordinasi internal PSJ.", color = Color(0xFF26364A), fontSize = 7.sp, lineHeight = 9.sp)
            Spacer(Modifier.weight(1f))
            Text("SOLID • INFO PERKOPIAN • BERINTEGRASI", color = KtaBlue, fontSize = 6.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            Text("PENCARI SPXINSTANT SE-JABODETABEK", color = Color.Gray, fontSize = 5.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun renderKtaCard(
    front: Boolean,
    memberId: String,
    displayName: String,
    role: String,
    photo: Bitmap?
): Bitmap {
    val w = 550
    val h = 850
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    fun rect(color: Int, l: Float, t: Float, r: Float, b: Float) {
        p.color = color
        canvas.drawRect(l, t, r, b, p)
    }
    fun text(value: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = false, center: Boolean = false) {
        p.color = color
        p.textSize = size
        p.typeface = if (bold) android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD) else android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
        p.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        canvas.drawText(value, x, y, p)
    }
    val navy = android.graphics.Color.rgb(18, 59, 112)
    val red = android.graphics.Color.rgb(179, 38, 30)
    val gold = android.graphics.Color.rgb(255, 214, 107)
    val ink = android.graphics.Color.rgb(38, 54, 74)
    if (front) {
        rect(android.graphics.Color.WHITE, 0f, 0f, w.toFloat(), h.toFloat())
        rect(navy, 0f, 0f, w.toFloat(), 190f)
        text("PSJ", 275f, 85f, 66f, android.graphics.Color.WHITE, true, true)
        text("COMMUNITY", 275f, 125f, 30f, android.graphics.Color.WHITE, true, true)
        text("KARTU TANDA ANGGOTA", 275f, 165f, 23f, gold, true, true)
        if (photo != null) {
            val dst = RectF(65f, 225f, 485f, 560f)
            val targetRatio = dst.width() / dst.height()
            val photoRatio = photo.width.toFloat() / photo.height.toFloat()
            val src = if (photoRatio > targetRatio) {
                val cropWidth = (photo.height * targetRatio).toInt()
                val left = (photo.width - cropWidth) / 2
                Rect(left, 0, left + cropWidth, photo.height)
            } else {
                val cropHeight = (photo.width / targetRatio).toInt()
                val top = (photo.height - cropHeight) / 2
                Rect(0, top, photo.width, top + cropHeight)
            }
            canvas.drawBitmap(photo, src, dst, p)
        } else {
            rect(0xFFEAF0F7.toInt(), 65f, 225f, 485f, 560f)
            text("FOTO", 275f, 410f, 35f, android.graphics.Color.GRAY, true, true)
        }
        text(memberId.ifBlank { "-" }, 275f, 625f, 36f, navy, true, true)
        text(displayName.ifBlank { "ANGGOTA PSJ" }.uppercase().take(28), 275f, 685f, 29f, ink, true, true)
        text(role.replace("_", " ").uppercase().ifBlank { "ANGGOTA" }.take(30), 275f, 730f, 24f, red, true, true)
        rect(red, 0f, 790f, w.toFloat(), h.toFloat())
        text("SOLID • PROFESIONAL • MAJU", 275f, 828f, 22f, android.graphics.Color.WHITE, true, true)
    } else {
        rect(0xFFF8FAFD.toInt(), 0f, 0f, w.toFloat(), h.toFloat())
        text("PSJ COMMUNITY", 275f, 100f, 39f, navy, true, true)
        rect(red, 55f, 130f, 495f, 139f)
        text("IDENTITAS KEANGGOTAAN", 275f, 205f, 26f, red, true, true)
        text("NAMA", 75f, 290f, 18f, android.graphics.Color.GRAY, true)
        text(displayName.ifBlank { "ANGGOTA PSJ" }.uppercase().take(32), 75f, 330f, 27f, ink, true)
        text("ID ANGGOTA", 75f, 400f, 18f, android.graphics.Color.GRAY, true)
        text(memberId.ifBlank { "-" }, 75f, 445f, 32f, navy, true)
        text("Kartu ini merupakan tanda pengenal anggota", 75f, 535f, 21f, ink)
        text("PSJ Community.", 75f, 565f, 21f, ink)
        text("Gunakan untuk kegiatan dan koordinasi internal PSJ.", 75f, 625f, 19f, ink)
        text("SOLID • INFO PERKOPIAN • BERINTEGRASI", 275f, 755f, 19f, navy, true, true)
        text("PENCARI SPXINSTANT SE-JABODETABEK", 275f, 800f, 16f, android.graphics.Color.GRAY, true, true)
    }
    return bitmap
}

// HELPER UNTUK MENUNGGU FIREBASE TASK
private suspend fun <T> Task<T>.awaitKta(): T =
    suspendCancellableCoroutine { continuation ->

        addOnCompleteListener { task ->

            if (!continuation.isActive) {
                return@addOnCompleteListener
            }

            if (task.isSuccessful) {
                continuation.resumeWith(
                    Result.success(task.result)
                )
            } else {
                continuation.resumeWith(
                    Result.failure(
                        task.exception
                            ?: Exception("Operasi Firebase gagal.")
                    )
                )
            }
        }
    }


// SIMPAN FOTO UNTUK DIBAGIKAN
private fun saveKtaImageForSharing(
    context: android.content.Context,
    bitmap: Bitmap,
    memberId: String
): Uri {

    val resolver = context.contentResolver

    val values = ContentValues().apply {
        put(
            MediaStore.MediaColumns.DISPLAY_NAME,
            "KTA_PSJ_${memberId.ifBlank { "ANGGOTA" }}.jpg"
        )

        put(
            MediaStore.MediaColumns.MIME_TYPE,
            "image/jpeg"
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/PSJ"
            )

            put(
                MediaStore.MediaColumns.IS_PENDING,
                1
            )
        }
    }

    val uri = resolver.insert(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        values
    ) ?: throw Exception("Tidak dapat membuat file foto.")

    resolver.openOutputStream(uri)?.use { output ->

        val success = bitmap.compress(
            Bitmap.CompressFormat.JPEG,
            95,
            output
        )

        if (!success) {
            throw Exception("Gagal menyimpan foto.")
        }

    } ?: throw Exception("Tidak dapat membuka file foto.")

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val completed = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }

        resolver.update(uri, completed, null, null)
    }

    return uri
}


// BUAT PDF BERISI FOTO RESMI
private fun saveKtaPdf(
    uri: Uri,
    bitmap: Bitmap,
    context: android.content.Context
) {
    val document = PdfDocument()

    try {
        val width = 540
        val height = 856

        val pageInfo = PdfDocument.PageInfo.Builder(
            width,
            height,
            1
        ).create()

        val page = document.startPage(pageInfo)

        page.canvas.drawColor(
            android.graphics.Color.WHITE
        )

        drawKtaPhoto(
            page.canvas,
            bitmap,
            width.toFloat(),
            height.toFloat()
        )

        document.finishPage(page)

        context.contentResolver
            .openOutputStream(uri)
            ?.use { output ->
                document.writeTo(output)
            } ?: throw Exception("Tidak dapat menyimpan PDF.")

    } finally {
        document.close()
    }
}


// FOTO MEMENUHI KOTAK PORTRAIT
private fun drawKtaPhoto(
    canvas: Canvas,
    bitmap: Bitmap,
    width: Float,
    height: Float
) {
    val scale = maxOf(
        width / bitmap.width,
        height / bitmap.height
    )

    val scaledWidth = bitmap.width * scale
    val scaledHeight = bitmap.height * scale

    val left = (width - scaledWidth) / 2f
    val top = (height - scaledHeight) / 2f

    val destination = RectF(
        left,
        top,
        left + scaledWidth,
        top + scaledHeight
    )

    val paint = Paint(
        Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG
    )

    canvas.save()
    canvas.clipRect(0f, 0f, width, height)

    canvas.drawBitmap(
        bitmap,
        null,
        destination,
        paint
    )

    canvas.restore()
}
