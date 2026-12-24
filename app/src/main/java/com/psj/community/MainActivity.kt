@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community

import coil.compose.AsyncImage
import android.content.ContentValues
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.withContext
import java.net.URL
import java.io.File
import androidx.compose.ui.layout.ContentScale
import com.psj.community.data.model.PSJEvent
import com.psj.community.data.model.PSJDocumentation
import com.psj.community.data.repository.PSJDocumentationRepository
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
import android.os.Build
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.text.TextStyle
import com.psj.community.ui.theme.Poppins
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.google.firebase.messaging.FirebaseMessaging
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.psj.community.data.repository.PSJNotificationApi
import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.auth.FirebaseAuthRepository
import com.psj.community.data.model.UserAccount
import com.psj.community.ui.theme.MyComposeApplicationTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private val PSJBlue = Color(0xFFF01868)
private val PSJRed = Color(0xFFF01868)
private val PSJGold = Color(0xFFF5A12A)
private val PSJLightBlue = Color(0xFFFFF5F8)
private val PSJDark = Color(0xFF171317)
private val PSJMuted = Color(0xFF6F626A)
private val PSJSplashBlue = Color(0xFFF01868)

private const val SUPER_ADMIN_UID =
    "3PAhthNZ12V4c3kIIh2fN4DacYF3"

class MainActivity : ComponentActivity() {
    private var pendingNotificationMenu by mutableStateOf<String?>(null)
    private var sessionExpired by mutableStateOf(false)
    private val sessionPrefs by lazy { getSharedPreferences("psj_session_state", MODE_PRIVATE) }
    private val backgroundAtKey = "background_at"
    private val maxBackgroundDurationMs = 30L * 60L * 1000L

