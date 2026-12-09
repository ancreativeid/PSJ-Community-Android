@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.psj.community

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import com.google.firebase.database.DataSnapshot
import com.google.firebase.auth.FirebaseAuth
import com.psj.community.data.repository.PSJResignationRepository
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.tasks.await
import com.psj.community.data.model.UserAccount
import com.psj.community.data.model.PSJMemberProfile
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL

private const val PSJ_DATABASE_URL =
    "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"

private data class PSJMemberItem(
    val id: String,
    val name: String,
    val profile: PSJMemberProfile
)

private data class PSJInactiveMemberItem(
    val id: String,
    val name: String,
    val position: String,
    val region: String,
    val email: String,
    val whatsapp: String,
    val address: String,
    val note: String,
    val deactivatedAt: Long,
    val deactivatedBy: String
)

// =====================================================
// PEMBACA FIELD FIREBASE
// =====================================================

private fun readMemberString(
    snapshot: DataSnapshot,
    vararg keys: String
): String {
    for (key in keys) {
        val value = snapshot.child(key)
            .getValue(String::class.java)
            ?.trim()

        if (!value.isNullOrBlank()) {
            return value
        }
    }

    return ""
}

@Composable
fun MemberListScreen(
    account: UserAccount,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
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

    val currentUid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    val isSuperAdmin = currentUid == "3PAhthNZ12V4c3kIIh2fN4DacYF3"
    val resignationRepository = remember { PSJResignationRepository() }
    var deactivateTarget by remember { mutableStateOf<PSJMemberItem?>(null) }
    var deactivateNote by remember { mutableStateOf("") }
    var deactivating by remember { mutableStateOf(false) }
    var deactivateMessage by remember { mutableStateOf("") }
    var showInactiveArchive by remember { mutableStateOf(false) }
    var inactiveMembers by remember { mutableStateOf<List<PSJInactiveMemberItem>>(emptyList()) }
    var inactiveLoading by remember { mutableStateOf(false) }
    var inactiveError by remember { mutableStateOf("") }
    var inactiveReloadKey by remember { mutableIntStateOf(0) }
    var selectedInactiveMember by remember { mutableStateOf<PSJInactiveMemberItem?>(null) }

    LaunchedEffect(showInactiveArchive, inactiveReloadKey) {
        if (showInactiveArchive) {
            inactiveLoading = true
            inactiveError = ""
            try {
                val snapshot = FirebaseDatabase.getInstance(PSJ_DATABASE_URL)
                    .reference.child("members").child("inactive").get().await()
                inactiveMembers = snapshot.children.mapNotNull { item ->
                    val id = item.key ?: return@mapNotNull null
                    if (!id.matches(Regex("PSJ-\\d{3}"))) return@mapNotNull null
                    val timestamp = item.child("nonaktifAt").getValue(Long::class.java) ?: 0L
                    PSJInactiveMemberItem(
                        id = id,
                        name = readMemberString(item, "nama", "namaLengkap", "name").ifBlank { "Nama belum tersedia" },
                        position = readMemberString(item, "jabatan", "position"),
                        region = readMemberString(item, "wilayah", "region"),
                        email = readMemberString(item, "email"),
                        whatsapp = readMemberString(item, "whatsapp", "noHp", "nomorHp", "phone"),
                        address = readMemberString(item, "alamat", "alamatDomisili", "address"),
                        note = readMemberString(item, "nonaktifNote"),
                        deactivatedAt = timestamp,
                        deactivatedBy = readMemberString(item, "nonaktifBy", "nonaktifSource")
                    )
                }.sortedByDescending { it.deactivatedAt }
            } catch (e: Exception) {
                inactiveError = e.localizedMessage ?: "Gagal memuat arsip anggota."
            }
            inactiveLoading = false
        }
    }

    // =================================================
    // MEMUAT DATA ANGGOTA
    // HANYA MEMBACA members/active
    // =================================================

    LaunchedEffect(reloadKey) {
        isLoading = true
        errorMessage = ""

        try {
            val activeSnapshot = FirebaseDatabase
                .getInstance(PSJ_DATABASE_URL)
                .reference
                .child("members")
                .child("active")
                .get()
                .await()

            val result = activeSnapshot.children.mapNotNull { memberSnapshot ->

                val memberId = memberSnapshot.key
                    ?: return@mapNotNull null

                if (!memberId.matches(Regex("PSJ-\\d{3}"))) {
                    return@mapNotNull null
                }

                // Membaca model profil dari data anggota aktif.
                val activeProfile = memberSnapshot.getValue(
                    PSJMemberProfile::class.java
                ) ?: PSJMemberProfile()

                // NAMA LENGKAP
                val name = readMemberString(
                    memberSnapshot,
                    "nama",
                    "namaLengkap",
                    "name"
                ).ifBlank {
                    activeProfile.name
                }.ifBlank {
                    "Nama belum tersedia"
                }

                // NAMA PANGGILAN
                val nickname = readMemberString(
                    memberSnapshot,
                    "namaPanggilan",
                    "panggilan",
                    "nickname"
                ).ifBlank {
                    activeProfile.nickname
                }

                // ALAMAT
                val address = readMemberString(
                    memberSnapshot,
                    "alamat",
                    "alamatDomisili",
                    "address"
                ).ifBlank {
                    activeProfile.address
                }

                // TANGGAL LAHIR
                val birthDate = readMemberString(
                    memberSnapshot,
                    "tanggalLahir",
                    "birthDate"
                ).ifBlank {
                    activeProfile.birthDate
                }

                // WILAYAH
                val region = readMemberString(
                    memberSnapshot,
                    "wilayah",
                    "region"
                ).ifBlank {
                    activeProfile.region
                }

                // JABATAN
                val position = readMemberString(
                    memberSnapshot,
                    "jabatan",
                    "position"
                ).ifBlank {
                    activeProfile.position
                }

                // JENIS KELAMIN
                val gender = readMemberString(
                    memberSnapshot,
                    "gender",
                    "jenisKelamin"
                ).ifBlank {
                    activeProfile.gender
                }

                // EMAIL
                val email = readMemberString(
                    memberSnapshot,
                    "email"
                ).ifBlank {
                    activeProfile.email
                }

                // WHATSAPP
                val whatsapp = readMemberString(
                    memberSnapshot,
                    "whatsapp",
                    "noHp",
                    "nomorHp",
                    "phone"
                ).ifBlank {
                    activeProfile.whatsapp
                }

                // TEMPAT LAHIR
                val birthPlace = readMemberString(
                    memberSnapshot,
                    "tempatLahir",
                    "birthPlace"
                ).ifBlank {
                    activeProfile.birthPlace
                }

                // FOTO PROFIL
                val photoUrl = readMemberString(
                    memberSnapshot,
                    "photoUrl",
                    "fotoUrl",
                    "foto"
                ).ifBlank {
                    activeProfile.photoUrl
                }

                // INSTAGRAM
                val instagram = readMemberString(
                    memberSnapshot,
                    "instagram"
                ).ifBlank {
                    activeProfile.instagram
                }

                // TIKTOK
                val tiktok = readMemberString(
                    memberSnapshot,
                    "tiktok"
                ).ifBlank {
                    activeProfile.tiktok
                }

                // DIVISI
                val division = readMemberString(
                    memberSnapshot,
                    "divisi",
                    "division"
                ).ifBlank {
                    activeProfile.division
                }

                // TANGGAL BERGABUNG
                val joinDate = readMemberString(
                    memberSnapshot,
                    "tanggalBergabung",
                    "joinDate"
                ).ifBlank {
                    activeProfile.joinDate
                }

                // STATUS
                val statusValue = readMemberString(
                    memberSnapshot,
                    "status"
                )

                val isActive = memberSnapshot
                    .child("aktif")
                    .getValue(Boolean::class.java)

                val finalStatus = when {
                    isActive == true -> "active"
                    isActive == false -> "nonactive"

                    statusValue.equals("aktif", true) -> "active"
                    statusValue.equals("active", true) -> "active"

                    statusValue.isNotBlank() -> statusValue

                    else -> activeProfile.status
                }

                // MEMBENTUK PROFIL ANGGOTA
                val profile = activeProfile.copy(
                    id = memberId,
                    name = name,
                    nickname = nickname,
                    address = address,
                    birthDate = birthDate,
                    region = region,
                    position = position,
                    gender = gender,
                    email = email,
                    whatsapp = whatsapp,
                    birthPlace = birthPlace,
                    photoUrl = photoUrl,
                    instagram = instagram,
                    tiktok = tiktok,
                    division = division,
                    joinDate = joinDate,
                    status = finalStatus
                )

                PSJMemberItem(
                    id = memberId,
                    name = name,
                    profile = profile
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

    // =================================================
    // PENCARIAN ANGGOTA
    // =================================================

    val filteredMembers = members.filter {
        it.name.contains(searchQuery, ignoreCase = true) ||
            it.id.contains(searchQuery, ignoreCase = true)
    }

    // =================================================
    // TAMPILAN HALAMAN
    // =================================================

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFFF4F7))
    ) {

        // HEADER HALAMAN
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFE6005C))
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
                            color = Color(0xFF625B65),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(5.dp))

                        Text(
                            if (isLoading) "..." else "${members.size} Anggota",
                            color = Color(0xFFE6005C),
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

            if (isSuperAdmin) {
                OutlinedButton(
                    onClick = { showInactiveArchive = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFB3261E))
                ) {
                    Text("RIWAYAT ANGGOTA TIDAK AKTIF", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
            }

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
                        color = Color(0xFFE6005C)
                    )
                },
                placeholder = {
                    Text(
                        "Contoh: Alpian / PSJ-006",
                        color = Color(0xFF8292A5)
                    )
                },
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = Color(0xFF262129),
                    fontSize = 14.sp
                ),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(Modifier.height(10.dp))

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
                                color = Color(0xFFE6005C)
                            )

                            Spacer(Modifier.height(12.dp))

                            Text(
                                "Memuat data anggota...",
                                color = Color(0xFF625B65),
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
                                    containerColor = Color(0xFFE6005C)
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
                            color = Color(0xFF625B65),
                            fontSize = 13.sp
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        items(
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
                                            color = Color(0xFF262129),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )

                                        Spacer(Modifier.height(3.dp))

                                        Text(
                                            "${member.id} • ${member.profile.position.ifBlank { "Jabatan belum diisi" }}",
                                            color = Color(0xFF625B65),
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
        }

        // =================================================
        // PROFIL ANGGOTA
        // =================================================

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
                                color = Color(0xFFE6005C),
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold
                            )

                            Text(
                                member.id,
                                color = Color(0xFF625B65),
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
                                        color = Color(0xFFE6005C),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            if (isSuperAdmin && member.id != "PSJ-006") {
                                TextButton(
                                    enabled = !deactivating,
                                    onClick = {
                                        deactivateNote = ""
                                        deactivateMessage = ""
                                        deactivateTarget = member
                                    }
                                ) {
                                    Text(
                                        "NONAKTIFKAN",
                                        color = Color(0xFFB3261E),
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
                                    color = Color(0xFFE6005C),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                )
            }

            deactivateTarget?.let { target ->
                AlertDialog(
                    onDismissRequest = { if (!deactivating) deactivateTarget = null },
                    title = { Text("Nonaktifkan anggota?") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "${target.id} • ${target.name} akan dipindahkan ke arsip anggota tidak aktif. " +
                                    "Jika akun login terhubung dengan ID anggota ini, akun tersebut juga dinonaktifkan. " +
                                    "Jika belum memiliki akun login, profil tetap dapat diarsipkan. Data profil dan role tetap tersimpan."
                            )
                            OutlinedTextField(
                                value = deactivateNote,
                                onValueChange = { deactivateNote = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Catatan Super Admin (opsional)") },
                                maxLines = 3
                            )
                            if (deactivateMessage.isNotBlank()) {
                                Text(deactivateMessage, color = Color(0xFFB3261E), fontSize = 12.sp)
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !deactivating,
                            onClick = {
                                scope.launch {
                                    deactivating = true
                                    deactivateMessage = ""
                                    resignationRepository.deactivateMember(
                                        target.id,
                                        deactivateNote
                                    ).fold(
                                        onSuccess = {
                                            selectedMember = null
                                            deactivateTarget = null
                                            reloadKey++
                                        },
                                        onFailure = {
                                            deactivateMessage = it.message ?: "Gagal menonaktifkan anggota."
                                        }
                                    )
                                    deactivating = false
                                }
                            }
                        ) {
                            Text(if (deactivating) "MEMPROSES..." else "YA, NONAKTIFKAN")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            enabled = !deactivating,
                            onClick = { deactivateTarget = null }
                        ) { Text("BATAL") }
                    }
                )
            }
        }

        if (isSuperAdmin && showInactiveArchive) {
            AlertDialog(
                onDismissRequest = { showInactiveArchive = false },
                containerColor = Color.White,
                title = {
                    Column {
                        Text("RIWAYAT ANGGOTA TIDAK AKTIF", color = Color(0xFFE6005C), fontWeight = FontWeight.ExtraBold)
                        Text("${inactiveMembers.size} anggota diarsipkan", color = Color(0xFF625B65), fontSize = 12.sp)
                    }
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when {
                            inactiveLoading -> CircularProgressIndicator(color = Color(0xFFE6005C))
                            inactiveError.isNotBlank() -> Text(inactiveError, color = Color(0xFFB3261E))
                            inactiveMembers.isEmpty() -> Text("Belum ada anggota dalam arsip tidak aktif.", color = Color(0xFF625B65))
                            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(inactiveMembers, key = { it.id }) { archived ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().clickable { selectedInactiveMember = archived },
                                        color = Color(0xFFFFF4F7),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(archived.name, color = Color(0xFF262129), fontWeight = FontWeight.Bold)
                                                Text("${archived.id} • ${archived.position.ifBlank { "Jabatan belum diisi" }}", color = Color(0xFF625B65), fontSize = 11.sp)
                                                if (archived.note.isNotBlank()) {
                                                    Text("Catatan: ${archived.note}", color = Color(0xFFB3261E), fontSize = 11.sp)
                                                }
                                            }
                                            Text("DETAIL", color = Color(0xFFE6005C), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Row {
                        TextButton(onClick = { inactiveReloadKey++ }) { Text("MUAT ULANG") }
                        TextButton(onClick = { showInactiveArchive = false }) { Text("TUTUP") }
                    }
                }
            )
        }

        selectedInactiveMember?.let { archived ->
            AlertDialog(
                onDismissRequest = { selectedInactiveMember = null },
                containerColor = Color.White,
                title = {
                    Column {
                        Text("DETAIL ANGGOTA NONAKTIF", color = Color(0xFFE6005C), fontWeight = FontWeight.ExtraBold)
                        Text(archived.id, color = Color(0xFF625B65), fontSize = 12.sp)
                    }
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 430.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProfileSectionTitle("DATA ANGGOTA")
                        ProfileInfoRow("Nama lengkap", archived.name)
                        ProfileInfoRow("Jabatan", archived.position)
                        ProfileInfoRow("Wilayah", archived.region)
                        ProfileDivider()
                        ProfileSectionTitle("KONTAK")
                        ProfileInfoRow("Email", archived.email)
                        ProfileInfoRow("WhatsApp", archived.whatsapp)
                        ProfileInfoRow("Alamat", archived.address)
                        ProfileDivider()
                        ProfileSectionTitle("RIWAYAT PENONAKTIFAN")
                        ProfileInfoRow(
                            "Tanggal dinonaktifkan",
                            if (archived.deactivatedAt > 0L) java.text.SimpleDateFormat("dd MMMM yyyy, HH:mm", java.util.Locale("id", "ID")).format(java.util.Date(archived.deactivatedAt)) else "Tidak tersedia"
                        )
                        ProfileInfoRow("Catatan Super Admin", archived.note)
                        ProfileInfoRow("UID Super Admin", archived.deactivatedBy)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { selectedInactiveMember = null }) { Text("TUTUP") }
                }
            )
        }
    }
}

// =====================================================
// JUDUL BAGIAN PROFIL
// =====================================================

@Composable
private fun ProfileSectionTitle(title: String) {
    Text(
        text = title,
        color = Color(0xFFE6005C),
        fontSize = 14.sp,
        fontWeight = FontWeight.ExtraBold
    )
}

// =====================================================
// BARIS INFORMASI PROFIL
// =====================================================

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
            color = Color(0xFF625B65),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )

        Spacer(Modifier.height(3.dp))

        Text(
            text = value.ifBlank { "Belum diisi" },
            color = Color(0xFF262129),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

// =====================================================
// PEMBATAS PROFIL
// =====================================================

@Composable
private fun ProfileDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color(0xFFE0E8F0))
    )
}

// =====================================================
// FOTO PROFIL ANGGOTA
// =====================================================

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
            color = Color(0xFFFFF4F7)
        ) {
            Box(
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "👤",
                    fontSize = 22.sp
                )
            }
        }
    }
}
