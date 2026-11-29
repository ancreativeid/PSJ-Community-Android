package com.psj.community.data.remote

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun MemberPhotoPicker(
    onPhotoUploaded: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var uploading by remember {
        mutableStateOf(false)
    }

    var message by remember {
        mutableStateOf("")
    }

    val galleryLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri: Uri? ->

            if (uri != null) {

                scope.launch {
                    uploading = true
                    message = "Mengunggah foto..."

                    try {
                        val photoUrl =
                            CloudinaryUploader.uploadImage(
                                contentResolver =
                                    context.contentResolver,
                                imageUri = uri
                            )

                        message = "Foto berhasil diunggah!"

                        onPhotoUploaded(photoUrl)

                    } catch (e: Exception) {

                        message =
                            "Upload gagal: ${e.message ?: "Terjadi kesalahan"}"

                    } finally {
                        uploading = false
                    }
                }
            }
        }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {

        Button(
            onClick = {
                galleryLauncher.launch("image/*")
            },
            enabled = !uploading,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (uploading) {
                    "MENGUNGGAH FOTO..."
                } else {
                    "PILIH FOTO DARI GALERI"
                }
            )
        }

        if (uploading) {
            CircularProgressIndicator()
        }

        if (message.isNotEmpty()) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
