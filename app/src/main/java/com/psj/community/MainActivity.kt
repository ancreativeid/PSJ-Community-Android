@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community

import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import com.psj.community.data.model.PSJEvent
import com.psj.community.data.repository.PSJEventRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.psj.community.ProposalScreen
import com.psj.community.ResignationScreen
import com.psj.community.NotificationScreen
import com.psj.community.data.repository.PSJNotificationRepository
import com.psj.community.ui.screens.OrganizationScreen
import com.psj.community.ui.screens.RegistrationApprovalScreen
import com.psj.community.ui.screens.AdminManagementScreen
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.auth.FirebaseAuthRepository
import com.psj.community.data.model.UserAccount
import com.psj.community.ui.theme.MyComposeApplicationTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private val PSJBlue = Color(0xFF0756A5)
private val PSJLightBlue = Color(0xFFEAF3FC)
private val PSJDark = Color(0xFF172B4D)
private val PSJMuted = Color(0xFF52657D)

private const val SUPER_ADMIN_UID =
    "3PAhthNZ12V4c3kIIh2fN4DacYF3"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MyComposeApplicationTheme {
                PSJApp()
            }
        }
    }
}

@Composable
fun PSJApp() {
    var currentPage by remember { mutableStateOf(0) }
    var registrationReturnPage by remember { mutableIntStateOf(2) }
    var loggedInAccount by remember { mutableStateOf<UserAccount?>(null) }

    val authRepository = remember { FirebaseAuthRepository() }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1800)
        currentPage = 1
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = PSJLightBlue
    ) {
        when (currentPage) {

            0 -> SplashScreen()

            1 -> WelcomeScreen(
                onStart = {
                    currentPage = 2
                }
            )

            2 -> LoginScreen(
                authRepository = authRepository,
                onBack = {
                    currentPage = 1
                },
                onLoginSuccess = {
                    loggedInAccount = it
                    currentPage = 3
                },
                onRegistration = {
                    registrationReturnPage = 2
                    currentPage = 4
                }
            )

            3 -> loggedInAccount?.let { account ->
                DashboardScreen(
                    account = account,
                    onLogout = {
                        authRepository.logout()
                        loggedInAccount = null
                        currentPage = 1
                    },
                    onRegistration = {
                        registrationReturnPage = 3
                        currentPage = 4
                    }
                )
            }

            4 -> PSJRegistrationScreen(
                onBack = {
                    currentPage = registrationReturnPage
                }
            )
        }
    }
}

@Composable
private fun PSJLogo(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.psj_logo),
        contentDescription = "Logo PSJ",
        modifier = modifier
    )
}

// ======================================================
// TENTANG APLIKASI
// ======================================================

@Composable
fun AboutApplicationScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PSJLightBlue)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PSJBlue)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) {
                Text("‹ KEMBALI", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "TENTANG APLIKASI",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = PSJBlue
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PSJLogo(Modifier.size(104.dp).background(Color.White, RoundedCornerShape(18.dp)).padding(8.dp))
                    Spacer(Modifier.height(14.dp))
                    Text("PSJ COMMUNITY", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Pencari Spxinstant Jabodetabek", color = Color.White, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("SOLID • PROFESIONAL • MAJU", color = Color(0xFFFFD66B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Versi Aplikasi 2.0", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
                }
            }

            AboutInfoCard(
                title = "TENTANG PSJ",
                body = "PSJ Community adalah wadah kebersamaan Pencari Spxinstant se-Jabodetabek. Komunitas ini dibangun untuk mempererat persaudaraan, menjaga komunikasi, berbagi informasi perkopian, serta mendorong kegiatan yang positif dan bermanfaat bagi seluruh anggota."
            )
            AboutInfoCard(
                title = "TUJUAN APLIKASI",
                body = "Aplikasi PSJ Community dibuat sebagai pusat informasi dan layanan digital komunitas. Anggota dapat mengakses informasi organisasi, data keanggotaan, kegiatan, administrasi kas, dokumentasi, serta layanan komunitas melalui satu aplikasi."
            )
            AboutInfoCard(
                title = "FITUR APLIKASI",
                body = "• Dashboard dan informasi komunitas\n• Profil organisasi dan data anggota\n• KTA Digital\n• Pendaftaran dan verifikasi anggota\n• Acara komunitas dan absensi digital\n• Kas Digital: Bulanan, Anniversary, dan Solidaritas\n• Dokumentasi kegiatan\n• Proposal Otomatis\n• Notifikasi\n• URC Darurat untuk laporan dan koordinasi bantuan"
            )
            AboutInfoCard(
                title = "NILAI DAN KOMITMEN",
                body = "SOLID: menjaga persaudaraan dan saling mendukung.\nPROFESIONAL: mengutamakan tanggung jawab, keterbukaan, dan tata kelola yang baik.\nMAJU: terus belajar, berinovasi, dan mengembangkan potensi anggota untuk kemajuan bersama."
            )
            AboutInfoCard(
                title = "INFORMASI ORGANISASI",
                body = "Nama: PSJ Community\nWilayah: Jabodetabek\nTahun berdiri: 2025\nSlogan: Solid • Profesional • Maju"
            )
            Text(
                "Dikembangkan untuk Keluarga Besar PSJ Community.\n© 2026 PSJ Community",
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                color = PSJMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun AboutInfoCard(title: String, body: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        shadowElevation = 2.dp
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = PSJBlue, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            Text(body, color = PSJDark, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}

// ======================================================
// SPLASH SCREEN
// ======================================================

@Composable
fun SplashScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PSJBlue)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        PSJLogo(
            Modifier
                .widthIn(max = 260.dp)
                .fillMaxWidth()
                .height(130.dp)
        )

        Spacer(Modifier.height(14.dp))

        Text(
            "PSJ COMMUNITY",
            color = Color.White,
            fontSize = 29.sp,
            fontWeight = FontWeight.ExtraBold
        )

        Spacer(Modifier.height(8.dp))

        Text(
            "Solid • Profesional • Maju",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )

        Spacer(Modifier.height(42.dp))

        CircularProgressIndicator(color = Color.White)

        Spacer(Modifier.height(14.dp))

        Text(
            "Mohon Tunggu...",
            color = Color.White,
            fontSize = 14.sp
        )
    }
}

