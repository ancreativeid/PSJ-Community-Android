package com.psj.community

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.core.content.FileProvider
import java.io.File
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.net.Uri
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.UserAccount
import com.psj.community.data.remote.CloudinaryUploader
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private val QrisPink = Color(0xFFE6005C)
private val QrisBackground = Color(0xFFFFF4F7)
private val QrisInk = Color(0xFF262129)
private val QrisMuted = Color(0xFF625B65)
private const val QRIS_SUPER_ADMIN_UID = "3PAhthNZ12V4c3kIIh2fN4DacYF3"
// QRIS bersama disimpan sebagai URL gambar pada Realtime Database, sedangkan berkas gambar berada di Cloudinary.\nprivate const val QRIS_DATABASE_URL =
    "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"

@Composable
fun QRISScreen(
    account: UserAccount,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember {
        context.getSharedPreferences("psj_qris_preferences", Context.MODE_PRIVATE)
    }
    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    val canManageQris = uid == QRIS_SUPER_ADMIN_UID &&
        account.role.equals("super_admin", ignoreCase = true) &&
        account.status.equals("active", ignoreCase = true)

    var qrisUri by remember {
        mutableStateOf<Uri?>(preferences.getString("qris_image_uri", null)?.let(Uri::parse))
    }
    var qrisBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var sharedQrisUrl by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Memuat QRIS resmi PSJ...") }

    LaunchedEffect(Unit) {
        try {
            val snapshot = FirebaseDatabase.getInstance(QRIS_DATABASE_URL)
                .reference.child("app_config").child("qris").child("imageUrl")
                .get().await()
            sharedQrisUrl = snapshot.getValue(String::class.java).orEmpty()
            message = if (sharedQrisUrl.isBlank()) {
                "QRIS resmi PSJ belum diunggah oleh Super Admin."
            } else {
                "QRIS resmi PSJ berhasil dimuat."
            }
        } catch (e: Exception) {
            message = "Gagal memuat QRIS bersama: ${e.message ?: "periksa koneksi atau izin Firebase"}"
        }
    }

    LaunchedEffect(qrisUri, sharedQrisUrl) {
        if (sharedQrisUrl.isNotBlank()) {
            qrisBitmap = null
        } else {
            qrisBitmap = try {
                qrisUri?.let { uri ->
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it)
                    }
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && canManageQris) {
            scope.launch {
                loading = true
                message = "Mengunggah QRIS agar dapat dilihat semua anggota..."
                try {
                    context.contentResolver.openInputStream(uri)?.use {
                        val bitmap = BitmapFactory.decodeStream(it)
                        if (bitmap == null) throw Exception("File gambar tidak valid.")
                        qrisBitmap = bitmap
                    } ?: throw Exception("Gambar tidak dapat dibaca.")

                    val uploadedUrl = CloudinaryUploader.uploadImage(
                        context.contentResolver,
                        uri
                    )
                    FirebaseDatabase.getInstance(QRIS_DATABASE_URL)
                        .reference.child("app_config").child("qris")
                        .updateChildren(
                            mapOf(
                                "imageUrl" to uploadedUrl,
                                "updatedAt" to System.currentTimeMillis(),
                                "updatedBy" to account.memberId
                            )
                        ).await()

                    sharedQrisUrl = uploadedUrl
                    qrisUri = uri
                    try {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                        preferences.edit().putString("qris_image_uri", uri.toString()).apply()
                    } catch (_: Exception) {
                        // QRIS bersama sudah tersimpan di Cloudinary dan Firebase.
                    }
                    message = "Berhasil! QRIS resmi sekarang tersedia untuk seluruh anggota PSJ."
                } catch (e: Exception) {
                    message = "Upload QRIS gagal: ${e.message ?: "kesalahan tidak diketahui"}"
                } finally {
                    loading = false
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(QrisBackground)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().background(QrisPink)
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) {
                Text("‹", color = Color.White, fontSize = 30.sp)
            }
            Column {
                Text("QRIS PSJ", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text("Pembayaran Digital PSJ", color = Color.White, fontSize = 12.sp)
            }
        }

        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("PEMBAYARAN QRIS", color = QrisInk, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Pindai kode QR untuk melakukan pembayaran",
                color = QrisMuted, fontSize = 12.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(0.88f)
                    .border(1.dp, Color(0xFFF1D5DF), RoundedCornerShape(18.dp)),
                shape = RoundedCornerShape(18.dp), color = Color.White, shadowElevation = 7.dp
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("PSJ COMMUNITY", color = QrisPink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Text("QRIS PEMBAYARAN", color = QrisMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(16.dp))

                    Surface(
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                            .border(1.dp, Color(0xFFE8E1E5), RoundedCornerShape(12.dp)),
                        shape = RoundedCornerShape(12.dp), color = Color(0xFFFFFAFC)
                    ) {
                        when {
                            sharedQrisUrl.isNotBlank() -> AsyncImage(
                                model = sharedQrisUrl,
                                contentDescription = "QRIS resmi PSJ",
                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                contentScale = ContentScale.Fit
                            )
                            qrisBitmap != null -> Image(
                                bitmap = qrisBitmap!!.asImageBitmap(),
                                contentDescription = "Pratinjau QRIS PSJ",
                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                contentScale = ContentScale.Fit
                            )
                            else -> Box(Modifier.fillMaxSize().padding(18.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("▦", color = Color(0xFFE8B8C9), fontSize = 76.sp)
                                    Text("AREA QRIS", color = QrisMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Gambar QRIS resmi akan tampil di sini",
                                        color = QrisMuted, fontSize = 10.sp, textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text("Scan / Pindai untuk membayar", color = QrisInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Pastikan nama merchant sesuai sebelum menyelesaikan pembayaran.",
                        color = QrisMuted, fontSize = 10.sp, textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            if (loading) {
                CircularProgressIndicator(color = QrisPink, modifier = Modifier.size(24.dp))
                Spacer(Modifier.height(8.dp))
            }
            Text(message, color = QrisMuted, fontSize = 11.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))

            if (canManageQris) {
                Button(
                    onClick = { galleryLauncher.launch(arrayOf("image/*")) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = QrisPink),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !loading
                ) {
                    Text(
                        if (sharedQrisUrl.isBlank()) "UNGGAH QRIS DARI GALERI" else "GANTI QRIS RESMI",
                        fontSize = 13.sp, fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(Modifier.height(9.dp))
            }

            Button(
                onClick = {
                    scope.launch {
                        try {
                            val imageToShare = if (sharedQrisUrl.isNotBlank()) {
                                withContext(Dispatchers.IO) {
                                    val bitmap = URL(sharedQrisUrl).openStream().use {
                                        BitmapFactory.decodeStream(it)
                                    } ?: throw Exception("Gambar QRIS tidak dapat diunduh.")
                                    val folder = File(context.cacheDir, "qris_share").apply { mkdirs() }
                                    val file = File(folder, "qris_psj.jpg")
                                    file.outputStream().use { output ->
                                        bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, output)
                                    }
                                    FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                }
                            } else {
                                qrisUri ?: throw Exception("QRIS belum tersedia.")
                            }
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "image/*"
                                putExtra(Intent.EXTRA_STREAM, imageToShare)
                                clipData = ClipData.newUri(
                                    context.contentResolver,
                                    "QRIS PSJ",
                                    imageToShare
                                )
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(
                                Intent.createChooser(shareIntent, "Kirim QRIS PSJ melalui WhatsApp")
                            )
                        } catch (e: Exception) {
                            message = "Gagal membagikan QRIS: ${e.message ?: "kesalahan tidak diketahui"}"
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                enabled = sharedQrisUrl.isNotBlank() || qrisUri != null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF168653),
                    disabledContainerColor = Color(0xFFB7C9BF)
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("KIRIM / BAGIKAN QRIS", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
            }

            Spacer(Modifier.height(8.dp))
            Text(
                if (canManageQris) {
                    "Hanya Super Admin yang dapat mengganti QRIS. Anggota lain hanya dapat melihat dan membagikan QRIS resmi."
                } else {
                    "QRIS ini dibagikan dari satu sumber resmi agar seluruh anggota melihat gambar yang sama."
                },
                color = QrisMuted, fontSize = 10.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))
        }
    }
}
