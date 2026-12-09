package com.psj.community

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
    onBack: () -> Unit
) {
    var notifications by remember { mutableStateOf<List<PSJNotification>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    suspend fun refresh() {
        loading = true
        repository.getNotifications(uid).fold(
            onSuccess = {
                notifications = it
                onUnreadCountChanged(it.count { item -> !item.isRead })
                error = ""
            },
            onFailure = { error = it.localizedMessage ?: "Gagal memuat notifikasi." }
        )
        loading = false
    }

    LaunchedEffect(uid) { refresh() }

    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xFFFFF4F7))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().background(Color(0xFFE6005C))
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
                        refresh()
                    }
                })
        }

        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color(0xFFE6005C))
            }
            error.isNotBlank() -> Text(error, color = Color(0xFFC62828),
                modifier = Modifier.padding(18.dp))
            notifications.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Belum ada notifikasi.\nPembaruan PSJ akan muncul di sini.",
                    color = Color(0xFF625B65), fontSize = 14.sp)
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(notifications, key = { it.id }) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            if (!item.isRead) {
                                scope.launch {
                                    repository.markAsRead(uid, item.id)
                                    refresh()
                                }
                            }
                        },
                        colors = CardDefaults.cardColors(
                            containerColor = if (item.isRead) Color.White else Color(0xFFE2F0FF)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(15.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(item.title.ifBlank { "Pembaruan PSJ" },
                                    color = Color(0xFF262129), fontWeight = FontWeight.Bold,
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
                            Text(item.message, color = Color(0xFF625B65), fontSize = 13.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (item.createdAt > 0) SimpleDateFormat(
                                    "dd MMM yyyy • HH:mm", Locale("id", "ID")
                                ).format(Date(item.createdAt)) else "",
                                color = Color(0xFF8291A5), fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
