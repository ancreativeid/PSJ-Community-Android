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
import java.io.File
import java.io.FileOutputStream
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

    var frontPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var backPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var loadingFront by remember { mutableStateOf(false) }
    var loadingBack by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var savingPdf by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    // Pulihkan foto yang pernah dipilih saat layar KTA dibuka kembali.
    LaunchedEffect(account.memberId) {
        val savedPhotos = withContext(Dispatchers.IO) {
            Pair(
                loadKtaPhotoLocally(context, account.memberId, "front"),
                loadKtaPhotoLocally(context, account.memberId, "back")
            )
        }
        frontPhoto = savedPhotos.first
        backPhoto = savedPhotos.second
    }

    fun loadSelectedPhoto(uri: Uri, front: Boolean) {
        scope.launch {
            if (front) loadingFront = true else loadingBack = true
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                } ?: throw Exception("Foto tidak dapat dibuka.")
                // Simpan ke penyimpanan privat aplikasi sebelum menampilkan foto.
                withContext(Dispatchers.IO) {
                    saveKtaPhotoLocally(context, account.memberId, if (front) "front" else "back", bitmap)
                }
                if (front) frontPhoto = bitmap else backPhoto = bitmap
                message = if (front) "Foto tampak depan dipilih." else "Foto tampak belakang dipilih."
            } catch (e: Exception) {
                message = "Gagal membuka foto: ${e.message}"
            } finally {
                if (front) loadingFront = false else loadingBack = false
            }
        }
    }

    val frontGalleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? -> if (uri != null) loadSelectedPhoto(uri, true) }

    val backGalleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? -> if (uri != null) loadSelectedPhoto(uri, false) }

    var pendingPdfSide by remember { mutableStateOf("DEPAN") }
    var exportBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        val bitmap = exportBitmap
        if (uri != null && bitmap != null) {
            scope.launch {
                savingPdf = true
                try {
                    withContext(Dispatchers.IO) { saveKtaPdf(uri, bitmap, context) }
                    message = "PDF KTA sisi $pendingPdfSide berhasil disimpan."
                } catch (e: Exception) {
                    message = "Gagal membuat PDF: ${e.message ?: "periksa ruang penyimpanan HP"}"
                } finally {
                    savingPdf = false
                    exportBitmap = null
                }
            }
        } else {
            exportBitmap = null
            message = "Penyimpanan PDF dibatalkan."
        }
    }

    fun currentCardBitmap(front: Boolean): Bitmap {
        val photo = if (front) frontPhoto else backPhoto
        return renderKtaCard(photo ?: throw Exception("Pilih foto dari galeri terlebih dahulu."))
    }

    fun shareCardWhatsApp(front: Boolean) {
        scope.launch {
            sharing = true
            try {
                val bitmap = withContext(Dispatchers.IO) { currentCardBitmap(front) }
                val imageUri = withContext(Dispatchers.IO) {
                    saveKtaImageForSharing(context, bitmap, account.memberId + if (front) "_DEPAN" else "_BELAKANG")
                }
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    putExtra(Intent.EXTRA_STREAM, imageUri)
                    clipData = ClipData.newUri(context.contentResolver, "Foto KTA PSJ", imageUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Kirim foto KTA melalui"))
                message = "Pilih WhatsApp untuk mengirim foto."
            } catch (e: Exception) {
                message = "Gagal membagikan foto: ${e.message}"
            } finally {
                sharing = false
            }
        }
    }

    fun exportCardPdf(front: Boolean) {
        try {
            pendingPdfSide = if (front) "DEPAN" else "BELAKANG"
            exportBitmap = currentCardBitmap(front)
            pdfLauncher.launch("KTA_PSJ_${account.memberId}_${pendingPdfSide}.pdf")
        } catch (e: Exception) {
            exportBitmap = null
            message = "Tidak dapat membuka penyimpanan PDF: ${e.message ?: "coba kembali"}"
        }
    }

    Column(Modifier.fillMaxSize().background(KtaBackground)) {
        Row(
            modifier = Modifier.fillMaxWidth().background(KtaBlue).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("‹", color = Color.White, fontSize = 30.sp) }
            Text("KTA DIGITAL PSJ", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        }
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("TAMPAK DEPAN", color = KtaBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    KtaPhotoPreview(frontPhoto, Modifier.fillMaxWidth().aspectRatio(55f / 85f), loadingFront)
                    Spacer(Modifier.height(8.dp))
                    KtaExportButtons(
                        hasPhoto = frontPhoto != null,
                        busy = sharing || savingPdf || loadingFront || loadingBack,
                        onGallery = { frontGalleryLauncher.launch("image/*") },
                        onWhatsApp = { shareCardWhatsApp(true) },
                        onPdf = { exportCardPdf(true) }
                    )
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("TAMPAK BELAKANG", color = KtaBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    KtaPhotoPreview(backPhoto, Modifier.fillMaxWidth().aspectRatio(55f / 85f), loadingBack)
                    Spacer(Modifier.height(8.dp))
                    KtaExportButtons(
                        hasPhoto = backPhoto != null,
                        busy = sharing || savingPdf || loadingFront || loadingBack,
                        onGallery = { backGalleryLauncher.launch("image/*") },
                        onWhatsApp = { shareCardWhatsApp(false) },
                        onPdf = { exportCardPdf(false) }
                    )
                }
            }
            if (sharing || savingPdf) {
                Spacer(Modifier.height(12.dp))
                CircularProgressIndicator(modifier = Modifier.size(24.dp), color = KtaBlue)
            }
            if (message.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(message, color = Color(0xFF665D64), fontSize = 11.sp)
            }
        }
    }
}