    private val notificationAuthListener = FirebaseAuth.AuthStateListener { auth ->
        if (auth.currentUser != null) {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                lifecycleScope.launch(Dispatchers.IO) {
                    PSJNotificationApi.registerDeviceToken(token)
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingNotificationMenu = intent.getStringExtra("psj_target_menu")
    }

    override fun onStart() {
        super.onStart()
        val backgroundAt = sessionPrefs.getLong(backgroundAtKey, 0L)
        if (backgroundAt > 0L) {
            val awayDuration = System.currentTimeMillis() - backgroundAt
            if (awayDuration > maxBackgroundDurationMs) {
                FirebaseAuth.getInstance().signOut()
                sessionExpired = true
            }
            // Konsumsi timestamp agar jeda berikutnya dihitung dari awal.
            sessionPrefs.edit().remove(backgroundAtKey).apply()
        }
        FirebaseAuth.getInstance().addAuthStateListener(notificationAuthListener)
    }

    override fun onStop() {
        FirebaseAuth.getInstance().removeAuthStateListener(notificationAuthListener)
        sessionPrefs.edit().putLong(backgroundAtKey, System.currentTimeMillis()).apply()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingNotificationMenu = intent.getStringExtra("psj_target_menu")
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7301)
        }

        setContent {
            val themePrefs = remember { getSharedPreferences("psj_display_settings", MODE_PRIVATE) }
            var darkMode by remember { mutableStateOf(themePrefs.getBoolean("dark_mode", false)) }
            MyComposeApplicationTheme(darkTheme = darkMode) {
                CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = Poppins)) {
                    PSJApp(
                        initialTargetMenu = pendingNotificationMenu,
                        darkMode = darkMode,
                        sessionExpired = sessionExpired,
                        onSessionExpiryHandled = { sessionExpired = false },
                        onDarkModeChange = { enabled ->
                            darkMode = enabled
                            themePrefs.edit().putBoolean("dark_mode", enabled).apply()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun PSJApp(
    initialTargetMenu: String? = null,
    darkMode: Boolean = false,
    onDarkModeChange: (Boolean) -> Unit = {},
    sessionExpired: Boolean = false,
    onSessionExpiryHandled: () -> Unit = {}
) {
    var currentPage by remember { mutableStateOf(0) }
    var loggedInAccount by remember { mutableStateOf<UserAccount?>(null) }
    // Menyimpan asal halaman Pendaftaran Anggota agar tombol Kembali kembali ke konteks yang benar.
    var registrationReturnToDashboard by remember { mutableStateOf(false) }

    val authRepository = remember { FirebaseAuthRepository() }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(4000)
        if (currentPage == 0) currentPage = 1
    }

    LaunchedEffect(sessionExpired) {
        if (sessionExpired) {
            loggedInAccount = null
            registrationReturnToDashboard = false
            currentPage = 2
            onSessionExpiryHandled()
        }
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
                    registrationReturnToDashboard = false
                    currentPage = 4
                },
                onLegacyActivation = {
                    currentPage = 5
                }
            )

            3 -> loggedInAccount?.let { account ->
                DashboardScreen(
                    account = account,
                    initialTargetMenu = initialTargetMenu,
                    darkMode = darkMode,
                    onDarkModeChange = onDarkModeChange,
                    onLogout = {
                        authRepository.logout()
                        loggedInAccount = null
                        currentPage = 1
                    },
                    onRegistration = {
                        registrationReturnToDashboard = true
                        currentPage = 4
                    }
                )
            }

            4 -> {
                val returnFromRegistration = {
                    currentPage = if (registrationReturnToDashboard && loggedInAccount != null) 3 else 2
                    registrationReturnToDashboard = false
                }
                BackHandler {
                    returnFromRegistration()
                }
                PSJRegistrationScreen(
                    onBack = {
                        returnFromRegistration()
                    }
                )
            }

            5 -> LegacyActivationScreen(
                onBack = {
                    currentPage = 2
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

// Ilustrasi lima anggota PSJ ditampilkan apa adanya tanpa logo-logo kecil tambahan.
@Composable
private fun PSJTeamIllustration(modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier = modifier) {
        val artworkWidth = maxHeight * 0.5625f
        Image(
            painter = painterResource(id = R.drawable.psj_team_splash),
            contentDescription = "Ilustrasi lima anggota PSJ",
            modifier = Modifier
                .width(artworkWidth)
                .fillMaxHeight()
                .align(Alignment.Center),
            contentScale = ContentScale.Fit
        )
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
            .background(PSJSplashBlue)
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

        Spacer(Modifier.height(8.dp))

        PSJTeamIllustration(
            Modifier.fillMaxWidth().height(330.dp)
        )

        Spacer(Modifier.height(8.dp))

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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PSJLightBlue)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(8.dp))

        // Hero utama: identitas PSJ tetap memakai logo asli.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(30.dp),
            color = PSJBlue,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 25.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    color = Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(50.dp)
                ) {
                    Text(
                        "ANNIVERSARY EDITION • 2026",
                        color = PSJGold,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 9.dp)
                    )
                }

                Spacer(Modifier.height(20.dp))

                Surface(
                    modifier = Modifier.size(142.dp),
                    shape = CircleShape,
                    color = Color.White,
                    border = androidx.compose.foundation.BorderStroke(4.dp, PSJGold),
                    shadowElevation = 7.dp
                ) {
                    Box(
                        modifier = Modifier.padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        PSJLogo(Modifier.fillMaxWidth().height(82.dp))
                    }
                }

                Spacer(Modifier.height(19.dp))

                Text(
                    "SELAMAT DATANG",
                    color = Color.White,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    letterSpacing = 0.5.sp
                )

                Spacer(Modifier.height(7.dp))

                Text(
                    "PSJ COMMUNITY",
                    color = PSJGold,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.5.sp
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    "Pencari Spxinstant se-Jabodetabek",
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(17.dp))

                Text(
                    "SOLID • PROFESIONAL • MAJU",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        // Sambutan singkat dengan hierarki teks yang lebih mudah dibaca.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color.White,
            shape = RoundedCornerShape(23.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF2D7E1)),
            shadowElevation = 3.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Text(
                    "SATU KOMUNITAS, SATU KELUARGA",
                    color = PSJBlue,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp
                )
                Text(
                    "Selamat bergabung di ruang digital keluarga besar PSJ.",
                    color = PSJDark,
                    fontSize = 17.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Aplikasi PSJ Community hadir untuk memudahkan informasi, pelayanan anggota, administrasi, dan kegiatan komunitas dalam satu tempat.",
                    color = PSJMuted,
                    fontSize = 13.sp,
                    lineHeight = 21.sp
                )
                Text(
                    "Mari terus menjaga kekompakan, memperkuat solidaritas, dan tumbuh bersama menjadi komunitas yang semakin tertib serta profesional.",
                    color = PSJDark,
                    fontSize = 13.sp,
                    lineHeight = 21.sp
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        Button(
            onClick = onStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = PSJRed,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(17.dp),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 5.dp)
        ) {
            Text(
                "MULAI  →",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp,
                letterSpacing = 1.sp
            )
        }

        Spacer(Modifier.height(14.dp))

        Text(
            "Dipersembahkan untuk seluruh Keluarga Besar PSJ",
            color = PSJDark,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(7.dp))

        Text(
            "© 2026 PSJ Community • Hak Cipta Dilindungi",
            color = PSJMuted,
            fontSize = 10.sp,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(12.dp))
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
    onRegistration: () -> Unit,
    onLegacyActivation: () -> Unit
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
                        androidx.compose.material3.IconButton(
                            onClick = { showPassword = !showPassword }
                        ) {
                            androidx.compose.foundation.Canvas(
                                modifier = Modifier.size(22.dp)
                            ) {
                                val eye = androidx.compose.ui.graphics.Path().apply {
                                    moveTo(size.width * 0.08f, size.height * 0.5f)
                                    cubicTo(size.width * 0.32f, size.height * 0.08f, size.width * 0.68f, size.height * 0.08f, size.width * 0.92f, size.height * 0.5f)
                                    cubicTo(size.width * 0.68f, size.height * 0.92f, size.width * 0.32f, size.height * 0.92f, size.width * 0.08f, size.height * 0.5f)
                                }
                                drawPath(
                                    eye,
                                    color = PSJBlue,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                                )
                                drawCircle(
                                    color = PSJBlue,
                                    radius = 2.8.dp.toPx(),
                                    center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                                )
                            }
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
                    OutlinedButton(
                        onClick = onLegacyActivation,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PSJBlue)
                    ) {
                        Text("Aktivasi Akun Anggota Lama", fontWeight = FontWeight.Bold)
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
    initialTargetMenu: String? = null,
    darkMode: Boolean = false,
    onDarkModeChange: (Boolean) -> Unit = {},
    onLogout: () -> Unit,
    onRegistration: () -> Unit
) {
    val context = LocalContext.current
    val drawerState = rememberDrawerState(
        initialValue = DrawerValue.Closed
    )
    val scope = rememberCoroutineScope()

    var selectedMenu by remember(initialTargetMenu) { mutableStateOf(initialTargetMenu ?: "Beranda") }
    var unreadNotificationCount by remember { mutableIntStateOf(0) }
    val notificationRepository = remember { PSJNotificationRepository() }
    var currentSlide by remember { mutableStateOf(0) }
    var financeSlide by remember { mutableStateOf(0) }
    var dashboardDocumentations by remember { mutableStateOf<List<PSJDocumentation>>(emptyList()) }
    val documentationRepository = remember { PSJDocumentationRepository() }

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
                    val deletedAt = row.child("deletedAt").getValue(Long::class.java)
                        ?: row.child("deletedAt").getValue(Double::class.java)?.toLong() ?: 0L
                    if (deletedAt > 0L) continue
                    val type = row.child("type").getValue(String::class.java).orEmpty()
                    val amount = row.child("amount").getValue(Long::class.java)
                        ?: row.child("amount").getValue(Double::class.java)?.toLong()
                        ?: row.child("amount").getValue(String::class.java)?.trim()?.toLongOrNull()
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

    // Dashboard memakai sumber data yang sama dengan menu Dokumentasi.
    LaunchedEffect(selectedMenu) {
        if (selectedMenu == "Beranda") {
            documentationRepository.getDocumentations().onSuccess { items ->
                dashboardDocumentations = items
            }
        }
    }

    val slideCount = dashboardDocumentations.size.coerceAtLeast(1)
    val slideScrollState = rememberScrollState()
    val financeScrollState = rememberScrollState()
    val financeSlideCount = 3

    LaunchedEffect(slideScrollState.value, slideCount) {
        currentSlide = ((slideScrollState.value + 151) / 302)
            .coerceIn(0, slideCount - 1)
    }

    LaunchedEffect(financeScrollState.value) {
        financeSlide = ((financeScrollState.value + 151) / 302)
            .coerceIn(0, financeSlideCount - 1)
    }

    // Kedua carousel bergerak otomatis setiap 5 detik saat Beranda terbuka.
    // Perhitungan posisi memakai scroll aktual agar swipe manual tetap sinkron.
    LaunchedEffect(selectedMenu, slideCount) {
        if (selectedMenu != "Beranda" || slideCount <= 1) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(5000)
            val next = (((slideScrollState.value + 151) / 302) + 1) % slideCount
            slideScrollState.animateScrollTo(next * 302)
        }
    }

    LaunchedEffect(selectedMenu) {
        if (selectedMenu != "Beranda") return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(5000)
            val next = (((financeScrollState.value + 151) / 302) + 1) % financeSlideCount
            financeScrollState.animateScrollTo(next * 302)
        }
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
                                        PSJBlue,
                                        PSJDark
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
                        icon = "✦",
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

        } else if (selectedMenu == "QRIS") {

            QRISScreen(
                onBack = { selectedMenu = "Beranda" }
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
                canManage = canUseAdminFeatures,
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

        } else if (selectedMenu == "Tentang Aplikasi") {

            AboutApplicationScreen(
                onBack = { selectedMenu = "Beranda" }
            )

        } else if (selectedMenu == "Notifikasi") {

            NotificationScreen(
                uid = currentUid,
                repository = notificationRepository,
                onUnreadCountChanged = { unreadNotificationCount = it },
                onOpenTarget = { target -> selectedMenu = target },
                onBack = { selectedMenu = "Beranda" }
            )

        } else {

            // HALAMAN UTAMA
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (darkMode) Color(0xFF171C23) else PSJLightBlue)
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
                        color = if (darkMode) Color.White else PSJDark,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        "Keluarga Besar PSJ - Pencari Spxinstant se-Jabodetabek",
                        color = if (darkMode) Color(0xFFB8C0CA) else PSJMuted,
                        fontSize = 12.sp
                    )

                    Spacer(Modifier.height(18.dp))

                    // SLIDE DOKUMENTASI: tampilkan foto asli dari Firebase.
                    Text(
                        "Dokumentasi Kegiatan",
                        color = if (darkMode) Color.White else PSJDark,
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
                        if (dashboardDocumentations.isEmpty()) {
                            Surface(
                                modifier = Modifier.width(290.dp).height(165.dp),
                                shape = RoundedCornerShape(18.dp),
                                color = PSJBlue
                            ) {
                                Box(
                                    modifier = Modifier.background(
                                        Brush.verticalGradient(listOf(PSJBlue, PSJDark))
                                    ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("📸", fontSize = 38.sp)
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            "Belum ada dokumentasi",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text("Album kegiatan PSJ akan tampil di sini", color = Color.White, fontSize = 10.sp)
                                    }
                                }
                            }
                        } else {
                            dashboardDocumentations.forEachIndexed { index, item ->
                                val coverUrl = listOf(item.photo1Url, item.photo2Url, item.photo3Url)
                                    .firstOrNull { it.isNotBlank() }.orEmpty()
                                Surface(
                                    modifier = Modifier
                                        .width(290.dp)
                                        .height(165.dp)
                                        .clickable { selectedMenu = "Dokumentasi" },
                                    shape = RoundedCornerShape(18.dp),
                                    color = PSJBlue,
                                    shadowElevation = 4.dp
                                ) {
                                    Box(Modifier.fillMaxSize()) {
                                        if (coverUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = coverUrl,
                                                contentDescription = "Dokumentasi ${item.eventName.ifBlank { item.title }}",
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Box(
                                                Modifier.fillMaxSize().background(
                                                    Brush.verticalGradient(listOf(PSJBlue, PSJDark))
                                                )
                                            )
                                        }
                                        Box(
                                            Modifier.fillMaxSize().background(
                                                Brush.verticalGradient(
                                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                                                )
                                            )
                                        )
                                        Column(
                                            modifier = Modifier.align(Alignment.BottomStart).padding(14.dp)
                                        ) {
                                            Text(
                                                item.eventName.ifBlank { item.title.ifBlank { "KEGIATAN PSJ" } },
                                                color = Color.White,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1
                                            )
                                            Text(
                                                "${item.date}  •  ${item.location}",
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                maxLines = 1
                                            )
                                            Text("LIHAT DOKUMENTASI  ›", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // INDIKATOR SLIDE MENGIKUTI JUMLAH ALBUM.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        repeat(slideCount) { index ->
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .size(if (currentSlide == index) 10.dp else 7.dp)
                                    .background(
                                        if (currentSlide == index) PSJBlue else Color.LightGray,
                                        CircleShape
                                    )
                                    .clickable {
                                        currentSlide = index
                                        scope.launch {
                                            slideScrollState.animateScrollTo(index * 302)
                                        }
                                    }
                            )
                        }
                    }

                    Spacer(Modifier.height(24.dp))

                    // RINGKASAN KAS
                    Text(
                        "Ringkasan Keuangan PSJ",
                        color = if (darkMode) Color.White else PSJDark,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(financeScrollState),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        KasDashboardCard(
                            "KAS BULANAN",
                            if (kasLoading) "Memuat..." else "Rp" + java.text.NumberFormat.getNumberInstance(Locale("id", "ID")).format(kasSummary["bulanan"] ?: 0L),
                            "💰",
                            width = 290.dp
                        )

                        KasDashboardCard(
                            "KAS ANNIVERSARY",
                            if (kasLoading) "Memuat..." else "Rp" + java.text.NumberFormat.getNumberInstance(Locale("id", "ID")).format(kasSummary["anniversary"] ?: 0L),
                            "🎉",
                            width = 290.dp
                        )

                        KasDashboardCard(
                            "KAS SOLIDARITAS",
                            if (kasLoading) "Memuat..." else "Rp" + java.text.NumberFormat.getNumberInstance(Locale("id", "ID")).format(kasSummary["solidaritas"] ?: 0L),
                            "🤝",
                            width = 290.dp
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        repeat(financeSlideCount) { index ->
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .size(if (financeSlide == index) 10.dp else 7.dp)
                                    .background(
                                        if (financeSlide == index) PSJBlue else Color.LightGray,
                                        CircleShape
                                    )
                                    .clickable {
                                        financeSlide = index
                                        scope.launch {
                                            financeScrollState.animateScrollTo(index * 302)
                                        }
                                    }
                            )
                        }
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
            color = if (darkMode) Color.White else PSJDark,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            "Informasi kegiatan keluarga besar PSJ",
            color = if (darkMode) Color(0xFFB8C0CA) else PSJMuted,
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
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(22.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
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
                                            color = if (darkMode) Color.White else PSJDark,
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

                                        Spacer(Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                color = if (event.attendanceEnabled) Color(0xFFE8F7EE) else Color(0xFFFFEEEE),
                                                shape = RoundedCornerShape(20.dp)
                                            ) {
                                                Text(
                                                    if (event.attendanceEnabled) "ABSENSI DIBUKA" else "ABSENSI DITUTUP",
                                                    color = if (event.attendanceEnabled) Color(0xFF187545) else Color(0xFFB3261E),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                                )
                                            }
                                            Spacer(Modifier.weight(1f))
                                            TextButton(
                                                onClick = { selectedMenu = "Acara Komunitas" }
                                            ) {
                                                Text("DETAIL ACARA  →", color = PSJBlue, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        if (canUseAdminFeatures) {
                                            Spacer(Modifier.height(8.dp))
                                            Button(
                                                onClick = { selectedMenu = "Absensi Digital" },
                                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                                shape = RoundedCornerShape(14.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = PSJBlue)
                                            ) {
                                                Text("✓  ABSENSI DATA ANGGOTA", fontWeight = FontWeight.ExtraBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    // PENGATURAN MODE TERANG / GELAP DASHBOARD
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(26.dp),
                        color = if (darkMode) Color(0xFF242A32) else Color(0xFFF7F8FC),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (darkMode) Color(0xFF39424D) else Color(0xFFE8EAF0)
                        ),
                        shadowElevation = 3.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "Mau mode terang atau gelap?",
                                color = if (darkMode) Color.White else Color(0xFF17191D),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                "Nyalain atau matiin saklar sesuai keinginan",
                                color = if (darkMode) Color(0xFFB8C0CA) else Color(0xFF777D86),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(24.dp))
                            Surface(
                                modifier = Modifier.size(142.dp).clickable { onDarkModeChange(!darkMode) },
                                shape = RoundedCornerShape(32.dp),
                                color = if (darkMode) Color(0xFF343C47) else Color.White,
                                shadowElevation = 2.dp
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Switch(
                                        checked = darkMode,
                                        onCheckedChange = onDarkModeChange,
                                        modifier = Modifier.width(76.dp),
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = Color(0xFF168BC4),
                                            uncheckedThumbColor = Color.White,
                                            uncheckedTrackColor = Color(0xFFB8C1CA),
                                            uncheckedBorderColor = Color(0xFFB8C1CA)
                                        )
                                    )
                                }
                            }
                            Spacer(Modifier.height(20.dp))
                            Text(
                                if (darkMode) "MODE GELAP AKTIF" else "MODE TERANG AKTIF",
                                color = if (darkMode) Color(0xFF7CC8F0) else Color(0xFF525B65),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                "Pengaturan tersimpan otomatis di perangkat ini.",
                                color = if (darkMode) Color(0xFF9AA5B1) else Color(0xFF858B93),
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                }

                // BOTTOM NAVIGATION TETAP DIPERTAHANKAN
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (darkMode) Color(0xFF20262E) else Color.White)
                        .padding(
                            horizontal = 5.dp,
                            vertical = 8.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DashboardNavItem("Beranda", "home", selectedMenu == "Beranda") {
                        selectedMenu = "Beranda"
                    }

                    DashboardNavItem("Keuangan", "wallet", selectedMenu == "Kas Digital") {
                        selectedMenu = "Kas Digital"
                    }

                    // QRIS utama: tombol tengah menonjol seperti referensi desain.
                    Box(
                        modifier = Modifier.weight(1f).offset(y = (-15).dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                modifier = Modifier
                                    .width(94.dp)
                                    .height(76.dp)
                                    .clickable { selectedMenu = "QRIS" },
                                shape = RoundedCornerShape(30.dp),
                                color = Color(0xFF159DD4),
                                border = androidx.compose.foundation.BorderStroke(4.dp, Color(0xFFE7F5FC)),
                                shadowElevation = 10.dp
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color(0xFF39B8E8), Color(0xFF087DBD))
                                            ),
                                            RoundedCornerShape(26.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    NavLineIcon("scan", Color.White, Modifier.size(39.dp))
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("QRIS", color = Color(0xFF33383D), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }

                    DashboardNavItem("Riwayat", "receipt", selectedMenu == "Absensi Digital") {
                        selectedMenu = "Absensi Digital"
                    }

                    DashboardNavItem("Profil", "profile", selectedMenu == "Profil PSJ") {
                        selectedMenu = "Profil PSJ"
                    }
                }
            }
        }
    }
}


// ======================================================
// QRIS PSJ
// ====================================@Composable
private fun QRISScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val databaseUrl = "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    var imageUrl by remember { mutableStateOf("") }
    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var pdfBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                busy = true
                try {
                    val bitmap = withContext(Dispatchers.IO) {
                        val directory = File(context.filesDir, "qris")
                        if (!directory.exists() && !directory.mkdirs()) throw Exception("Folder penyimpanan QRIS tidak dapat dibuat.")
                        val target = File(directory, "official_qris.img")
                        val temp = File(directory, "official_qris.tmp")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            temp.outputStream().use { output -> input.copyTo(output) }
                        } ?: throw Exception("Gambar dari galeri tidak dapat dibaca.")
                        if (target.exists() && !target.delete()) throw Exception("QRIS lama tidak dapat diganti.")
                        if (!temp.renameTo(target)) throw Exception("QRIS gagal disimpan.")
                        BitmapFactory.decodeFile(target.absolutePath)
                            ?: throw Exception("File yang dipilih bukan gambar yang dapat dibaca.")
                    }
                    selectedBitmap = bitmap
                    message = "QRIS berhasil dipilih dan tersimpan di aplikasi pada perangkat ini."
                    error = ""
                } catch (e: Exception) {
                    message = "Gagal menyimpan QRIS: ${e.localizedMessage ?: "Terjadi kesalahan."}"
                } finally {
                    busy = false
                }
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        val bitmap = pdfBitmap
        if (uri != null && bitmap != null) scope.launch {
            busy = true
            try {
                withContext(Dispatchers.IO) { saveQrisPdf(context, uri, bitmap) }
                message = "PDF QRIS berhasil disimpan."
            } catch (e: Exception) {
                message = "Gagal membuat PDF: ${e.localizedMessage ?: "Terjadi kesalahan."}"
            } finally {
                busy = false
                pdfBitmap = null
            }
        } else {
            pdfBitmap = null
        }
    }

    LaunchedEffect(Unit) {
        try {
            val localFile = File(File(context.filesDir, "qris"), "official_qris.img")
            if (localFile.exists()) {
                selectedBitmap = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(localFile.absolutePath) }
            }
            val snap = FirebaseDatabase.getInstance(databaseUrl).reference
                .child("app_config").child("qris").child("imageUrl").get().await()
            imageUrl = snap.getValue(String::class.java).orEmpty()
            if (selectedBitmap == null && imageUrl.isBlank()) {
                error = "Gambar QRIS belum tersedia. Silakan pilih dari galeri atau hubungi Bendahara."
            }
        } catch (e: Exception) {
            if (selectedBitmap == null) {
                error = "QRIS gagal dimuat: ${e.localizedMessage ?: "Periksa koneksi internet atau pilih gambar dari galeri."}"
            }
        } finally {
            loading = false
        }
    }

    suspend fun fetchBitmap(): Bitmap = withContext(Dispatchers.IO) {
        selectedBitmap?.let { return@withContext it }
        if (imageUrl.isBlank()) throw Exception("Gambar QRIS belum tersedia. Pilih gambar dari galeri.")
        URL(imageUrl).openConnection().apply {
            connectTimeout = 15000
            readTimeout = 20000
        }.getInputStream().use {
            BitmapFactory.decodeStream(it) ?: throw Exception("Gambar QRIS tidak dapat dibaca.")
        }
    }

    fun runExport(mode: String) {
        if (busy || (selectedBitmap == null && imageUrl.isBlank())) return
        scope.launch {
            busy = true
            try {
                val bitmap = fetchBitmap()
                when (mode) {
                    "share" -> {
                        val uri = withContext(Dispatchers.IO) { saveQrisImage(context, bitmap) }
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "image/jpeg"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            clipData = ClipData.newUri(context.contentResolver, "QRIS PSJ", uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(send, "Kirim QRIS melalui"))
                        message = "Pilih WhatsApp atau aplikasi berbagi lainnya."
                    }
                    "pdf" -> {
                        pdfBitmap = bitmap
                        pdfLauncher.launch("QRIS_RESMI_PSJ.pdf")
                        message = "Pilih lokasi penyimpanan PDF QRIS."
                    }
                }
            } catch (e: Exception) {
                message = "Proses QRIS gagal: ${e.localizedMessage ?: "Terjadi kesalahan."}"
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Color(0xFFF2F5FA))) {
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF123B70)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("‹", color = Color.White, fontSize = 30.sp) }
            Column {
                Text("QRIS PSJ COMMUNITY", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text("Pembayaran resmi komunitas PSJ", color = Color.White, fontSize = 12.sp)
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(12.dp))
            Text("QRIS RESMI PSJ", color = Color(0xFF123B70), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(18.dp))
            Surface(
                Modifier.fillMaxWidth(0.82f).aspectRatio(55f / 85f),
                shape = RoundedCornerShape(9.dp),
                color = Color.White,
                shadowElevation = 5.dp
            ) {
                Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
                    when {
                        loading -> CircularProgressIndicator(color = Color(0xFF123B70))
                        selectedBitmap != null -> AsyncImage(
                            model = selectedBitmap,
                            contentDescription = "QRIS pilihan dari galeri",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                        imageUrl.isNotBlank() -> AsyncImage(
                            model = imageUrl,
                            contentDescription = "QRIS resmi PSJ Community",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                        else -> Text(error, color = Color(0xFF665D64), fontSize = 12.sp, textAlign = TextAlign.Center)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = { galleryLauncher.launch("image/*") },
                    enabled = !loading && !busy,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 3.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF123B70))
                ) { Text("GALERI", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                Button(
                    onClick = { runExport("share") },
                    enabled = !loading && !busy && (selectedBitmap != null || imageUrl.isNotBlank()),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 3.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF168653))
                ) { Text("KIRIM", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                Button(
                    onClick = { runExport("pdf") },
                    enabled = !loading && !busy && (selectedBitmap != null || imageUrl.isNotBlank()),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 3.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB3261E))
                ) { Text("PDF", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
            }
            if (busy) {
                Spacer(Modifier.height(8.dp))
                CircularProgressIndicator(Modifier.size(22.dp), color = Color(0xFF123B70))
            }
            if (message.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(message, color = Color(0xFF665D64), fontSize = 11.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(14.dp))
            Surface(
                Modifier.fillMaxWidth(),
                color = Color(0xFFFFF3CD),
                shape = RoundedCornerShape(10.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE7C76A))
            ) {
                Text(
                    "PEMASUKAN HANYA QRIS TERSEBUT. TIDAK ADA QRIS LAIN SELAIN INFO DARI BENDAHARA. HARAP KIRIM BUKTI KE BENDAHARA.",
                    Modifier.padding(14.dp),
                    color = Color(0xFF805900),
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
)
        }
    }
}

private fun saveQrisImage(context: android.content.Context, bitmap: Bitmap): Uri {
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "QRIS_RESMI_PSJ.jpg")
        put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) { put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PSJ"); put(MediaStore.MediaColumns.IS_PENDING, 1) }
    }
    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: throw Exception("Tidak dapat membuat file gambar.")
    context.contentResolver.openOutputStream(uri)?.use { if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) throw Exception("Gagal menyimpan gambar.") } ?: throw Exception("Tidak dapat membuka file gambar.")
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    return uri
}

