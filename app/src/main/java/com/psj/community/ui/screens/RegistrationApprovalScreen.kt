@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.psj.community.data.model.PSJRegistration
import com.psj.community.data.model.UserAccount
import com.psj.community.data.repository.PSJRegistrationRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val RegistrationBlue = Color(0xFFF01868)
private val RegistrationLightBlue = Color(0xFFFFF5F8)
private val RegistrationDark = Color(0xFF171317)
private val RegistrationGreen = Color(0xFF167044)
private val RegistrationRed = Color(0xFFB3261E)
private val RegistrationOrange = Color(0xFFB36B00)

@Composable
fun RegistrationApprovalScreen(
    account: UserAccount,
    onBack: () -> Unit
) {
    val repository = remember { PSJRegistrationRepository() }
    val scope = rememberCoroutineScope()

    val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()

    val isSuperAdmin = account.role.equals("super_admin", true) ||
        uid == "3PAhthNZ12V4c3kIIh2fN4DacYF3"

    val isAdmin = isSuperAdmin || account.role.equals("admin", true)

    var registrations by remember {
        mutableStateOf<List<PSJRegistration>>(emptyList())
    }

    var isLoading by remember {
        mutableStateOf(true)
    }

    var errorMessage by remember {
        mutableStateOf("")
    }

    var infoMessage by remember {
        mutableStateOf("")
    }

    var selectedRegistration by remember {
        mutableStateOf<PSJRegistration?>(null)
    }

    var dialogAction by remember {
        mutableStateOf("")
    }

    var note by remember {
        mutableStateOf("")
    }

    var isProcessing by remember {
        mutableStateOf(false)
    }

    fun loadRegistrations() {
        scope.launch {
            isLoading = true
            errorMessage = ""

            repository.getRegistrations().fold(
                onSuccess = { data ->
                    registrations = data
                },
                onFailure = { error ->
                    errorMessage = error.localizedMessage
                        ?: "Gagal memuat data pendaftaran."
                }
            )

            isLoading = false
        }
    }

    LaunchedEffect(uid) {
        loadRegistrations()
    }

    val visibleRegistrations = when {
        isSuperAdmin -> registrations.filter {
            it.status == "pending_superadmin" ||
                it.status == "approved" ||
                it.status == "rejected"
        }

        isAdmin -> registrations.filter {
            it.status == "pending_admin" ||
                it.status == "pending_superadmin" ||
                it.status == "rejected"
        }

        else -> emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RegistrationLightBlue)
    ) {

        // HEADER
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(RegistrationBlue)
                .padding(18.dp)
        ) {
            Text(
                text = "VERIFIKASI PENDAFTARAN",
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Spacer(Modifier.height(5.dp))

            Text(
                text = if (isSuperAdmin) {
                    "Panel Persetujuan Super Admin"
                } else {
                    "Panel Verifikasi Admin PSJ"
                },
                color = Color.White,
                fontSize = 12.sp
            )

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) {
                    Text(
                        "‹ Kembali",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }

                TextButton(
                    onClick = { loadRegistrations() },
                    enabled = !isLoading
                ) {
                    Text(
                        "↻ Muat Ulang",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // INFORMASI AKUN
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            color = Color.White,
            shape = RoundedCornerShape(14.dp),
            shadowElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(14.dp)
            ) {
                Text(
                    account.displayName,
                    color = RegistrationDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )

                Text(
                    if (isSuperAdmin) {
                        "SUPER ADMIN PSJ"
                    } else {
                        "ADMIN ${account.memberId.ifBlank { "PSJ" }}"
                    },
                    color = RegistrationBlue,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (infoMessage.isNotBlank()) {
            Text(
                infoMessage,
                modifier = Modifier.padding(horizontal = 14.dp),
                color = RegistrationGreen,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (errorMessage.isNotBlank()) {
            Text(
                errorMessage,
                modifier = Modifier.padding(14.dp),
                color = RegistrationRed,
                fontSize = 12.sp
            )
        }

        when {
            !isAdmin && !isSuperAdmin -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Akses ditolak. Halaman ini hanya untuk Admin dan Super Admin PSJ.",
                        color = RegistrationRed,
                        textAlign = TextAlign.Center
                    )
                }
            }

            isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = RegistrationBlue
                    )
                }
            }

            visibleRegistrations.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "📋",
                            fontSize = 42.sp
                        )

                        Spacer(Modifier.height(12.dp))

                        Text(
                            "BELUM ADA PENDAFTARAN",
                            color = RegistrationDark,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )

                        Text(
                            "Data pendaftaran yang perlu diproses akan tampil di sini.",
                            color = RegistrationDark,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = visibleRegistrations,
                        key = { it.id }
                    ) { registration ->

                        RegistrationCard(
                            registration = registration,
                            isSuperAdmin = isSuperAdmin,
                            isAdmin = isAdmin,
                            isProcessing = isProcessing,
                            onAdminVerify = {
                                selectedRegistration = registration
                                dialogAction = "admin_verify"
                                note = ""
                            },
                            onSuperApprove = {
                                if (!isProcessing) {
                                    scope.launch {
                                        isProcessing = true
                                        infoMessage = ""
                                        errorMessage = ""
                                        try {
                                            repository.decideBySuperAdmin(
                                                registrationId = registration.id,
                                                approved = true,
                                                note = ""
                                            ).fold(
                                                onSuccess = {
                                                    infoMessage = if (registration.requestType == "legacy_activation") {
                                                        "Persetujuan aktivasi PSJ berhasil diproses. Muat ulang untuk melihat status akun."
                                                    } else {
                                                        "Pendaftaran anggota berhasil disetujui."
                                                    }
                                                    loadRegistrations()
                                                },
                                                onFailure = { error ->
                                                    errorMessage = error.localizedMessage
                                                        ?: "Persetujuan gagal diproses oleh server."
                                                }
                                            )
                                        } catch (error: Exception) {
                                            errorMessage = error.localizedMessage
                                                ?: "Terjadi kesalahan saat menyetujui anggota."
                                        } finally {
                                            isProcessing = false
                                        }
                                    }
                                }
                            },
                            onSuperReject = {
                                selectedRegistration = registration
                                dialogAction = "super_reject"
                                note = ""
                            },
                            onResendActivationEmail = {
                                scope.launch {
                                    isProcessing = true
                                    repository.resendLegacyActivationPasswordEmail(registration.id).fold(
                                        onSuccess = {
                                            infoMessage = "Email pengaturan password berhasil dikirim ulang ke anggota."
                                            loadRegistrations()
                                        },
                                        onFailure = { error ->
                                            errorMessage = error.localizedMessage ?: "Gagal mengirim ulang email password."
                                        }
                                    )
                                    isProcessing = false
                                }
                            }
                        )
                    }

                    item {
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }
        }
    }

    // DIALOG CATATAN DAN KONFIRMASI
    if (selectedRegistration != null && dialogAction.isNotBlank()) {

        val title = when (dialogAction) {
            "admin_verify" -> "Verifikasi Admin"
            "super_approve" -> "Persetujuan Super Admin"
            else -> "Tolak Pendaftaran"
        }

        val message = when (dialogAction) {
            "admin_verify" ->
                "Apakah pendaftaran ini diteruskan kepada Super Admin?"

            "super_approve" ->
                "Pendaftaran akan disetujui melalui proses persetujuan Super Admin."

            else ->
                "Apakah kamu yakin ingin menolak pendaftaran ini?"
        }

        AlertDialog(
            onDismissRequest = {
                if (!isProcessing) {
                    selectedRegistration = null
                    dialogAction = ""
                }
            },
            title = {
                Text(
                    title,
                    color = RegistrationBlue,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        message,
                        color = RegistrationDark,
                        fontSize = 13.sp
                    )

                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = note,
                        onValueChange = { newValue ->
                            note = newValue
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text("Catatan (opsional)")
                        },
                        singleLine = false,
                        maxLines = 4,
                        enabled = !isProcessing
                    )

                    if (isProcessing) {
                        Spacer(Modifier.height(14.dp))

                        CircularProgressIndicator(
                            modifier = Modifier.align(
                                Alignment.CenterHorizontally
                            ),
                            color = RegistrationBlue
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isProcessing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (dialogAction == "super_reject") {
                            RegistrationRed
                        } else {
                            RegistrationBlue
                        }
                    ),
                    onClick = {
                        val registration = selectedRegistration
                            ?: return@Button

                        scope.launch {
                            isProcessing = true
                            infoMessage = ""
                            errorMessage = ""
                            try {
                                val result = when (dialogAction) {
                                    "admin_verify" -> {
                                        repository.verifyByAdmin(
                                            registrationId = registration.id,
                                            approved = true,
                                            note = note
                                        ).map {
                                            if (registration.requestType == "legacy_activation") "Aktivasi diteruskan kepada Super Admin." else "Pendaftaran diteruskan kepada Super Admin."
                                        }
                                    }

                                    "super_approve" -> {
                                        repository.decideBySuperAdmin(
                                            registrationId = registration.id,
                                            approved = true,
                                            note = note
                                        ).map {
                                            if (registration.requestType == "legacy_activation") "Aktivasi anggota lama berhasil diproses." else "Pendaftaran berhasil disetujui."
                                        }
                                    }

                                    else -> {
                                        repository.decideBySuperAdmin(
                                            registrationId = registration.id,
                                            approved = false,
                                            note = note
                                        ).map {
                                            if (registration.requestType == "legacy_activation") "Permintaan aktivasi ditolak." else "Pendaftaran berhasil ditolak."
                                        }
                                    }
                                }

                                result.fold(
                                    onSuccess = { messageResult ->
                                        infoMessage = messageResult
                                        selectedRegistration = null
                                        dialogAction = ""
                                        loadRegistrations()
                                    },
                                    onFailure = { error ->
                                        errorMessage = error.localizedMessage
                                            ?: "Proses gagal dilakukan."
                                    }
                                )
                            } catch (error: Exception) {
                                errorMessage = error.localizedMessage
                                    ?: "Proses persetujuan gagal. Silakan muat ulang dan periksa status permintaan."
                            } finally {
                                isProcessing = false
                            }
                        }
                    }
                ) {
                    Text(
                        if (isProcessing) "MEMPROSES..." else when (dialogAction) {
                            "admin_verify" -> "TERUSKAN"
                            "super_approve" -> "SETUJUI ANGGOTA"
                            else -> "TOLAK PENDAFTARAN"
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isProcessing,
                    onClick = {
                        selectedRegistration = null
                        dialogAction = ""
                    }
                ) {
                    Text("BATAL")
                }
            }
        )
    }
}