@Composable
private fun KtaPhotoPreview(
    photo: Bitmap?,
    modifier: Modifier,
    loading: Boolean
) {
    Surface(modifier = modifier, shape = RoundedCornerShape(8.dp), color = Color(0xFFE2E7EF), shadowElevation = 3.dp) {
        when {
            photo != null -> Image(
                bitmap = photo.asImageBitmap(),
                contentDescription = "Foto KTA",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = KtaBlue)
            }
            else -> Box(Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun KtaExportButtons(
    hasPhoto: Boolean,
    busy: Boolean,
    onGallery: () -> Unit,
    onWhatsApp: () -> Unit,
    onPdf: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Button(onClick = onGallery, enabled = !busy, modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 3.dp),
            colors = ButtonDefaults.buttonColors(containerColor = KtaBlue)) {
            Text("GALERI", fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
        Button(onClick = onWhatsApp, enabled = hasPhoto && !busy, modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 3.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF168653))) {
            Text("KIRIM WA", fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
        Button(onClick = onPdf, enabled = hasPhoto && !busy, modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 3.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB3261E))) {
            Text("PDF", fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// Foto KTA disimpan lokal per akun agar tetap ada setelah pindah layar atau aplikasi dibuka ulang.
private fun ktaPhotoFile(context: android.content.Context, memberId: String, side: String): File {
    val safeMemberId = memberId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "ANGGOTA" }
    val directory = File(context.filesDir, "kta_photos/$safeMemberId")
    if (!directory.exists() && !directory.mkdirs()) {
        throw Exception("Folder penyimpanan foto KTA tidak dapat dibuat.")
    }
    return File(directory, "$side.jpg")
}

private fun saveKtaPhotoLocally(
    context: android.content.Context,
    memberId: String,
    side: String,
    bitmap: Bitmap
) {
    val target = ktaPhotoFile(context, memberId, side)
    val temporary = File(target.parentFile, "$side.jpg.tmp")
    FileOutputStream(temporary).use { output ->
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 94, output)) {
            throw Exception("Foto KTA gagal disimpan.")
        }
        output.flush()
    }
    if (target.exists() && !target.delete()) {
        temporary.delete()
        throw Exception("Foto KTA lama tidak dapat diperbarui.")
    }
    if (!temporary.renameTo(target)) {
        temporary.delete()
        throw Exception("Foto KTA tidak berhasil disimpan ke perangkat.")
    }
}

private fun loadKtaPhotoLocally(
    context: android.content.Context,
    memberId: String,
    side: String
): Bitmap? {
    val file = ktaPhotoFile(context, memberId, side)
    return if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
}

private fun renderKtaCard(photo: Bitmap): Bitmap {
    val width = 550
    val height = 850
    val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val scale = maxOf(width.toFloat() / photo.width, height.toFloat() / photo.height)
    val scaledWidth = photo.width * scale
    val scaledHeight = photo.height * scale
    val destination = RectF(
        (width - scaledWidth) / 2f,
        (height - scaledHeight) / 2f,
        (width + scaledWidth) / 2f,
        (height + scaledHeight) / 2f
    )
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawColor(android.graphics.Color.WHITE)
    canvas.save()
    canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())
    canvas.drawBitmap(photo, null, destination, paint)
    canvas.restore()
    return output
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
