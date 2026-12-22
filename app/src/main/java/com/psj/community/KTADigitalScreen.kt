package com.psj.community

import android.content.ContentValues
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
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

private val KtaBlue = Color(0xFFF01868)
private val KtaBackground = Color(0xFFFFF5F8)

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

    // PDF MENGGUNAKAN FOTO RESMI
    val pdfLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/pdf")
        ) { uri: Uri? ->

            val bitmap = officialPhoto

            if (uri != null && bitmap != null) {
                scope.launch {
                    savingPdf = true
                    message = "Membuat PDF..."

                    try {
                        withContext(Dispatchers.IO) {
                            saveKtaPdf(uri, bitmap, context)
                        }

                        message = "PDF berhasil disimpan."

                    } catch (e: Exception) {
                        message = "Gagal membuat PDF: ${e.message}"
                    }

                    savingPdf = false
                }
            }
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

            // DUA SISI KTA: DEPAN DAN BELAKANG
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                val displayPhoto = selectedPhoto ?: officialPhoto

                Surface(
                    modifier = Modifier.weight(1f).aspectRatio(1.586f),
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    shadowElevation = 5.dp
                ) {
                    Column(Modifier.fillMaxSize()) {
                        Column(
                            Modifier.fillMaxWidth().background(Color(0xFF123B70)).padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("PSJ COMMUNITY", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                            Text("KARTU TANDA ANGGOTA", color = Color(0xFFFFD66B), fontSize = 6.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(
                            Modifier.weight(1f).fillMaxWidth().padding(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                Modifier.weight(0.78f).fillMaxHeight(0.88f),
                                shape = RoundedCornerShape(5.dp),
                                color = Color(0xFFEAF0F7)
                            ) {
                                if (displayPhoto != null) {
                                    Image(displayPhoto.asImageBitmap(), "Foto anggota KTA", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                } else {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text("FOTO", fontSize = 8.sp, color = Color.Gray)
                                    }
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1.22f), verticalArrangement = Arrangement.Center) {
                                Text("ID ANGGOTA", fontSize = 6.sp, color = Color.Gray)
                                Text(account.memberId.ifBlank { "-" }, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF123B70))
                                Spacer(Modifier.height(5.dp))
                                Text("NAMA", fontSize = 6.sp, color = Color.Gray)
                                Text(account.displayName.ifBlank { "ANGGOTA PSJ" }, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color(0xFF202A38), maxLines = 2)
                                Spacer(Modifier.height(5.dp))
                                Text("JABATAN", fontSize = 6.sp, color = Color.Gray)
                                Text(account.role.replace("_", " ").uppercase().ifBlank { "ANGGOTA" }, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = Color(0xFFB3261E), maxLines = 2)
                            }
                        }
                        Box(Modifier.fillMaxWidth().background(Color(0xFFB3261E)).padding(vertical = 3.dp), contentAlignment = Alignment.Center) {
                            Text("SOLID • PROFESIONAL • MAJU", color = Color.White, fontSize = 6.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f).aspectRatio(1.586f),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8FAFD),
                    shadowElevation = 5.dp
                ) {
                    Column(
                        Modifier.fillMaxSize().border(1.dp, Color(0xFFD7E0EC), RoundedCornerShape(10.dp)).padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("PSJ COMMUNITY", color = Color(0xFF123B70), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(2.dp))
                        Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0xFFB3261E))
                        )
                        Spacer(Modifier.height(5.dp))
                        Text("IDENTITAS KEANGGOTAAN", color = Color(0xFFB3261E), fontSize = 7.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(5.dp))
                        Text("Kartu ini merupakan tanda pengenal anggota PSJ Community.", color = Color(0xFF26364A), fontSize = 7.sp, lineHeight = 9.sp)
                        Spacer(Modifier.height(5.dp))
                        Text("Gunakan kartu ini untuk keperluan kegiatan dan koordinasi internal PSJ.", color = Color(0xFF26364A), fontSize = 7.sp, lineHeight = 9.sp)
                        Spacer(Modifier.weight(1f))
                        Text("SOLID • INFO PERKOPIAN • BERINTEGRASI", color = Color(0xFF123B70), fontSize = 6.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(3.dp))
                        Text("PENCARI SPXINSTANT SE-JABODETABEK", color = Color.Gray, fontSize = 5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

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

            // TOMBOL GALLERY, WA, PDF
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {

                Button(
                    onClick = {
                        galleryLauncher.launch("image/*")
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !loadingPhoto &&
                        !submitting &&
                        !sharing &&
                        !savingPdf,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KtaBlue
                    ),
                    contentPadding = PaddingValues(4.dp)
                ) {
                    Text(
                        "GALLERY",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = {
                        val bitmap = officialPhoto

                        if (bitmap != null) {
                            scope.launch {
                                sharing = true
                                message = "Menyiapkan foto KTA..."

                                try {
                                    val imageUri = withContext(Dispatchers.IO) {
                                        saveKtaImageForSharing(
                                            context,
                                            bitmap,
                                            account.memberId
                                        )
                                    }

                                    val shareIntent = Intent(
                                        Intent.ACTION_SEND
                                    ).apply {
                                        type = "image/jpeg"
                                        putExtra(
                                            Intent.EXTRA_STREAM,
                                            imageUri
                                        )
                                        clipData = ClipData.newUri(
                                            context.contentResolver,
                                            "Foto KTA PSJ",
                                            imageUri
                                        )
                                        addFlags(
                                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                                        )
                                    }

                                    context.startActivity(
                                        Intent.createChooser(
                                            shareIntent,
                                            "Kirim KTA melalui"
                                        )
                                    )

                                    message =
                                        "Pilih WhatsApp untuk mengirim foto KTA."

                                } catch (e: Exception) {
                                    message =
                                        "Gagal membagikan foto: ${e.message}"
                                }

                                sharing = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = officialPhoto != null &&
                        !loadingPhoto &&
                        !submitting &&
                        !sharing &&
                        !savingPdf,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF168653)
                    ),
                    contentPadding = PaddingValues(4.dp)
                ) {
                    Text(
                        "KIRIM WA",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = {
                        val fileName =
                            "KTA_PSJ_${account.memberId.ifBlank { "ANGGOTA" }}.pdf"

                        pdfLauncher.launch(fileName)
                    },
                    modifier = Modifier.weight(1f),
                    enabled = officialPhoto != null &&
                        !loadingPhoto &&
                        !submitting &&
                        !sharing &&
                        !savingPdf,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFB3261E)
                    ),
                    contentPadding = PaddingValues(4.dp)
                ) {
                    Text(
                        "PDF",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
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