@Composable
private fun RegistrationCard(
    registration: PSJRegistration,
    isSuperAdmin: Boolean,
    isAdmin: Boolean,
    isProcessing: Boolean,
    onAdminVerify: () -> Unit,
    onSuperApprove: () -> Unit,
    onSuperReject: () -> Unit,
    onResendActivationEmail: () -> Unit
) {
    val statusColor = when (registration.status) {
        "pending_admin" -> RegistrationOrange
        "pending_superadmin" -> RegistrationBlue
        "approved" -> RegistrationGreen
        "rejected" -> RegistrationRed
        else -> RegistrationDark
    }

    val statusText = when (registration.status) {
        "pending_admin" -> "MENUNGGU VERIFIKASI ADMIN"
        "pending_superadmin" -> "MENUNGGU SUPER ADMIN"
        "approved" -> "DISETUJUI"
        "rejected" -> "DITOLAK"
        else -> registration.status.uppercase()
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 3.dp
        )
    ) {
        Column(
            modifier = Modifier.padding(15.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        registration.name,
                        color = RegistrationDark,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    Text(
                        registration.nickname,
                        color = RegistrationBlue,
                        fontSize = 12.sp
                    )
                }

                Spacer(Modifier.width(6.dp))

                Surface(
                    color = statusColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        statusText,
                        modifier = Modifier.padding(
                            horizontal = 8.dp,
                            vertical = 6.dp
                        ),
                        color = statusColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Divider(color = Color(0xFFE6ECF2))
            Spacer(Modifier.height(10.dp))

            if (registration.requestType == "legacy_activation") {
                RegistrationInfo("Jenis Permintaan", "Aktivasi Akun Anggota Lama")
                RegistrationInfo("ID PSJ Lama", registration.memberId)
            } else {
                RegistrationInfo("Jenis Permintaan", "Pendaftaran Anggota Baru")
            }
            RegistrationInfo("WhatsApp", registration.whatsapp)
            RegistrationInfo("Email", registration.email)
            RegistrationInfo("Alamat", registration.address)
            RegistrationInfo("Tanggal Lahir", registration.birthDate)
            RegistrationInfo("Gender", registration.gender)
            RegistrationInfo("Wilayah", registration.region)
            RegistrationInfo("Kontak Darurat", registration.emergencyContact)
            RegistrationInfo("Alasan Bergabung", registration.reason)

            RegistrationInfo(
                "Tanggal Daftar",
                formatRegistrationDate(registration.submittedAt)
            )

            if (registration.adminNote.isNotBlank()) {
                RegistrationInfo(
                    "Catatan Admin",
                    registration.adminNote
                )
            }

            if (registration.superAdminNote.isNotBlank()) {
                RegistrationInfo(
                    "Catatan Super Admin",
                    registration.superAdminNote
                )
            }

            Spacer(Modifier.height(12.dp))

            if (isAdmin && registration.status == "pending_admin") {
                Button(
                    onClick = onAdminVerify,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RegistrationBlue
                    )
                ) {
                    Text("VERIFIKASI & TERUSKAN")
                }
            }

            if (isSuperAdmin && registration.status == "pending_superadmin") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onSuperApprove,
                        enabled = !isProcessing,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RegistrationGreen
                        )
                    ) {
                        if (isProcessing) {
                            CircularProgressIndicator(
                                modifier = Modifier.width(18.dp).height(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("MEMPROSES PERSETUJUAN...")
                        } else {
                            Text("SETUJUI & BUAT AKUN ANGGOTA")
                        }
                    }

                    OutlinedButton(
                        onClick = onSuperReject,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = RegistrationRed
                        )
                    ) {
                        Text("TOLAK PENDAFTARAN")
                    }
                }
            }

            if (registration.status == "approved") {
                Text(
                    if (registration.requestType == "legacy_activation")
                        "Aktivasi disetujui. Jika anggota belum menerima email pengaturan password, Super Admin dapat mengirimkannya kembali."
                    else
                        "Pendaftaran anggota baru telah disetujui.",
                    color = RegistrationGreen,
                    fontSize = 11.sp
                )
                if (isSuperAdmin && registration.requestType == "legacy_activation") {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onResendActivationEmail,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RegistrationBlue)
                    ) {
                        Text("KIRIM ULANG EMAIL PENGATURAN PASSWORD")
                    }
                }
            }
        }
    }
}

@Composable
private fun RegistrationInfo(
    label: String,
    value: String
) {
    if (value.isBlank()) return

    Column(
        modifier = Modifier.padding(vertical = 3.dp)
    ) {
        Text(
            label,
            color = RegistrationBlue,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            value,
            color = RegistrationDark,
            fontSize = 12.sp
        )
    }
}

private fun formatRegistrationDate(timestamp: Long): String {
    if (timestamp <= 0L) return "-"

    return try {
        SimpleDateFormat(
            "dd MMMM yyyy, HH:mm",
            Locale("id", "ID")
        ).format(Date(timestamp))
    } catch (_: Exception) {
        "-"
    }
}