private fun saveQrisPdf(context: android.content.Context, uri: Uri, bitmap: Bitmap) {
    val doc = PdfDocument()
    try {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val scale = minOf(500f / bitmap.width, 720f / bitmap.height)
        val w = bitmap.width * scale; val h = bitmap.height * scale
        val rect = android.graphics.RectF((595f - w) / 2f, (842f - h) / 2f, (595f + w) / 2f, (842f + h) / 2f)
        page.canvas.drawBitmap(bitmap, null, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        doc.finishPage(page)
        context.contentResolver.openOutputStream(uri)?.use { doc.writeTo(it) } ?: throw Exception("Tidak dapat menyimpan PDF.")
    } finally { doc.close() }
}
// ======================================================
// TENTANG APLIKASI
// ======================================================

@Composable
private fun AboutApplicationScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PSJLightBlue)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("TENTANG APLIKASI", modifier = Modifier.weight(1f), color = PSJDark, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
            TextButton(onClick = onBack) { Text("KEMBALI", color = PSJBlue, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(12.dp))
        Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = Color.White, shadowElevation = 5.dp) {
            Column(modifier = Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PSJLogo(Modifier.size(width = 170.dp, height = 92.dp))
                Spacer(Modifier.height(12.dp))
                Text("PSJ COMMUNITY", color = PSJBlue, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                Text("Pencari Spxinstant se-Jabodetabek", color = PSJDark, fontSize = 13.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text("SOLID • PROFESIONAL • MAJU", color = PSJGold, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.height(14.dp))
        AboutInfoCard(title = "TENTANG PSJ COMMUNITY") {
            Text("PSJ Community merupakan aplikasi resmi komunitas Pencari Spxinstant se-Jabodetabek. Aplikasi ini hadir untuk mendukung komunikasi, koordinasi, administrasi, kegiatan, dan pelayanan anggota dalam satu platform digital.", color = PSJMuted, fontSize = 13.sp, lineHeight = 21.sp)
        }
        Spacer(Modifier.height(12.dp))
        AboutInfoCard(title = "VISI") {
            Text("Menjadikan PSJ sebagai komunitas yang solid, profesional, mandiri, dan terus berkembang melalui potensi serta keterampilan setiap anggota.", color = PSJMuted, fontSize = 13.sp, lineHeight = 21.sp)
        }
        Spacer(Modifier.height(12.dp))
        AboutInfoCard(title = "MISI") {
            listOf(
                "Mempererat solidaritas dan kekeluargaan antaranggota.",
                "Mempermudah informasi dan koordinasi kegiatan komunitas.",
                "Mendukung kegiatan sosial dan bantuan darurat melalui URC.",
                "Mengembangkan potensi anggota dalam desain, editing, coding, marketing, fotografi, dan bidang lainnya.",
                "Membangun peluang usaha serta kerja sama antaranggota."
            ).forEachIndexed { index, item ->
                Text("${index + 1}. $item", color = PSJMuted, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(bottom = 7.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        AboutInfoCard(title = "FITUR APLIKASI") {
            Text("Dashboard • Profil Anggota • KTA Digital • Data Anggota • Acara Komunitas • Absensi Digital • Kas Digital • Dokumentasi • Notifikasi • URC Darurat • Proposal Otomatis • Administrasi Keanggotaan", color = PSJMuted, fontSize = 13.sp, lineHeight = 21.sp)
        }
        Spacer(Modifier.height(12.dp))
        AboutInfoCard(title = "PENGELOLA") {
            Text("Aplikasi dikelola oleh Super Admin dan Administrator PSJ Community untuk mendukung operasional serta pelayanan komunitas.", color = PSJMuted, fontSize = 13.sp, lineHeight = 21.sp)
        }
        Spacer(Modifier.height(12.dp))
        Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = PSJDark) {
            Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("VERSI APLIKASI", color = PSJGold, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(7.dp))
                Text("v${BuildConfig.VERSION_NAME}", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                Text("Build ${BuildConfig.VERSION_CODE}", color = Color.White.copy(alpha = 0.82f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(7.dp))
                Text("Nomor versi diperbarui otomatis mengikuti APK terbaru yang terpasang.", color = Color.White.copy(alpha = 0.78f), fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 17.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        AboutInfoCard(title = "PENGEMBANGAN & HAK CIPTA") {
            Text("Dikembangkan untuk mendukung digitalisasi dan kemajuan komunitas Pencari Spxinstant se-Jabodetabek.\n\n© 2025–2026 PSJ Community. Hak cipta dilindungi.", color = PSJMuted, fontSize = 13.sp, lineHeight = 21.sp)
        }
        Spacer(Modifier.height(12.dp))
        AboutInfoCard(title = "MEDIA SOSIAL RESMI") {
            Text("TikTok: @pencari_spxinstant_", color = PSJMuted, fontSize = 13.sp)
            Spacer(Modifier.height(5.dp))
            Text("Instagram: @pencari_spxinstant", color = PSJMuted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(18.dp))
        Text("SATU KOMUNITAS • SATU KELUARGA • TUMBUH BERSAMA", color = PSJBlue, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AboutInfoCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = Color.White, shadowElevation = 2.dp) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, color = PSJBlue, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(9.dp))
            content()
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
            .padding(horizontal = 10.dp, vertical = 3.dp)
            .background(
                color = if (selected) PSJBlue.copy(alpha = 0.09f) else Color.Transparent,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(29.dp)
                .background(
                    if (selected) PSJBlue else Color.Transparent,
                    RoundedCornerShape(4.dp)
                )
        )
        Spacer(Modifier.width(8.dp))
        Surface(
            modifier = Modifier.size(36.dp),
            shape = RoundedCornerShape(11.dp),
            color = if (selected) PSJBlue.copy(alpha = 0.13f) else PSJLightBlue
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    icon,
                    color = iconColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            title,
            modifier = Modifier.padding(start = 12.dp),
            color = if (selected) PSJBlue else textColor,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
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
            .background(Color(0xFFF7DCE7))
    )
}

// ======================================================
// KARTU RINGKASAN KAS
// ======================================================

@Composable
fun KasDashboardCard(
    title: String,
    amount: String,
    icon: String,
    width: androidx.compose.ui.unit.Dp = 165.dp
) {
    Surface(
        modifier = Modifier.width(width),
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
private fun NavLineIcon(
    type: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val sw = 2.3.dp.toPx()
        val w = size.width
        val h = size.height
        val p = androidx.compose.ui.graphics.Path()
        when (type) {
            "home" -> {
                p.moveTo(w * 0.12f, h * 0.46f); p.lineTo(w * 0.5f, h * 0.12f); p.lineTo(w * 0.88f, h * 0.46f)
                drawPath(p, tint, style = Stroke(sw, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                drawRoundRect(tint, Offset(w * 0.25f, h * 0.43f), Size(w * 0.5f, h * 0.46f), CornerRadius(w * 0.06f), style = Stroke(sw))
            }
            "wallet" -> {
                drawRoundRect(tint, Offset(w * 0.12f, h * 0.2f), Size(w * 0.76f, h * 0.65f), CornerRadius(w * 0.12f), style = Stroke(sw))
                drawRoundRect(tint, Offset(w * 0.48f, h * 0.34f), Size(w * 0.42f, h * 0.27f), CornerRadius(w * 0.07f), style = Stroke(sw))
                drawCircle(tint, w * 0.025f, Offset(w * 0.67f, h * 0.475f))
            }
            "receipt" -> {
                p.moveTo(w * 0.22f, h * 0.12f); p.lineTo(w * 0.78f, h * 0.12f); p.lineTo(w * 0.78f, h * 0.88f)
                p.lineTo(w * 0.62f, h * 0.77f); p.lineTo(w * 0.5f, h * 0.88f); p.lineTo(w * 0.38f, h * 0.77f); p.lineTo(w * 0.22f, h * 0.88f); p.close()
                drawPath(p, tint, style = Stroke(sw, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                drawLine(tint, Offset(w * 0.34f, h * 0.34f), Offset(w * 0.66f, h * 0.34f), sw)
                drawLine(tint, Offset(w * 0.34f, h * 0.49f), Offset(w * 0.66f, h * 0.49f), sw)
            }
            "profile" -> {
                drawCircle(tint, w * 0.18f, Offset(w * 0.5f, h * 0.29f), style = Stroke(sw))
                drawArc(tint, 180f, 180f, false, Offset(w * 0.12f, h * 0.48f), Size(w * 0.76f, h * 0.43f), style = Stroke(sw))
            }
            "scan" -> {
                val r = w * 0.18f
                // Empat sudut bingkai pemindai QR.
                drawLine(tint, Offset(w * 0.18f, h * 0.38f), Offset(w * 0.18f, h * 0.18f), sw)
                drawLine(tint, Offset(w * 0.18f, h * 0.18f), Offset(w * 0.18f + r, h * 0.18f), sw)
                drawLine(tint, Offset(w * 0.82f, h * 0.38f), Offset(w * 0.82f, h * 0.18f), sw)
                drawLine(tint, Offset(w * 0.82f - r, h * 0.18f), Offset(w * 0.82f, h * 0.18f), sw)
                drawLine(tint, Offset(w * 0.18f, h * 0.62f), Offset(w * 0.18f, h * 0.82f), sw)
                drawLine(tint, Offset(w * 0.18f, h * 0.82f), Offset(w * 0.18f + r, h * 0.82f), sw)
                drawLine(tint, Offset(w * 0.82f, h * 0.62f), Offset(w * 0.82f, h * 0.82f), sw)
                drawLine(tint, Offset(w * 0.82f - r, h * 0.82f), Offset(w * 0.82f, h * 0.82f), sw)
            }
        }
    }
}

@Composable
fun RowScope.DashboardNavItem(
    title: String,
    icon: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier.weight(1f).clickable { onClick() }.padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(if (selected) 54.dp else 48.dp),
            shape = RoundedCornerShape(28.dp),
            color = if (selected) Color(0xFFDDF7FB) else Color.Transparent
        ) {
            Box(contentAlignment = Alignment.Center) {
                NavLineIcon(icon, if (selected) Color(0xFF08AFC2) else Color(0xFF30383D), Modifier.size(29.dp))
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            title,
            fontSize = 10.sp,
            color = if (selected) Color(0xFF20272B) else Color(0xFF4D555A),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1
        )
    }
}
