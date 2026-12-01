package com.psj.community

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.psj.community.data.model.PSJRegistration
import com.psj.community.data.repository.PSJRegistrationRepository

private val PSJBlue = Color(0xFF0756A5)
private val PSJBackground = Color(0xFFEAF3FC)

@Composable
fun PSJRegistrationScreen(
    onBack: () -> Unit
) {
    val repository = remember {
        PSJRegistrationRepository()
    }

    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var nickname by remember { mutableStateOf("") }
    var whatsapp by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var birthDate by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("") }
    var region by remember { mutableStateOf("") }
    var emergencyContact by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }

    var isLoading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var success by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PSJBackground)
    ) {

        // HEADER
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PSJBlue)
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

            Spacer(Modifier.width(8.dp))

            Column {
                Text(
                    "PENDAFTARAN ANGGOTA",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Text(
                    "PSJ Community",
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Text(
                "FORMULIR CALON ANGGOTA",
                color = PSJBlue,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Text(
                "Silakan isi data dengan benar dan lengkap.",
                color = Color.DarkGray,
                fontSize = 13.sp
            )

            RegistrationField(
                "Nama Lengkap",
                name,
                { name = it }
            )

            RegistrationField(
                "Nama Panggilan",
                nickname,
                { nickname = it }
            )

            RegistrationField(
                "Nomor WhatsApp",
                whatsapp,
                { whatsapp = it },
                keyboardType = KeyboardType.Phone
            )

            RegistrationField(
                "Email Aktif",
                email,
                { email = it },
                keyboardType = KeyboardType.Email
            )

            RegistrationField(
                "Alamat Domisili",
                address,
                { address = it },
                singleLine = false
            )

            RegistrationField(
                "Tanggal Lahir (DD-MM-YYYY)",
                birthDate,
                { birthDate = it }
            )

            // GENDER
            Text(
                "Jenis Kelamin",
                color = PSJBlue,
                fontWeight = FontWeight.Bold
            )

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = gender == "Laki-laki",
                        onClick = { gender = "Laki-laki" }
                    )
                    Text("Laki-laki")
                }

                Spacer(Modifier.width(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = gender == "Perempuan",
                        onClick = { gender = "Perempuan" }
                    )
                    Text("Perempuan")
                }
            }

            RegistrationField(
                "Wilayah / Domisili",
                region,
                { region = it }
            )

            RegistrationField(
                "Kontak Darurat",
                emergencyContact,
                { emergencyContact = it },
                keyboardType = KeyboardType.Phone
            )

            RegistrationField(
                "Alasan Bergabung dengan PSJ",
                reason,
                { reason = it },
                singleLine = false
            )

            Spacer(Modifier.height(8.dp))

            // INFORMASI ALUR
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = Color.White
            ) {
                Column(
                    modifier = Modifier.padding(14.dp)
                ) {
                    Text(
                        "TAHAPAN PENDAFTARAN",
                        color = PSJBlue,
                        fontWeight = FontWeight.ExtraBold
                    )

                    Spacer(Modifier.height(8.dp))

                    Text("1. Mengisi formulir pendaftaran")
                    Text("2. Menunggu verifikasi Admin")
                    Text("3. Menunggu persetujuan Super Admin")
                    Text("4. Aktivasi akun melalui email")
                }
            }

            if (message.isNotBlank()) {
                Text(
                    message,
                    color = if (success) {
                        Color(0xFF167044)
                    } else {
                        Color(0xFFB3261E)
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Button(
                onClick = {
                    if (
                        name.isBlank() ||
                        whatsapp.isBlank() ||
                        email.isBlank() ||
                        address.isBlank() ||
                        birthDate.isBlank() ||
                        gender.isBlank() ||
                        region.isBlank() ||
                        emergencyContact.isBlank() ||
                        reason.isBlank()
                    ) {
                        message = "Mohon lengkapi seluruh data wajib."
                        success = false
                        return@Button
                    }

                    if (!android.util.Patterns.EMAIL_ADDRESS
                            .matcher(email.trim()).matches()
                    ) {
                        message = "Format email tidak valid."
                        success = false
                        return@Button
                    }

                    scope.launch {
                        isLoading = true
                        message = ""

                        val registration = PSJRegistration(
                            name = name.trim(),
                            nickname = nickname.trim(),
                            whatsapp = whatsapp.trim(),
                            email = email.trim(),
                            address = address.trim(),
                            birthDate = birthDate.trim(),
                            gender = gender,
                            region = region.trim(),
                            emergencyContact = emergencyContact.trim(),
                            reason = reason.trim()
                        )

                        val result = repository.submitRegistration(
                            registration
                        )

                        result.onSuccess { id ->
                            success = true
                            message =
                                "Pendaftaran berhasil dikirim. Nomor pendaftaran: $id"

                            name = ""
                            nickname = ""
                            whatsapp = ""
                            email = ""
                            address = ""
                            birthDate = ""
                            gender = ""
                            region = ""
                            emergencyContact = ""
                            reason = ""
                        }

                        result.onFailure { error ->
                            success = false
                            message =
                                error.localizedMessage
                                    ?: "Pendaftaran gagal dikirim."
                        }

                        isLoading = false
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PSJBlue
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        "KIRIM PENDAFTARAN",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun RegistrationField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType
        ),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = PSJBlue,
            focusedLabelColor = PSJBlue
        )
    )
} 
