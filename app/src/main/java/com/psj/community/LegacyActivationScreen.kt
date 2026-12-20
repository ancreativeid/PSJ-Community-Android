package com.psj.community

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.psj.community.data.repository.PSJRegistrationRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegacyActivationScreen(onBack: () -> Unit) {
    val repository = remember { PSJRegistrationRepository() }
    val scope = rememberCoroutineScope()
    var memberId by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var success by remember { mutableStateOf(false) }
    val blue = Color(0xFF1769AA)

    Column(Modifier.fillMaxSize().background(Color(0xFFF2F7FC))) {
        Row(
            Modifier.fillMaxWidth().background(blue).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("‹", color = Color.White, fontSize = 30.sp) }
            Spacer(Modifier.width(8.dp))
            Column {
                Text("AKTIVASI AKUN ANGGOTA LAMA", color = Color.White, fontWeight = FontWeight.ExtraBold)
                Text("PSJ Community", color = Color.White, fontSize = 12.sp)
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("AKTIVASI AKUN", color = blue, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                "Gunakan ID PSJ dan email aktif yang akan dipakai untuk masuk. Permintaan akan diperiksa Admin, lalu menunggu persetujuan Super Admin.",
                color = Color.DarkGray, fontSize = 13.sp
            )
            OutlinedTextField(
                value = memberId,
                onValueChange = { memberId = it.uppercase().filter { ch -> ch.isLetterOrDigit() || ch == '-' }.take(7); message = "" },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("ID Anggota (contoh PSJ-006)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                shape = RoundedCornerShape(12.dp)
            )
            OutlinedTextField(
                value = email,
                onValueChange = { email = it; message = "" },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Email Aktif") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                shape = RoundedCornerShape(12.dp)
            )
            Surface(color = Color.White, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("ALUR AKTIVASI", color = blue, fontWeight = FontWeight.Bold)
                    Text("1. Permintaan masuk ke antrean Admin")
                    Text("2. Admin memeriksa dan meneruskan")
                    Text("3. Super Admin menyetujui aktivasi")
                    Text("4. Link pengaturan password dikirim ke email")
                }
            }
            if (message.isNotBlank()) {
                Text(message, color = if (success) Color(0xFF167044) else Color(0xFFB3261E), fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = {
                    if (!memberId.matches(Regex("PSJ-\\d{3}"))) {
                        message = "Masukkan ID PSJ dengan format PSJ-000."; success = false
                    } else if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
                        message = "Masukkan email aktif dengan format yang benar."; success = false
                    } else {
                        scope.launch {
                            loading = true; message = ""
                            repository.submitLegacyActivation(memberId, email).fold(
                                onSuccess = { id ->
                                    success = true
                                    message = "Permintaan aktivasi terkirim ke Admin. Nomor permintaan: $id"
                                    memberId = ""; email = ""
                                },
                                onFailure = { error ->
                                    success = false
                                    message = error.localizedMessage ?: "Permintaan aktivasi gagal dikirim."
                                }
                            )
                            loading = false
                        }
                    }
                },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = blue)
            ) {
                if (loading) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
                else Text("KIRIM PERMINTAAN AKTIVASI", fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Kembali ke Login", color = blue)
            }
        }
    }
}