// ======================================================
// WELCOME SCREEN
// ======================================================

@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    val scrollState = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF020B2C),
                        Color(0xFF071B4A),
                        Color(0xFF03102F)
                    )
                )
            )
    ) {
        // Kilau dekoratif agar nuansa anniversary terasa tanpa mengganggu teks.
        Text(
            "✦     ✧       ✦       ✧      ✦",
            color = Color(0xFFFFD36A),
            fontSize = 20.sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp)
        )
        Text(
            "🎆       ✨       🎇",
            fontSize = 32.sp,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = 5.dp)
        )
        Text(
            "✧       ✦       ✧       ✦",
            color = Color(0xFFFFD36A),
            fontSize = 20.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 22.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color(0xFF12366C),
                    shape = RoundedCornerShape(bottomEnd = 14.dp)
                ) {
                    Text(
                        "ANNIVERSARY CELEBRATION",
                        color = Color(0xFFFFD36A),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
                Surface(
                    color = Color(0xFF12366C),
                    shape = RoundedCornerShape(bottomStart = 14.dp)
                ) {
                    Text(
                        "HAPPY ANNIVERSARY!",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            Surface(
                modifier = Modifier.size(154.dp),
                shape = CircleShape,
                color = Color.White,
                border = androidx.compose.foundation.BorderStroke(4.dp, Color(0xFFD71920)),
                shadowElevation = 12.dp
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(15.dp)
                ) {
                    PSJLogo(
                        Modifier
                            .fillMaxWidth()
                            .height(86.dp)
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            Text(
                "Selamat Datang",
                color = Color.White,
                fontSize = 29.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(5.dp))

            Text(
                "PSJ - Pencari Spxinstant Jabodetabek",
                color = Color(0xFFF2F5FF),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(18.dp))

            Surface(
                color = Color(0xDD252B38),
                shape = RoundedCornerShape(28.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF68748A))
            ) {
                Text(
                    "🎊  Version 5.0 - Anniversary Edition  🎊",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 17.dp, vertical = 11.dp)
                )
            }

            Spacer(Modifier.height(22.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xE9212630),
                shape = RoundedCornerShape(24.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF657187)),
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        "Terima kasih telah menjadi bagian dari perjalanan 1 tahun PSJ.",
                        color = Color.White,
                        fontSize = 15.sp,
                        lineHeight = 23.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "Aplikasi ini dibuat sebagai langkah awal digitalisasi komunitas untuk memberikan kemudahan dalam pelayanan anggota, administrasi, serta kegiatan komunitas.",
                        color = Color(0xFFF0F2F7),
                        fontSize = 14.sp,
                        lineHeight = 22.sp
                    )
                    Text(
                        "Semoga aplikasi ini dapat memberikan manfaat bagi seluruh Keluarga Besar PSJ - Pencari Spxinstant se-Jabodetabek.",
                        color = Color(0xFFF0F2F7),
                        fontSize = 14.sp,
                        lineHeight = 22.sp
                    )
                    Text(
                        "Mari bersama-sama membangun komunitas yang semakin modern, tertib, kompak, dan profesional.",
                        color = Color(0xFFF0F2F7),
                        fontSize = 14.sp,
                        lineHeight = 22.sp
                    )
                }
            }

            Spacer(Modifier.height(26.dp))

            Button(
                onClick = onStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFD90000),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(18.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 5.dp)
            ) {
                Text(
                    "MULAI",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.sp
                )
            }

            Spacer(Modifier.height(28.dp))

            Text(
                "Dipersembahkan untuk Anniversary 1 Tahun PSJ\nPSJ - Pencari Spxinstant se-Jabodetabek",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                lineHeight = 21.sp
            )

            Spacer(Modifier.height(14.dp))

            Text(
                "© 2026 Seluruh Hak Cipta Dilindungi",
                color = Color(0xFFD5DCEC),
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(18.dp))
        }
    }
}

