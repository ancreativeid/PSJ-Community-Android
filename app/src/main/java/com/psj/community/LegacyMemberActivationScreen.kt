package com.psj.community

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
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

private val ActivationBlue = Color(0xFF174A91)
private val ActivationLight = Color(0xFFF1F6FC)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LegacyMemberActivationScreen(onBack: () -> Unit) {
    var memberId by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    val repository = remember { PSJRegistrationRepository() }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier.fillMaxSize().background(ActivationLight)
            .verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("AKTIVASI AKUN ANGGOTA LAMA", color = ActivationBlue,
                fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f))
            TextButton(onClick = onBack, enabled = !loading) { Text("KEMBALI") }
        }
        Spacer(Modifier.height(20.dp))
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            color = Color.White, shadowElevation = 3.dp) {
            Column(Modifier.padding(20.dp)) {
                Text("Gunakan ID PSJ yang sudah Anda miliki", color = ActivationBlue,
                    fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Fitur ini khusus anggota lama. Tidak membuat ID baru dan tidak membuat data anggota baru.",
                    color = Color(0xFF596579), fontSize = 13.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(18.dp))
                OutlinedTextField(
                    value = memberId,
                    onValueChange = { memberId = it.uppercase().filter { ch -> ch.isLetterOrDigit() || ch == '-' }.take(7); message = "" },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("ID Anggota (contoh: PSJ-006)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it.trim().take(254); message = "" },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Email aktif") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            message = ""
                            repository.submitLegacyActivation(memberId, email).fold(
                                onSuccess = {
                                    isError = false
                                    message = "Permintaan aktivasi terkirim. Silakan tunggu pemeriksaan Admin dan persetujuan Super Admin."
                                },
                                onFailure = {
                                    isError = true
                                    message = it.localizedMessage ?: "Permintaan aktivasi gagal."
                                }
                            )
                            loading = false
                        }
                    },
                    enabled = !loading && memberId.matches(Regex("^PSJ-\\d{3}$")) &&
                        android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches(),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ActivationBlue)
                ) {
                    if (loading) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                    else Text("KIRIM PERMINTAAN AKTIVASI", fontWeight = FontWeight.Bold)
                }
                if (message.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Text(message, color = if (isError) Color(0xFFC62828) else Color(0xFF247443),
                        fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Setelah diverifikasi Admin dan disetujui Super Admin, email pengaturan password akan dikirim ke alamat email yang didaftarkan.",
            color = Color(0xFF596579), fontSize = 12.sp, lineHeight = 18.sp)
    }
}
