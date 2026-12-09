package com.psj.community

import android.content.ClipData
import android.content.Intent
import android.graphics.BitmapFactory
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
import android.net.Uri
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val QrisPink = Color(0xFFE6005C)
private val QrisBackground = Color(0xFFFFF4F7)
private val QrisInk = Color(0xFF262129)
private val QrisMuted = Color(0xFF625B65)

@Composable
fun QRISScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("psj_qris_preferences", android.content.Context.MODE_PRIVATE) }
    var qrisUri by remember { mutableStateOf<Uri?>(preferences.getString("qris_image_uri", null)?.let(Uri::parse)) }
    var qrisBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

    LaunchedEffect(qrisUri) {
        qrisBitmap = try {
            qrisUri?.let { uri ->
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }
        } catch (_: Exception) {
            null
        }
        if (qrisUri != null && qrisBitmap == null) {
            message = "Gambar QRIS tidak dapat diakses. Silakan pilih ulang dari galeri."
            qrisUri = null
            preferences.edit().remove("qris_image_uri").apply()
        }
    }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("QRIS resmi PSJ belum ditambahkan.") }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            loading = true
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    qrisBitmap = BitmapFactory.decodeStream(input)
                }
                qrisUri = if (qrisBitmap != null) uri else null
                if (qrisBitmap != null) {
                    try {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                        preferences.edit().putString("qris_image_uri", uri.toString()).apply()
                    } catch (_: Exception) {
                        message = "Gambar terpilih, tetapi izin penyimpanan perlu dipilih ulang jika aplikasi ditutup."
                    }
                }
                message = if (qrisBitmap != null) {
                    "Gambar berhasil dipilih untuk pratinjau."
                } else {
                    "Gambar tidak dapat dibuka. Silakan pilih file gambar lain."
                }
            } catch (e: Exception) {
                qrisBitmap = null
                qrisUri = null
                message = "Gagal membuka gambar: ${e.message ?: "kesalahan tidak diketahui"}"
            } finally {
                loading = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(QrisBackground)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(QrisPink)
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) {
                Text("‹", color = Color.White, fontSize = 30.sp)
            }
            Column {
                Text(
                    "QRIS PSJ",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "Pembayaran Digital PSJ",
                    color = Color.White,
                    fontSize = 12.sp
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "PEMBAYARAN QRIS",
                color = QrisInk,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Pindai kode QR untuk melakukan pembayaran",
                color = QrisMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))

            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .border(1.dp, Color(0xFFF1D5DF), RoundedCornerShape(18.dp)),
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                shadowElevation = 7.dp
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "PSJ COMMUNITY",
                        color = QrisPink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        "QRIS PEMBAYARAN",
                        color = QrisMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(16.dp))

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .border(1.dp, Color(0xFFE8E1E5), RoundedCornerShape(12.dp)),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFFAFC)
                    ) {
                        if (qrisBitmap != null) {
                            Image(
                                bitmap = qrisBitmap!!.asImageBitmap(),
                                contentDescription = "Pratinjau kode QRIS PSJ",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "▦",
                                        color = Color(0xFFE8B8C9),
                                        fontSize = 76.sp
                                    )
                                    Text(
                                        "AREA QRIS",
                                        color = QrisMuted,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Gambar QRIS resmi akan tampil di sini",
                                        color = QrisMuted,
                                        fontSize = 10.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Scan / Pindai untuk membayar",
                        color = QrisInk,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Pastikan nama merchant sesuai sebelum menyelesaikan pembayaran.",
                        color = QrisMuted,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            if (loading) {
                CircularProgressIndicator(color = QrisPink, modifier = Modifier.size(24.dp))
                Spacer(Modifier.height(8.dp))
            }
            Text(
                message,
                color = QrisMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))

            Button(
                onClick = { galleryLauncher.launch(arrayOf("image/*")) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = QrisPink),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    "PILIH QRIS DARI GALERI",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.height(9.dp))
            Button(
                onClick = {
                    val imageUri = qrisUri
                    if (imageUri != null) {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/*"
                            putExtra(Intent.EXTRA_STREAM, imageUri)
                            clipData = ClipData.newUri(
                                context.contentResolver,
                                "QRIS PSJ",
                                imageUri
                            )
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(
                            Intent.createChooser(shareIntent, "Kirim QRIS melalui WhatsApp")
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                enabled = qrisUri != null && !loading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF168653),
                    disabledContainerColor = Color(0xFFB7C9BF)
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    "KIRIM WHATSAPP",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Untuk saat ini gambar hanya tampil sebagai pratinjau di perangkat ini.",
                color = QrisMuted,
                fontSize = 10.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))
        }
    }
}
