```kotlin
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val KtaBlue = Color(0xFF0756A5)
private val KtaBackground = Color(0xFFEAF3FC)

@Composable
fun KTADigitalScreen(
    account: com.psj.community.data.model.UserAccount,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedPhoto by remember {
        mutableStateOf<Bitmap?>(null)
    }

    var loadingPhoto by remember {
        mutableStateOf(false)
    }

    var sharing by remember {
        mutableStateOf(false)
    }

    var savingPdf by remember {
        mutableStateOf(false)
    }

    var message by remember {
        mutableStateOf("")
    }

    // GALLERY
    val galleryLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri: Uri? ->

            if (uri != null) {
                scope.launch {
                    loadingPhoto = true
                    message = "Memuat foto..."

                    selectedPhoto = withContext(Dispatchers.IO) {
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

                    loadingPhoto = false

                    message = if (selectedPhoto != null) {
                        "Foto berhasil dipilih."
                    } else {
                        "Foto tidak dapat dibuka."
                    }
                }
            }
        }

    // PDF
    val pdfLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/pdf")
        ) { uri: Uri? ->

            val bitmap = selectedPhoto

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

    // OTOMATIS MEMBUKA GALLERY
    LaunchedEffect(Unit) {
        galleryLauncher.launch("image/*")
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
                color = Color(0xFF172B4D),
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Spacer(Modifier.height(18.dp))

            // KOTAK KTA PORTRAIT
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .aspectRatio(54f / 85.6f)
                    .border(
                        1.dp,
                        Color(0xFFB8CBE0),
                        RoundedCornerShape(12.dp)
                    ),
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                shadowElevation = 7.dp
            ) {
                if (selectedPhoto != null) {
                    Image(
                        bitmap = selectedPhoto!!.asImageBitmap(),
                        contentDescription = "Foto KTA",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White)
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            if (loadingPhoto || sharing || savingPdf) {
                CircularProgressIndicator(
                    modifier = Modifier.size(25.dp),
                    color = KtaBlue
                )

                Spacer(Modifier.height(8.dp))
            }

            if (message.isNotBlank()) {
                Text(
                    message,
                    color = Color(0xFF52657D),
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
                    enabled = !loadingPhoto && !sharing && !savingPdf,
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
                        val bitmap = selectedPhoto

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

                                    message = "Pilih WhatsApp untuk mengirim foto KTA."

                                } catch (e: Exception) {
                                    message = "Gagal membagikan foto: ${e.message}"
                                }

                                sharing = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = selectedPhoto != null &&
                        !loadingPhoto && !sharing && !savingPdf,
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
                    enabled = selectedPhoto != null &&
                        !loadingPhoto && !sharing && !savingPdf,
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

            Spacer(Modifier.height(20.dp))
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


// BUAT PDF BERISI FOTO SAJA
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
```
