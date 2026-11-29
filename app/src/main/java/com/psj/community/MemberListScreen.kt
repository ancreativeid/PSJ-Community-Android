@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community

import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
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
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.tasks.await
import com.psj.community.data.model.UserAccount
import com.psj.community.data.model.PSJMemberProfile
import androidx.compose.foundation.verticalScroll
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

private const val PSJ_DATABASE_URL =
    "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"

private data class PSJMemberItem(
    val id: String,
    val name: String,
    val profile: PSJMemberProfile
)

@Composable
fun MemberListScreen(
    account: UserAccount,
    onBack: () -> Unit
) {
    var members by remember {
        mutableStateOf<List<PSJMemberItem>>(emptyList())
    }
    
    var selectedMember by remember {
    mutableStateOf<PSJMemberItem?>(null)
}
    var showEditProfile by remember {
    mutableStateOf(false)
}

    var searchQuery by remember {
        mutableStateOf("")
    }

    var isLoading by remember {
        mutableStateOf(true)
    }

    var errorMessage by remember {
        mutableStateOf("")
    }

   var reloadKey by remember {
    mutableStateOf(0)
}

   LaunchedEffect(reloadKey) {
        isLoading = true
        errorMessage = ""

        try {
            val snapshot = FirebaseDatabase
                .getInstance(PSJ_DATABASE_URL)
                .reference
                .child("members")
                .child("active")
                .get()
                .await()

            val result = snapshot.children.mapNotNull { child ->

                val memberId = child.key ?: return@mapNotNull null

                // Hanya mengambil ID anggota PSJ.
                if (!memberId.matches(Regex("PSJ-\\d{3}"))) {
                    return@mapNotNull null
                }

              val profile = child.getValue(
    PSJMemberProfile::class.java
) ?: PSJMemberProfile()

val name = profile.name
    .takeIf { it.isNotBlank() }
    ?: child.child("name")
        .getValue(String::class.java)
        ?.takeIf { it.isNotBlank() }
    ?: "Nama belum tersedia"

PSJMemberItem(
    id = memberId,
    name = name,
    profile = profile.copy(
        id = memberId,
        name = name
    )
)
            }.sortedBy {
                it.id.substringAfter("-").toIntOrNull() ?: 0
            }

            members = result

            if (result.isEmpty()) {
                errorMessage = "Belum ada data anggota aktif."
            }

        } catch (e: Exception) {
            errorMessage = e.localizedMessage
                ?: "Gagal mengambil data anggota dari Firebase."
        }

        isLoading = false
    }

    val filteredMembers = members.filter {
        it.name.contains(searchQuery, ignoreCase = true) ||
                it.id.contains(searchQuery, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFEAF3FC))
    ) {

        // HEADER HALAMAN

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0756A5))
                .padding(
                    horizontal = 16.dp,
                    vertical = 16.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {

            TextButton(
                onClick = onBack,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = Color.White
                )
            ) {
                Text(
                    "‹",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.width(8.dp))

            Column {
                Text(
                    "DATA ANGGOTA",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Text(
                    "Keluarga Besar PSJ",
                    color = Color.White,
                    fontSize = 12.sp
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {

            // TOTAL ANGGOTA

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                shadowElevation = 3.dp
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            "TOTAL ANGGOTA AKTIF",
                            color = Color(0xFF52657D),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(5.dp))

                        Text(
                            if (isLoading) "..." else "${members.size} Anggota",
                            color = Color(0xFF0756A5),
                            fontSize = 25.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Text(
                        "👥",
                        fontSize = 35.sp
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // PENCARIAN

            OutlinedTextField(
    value = searchQuery,
    onValueChange = {
        searchQuery = it
    },
    modifier = Modifier.fillMaxWidth(),
    singleLine = true,
    label = {
        Text(
            "Cari nama atau ID anggota",
            color = Color(0xFF0756A5)
        )
    },
    placeholder = {
        Text(
            "Contoh: Alpian / PSJ-006",
            color = Color(0xFF8292A5)
        )
    },
    textStyle = androidx.compose.ui.text.TextStyle(
        color = Color(0xFF172B4D),
        fontSize = 14.sp
    ),
    shape = RoundedCornerShape(12.dp)
)
            // DAFTAR ANGGOTA
 
            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(
                                color = Color(0xFF0756A5)
                            )

                            Spacer(Modifier.height(12.dp))

                            Text(
                                "Memuat data anggota...",
                                color = Color(0xFF52657D),
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                errorMessage.isNotBlank() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                errorMessage,
                                color = Color(0xFFB3261E),
                                fontSize = 13.sp
                            )

                            Spacer(Modifier.height(12.dp))

                            Button(
                                onClick = {
                                    reloadKey++
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF0756A5)
                                )
                            ) {
                                Text("Coba Lagi")
                            }
                        }
                    }
                }

                filteredMembers.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Anggota tidak ditemukan.",
                            color = Color(0xFF52657D),
                            fontSize = 13.sp
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        items<PSJMemberItem>(
                            items = filteredMembers,
                            key = { member -> member.id }
                        ) { member ->

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedMember = member
                                    },
                                shape = RoundedCornerShape(13.dp),
                                color = Color.White,
                                shadowElevation = 2.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    MemberRemotePhoto(
    url = member.profile.photoUrl,
    modifier = Modifier.size(43.dp)
)

                                    Spacer(Modifier.width(12.dp))

                                    Column(
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            member.name,
                                            color = Color(0xFF172B4D),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )

                                        Spacer(Modifier.height(3.dp))

                                        Text(
                                            member.id,
                                            color = Color(0xFF52657D),
                                            fontSize = 11.sp
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = Color(0xFFE5F5EC)
                                    ) {
                                        Text(
                                            "AKTIF",
                                            modifier = Modifier.padding(
                                                horizontal = 10.dp,
                                                vertical = 5.dp
                                            ),
                                            color = Color(0xFF167044),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } // Penutup Column bagian dalam

       // PROFIL ANGGOTA
selectedMember?.let { member ->

    val profile = member.profile

    if (showEditProfile) {

        MemberProfileRequestForm(
            account = account,
            profile = profile,
            currentPhotoUrl = profile.photoUrl,
            onClose = {
                showEditProfile = false
            },
            onSubmitted = {
                showEditProfile = false
                selectedMember = null
                reloadKey++
            }
        )

    } else {

        AlertDialog(
            onDismissRequest = {
                selectedMember = null
                showEditProfile = false
            },
            containerColor = Color.White,

            title = {
                Column {
                    Text(
                        "PROFIL ANGGOTA PSJ",
                        color = Color(0xFF0756A5),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    Text(
                        member.id,
                        color = Color(0xFF52657D),
                        fontSize = 12.sp
                    )
                }
            },

            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 430.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                    MemberRemotePhoto(
    url = profile.photoUrl,
    modifier = Modifier
        .size(100.dp)
        .align(Alignment.CenterHorizontally)
)

ProfileSectionTitle("IDENTITAS ANGGOTA")

ProfileInfoRow("Nama lengkap", profile.name)
                    ProfileInfoRow("Nama panggilan", profile.nickname)
                    ProfileInfoRow("Jenis kelamin", profile.gender)
                    ProfileInfoRow("Tempat lahir", profile.birthPlace)
                    ProfileInfoRow("Tanggal lahir", profile.birthDate)

                    ProfileDivider()

                    ProfileSectionTitle("DATA KEANGGOTAAN")

                    ProfileInfoRow("ID anggota", member.id)
                    ProfileInfoRow("Jabatan", profile.position)
                    ProfileInfoRow("Divisi", profile.division)
                    ProfileInfoRow("Wilayah / Korwil", profile.region)
                    ProfileInfoRow("Tanggal bergabung", profile.joinDate)

                    ProfileInfoRow(
                        "Status",
                        if (profile.status.equals("active", true)) {
                            "AKTIF"
                        } else {
                            profile.status
                        }
                    )

                    ProfileDivider()

                    ProfileSectionTitle("INFORMASI KONTAK")

                    ProfileInfoRow("Email", profile.email)
                    ProfileInfoRow("WhatsApp", profile.whatsapp)
                    ProfileInfoRow("Alamat", profile.address)

                    ProfileDivider()

                    ProfileSectionTitle("MEDIA SOSIAL")

                    ProfileInfoRow("Instagram", profile.instagram)
                    ProfileInfoRow("TikTok", profile.tiktok)
                }
            },

            confirmButton = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    if (
                        account.role == "admin" ||
                        account.role == "super_admin"
                    ) {
                        TextButton(
                            onClick = {
                                showEditProfile = true
                            }
                        ) {
                            Text(
                                "EDIT PROFIL",
                                color = Color(0xFF0756A5),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    TextButton(
                        onClick = {
                            selectedMember = null
                        }
                    ) {
                        Text(
                            "TUTUP",
                            color = Color(0xFF0756A5),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        )
    }
}

} // Penutup Column bagian luar

} // Penutup MemberListScreen
@Composable
private fun ProfileSectionTitle(title: String) {
    Text(
        text = title,
        color = Color(0xFF0756A5),
        fontSize = 14.sp,
        fontWeight = FontWeight.ExtraBold
    )
}

@Composable
private fun ProfileInfoRow(
    label: String,
    value: String
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            color = Color(0xFF52657D),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )

        Spacer(Modifier.height(3.dp))

        Text(
            text = value.ifBlank { "Belum diisi" },
            color = Color(0xFF172B4D),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun ProfileDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color(0xFFE0E8F0))
    )
}
@Composable
private fun MemberRemotePhoto(
    url: String,
    modifier: Modifier = Modifier
) {
    val bitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = url
    ) {
        value = if (url.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    URL(url).openConnection().apply {
                        connectTimeout = 10000
                        readTimeout = 10000
                    }.getInputStream().use {
                        BitmapFactory.decodeStream(it)
                    }
                }.getOrNull()
            }
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = "Foto profil anggota",
            modifier = modifier.clip(CircleShape),
            contentScale = ContentScale.Crop
        )
    } else {
        Surface(
            modifier = modifier,
            shape = CircleShape,
            color = Color(0xFFEAF3FC)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("👤", fontSize = 22.sp)
            }
        }
    }
}