// ======================================================
// LOGIN SCREEN
// ======================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    authRepository: FirebaseAuthRepository,
    onBack: () -> Unit,
    onLoginSuccess: (UserAccount) -> Unit,
    onRegistration: () -> Unit
) {
    var memberId by remember { mutableStateOf("") }
    var adminEmail by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var adminLoginMode by remember { mutableStateOf(false) }
    var logoTaps by remember { mutableIntStateOf(0) }
    var rememberMe by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf("") }
    var infoMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PSJLightBlue)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        PSJLogo(
            Modifier
                .widthIn(max = 190.dp)
                .fillMaxWidth()
                .height(90.dp)
                .clickable {
                    logoTaps++
                    if (logoTaps >= 5) {
                        adminLoginMode = !adminLoginMode
                        logoTaps = 0
                        errorMessage = ""
                        infoMessage = ""
                        password = ""
                    }
                }
        )

        Spacer(Modifier.height(6.dp))
        Text(
            "PSJ COMMUNITY",
            color = PSJBlue,
            fontSize = 25.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(18.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color.White,
            shape = RoundedCornerShape(20.dp),
            shadowElevation = 5.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    if (adminLoginMode) "LOGIN SUPER ADMIN" else "LOGIN ANGGOTA",
                    color = PSJBlue,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (adminLoginMode)
                        "Masuk menggunakan email dan password Super Admin."
                    else
                        "Masuk menggunakan ID-PSJ dan password anggota.",
                    color = PSJDark,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))

                if (adminLoginMode) {
                    OutlinedTextField(
                        value = adminEmail,
                        onValueChange = {
                            adminEmail = it
                            errorMessage = ""
                            infoMessage = ""
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Email Super Admin", color = PSJBlue) },
                        placeholder = { Text("Masukkan email terdaftar", color = PSJMuted) },
                        singleLine = true,
                        enabled = !isLoading,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        colors = TextFieldDefaults.outlinedTextFieldColors(
                            textColor = PSJDark,
                            focusedBorderColor = PSJBlue,
                            unfocusedBorderColor = PSJMuted,
                            cursorColor = PSJBlue
                        )
                    )
                } else {
                    OutlinedTextField(
                        value = memberId,
                        onValueChange = {
                            memberId = it.uppercase().filter { ch -> ch.isLetterOrDigit() || ch == '-' }.take(7)
                            errorMessage = ""
                            infoMessage = ""
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("ID Anggota", color = PSJBlue) },
                        placeholder = { Text("Contoh: PSJ-006", color = PSJMuted) },
                        singleLine = true,
                        enabled = !isLoading,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        colors = TextFieldDefaults.outlinedTextFieldColors(
                            textColor = PSJDark,
                            focusedBorderColor = PSJBlue,
                            unfocusedBorderColor = PSJMuted,
                            cursorColor = PSJBlue
                        )
                    )
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMessage = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Password", color = PSJBlue) },
                    singleLine = true,
                    enabled = !isLoading,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showPassword = !showPassword }) {
                            Text(
                                if (showPassword) "SEMBUNYIKAN" else "LIHAT",
                                color = PSJBlue,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = TextFieldDefaults.outlinedTextFieldColors(
                        textColor = PSJDark,
                        focusedBorderColor = PSJBlue,
                        unfocusedBorderColor = PSJMuted,
                        cursorColor = PSJBlue
                    )
                )

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = rememberMe,
                            onCheckedChange = { rememberMe = it },
                            colors = CheckboxDefaults.colors(checkedColor = PSJBlue)
                        )
                        Text("Ingat saya", color = PSJDark, fontSize = 13.sp)
                    }

                    TextButton(
                        enabled = !isLoading && if (adminLoginMode) adminEmail.contains("@") else memberId.matches(Regex("PSJ-\\d{3}")),
                        onClick = {
                            scope.launch {
                                errorMessage = ""
                                infoMessage = ""
                                isLoading = true
                                if (adminLoginMode) {
                                    try {
                                        FirebaseAuth.getInstance()
                                            .sendPasswordResetEmail(adminEmail.trim())
                                            .await()
                                        infoMessage = "Link reset password dikirim ke email Super Admin."
                                    } catch (e: Exception) {
                                        errorMessage = e.localizedMessage ?: "Gagal mengirim reset password."
                                    }
                                } else {
                                    authRepository.requestMemberPasswordReset(memberId).fold(
                                        onSuccess = {
                                            infoMessage = "Jika ID terdaftar, link pengaturan password dikirim ke email anggota."
                                        },
                                        onFailure = {
                                            errorMessage = it.message ?: "Gagal meminta link password."
                                        }
                                    )
                                }
                                isLoading = false
                            }
                        }
                    ) {
                        Text("Lupa Password", color = PSJBlue, fontSize = 13.sp)
                    }
                }

                if (errorMessage.isNotBlank()) {
                    Text(errorMessage, color = Color(0xFFB3261E), fontSize = 12.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                }
                if (infoMessage.isNotBlank()) {
                    Text(infoMessage, color = Color(0xFF167044), fontSize = 12.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                }

                Button(
                    onClick = {
                        val valid = if (adminLoginMode) adminEmail.contains("@") else memberId.matches(Regex("PSJ-\\d{3}"))
                        if (!valid || password.isBlank()) {
                            errorMessage = if (adminLoginMode)
                                "Email dan password wajib diisi."
                            else
                                "Masukkan ID-PSJ yang benar dan password."
                        } else {
                            scope.launch {
                                isLoading = true
                                errorMessage = ""
                                val result = if (adminLoginMode) {
                                    authRepository.login(adminEmail.trim(), password)
                                } else {
                                    authRepository.loginMember(memberId, password)
                                }
                                isLoading = false
                                result.fold(
                                    onSuccess = { onLoginSuccess(it) },
                                    onFailure = {
                                        errorMessage = it.message ?: "Login gagal. Periksa data masuk."
                                    }
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PSJBlue,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("LOGIN", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }

                if (adminLoginMode) {
                    TextButton(
                        onClick = {
                            adminLoginMode = false
                            password = ""
                            errorMessage = ""
                            infoMessage = ""
                        }
                    ) {
                        Text("Kembali ke Login Anggota", color = PSJBlue)
                    }
                } else {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Belum punya akun? Hubungi Pengurus",
                        color = PSJDark,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    OutlinedButton(
                        onClick = onRegistration,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PSJBlue)
                    ) {
                        Text("+  Formulir Pendaftaran Anggota", fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Login Super Admin: ketuk logo PSJ 5 kali.",
                        color = PSJMuted,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                TextButton(onClick = onBack, enabled = !isLoading) {
                    Text("Kembali", color = PSJBlue)
                }
            }
        }
    }
}

// ======================================================
// DASHBOARD + NAVIGATION DRAWER
// ======================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    account: UserAccount,
    onLogout: () -> Unit,
    onRegistration: () -> Unit
) {
    val context = LocalContext.current
    val drawerState = rememberDrawerState(
        initialValue = DrawerValue.Closed
    )
    val scope = rememberCoroutineScope()

    var selectedMenu by remember { mutableStateOf("Beranda") }
    var unreadNotificationCount by remember { mutableIntStateOf(0) }
    val notificationRepository = remember { PSJNotificationRepository() }
    var currentSlide by remember { mutableStateOf(0) }

    val currentUid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()

    // Hak akses operasional mengikuti role pada accounts/{uid}.
    // Dengan demikian setiap anggota yang diangkat menjadi Admin otomatis
    // memperoleh kemampuan operasional yang sama tanpa menambahkan UID manual.
    val isSuperAdmin = currentUid == SUPER_ADMIN_UID ||
        account.role.trim().equals("super_admin", ignoreCase = true)
    val isAdmin = account.role.trim().equals("admin", ignoreCase = true)
    val canUseAdminFeatures = isSuperAdmin || isAdmin
    val canVerifyRegistration = canUseAdminFeatures

    var eventLoading by remember {
        mutableStateOf(true)
    }

    // DATA ACARA TERDEKAT DARI FIREBASE
    val eventRepository = remember { PSJEventRepository() }

    var nearestEvent by remember {
        mutableStateOf<PSJEvent?>(null)
    }

    var eventError by remember {
        mutableStateOf("")
    }

    var kasSummary by remember {
        mutableStateOf(mapOf("bulanan" to 0L, "anniversary" to 0L, "solidaritas" to 0L))
    }
    var kasLoading by remember { mutableStateOf(true) }
    var kasError by remember { mutableStateOf("") }

    LaunchedEffect(selectedMenu, currentUid) {
        if (selectedMenu == "Beranda" && currentUid.isNotBlank()) {
            notificationRepository.getNotifications(currentUid).onSuccess { items ->
                unreadNotificationCount = items.count { !it.isRead }
            }
        }
    }

    LaunchedEffect(selectedMenu) {
        if (selectedMenu != "Beranda") return@LaunchedEffect

        // Muat ulang acara komunitas setiap dashboard dibuka kembali.
        eventLoading = true
        eventError = ""
        try {
            val result = eventRepository.getEvents()
            result.fold(
                onSuccess = { eventList ->
                    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    nearestEvent = eventList
                        .filter { it.date.isNotBlank() }
                        .filter { it.date >= today }
                        .minByOrNull { it.date + it.startTime }
                        ?: eventList.filter { it.date.isNotBlank() }
                            .maxByOrNull { it.date + it.startTime }
                },
                onFailure = { err ->
                    nearestEvent = null
                    eventError = err.localizedMessage ?: "Gagal memuat data acara."
                }
            )
        } catch (e: Exception) {
            nearestEvent = null
            eventError = e.localizedMessage ?: "Terjadi kesalahan saat memuat acara."
        } finally {
            eventLoading = false
        }

        // Ringkasan kas dibaca langsung dari struktur yang dipakai menu Kas Digital.
        kasLoading = true
        kasError = ""
        try {
            val kasRoot = FirebaseDatabase.getInstance(
                "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
            ).reference.child("kas")
            val categories = listOf("bulanan", "anniversary", "solidaritas")
            val totals = mutableMapOf<String, Long>()
            for (category in categories) {
                val snapshot = kasRoot.child(category).child("transactions").get().await()
                var income = 0L
                var expense = 0L
                for (row in snapshot.children) {
                    val type = row.child("type").getValue(String::class.java).orEmpty()
                    val amount = row.child("amount").getValue(Long::class.java)
                        ?: row.child("amount").getValue(Double::class.java)?.toLong()
                        ?: 0L
                    when (type.uppercase(Locale.ROOT)) {
                        "PEMASUKAN" -> income += amount
                        "PENGELUARAN" -> expense += amount
                    }
                }
                totals[category] = income - expense
            }
            kasSummary = totals
        } catch (e: Exception) {
            kasError = e.localizedMessage ?: "Gagal memuat ringkasan kas."
        } finally {
            kasLoading = false
        }
    }

    val slides = listOf(
        "DOKUMENTASI KOPDAR PSJ",
        "KEGIATAN KELUARGA BESAR PSJ",
        "MOMEN KEBERSAMAAN PSJ"
    )

    val slideScrollState = rememberScrollState()

    LaunchedEffect(slideScrollState.value) {
        currentSlide = ((slideScrollState.value + 151) / 302)
            .coerceIn(0, slides.lastIndex)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(310.dp),
                drawerContainerColor = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .background(Color.White)
                ) {

                    // HEADER PROFIL DRAWER
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF0B70C9),
                                        Color(0xFF063B78)
                                    )
                                )
                            )
                            .padding(
                                horizontal = 18.dp,
                                vertical = 24.dp
                            )
                    ) {
                        Column {
                            PSJLogo(
                                Modifier
                                    .size(72.dp)
                                    .background(
                                        Color.White,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .padding(5.dp)
                            )

                            Spacer(Modifier.height(14.dp))

                            Text(
                                "KELUARGA BESAR PSJ",
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold
                            )

                            Spacer(Modifier.height(5.dp))

                            Text(
                                account.displayName,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                if (account.memberId.isBlank()) {
                                    "FOUNDER"
                                } else {
                                    account.memberId
                                },
                                color = Color.White,
                                fontSize = 12.sp
                            )

                            Spacer(Modifier.height(8.dp))

                            Surface(
                                color = Color.White.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                Text(
                                    "AKUN PSJ",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(
                                        horizontal = 12.dp,
                                        vertical = 6.dp
                                    )
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // MENU UTAMA
                    DrawerSectionTitle("MENU UTAMA")

                    DrawerMenuItem(
                        icon = "⌂",
                        title = "Dashboard",
                        selected = selectedMenu == "Beranda"
                    ) {
                        selectedMenu = "Beranda"
                        scope.launch { drawerState.close() }
                    }

                    DrawerMenuItem(
                        icon = "👥",
                        title = "Profil PSJ",
                        selected = selectedMenu == "Profil PSJ"
                    ) {
                        selectedMenu = "Profil PSJ"
                        scope.launch {
                            drawerState.close()
                        }
                    }

                    DrawerMenuItem(
                        icon = "📋",
                        title = "Data Anggota",
                        selected = selectedMenu == "Data Anggota"
                    ) {
                        selectedMenu = "Data Anggota"

                        scope.launch {
                            drawerState.close()
                        }
                    }

                    if (isSuperAdmin) {
                        DrawerMenuItem(
                            icon = "⚙",
                            title = "Kelola Admin",
                            selected = selectedMenu == "Kelola Admin"
                        ) {
                            selectedMenu = "Kelola Admin"
                            scope.launch { drawerState.close() }
                        }

                        DrawerMenuItem(
                            icon = "🛡",
                            title = "Persetujuan Profil",
                            selected = selectedMenu == "Persetujuan Profil"
                        ) {
                            selectedMenu = "Persetujuan Profil"

                            scope.launch {
                                drawerState.close()
                            }
                        }
                    }

                    // Menu operasional tampil otomatis untuk semua akun dengan role admin.
                    if (canUseAdminFeatures) {
                        DrawerDivider()
                        DrawerSectionTitle("MENU ADMIN")
                    }

                    if (canVerifyRegistration) {
                        DrawerMenuItem(
                            icon = "📝",
                            title = "Verifikasi Pendaftaran",
                            selected = selectedMenu == "Verifikasi Pendaftaran"
                        ) {
                            selectedMenu = "Verifikasi Pendaftaran"

                            scope.launch {
                                drawerState.close()
                            }
                        }
                    }

                    DrawerMenuItem(
                        icon = "📸",
                        title = "Dokumentasi",
                        selected = selectedMenu == "Dokumentasi"
                    ) {
                        selectedMenu = "Dokumentasi"
                        scope.launch {
                            drawerState.close()
                        }
                    }

                    DrawerMenuItem(
                        icon = "📅",
                        title = "Acara Komunitas",
                        selected = selectedMenu == "Acara Komunitas"
                    ) {
                        selectedMenu = "Acara Komunitas"
                        scope.launch {
                            drawerState.close()
                        }
                    }

                    DrawerMenuItem(
                        icon = "🚨",
                        title = "URC Darurat",
                        selected = selectedMenu == "URC Darurat"
                    ) {
                        selectedMenu = "URC Darurat"
                        scope.launch { drawerState.close() }
                    }

                    DrawerDivider()

                    // LAYANAN DIGITAL
                    DrawerSectionTitle("LAYANAN DIGITAL")

                    DrawerMenuItem(
                        icon = "🪪",
                        title = "KTA Digital",
                        selected = selectedMenu == "KTA Digital"
                    ) {
                        selectedMenu = "KTA Digital"

                        scope.launch {
                            drawerState.close()
                        }
                    }

                    DrawerMenuItem(
                        icon = "✓",
                        title = "Absensi Digital",
                        selected = selectedMenu == "Absensi Digital"
                    ) {
                        selectedMenu = "Absensi Digital"
                        scope.launch { drawerState.close() }
                    }

                    DrawerMenuItem(
                        icon = "💰",
                        title = "Kas Digital",
                        selected = selectedMenu == "Kas Digital"
                    ) {
                        selectedMenu = "Kas Digital"
                        scope.launch { drawerState.close() }
                    }

                    DrawerMenuItem(
                        icon = "📄",
                        title = "Proposal Otomatis",
                        selected = selectedMenu == "Proposal Otomatis"
                    ) {
                        selectedMenu = "Proposal Otomatis"
                        scope.launch { drawerState.close() }
                    }

                    DrawerDivider()

                    // KEANGGOTAAN
                    DrawerSectionTitle("KEANGGOTAAN")

                    DrawerMenuItem(
                        icon = "➕",
                        title = "Pendaftaran Anggota"
                    ) {
                        scope.launch {
                            drawerState.close()
                            onRegistration()
                        }
                    }

                    DrawerMenuItem(
                        icon = "📤",
                        title = "Pengunduran Diri",
                        selected = selectedMenu == "Pengunduran Diri"
                    ) {
                        selectedMenu = "Pengunduran Diri"
                        scope.launch { drawerState.close() }
                    }

                    DrawerDivider()

                    // LAINNYA
                    DrawerSectionTitle("LAINNYA")

                    DrawerMenuItem(
                        icon = "ℹ",
                        title = "Tentang Aplikasi",
                        selected = selectedMenu == "Tentang Aplikasi"
                    ) {
                        selectedMenu = "Tentang Aplikasi"
                        scope.launch { drawerState.close() }
                    }

                    Spacer(Modifier.height(12.dp))

                    DrawerDivider()

                    // KELUAR AKUN
                    DrawerMenuItem(
                        icon = "⇥",
                        title = "Keluar Akun",
                        iconColor = Color(0xFFC62828),
                        textColor = Color(0xFFC62828)
                    ) {
                        scope.launch {
                            drawerState.close()
                            onLogout()
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    Text(
                        "PSJ COMMUNITY V2.0",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp),
                        color = PSJMuted,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) {

        if (selectedMenu == "Profil PSJ") {

            OrganizationScreen(
                onBack = {
                    selectedMenu = "Beranda"
                }
            )

        } else if (selectedMenu == "Data Anggota") {

            MemberListScreen(
                account = account,
                onBack = {
                    selectedMenu = "Beranda"
                }
            )

        } else if (selectedMenu == "KTA Digital") {

            KTADigitalScreen(
                account = account,
                onBack = {
                    selectedMenu = "Beranda"
                }
            )

        } else if (selectedMenu == "Kelola Admin") {

            if (isSuperAdmin) {
                AdminManagementScreen(
                    account = account,
                    onBack = { selectedMenu = "Beranda" }
                )
            } else {
                selectedMenu = "Beranda"
            }

        } else if (selectedMenu == "Persetujuan Profil") {

            ProfileApprovalScreen(
                account = account,
                onBack = {
                    selectedMenu = "Beranda"
                }
            )

        } else if (selectedMenu == "Verifikasi Pendaftaran") {

            RegistrationApprovalScreen(
                account = account,
                onBack = {
                    selectedMenu = "Beranda"
                }
            )

        } else if (selectedMenu == "Dokumentasi") {

            DokumentasiScreen(
                canManage = canUseAdminFeatures,
                onBack = {
                    selectedMenu = "Beranda"
                }
            )

        } else if (selectedMenu == "URC Darurat") {

            URCEmergencyScreen(
                account = account,
                canManage = canUseAdminFeatures || account.role.trim().lowercase(Locale.ROOT) in listOf("pengurus", "koordinator", "petugas_urc"),
                onBack = { selectedMenu = "Beranda" }
            )

        } else if (selectedMenu == "Acara Komunitas") {

            EventScreen(
                account = account,
                onBack = {
                    selectedMenu = "Beranda"
                }
            )

        } else if (selectedMenu == "Absensi Digital") {

            AbsensiDigitalScreen(
                account = account,
                onBack = { selectedMenu = "Beranda" }
            )

        } else if (selectedMenu == "Kas Digital") {

            KasDigitalScreen(
                account = account,
                onBack = { selectedMenu = "Beranda" }
            )

        } else if (selectedMenu == "Proposal Otomatis") {

            ProposalScreen(
                account = account,
                onBack = { selectedMenu = "Beranda" }
            )

        } else if (selectedMenu == "Pengunduran Diri") {

            ResignationScreen(
                account = account,
                onBack = { selectedMenu = "Beranda" }
            )

        } else if (selectedMenu == "Notifikasi") {

            NotificationScreen(
                uid = currentUid,
                repository = notificationRepository,
                onUnreadCountChanged = { unreadNotificationCount = it },
                onBack = { selectedMenu = "Beranda" }
            )

        } else if (selectedMenu == "Tentang Aplikasi") {

            AboutApplicationScreen(
                onBack = { selectedMenu = "Beranda" }
            )

        } else {

            // HALAMAN UTAMA
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PSJLightBlue)
            ) {

                // HEADER DASHBOARD
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PSJBlue)
                        .padding(
                            horizontal = 14.dp,
                            vertical = 13.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    // TOMBOL HAMBURGER
                    Surface(
                        modifier = Modifier
                            .size(42.dp)
                            .clickable {
                                scope.launch {
                                    drawerState.open()
                                }
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.15f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "☰",
                                color = Color.White,
                                fontSize = 25.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(Modifier.width(12.dp))

                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            "PSJ COMMUNITY",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )

                        Text(
                            "Solid • Profesional • Maju",
                            color = Color.White,
                            fontSize = 11.sp
                        )
                    }

                    Surface(
                        modifier = Modifier.size(42.dp).clickable {
                            selectedMenu = "Notifikasi"
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.15f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("🔔", fontSize = 20.sp)
                            if (unreadNotificationCount > 0) {
                                Box(
                                    modifier = Modifier.align(Alignment.TopEnd)
                                        .size(17.dp)
                                        .background(Color(0xFFE53935), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        unreadNotificationCount.coerceAtMost(99).toString(),
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    Column(
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            account.displayName,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )

                        Text(
                            account.memberId.ifBlank { "FOUNDER" },
                            color = Color.White,
                            fontSize = 10.sp
                        )
                    }
                }

                // KONTEN DASHBOARD
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Text(
                        "Selamat Datang 👋",
                        color = PSJDark,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        "Keluarga Besar PSJ - Pencari Spxinstant se-Jabodetabek",
                        color = PSJMuted,
                        fontSize = 12.sp
                    )

                    Spacer(Modifier.height(18.dp))

                    // SLIDE DOKUMENTASI
                    Text(
                        "Dokumentasi Kegiatan",
                        color = PSJDark,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(slideScrollState),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        slides.forEachIndexed { index, title ->
                            Surface(
                                modifier = Modifier
                                    .width(290.dp)
                                    .height(165.dp)
                                    .clickable {
                                        currentSlide = index
                                        scope.launch {
                                            slideScrollState.animateScrollTo(
                                                index * 302
                                            )
                                        }
                                    },
                                shape = RoundedCornerShape(18.dp),
                                color = PSJBlue,
                                shadowElevation = 4.dp
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color(0xFF0B70C9),
                                                    Color(0xFF063B78)
                                                )
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            "📸",
                                            fontSize = 38.sp
                                        )

                                        Spacer(Modifier.height(10.dp))

                                        Text(
                                            title,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            textAlign = TextAlign.Center
                                        )

                                        Text(
                                            "Foto kegiatan PSJ",
                                            color = Color.White,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // INDIKATOR SLIDE
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        slides.indices.forEach { index ->
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .size(
                                        if (currentSlide == index) 10.dp else 7.dp
                                    )
                                    .background(
                                        if (currentSlide == index) {
                                            PSJBlue
                                        } else {
                                            Color.LightGray
                                        },
                                        CircleShape
                                    )
                                    .clickable {
                                        currentSlide = index
                                        scope.launch {
                                            slideScrollState.animateScrollTo(
                                                index * 302
                                            )
                                        }
                                    }
                            )
                        }
                    }

                    Spacer(Modifier.height(24.dp))

                    // RINGKASAN KAS
                    Text(
                        "Ringkasan Keuangan PSJ",
                        color = PSJDark,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KasDashboardCard(
                            "KAS BULANAN",
                            if (kasLoading) "Memuat..." else "Rp" + java.text.NumberFormat.getNumberInstance(Locale("id", "ID")).format(kasSummary["bulanan"] ?: 0L),
                            "💰"
                        )

                        KasDashboardCard(
                            "KAS ANNIVERSARY",
                            if (kasLoading) "Memuat..." else "Rp" + java.text.NumberFormat.getNumberInstance(Locale("id", "ID")).format(kasSummary["anniversary"] ?: 0L),
                            "🎉"
                        )

                        KasDashboardCard(
                            "KAS SOLIDARITAS",
                            if (kasLoading) "Memuat..." else "Rp" + java.text.NumberFormat.getNumberInstance(Locale("id", "ID")).format(kasSummary["solidaritas"] ?: 0L),
                            "🤝"
                        )
                    }

                    Spacer(Modifier.height(24.dp))

                  /// HEADER ACARA KOMUNITAS
Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
) {
    Column(
        modifier = Modifier.weight(1f)
    ) {
        Text(
            "Acara Komunitas",
            color = PSJDark,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            "Informasi kegiatan keluarga besar PSJ",
            color = PSJMuted,
            fontSize = 11.sp
        )
    }

    TextButton(
        onClick = {
            selectedMenu = "Acara Komunitas"
        },
        contentPadding = PaddingValues(
            horizontal = 8.dp,
            vertical = 4.dp
        )
    ) {
        Text(
            "LIHAT SEMUA →",
            color = PSJBlue,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

Spacer(Modifier.height(10.dp))

                    if (eventLoading) {

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(205.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }

                    } else if (eventError.isNotBlank()) {

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(205.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = PSJBlue,
                            shadowElevation = 4.dp
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "GAGAL MEMUAT ACARA\n$eventError",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                    } else {

                        val event = nearestEvent

                        if (event == null) {

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(205.dp),
                                shape = RoundedCornerShape(18.dp),
                                color = PSJBlue,
                                shadowElevation = 4.dp
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text("📅", fontSize = 42.sp)

                                        Spacer(Modifier.height(8.dp))

                                        Text(
                                            "BELUM ADA ACARA MENDATANG",
                                            color = Color.White,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Bold
                                        )

                                        Text(
                                            "Informasi acara PSJ akan tampil di sini",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }

                        } else {

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedMenu = "Acara Komunitas"
                                    },
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Column {

                                    if (event.flyerUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = event.flyerUrl,
                                            contentDescription = "Flyer ${event.title}",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(250.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(130.dp)
                                                .background(PSJBlue),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("📅", fontSize = 42.sp)
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.padding(16.dp)
                                    ) {
                                        Text(
                                            event.title,
                                            color = PSJDark,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold
                                        )

                                        Spacer(Modifier.height(6.dp))

                                        Text(
                                            "Tanggal: ${event.date}",
                                            color = PSJMuted
                                        )

                                        Text(
                                            "Waktu: ${event.startTime} - ${event.endTime}",
                                            color = PSJMuted
                                        )

                                        Text(
                                            "Lokasi: ${event.location}",
                                            color = PSJMuted
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                }

                // BOTTOM NAVIGATION TETAP DIPERTAHANKAN
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White)
                        .padding(
                            horizontal = 5.dp,
                            vertical = 8.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DashboardNavItem(
                        "Beranda",
                        "⌂",
                        selectedMenu == "Beranda"
                    ) {
                        selectedMenu = "Beranda"
                    }

                    DashboardNavItem(
                        "Kas",
                        "💰",
                        selectedMenu == "Kas"
                    ) {
                        selectedMenu = "Kas Digital"
                    }

                    // TOMBOL QRIS TENGAH
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .offset(y = (-12).dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(62.dp)
                                .clickable {
                                    Toast.makeText(
                                        context,
                                        "Menu QRIS PSJ",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                            shape = CircleShape,
                            color = PSJBlue,
                            shadowElevation = 8.dp
                        ) {
                            Box(
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        "▦",
                                        color = Color.White,
                                        fontSize = 27.sp
                                    )

                                    Text(
                                        "QRIS",
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Shortcut bottom navigation menggunakan tujuan menu yang sama
                    // dengan sidebar agar tidak memiliki route terpisah.
                    DashboardNavItem(
                        "Absensi",
                        "✓",
                        selectedMenu == "Absensi Digital"
                    ) {
                        selectedMenu = "Absensi Digital"
                    }

                    DashboardNavItem(
                        "Profil",
                        "👤",
                        selectedMenu == "Profil PSJ"
                    ) {
                        selectedMenu = "Profil PSJ"
                    }
                }
            }
        }
    }
}

// ======================================================
// FUNGSI MEMBUKA MENU DRAWER
// ======================================================

private fun openDrawerMenu(
    menu: String,
    scope: kotlinx.coroutines.CoroutineScope,
    drawerState: DrawerState,
    context: android.content.Context
) {
    scope.launch {
        drawerState.close()

        Toast.makeText(
            context,
            "Menu $menu akan dikembangkan pada tahap berikutnya.",
            Toast.LENGTH_SHORT
        ).show()
    }
}

// ======================================================
// JUDUL KELOMPOK MENU DRAWER
// ======================================================

@Composable
fun DrawerSectionTitle(title: String) {
    Text(
        title,
        color = PSJBlue,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 20.dp,
                end = 16.dp,
                top = 13.dp,
                bottom = 6.dp
            )
    )
}

// ======================================================
// ITEM MENU DRAWER
// ======================================================

@Composable
fun DrawerMenuItem(
    icon: String,
    title: String,
    selected: Boolean = false,
    iconColor: Color = PSJBlue,
    textColor: Color = PSJDark,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .background(
                color = if (selected) {
                    PSJLightBlue
                } else {
                    Color.Transparent
                },
                shape = RoundedCornerShape(10.dp)
            )
            .clickable {
                onClick()
            }
            .padding(
                horizontal = 12.dp,
                vertical = 11.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            icon,
            color = iconColor,
            fontSize = 19.sp,
            modifier = Modifier.width(34.dp)
        )

        Text(
            title,
            color = textColor,
            fontSize = 13.sp,
            fontWeight = if (selected) {
                FontWeight.Bold
            } else {
                FontWeight.Medium
            }
        )
    }
}

// ======================================================
// GARIS PEMBATAS DRAWER
// ======================================================

@Composable
fun DrawerDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = 18.dp,
                vertical = 7.dp
            )
            .height(1.dp)
            .background(Color(0xFFE6ECF2))
    )
}

// ======================================================
// KARTU RINGKASAN KAS
// ======================================================

@Composable
fun KasDashboardCard(
    title: String,
    amount: String,
    icon: String
) {
    Surface(
        modifier = Modifier.width(165.dp),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        shadowElevation = 3.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp)
        ) {
            Text(
                icon,
                fontSize = 24.sp
            )

            Spacer(Modifier.height(8.dp))

            Text(
                title,
                color = PSJMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(6.dp))

            Text(
                amount,
                color = PSJBlue,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

// ======================================================
// ITEM BOTTOM NAVIGATION
// ======================================================

@Composable
fun RowScope.DashboardNavItem(
    title: String,
    icon: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clickable {
                onClick()
            }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            icon,
            fontSize = 21.sp,
            color = if (selected) PSJBlue else PSJMuted
        )

        Text(
            title,
            fontSize = 10.sp,
            color = if (selected) PSJBlue else PSJMuted,
            fontWeight = if (selected) {
                FontWeight.Bold
            } else {
                FontWeight.Normal
            }
        )
    }
}
