package com.psj.community

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.database.FirebaseDatabase
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.psj.community.data.model.PSJMemberProfile
import com.psj.community.data.model.UserAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private val KtaBlue = Color(0xFF0756A5)
private val KtaDark = Color(0xFF172B4D)

private const val KTA_DATABASE_URL =
    "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"

@Composable
fun KTADigitalScreen(
    account: UserAccount,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var profile by remember {
        mutableStateOf<PSJMemberProfile?>(null)
    }

    var selectedPhoto by remember {
        mutableStateOf<Bitmap?>(null)
    }

    var loading by remember {
        mutableStateOf(true)
    }

    var loadingPhoto by remember {
        mutableStateOf(false)
    }

    var pickerCompleted by remember {
        mutableStateOf(false)
    }

    var errorMessage by remember {
        mutableStateOf("")
    }

    val galleryLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri: Uri? ->

            pickerCompleted = true

            if (uri != null) {
                scope.launch {
                    loadingPhoto = true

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

                    if (selectedPhoto == null) {
                        errorMessage = "Foto tidak dapat dibuka."
                    }
                }
            }
        }

    // Gallery dibuka otomatis ketika halaman KTA pertama kali tampil.
    LaunchedEffect(Unit) {
        if (account.memberId.isNotBlank()) {
            galleryLauncher.launch("image/*")
        }
    }

    // Mengambil identitas anggota dari Firebase.
    LaunchedEffect(account.memberId) {
        if (account.memberId.isBlank()) {
            loading = false
            return@LaunchedEffect
        }

        try {
            val snapshot = FirebaseDatabase
                .getInstance(KTA_DATABASE_URL)
                .reference
                .child("members")
                .child("active")
                .child(account.memberId)
                .get()
                .await()

            profile = snapshot.getValue(
                PSJMemberProfile::class.java
            )?.copy(
                id = account.memberId,
                name = snapshot.child("name")
                    .getValue(String::class.java)
                    ?.takeIf { it.isNotBlank() }
                    ?: account.displayName
            )

            if (profile == null) {
                errorMessage = "Data anggota tidak ditemukan."
            }

        } catch (e: Exception) {
            errorMessage = e.localizedMessage
                ?: "Gagal mengambil data anggota."
        }

        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFEAF3FC))
    ) {

        // HEADER
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(KtaBlue)
                .padding(16.dp),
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

        if (account.memberId.isBlank()) {

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "KTA Digital hanya tersedia untuk akun anggota yang memiliki ID PSJ.",
                    modifier = Modifier.padding(24.dp),
                    color = KtaDark,
                    textAlign = TextAlign.Center
                )
            }

        } else if (loading) {

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = KtaBlue)
            }

        } else if (profile == null) {

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    errorMessage.ifBlank {
                        "Data anggota belum tersedia."
                    },
                    color = Color(0xFFB3261E),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp)
                )
            }

        } else {

            val member = profile!!

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                Text(
                    "KARTU TANDA ANGGOTA",
                    color = KtaDark,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Spacer(Modifier.height(14.dp))

                // KARTU KTA
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.58f),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    shadowElevation = 7.dp
                ) {
                    Column {

                        // BAGIAN ATAS KARTU
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(KtaBlue)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = androidx.compose.ui.res
                                    .painterResource(R.drawable.psj_logo),
                                contentDescription = "Logo PSJ",
                                modifier = Modifier.size(43.dp)
                            )

                            Spacer(Modifier.width(10.dp))

                            Column {
                                Text(
                                    "PSJ COMMUNITY",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )

                                Text(
                                    "PENCARI SPXINSTANT SE-JABODETABEK",
                                    color = Color.White,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // IDENTITAS DAN FOTO
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {

                            // FOTO PERSEGI PANJANG
                            Surface(
                                modifier = Modifier
                                    .width(82.dp)
                                    .fillMaxHeight(),
                                shape = RoundedCornerShape(7.dp),
                                color = Color(0xFFEAF3FC)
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
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "FOTO\nANGGOTA",
                                            color = KtaBlue,
                                            fontSize = 10.sp,
                                            textAlign = TextAlign.Center,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.width(10.dp))

                            Column(
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    member.name,
                                    color = KtaDark,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )

                                Spacer(Modifier.height(5.dp))

                                KtaInfo("ID", member.id)
                                KtaInfo("JABATAN", member.position)
                                KtaInfo("WILAYAH", member.region)

                                Spacer(Modifier.height(5.dp))

                                Text(
                                    "ANGGOTA AKTIF PSJ",
                                    color = Color(0xFF167044),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            // QR CODE
                            val qrBitmap = remember(
                                member.id,
                                member.name
                            ) {
                                createKtaQr(
                                    "PSJ|${member.id}|${member.name}"
                                )
                            }

                            if (qrBitmap != null) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "QR Code KTA",
                                    modifier = Modifier.size(62.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                if (loadingPhoto) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(25.dp),
                        color = KtaBlue
                    )

                    Text(
                        "Memuat foto...",
                        color = KtaDark,
                        fontSize = 12.sp
                    )

                } else if (!pickerCompleted) {
                    Text(
                        "Membuka galeri...",
                        color = KtaDark,
                        fontSize = 12.sp
                    )
                }

                if (errorMessage.isNotBlank()) {
                    Text(
                        errorMessage,
                        color = Color(0xFFB3261E),
                        fontSize = 12.sp
                    )
                }

                Button(
                    onClick = {
                        galleryLauncher.launch("image/*")
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KtaBlue
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        if (selectedPhoto == null) {
                            "PILIH FOTO KTA"
                        } else {
                            "GANTI FOTO"
                        },
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    "Foto yang dipilih digunakan untuk tampilan KTA pada perangkat ini.",
                    color = Color(0xFF52657D),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun KtaInfo(
    label: String,
    value: String
) {
    Column(
        modifier = Modifier.padding(bottom = 3.dp)
    ) {
        Text(
            label,
            color = Color(0xFF52657D),
            fontSize = 7.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            value.ifBlank { "-" },
            color = KtaDark,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

private fun createKtaQr(
    content: String
): Bitmap? {
    return try {
        val matrix = QRCodeWriter().encode(
            content,
            BarcodeFormat.QR_CODE,
            250,
            250
        )

        val bitmap = Bitmap.createBitmap(
            250,
            250,
            Bitmap.Config.ARGB_8888
        )

        for (x in 0 until 250) {
            for (y in 0 until 250) {
                bitmap.setPixel(
                    x,
                    y,
                    if (matrix[x, y]) {
                        android.graphics.Color.BLACK
                    } else {
                        android.graphics.Color.WHITE
                    }
                )
            }
        }

        bitmap
    } catch (_: Exception) {
        null
    }
}
