@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.psj.community.data.model.UserAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.net.URL
import java.net.HttpURLConnection
import org.json.JSONObject

private const val APPROVAL_DATABASE =
    "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"

private data class ProfileApprovalItem(
    val memberId: String,
    val requestId: String,
    val requestedBy: String,
    val requestedAt: String,
    val changes: Map<String, String>,
    val oldPhotoUrl: String
)

@Composable
fun ProfileApprovalScreen(
    account: UserAccount,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()

    var requests by remember {
        mutableStateOf<List<ProfileApprovalItem>>(emptyList())
    }

    var loading by remember { mutableStateOf(true) }
    var processing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    val database = remember {
        FirebaseDatabase.getInstance(APPROVAL_DATABASE).reference
    }

    suspend fun loadRequests() {
        loading = true

        try {
            val snapshot = database
                .child("profileChanges")
                .get()
                .await()

            val result = mutableListOf<ProfileApprovalItem>()

            for (memberNode in snapshot.children) {
                val memberId = memberNode.key ?: continue

                for (requestNode in memberNode.children) {
                    val requestId = requestNode.key ?: continue

                    val status = requestNode
                        .child("status")
                        .getValue(String::class.java)

                    if (status != "pending") continue

                    val changes = requestNode
                        .child("changes")
                        .children
                        .associate { child ->
                            child.key.orEmpty() to
                                (child.getValue(String::class.java) ?: "")
                        }

                    val oldPhotoUrl = database
                        .child("members")
                        .child("active")
                        .child(memberId)
                        .child("photoUrl")
                        .get()
                        .await()
                        .getValue(String::class.java)
                        .orEmpty()

                    result.add(
                        ProfileApprovalItem(
                            memberId = memberId,
                            requestId = requestId,
                            requestedBy = requestNode
                                .child("requestedBy")
                                .getValue(String::class.java).orEmpty(),
                            requestedAt = requestNode
                                .child("requestedAt")
                                .value?.toString().orEmpty(),
                            changes = changes,
                            oldPhotoUrl = oldPhotoUrl
                        )
                    )
                }
            }

            requests = result

        } catch (e: Exception) {
            message = "Gagal memuat pengajuan: ${e.message}"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(account.role) {
        if (account.role == "super_admin") {
            loadRequests()
        } else {
            loading = false
        }
    }

    fun reviewRequest(
        item: ProfileApprovalItem,
        approved: Boolean
    ) {
        if (account.role != "super_admin" || processing) return

        scope.launch {
            processing = true
            message = ""

            try {
                val uid = com.google.firebase.auth.FirebaseAuth
                    .getInstance()
                    .currentUser?.uid
                    ?: throw Exception("Sesi login tidak ditemukan.")

                val updates = mutableMapOf<String, Any?>()

                if (approved) {
                    // Email harus diselaraskan ke Firebase Authentication melalui Worker
                    // yang memverifikasi sesi Super Admin.
                    val requestedEmail = item.changes["email"].orEmpty().trim()
                    val currentEmail = database
                        .child("members")
                        .child("active")
                        .child(item.memberId)
                        .child("email")
                        .get()
                        .await()
                        .getValue(String::class.java)
                        .orEmpty()
                        .trim()

                    if (requestedEmail.isNotBlank() &&
                        !requestedEmail.equals(currentEmail, ignoreCase = true)
                    ) {
                        val currentUser = com.google.firebase.auth.FirebaseAuth
                            .getInstance().currentUser
                            ?: throw Exception("Sesi Super Admin tidak ditemukan.")
                        val idToken = currentUser.getIdToken(false).await().token
                            ?: throw Exception("Token Super Admin tidak tersedia.")

                        val workerResult = withContext(Dispatchers.IO) {
                            val connection = URL(
                                "https://psj-community-api-v2.ancreative-id.workers.dev"
                            ).openConnection() as HttpURLConnection
                            try {
                                connection.requestMethod = "POST"
                                connection.connectTimeout = 20000
                                connection.readTimeout = 30000
                                connection.doOutput = true
                                connection.setRequestProperty("Content-Type", "application/json")
                                connection.setRequestProperty("Authorization", "Bearer $idToken")
                                val body = JSONObject().apply {
                                    put("action", "approveMemberEmailChange")
                                    put("memberId", item.memberId)
                                    put("email", requestedEmail)
                                }
                                connection.outputStream.use {
                                    it.write(body.toString().toByteArray(Charsets.UTF_8))
                                }
                                val status = connection.responseCode
                                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                                if (status !in 200..299) {
                                    val message = try {
                                        JSONObject(text).optString("message", "Gagal memperbarui email anggota.")
                                    } catch (_: Exception) {
                                        "Gagal memperbarui email anggota."
                                    }
                                    throw Exception(message)
                                }
                                JSONObject(text)
                            } finally {
                                connection.disconnect()
                            }
                        }
                        if (!workerResult.optBoolean("success", false)) {
                            throw Exception(workerResult.optString("message", "Gagal memperbarui email anggota."))
                        }
                    }

                    item.changes.filterKeys { it != "email" }.forEach { (field, value) ->
                        updates["members/active/${item.memberId}/$field"] = value
                    }
                }

                val requestPath =
                    "profileChanges/${item.memberId}/${item.requestId}"

                updates["$requestPath/status"] =
                    if (approved) "approved" else "rejected"

                updates["$requestPath/reviewedBy"] = uid
                updates["$requestPath/reviewedAt"] =
                    ServerValue.TIMESTAMP

                database.updateChildren(updates).await()

                message = if (approved) {
                    "Pengajuan ${item.memberId} berhasil disetujui."
                } else {
                    "Pengajuan ${item.memberId} ditolak."
                }

                loadRequests()

            } catch (e: Exception) {
                message = "Gagal memproses: ${e.message}"
            } finally {
                processing = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = onBack) {
                Text("← KEMBALI")
            }

            TextButton(
                enabled = !loading && !processing,
                onClick = {
                    scope.launch { loadRequests() }
                }
            ) {
                Text("MUAT ULANG")
            }
        }

        Text(
            "PERSETUJUAN PROFIL",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary
        )

        Text(
            "Periksa perubahan data anggota sebelum menyetujui.",
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(Modifier.height(14.dp))

        if (account.role != "super_admin") {
            Text("Halaman ini hanya dapat diakses Super Admin.")
            return@Column
        }

        if (message.isNotBlank()) {
            Text(
                message,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
        }

        when {
            loading -> {
                CircularProgressIndicator()
                Text("Memuat pengajuan...")
            }

            requests.isEmpty() -> {
                Text("Belum ada pengajuan yang menunggu persetujuan.")
            }

            else -> {
                Text("Jumlah pengajuan: ${requests.size}")

                Spacer(Modifier.height(10.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(requests) { item ->

                        Card(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement =
                                    Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    item.memberId,
                                    style = MaterialTheme.typography.titleMedium
                                )

                                Text(
                                    "Pengaju: ${item.requestedBy}",
                                    style = MaterialTheme.typography.bodySmall
                                )

                                val newPhotoUrl =
                                    item.changes["photoUrl"].orEmpty()

                                if (newPhotoUrl.isNotBlank()) {
                                   Divider()
                                    Text(
                                        "PERBANDINGAN FOTO KTA",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement =
                                            Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment =
                                                Alignment.CenterHorizontally
                                        ) {
                                            Text("FOTO LAMA")

                                            NetworkPhotoPreview(
                                                url = item.oldPhotoUrl,
                                                label = "Foto lama belum tersedia"
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment =
                                                Alignment.CenterHorizontally
                                        ) {
                                            Text("FOTO BARU")

                                            NetworkPhotoPreview(
                                                url = newPhotoUrl,
                                                label = "Foto pengajuan tidak dapat dimuat"
                                            )
                                        }
                                    }

                                    Text(
                                        "Ketuk foto untuk memperbesar.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                Divider()

                                item.changes
                                    .filterKeys { it != "photoUrl" }
                                    .forEach { (field, value) ->
                                        Text(
                                            "$field: ${
                                                value.ifBlank {
                                                    "(kosong / hapus data)"
                                                }
                                            }",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }

                               Divider()

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement =
                                        Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        enabled = !processing,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            reviewRequest(item, true)
                                        }
                                    ) {
                                        Text("SETUJUI")
                                    }

                                    OutlinedButton(
                                        enabled = !processing,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            reviewRequest(item, false)
                                        }
                                    ) {
                                        Text("TOLAK")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkPhotoPreview(
    url: String,
    label: String
) {
    var bitmap by remember(url) {
        mutableStateOf<Bitmap?>(null)
    }

    var failed by remember(url) {
        mutableStateOf(false)
    }

    var loading by remember(url) {
        mutableStateOf(true)
    }

    var showLarge by remember {
        mutableStateOf(false)
    }

    LaunchedEffect(url) {
        bitmap = null
        failed = false
        loading = true

        try {
            bitmap = withContext(Dispatchers.IO) {
                val connection = URL(url).openConnection()
                connection.connectTimeout = 10000
                connection.readTimeout = 15000

                connection.getInputStream().use {
                    BitmapFactory.decodeStream(it)
                }
            }

            if (bitmap == null) {
                failed = true
            }
        } catch (e: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(155.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            loading -> {
                CircularProgressIndicator()
            }

            bitmap != null -> {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = "Pratinjau foto KTA",
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            showLarge = true
                        },
                    contentScale = ContentScale.Crop
                )
            }

            failed -> {
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    if (showLarge && bitmap != null) {
        Dialog(
            onDismissRequest = {
                showLarge = false
            }
        ) {
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = "Foto KTA diperbesar",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 480.dp),
                        contentScale = ContentScale.Fit
                    )

                    Spacer(Modifier.height(8.dp))

                    TextButton(
                        onClick = {
                            showLarge = false
                        }
                    ) {
                        Text("TUTUP")
                    }
                }
            }
        }
    }
}
