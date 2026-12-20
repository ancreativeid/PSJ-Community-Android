package com.psj.community

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.psj.community.data.model.PSJNotification
import com.psj.community.data.repository.PSJNotificationRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotificationScreen(
    uid: String,
    repository: PSJNotificationRepository,
    onUnreadCountChanged: (Int) -> Unit,
    onOpenTarget: (String) -> Unit,
    onBack: () -> Unit
) {
    var notifications by remember { mutableStateOf<List<PSJNotification>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    DisposableEffect(uid, repository) {
        loading = true
        error = ""
        val listener = if (uid.isNotBlank()) {
            repository.observeNotifications(
                uid = uid,
                onUpdate = { items ->
                    notifications = items
                    onUnreadCountChanged(items.count { item -> !item.isRead })
                    loading = false
                    error = ""
                },
                onError = { databaseError ->
                    error = databaseError.message ?: "Gagal memuat notifikasi."
                    loading = false
                }
            )
        } else {
            error = "UID akun tidak ditemukan."
            loading = false
            null
        }
        onDispose {
            if (listener != null) repository.removeNotificationListener(uid, listener)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xFFFFF5F8))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().background(Color(0xFFF01868))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("‹", color = Color.White, fontSize = 30.sp,
                modifier = Modifier.clickable(onClick = onBack))
            Spacer(Modifier.width(12.dp))
            Text("PUSAT NOTIFIKASI", color = Color.White,
                fontWeight = FontWeight.ExtraBold, fontSize = 18.sp,
                modifier = Modifier.weight(1f))
            Text("Tandai semua dibaca", color = Color.White, fontSize = 11.sp,
                modifier = Modifier.clickable {
                    scope.launch {
                        repository.markAllAsRead(uid)
                    }
                })
        }

        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color(0xFFF01868))
            }
            error.isNotBlank() -> Text(error, color = Color(0xFFC62828),
                modifier = Modifier.padding(18.dp))
            notifications.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Belum ada notifikasi.\nPembaruan PSJ akan muncul di sini.",
                    color = Color(0xFF665D64), fontSize = 14.sp)
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(notifications, key = { it.id }) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            scope.launch {
                                if (!item.isRead) repository.markAsRead(uid, item.id)
                                onOpenTarget(item.targetMenu.ifBlank { "Beranda" })
                            }
                        },
                        colors = CardDefaults.cardColors(
                            containerColor = if (item.isRead) Color.White else Color(0xFFFFE3EC)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(15.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(item.title.ifBlank { "Pembaruan PSJ" },
                                    color = Color(0xFF171317), fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp, modifier = Modifier.weight(1f))
                                if (!item.isRead) {
                                    Surface(color = Color(0xFFE53935),
                                        shape = RoundedCornerShape(20.dp)) {
                                        Text("BARU", color = Color.White, fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(item.message, color = Color(0xFF665D64), fontSize = 13.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (item.createdAt > 0) SimpleDateFormat(
                                    "dd MMM yyyy • HH:mm", Locale("id", "ID")
                                ).format(Date(item.createdAt)) else "",
                                color = Color(0xFF8C8188), fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
