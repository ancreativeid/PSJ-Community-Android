@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.psj.community.data.model.PSJMemberProfile
import com.psj.community.data.model.UserAccount
import com.psj.community.data.remote.MemberPhotoPicker
import com.psj.community.data.repository.PSJNotificationApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

private const val PROFILE_REQUEST_DATABASE =
    "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"

@Composable
fun MemberProfileRequestForm(
    account: UserAccount,
    profile: PSJMemberProfile,
    currentPhotoUrl: String = "",
    onClose: () -> Unit,
    onSubmitted: () -> Unit
) {
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf(profile.name) }
    var nickname by remember { mutableStateOf(profile.nickname) }
    var gender by remember { mutableStateOf(profile.gender) }
    var birthPlace by remember { mutableStateOf(profile.birthPlace) }
    var birthDate by remember { mutableStateOf(profile.birthDate) }
    var position by remember { mutableStateOf(profile.position) }
    var division by remember { mutableStateOf(profile.division) }
    var region by remember { mutableStateOf(profile.region) }
    var email by remember { mutableStateOf(profile.email) }
    var whatsapp by remember { mutableStateOf(profile.whatsapp) }
    var address by remember { mutableStateOf(profile.address) }
    var instagram by remember { mutableStateOf(profile.instagram) }
    var tiktok by remember { mutableStateOf(profile.tiktok) }

    var photoUrl by remember {
        mutableStateOf(currentPhotoUrl)
    }

    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    // Anggota boleh mengajukan perubahan data miliknya sendiri.
    // Persetujuan tetap dilakukan oleh Super Admin.
    val allowedRole =
        account.role == "member" || account.role == "admin" || account.role == "super_admin"

    AlertDialog(
        onDismissRequest = {
            if (!loading) onClose()
        },
        title = {
            Text("PENGAJUAN PERUBAHAN PROFIL")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "ID Anggota: ${profile.id}",
                    style = MaterialTheme.typography.titleSmall
                )

                Text(
                    text = "Perubahan akan dikirim kepada Super Admin untuk mendapatkan persetujuan.",
                    style = MaterialTheme.typography.bodySmall
                )

                Divider()

                Text(
                    "FOTO ANGGOTA",
                    style = MaterialTheme.typography.titleSmall
                )

                MemberPhotoPicker(
                    onPhotoUploaded = { uploadedUrl ->
                        photoUrl = uploadedUrl
                        message = "Foto baru siap diajukan."
                    }
                )

                if (photoUrl.isNotBlank()) {
                    Text(
                        "Foto tersedia untuk diajukan.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                OutlinedButton(
                    onClick = {
                        photoUrl = ""
                        message =
                            "Penghapusan foto akan diajukan untuk persetujuan."
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("AJUKAN HAPUS FOTO")
                }

                Divider()

                Text(
                    "IDENTITAS",
                    style = MaterialTheme.typography.titleSmall
                )

                ProfileRequestField(
                    label = "Nama Lengkap",
                    value = name,
                    onValueChange = { name = it }
                )

                ProfileRequestField(
                    label = "Nama Panggilan",
                    value = nickname,
                    onValueChange = { nickname = it }
                )

                ProfileRequestField(
                    label = "Jenis Kelamin",
                    value = gender,
                    onValueChange = { gender = it }
                )

                ProfileRequestField(
                    label = "Tempat Lahir",
                    value = birthPlace,
                    onValueChange = { birthPlace = it }
                )

                ProfileRequestField(
                    label = "Tanggal Lahir",
                    value = birthDate,
                    onValueChange = { birthDate = it }
                )

                Divider()

                Text(
                    "KEANGGOTAAN",
                    style = MaterialTheme.typography.titleSmall
                )

                ProfileRequestField(
                    label = "Jabatan",
                    value = position,
                    onValueChange = { position = it }
                )

                ProfileRequestField(
                    label = "Divisi",
                    value = division,
                    onValueChange = { division = it }
                )

                ProfileRequestField(
                    label = "Wilayah",
                    value = region,
                    onValueChange = { region = it }
                )

                Divider()

                Text(
                    "KONTAK",
                    style = MaterialTheme.typography.titleSmall
                )

                ProfileRequestField(
                    label = "Email",
                    value = email,
                    onValueChange = { email = it }
                )

                ProfileRequestField(
                    label = "WhatsApp",
                    value = whatsapp,
                    onValueChange = { whatsapp = it }
                )

                ProfileRequestField(
                    label = "Alamat",
                    value = address,
                    onValueChange = { address = it },
                    singleLine = false
                )

                Divider()

                Text(
                    "MEDIA SOSIAL",
                    style = MaterialTheme.typography.titleSmall
                )

                ProfileRequestField(
                    label = "Instagram",
                    value = instagram,
                    onValueChange = { instagram = it }
                )

                ProfileRequestField(
                    label = "TikTok",
                    value = tiktok,
                    onValueChange = { tiktok = it }
                )

                if (message.isNotBlank()) {
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (loading) {
                    CircularProgressIndicator()
                    Text("Mengirim pengajuan...")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !loading && allowedRole,
                onClick = {
                    val uid = FirebaseAuth.getInstance()
                        .currentUser?.uid

                    if (uid.isNullOrBlank()) {
                        message = "Sesi login tidak ditemukan."
                        return@Button
                    }

                    if (profile.id.isBlank()) {
                        message = "ID anggota tidak valid."
                        return@Button
                    }

                    if (name.isBlank()) {
                        message = "Nama lengkap wajib diisi."
                        return@Button
                    }

                    scope.launch {
                        loading = true
                        message = ""

                        try {
                            val requestId =
                                UUID.randomUUID().toString()

                            val changes = mapOf(
                                "name" to name.trim(),
                                "nickname" to nickname.trim(),
                                "gender" to gender.trim(),
                                "birthPlace" to birthPlace.trim(),
                                "birthDate" to birthDate.trim(),
                                "position" to position.trim(),
                                "division" to division.trim(),
                                "region" to region.trim(),
                                "email" to email.trim(),
                                "whatsapp" to whatsapp.trim(),
                                "address" to address.trim(),
                                "instagram" to instagram.trim(),
                                "tiktok" to tiktok.trim(),
                                "photoUrl" to photoUrl
                            )

                            val request = mapOf(
                                "memberId" to profile.id,
                                "requestedBy" to uid,
                                "requestedByRole" to account.role,
                                "requestType" to "profile_update",
                                "status" to "pending",
                                "requestedAt" to ServerValue.TIMESTAMP,
                                "changes" to changes
                            )

                            FirebaseDatabase
                                .getInstance(PROFILE_REQUEST_DATABASE)
                                .reference
                                .child("profileChanges")
                                .child(profile.id)
                                .child(requestId)
                                .setValue(request)
                                .await()

                            val notificationResult = PSJNotificationApi.dispatch(
                                title = "Pengajuan Perubahan Profil",
                                message = "Anggota " + profile.id + " mengirim perubahan data untuk diperiksa.",
                                type = "profile",
                                targetMenu = "Persetujuan Profil",
                                audience = "admins",
                                eventKey = "profile-update-submitted-" + requestId,
                                targetMemberId = profile.id
                            )

                            message = if (notificationResult.isSuccess) {
                                "Pengajuan berhasil dikirim dan pengurus telah diberi notifikasi."
                            } else {
                                "Pengajuan tersimpan, tetapi notifikasi pengurus gagal dikirim. Pengurus tetap dapat memeriksa antrean."
                            }
                            onSubmitted()

                        } catch (e: Exception) {
                            message =
                                "Gagal mengirim: ${
                                    e.message ?: "Periksa koneksi Firebase."
                                }"
                        } finally {
                            loading = false
                        }
                    }
                }
            ) {
                Text("KIRIM PENGAJUAN")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !loading,
                onClick = onClose
            ) {
                Text("BATAL")
            }
        }
    )
}

@Composable
private fun ProfileRequestField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = singleLine
    )
}
