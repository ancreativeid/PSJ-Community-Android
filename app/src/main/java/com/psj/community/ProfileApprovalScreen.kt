@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.psj.community.data.model.UserAccount
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private const val APPROVAL_DATABASE =
    "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"

private data class ProfileApprovalItem(
    val memberId: String,
    val requestId: String,
    val requestedBy: String,
    val requestedAt: String,
    val changes: Map<String, String>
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
                            changes = changes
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
                    .getInstance().currentUser?.uid
                    ?: throw Exception("Sesi login tidak ditemukan.")

                val updates = mutableMapOf<String, Any?>()

                if (approved) {
                    item.changes.forEach { (field, value) ->
                        updates[
                            "members/active/${item.memberId}/$field"
                        ] = value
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
            color = PSJBlue
        )

        Text(
            "Pengajuan perubahan data anggota",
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
                                    Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    item.memberId,
                                    style = MaterialTheme.typography.titleMedium
                                )

                                Text(
                                    "Pengaju: ${item.requestedBy}",
                                    style = MaterialTheme.typography.bodySmall
                                )

                                HorizontalDivider()

                                item.changes.forEach { (field, value) ->
                                    Text(
                                        "$field: ${
                                            value.ifBlank { "(kosong / hapus data)" }
                                        }",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                HorizontalDivider()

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
