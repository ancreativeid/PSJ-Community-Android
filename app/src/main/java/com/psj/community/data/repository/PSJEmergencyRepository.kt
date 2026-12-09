package com.psj.community.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.database.Query
import com.psj.community.data.model.PSJEmergencyReport
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UrcOfficer(
    val uid: String = "",
    val memberId: String = "",
    val name: String = "",
    val position: String = "",
    val region: String = "",
    val whatsapp: String = "",
    val phone: String = "",
    val photoUrl: String = "",
    val onDuty: Boolean = false,
    val active: Boolean = true
)

data class UrcChatMessage(
    val id: String = "",
    val ticketId: String = "",
    val senderUid: String = "",
    val senderMemberId: String = "",
    val senderName: String = "",
    val senderRole: String = "",
    val message: String = "",
    val createdAt: Long = 0L
)

class PSJEmergencyRepository {
    private val root = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference.child("urc")

    fun observeReports(memberId: String, canManage: Boolean, onChange: (List<PSJEmergencyReport>) -> Unit, onError: (String) -> Unit): ValueEventListener {
        val ref: Query = if (canManage) root.child("permintaan")
            else root.child("permintaan").orderByChild("memberId").equalTo(memberId)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val rows = snapshot.children.mapNotNull { child ->
                    val row = child.getValue(PSJEmergencyReport::class.java) ?: return@mapNotNull null
                    row.copy(id = child.key.orEmpty())
                }.filter { canManage || it.memberId == memberId }
                    .sortedByDescending { it.createdAt }
                onChange(rows)
            }
            override fun onCancelled(error: DatabaseError) { onError(error.message) }
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeReportsListener(memberId: String, canManage: Boolean, listener: ValueEventListener) {
        val ref: Query = if (canManage) root.child("permintaan")
            else root.child("permintaan").orderByChild("memberId").equalTo(memberId)
        ref.removeEventListener(listener)
    }

    suspend fun submitReport(report: PSJEmergencyReport): Result<String> = runCatching {
        require(report.memberId.isNotBlank()) { "ID anggota tidak ditemukan." }
        require(report.memberName.isNotBlank()) { "Nama anggota tidak ditemukan." }
        require(report.emergencyType in listOf("DARURAT", "PRIORITAS", "BIASA")) { "Kategori bantuan tidak valid." }
        require(report.location.isNotBlank()) { "Lokasi kejadian wajib diisi." }
        val key = root.child("permintaan").push().key ?: error("Gagal membuat ID laporan.")
        val year = SimpleDateFormat("yyyy", Locale.US).format(Date())
        val ticket = "URC-$year-${key.filter { it.isLetterOrDigit() }.takeLast(6).uppercase(Locale.US)}"
        val now = System.currentTimeMillis()
        val saved = report.copy(id = key, ticketNumber = ticket, status = "Menunggu Petugas", createdAt = now, updatedAt = now)
        val updates = mapOf<String, Any>(
            "permintaan/$key" to saved,
            "riwayat/$key" to saved,
            "notifikasi/petugas/$key" to mapOf(
                "ticketNumber" to ticket,
                "memberId" to report.memberId,
                "category" to report.emergencyType,
                "createdAt" to now,
                "read" to false
            )
        )
        root.updateChildren(updates).await()
        ticket
    }

    suspend fun updateStatus(report: PSJEmergencyReport, status: String, handlerUid: String, handlerName: String): Result<Unit> = runCatching {
        val allowed = listOf("Menunggu Petugas", "Petugas Ditemukan", "Dalam Perjalanan", "Sedang Ditangani", "Selesai")
        require(report.id.isNotBlank()) { "ID laporan tidak valid." }
        require(status in allowed) { "Status tidak valid." }
        require(handlerUid.isNotBlank()) { "Identitas petugas tidak valid." }
        require(handlerName.isNotBlank()) { "Nama petugas tidak boleh kosong." }
        val now = System.currentTimeMillis()
        val updates = mapOf<String, Any>(
            "permintaan/" + report.id + "/status" to status,
            "permintaan/" + report.id + "/handlerUid" to handlerUid,
            "permintaan/" + report.id + "/handlerName" to handlerName,
            "permintaan/" + report.id + "/updatedAt" to now,
            "riwayat/" + report.id + "/status" to status,
            "riwayat/" + report.id + "/handlerUid" to handlerUid,
            "riwayat/" + report.id + "/handlerName" to handlerName,
            "riwayat/" + report.id + "/updatedAt" to now
        )
        // Satu multi-location update menjaga data monitoring dan riwayat tetap sinkron.
        root.updateChildren(updates).await()
    }

    suspend fun getOfficers(): Result<List<UrcOfficer>> = runCatching {
        // Kontak URC bersumber langsung dari anggota aktif PSJ.
        // Anggota harus sudah terdaftar dan mengisi WhatsApp pada profil.
        val members = FirebaseDatabase.getInstance(
            "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
        ).reference.child("members").child("active").get().await()

        val allowedPositions = listOf(
            "PEMBINA", "KETUA", "WAKIL KETUA",
            "KETUA URC", "WAKIL URC", "TEAM URC"
        )
        fun value(snapshot: DataSnapshot, vararg keys: String): String =
            keys.firstNotNullOfOrNull { key ->
                snapshot.child(key).getValue(String::class.java)?.trim()?.takeIf { it.isNotBlank() }
            }.orEmpty()
        fun normalizePosition(raw: String): String {
            val normalized = raw.trim().uppercase(Locale.ROOT)
                .replace(Regex("\\s+"), " ")
            return when (normalized) {
                "TIM URC", "TEAM UNIT REAKSI CEPAT", "TIM UNIT REAKSI CEPAT" -> "TEAM URC"
                "WAKIL KETUA URC" -> "WAKIL KETUA"
                else -> normalized
            }
        }
        fun normalizeRegion(raw: String): String {
            val normalized = raw.trim().uppercase(Locale.ROOT)
            return when {
                normalized.contains("JAKARTA") -> "All Jakarta"
                normalized.contains("TANGERANG") -> "All Tangerang"
                normalized.contains("BEKASI") -> "Bekasi"
                normalized.contains("DEPOK") -> "Depok"
                normalized.contains("BOGOR") -> "Bogor"
                else -> raw.trim()
            }
        }

        members.children.mapNotNull { child ->
            val memberId = child.key.orEmpty()
            if (!memberId.matches(Regex("PSJ-\\d{3}"))) return@mapNotNull null

            val name = value(child, "nama", "namaLengkap", "name")
            val whatsapp = value(child, "whatsapp", "noHp", "nomorHp", "phone")
            val position = normalizePosition(value(child, "jabatan", "position"))
            val region = normalizeRegion(value(child, "wilayah", "region"))

            if (name.isBlank() || whatsapp.isBlank() || position !in allowedPositions) {
                return@mapNotNull null
            }
            if (position == "TEAM URC" && region !in listOf("All Jakarta", "All Tangerang", "Bekasi", "Depok", "Bogor")) {
                return@mapNotNull null
            }

            UrcOfficer(
                uid = memberId,
                memberId = memberId,
                name = name,
                position = position,
                region = if (position == "TEAM URC") region else "",
                whatsapp = whatsapp,
                phone = whatsapp,
                active = true
            )
        }.sortedWith(
            compareBy<UrcOfficer> {
                allowedPositions.indexOf(it.position)
            }.thenBy { listOf("All Jakarta", "All Tangerang", "Bekasi", "Depok", "Bogor").indexOf(it.region).let { n -> if (n < 0) 99 else n } }
                .thenBy { it.name }
        )
    }

    fun observeChat(ticketKey: String, onChange: (List<UrcChatMessage>) -> Unit, onError: (String) -> Unit): ValueEventListener {
        val ref = root.child("chat").child(ticketKey)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                onChange(snapshot.children.mapNotNull { child -> child.getValue(UrcChatMessage::class.java)?.copy(id = child.key.orEmpty()) }.sortedBy { it.createdAt })
            }
            override fun onCancelled(error: DatabaseError) { onError(error.message) }
        }
        ref.addValueEventListener(listener)
        return listener
    }

    fun removeChatListener(ticketKey: String, listener: ValueEventListener) {
        root.child("chat").child(ticketKey).removeEventListener(listener)
    }

    suspend fun sendChat(ticketKey: String, memberId: String, name: String, role: String, message: String): Result<Unit> = runCatching {
        require(ticketKey.isNotBlank() && message.isNotBlank()) { "Pesan tidak boleh kosong." }
        val user = FirebaseAuth.getInstance().currentUser ?: error("Sesi login tidak ditemukan.")
        val ref = root.child("chat").child(ticketKey).push()
        ref.setValue(UrcChatMessage(id = ref.key.orEmpty(), ticketId = ticketKey, senderUid = user.uid, senderMemberId = memberId, senderName = name, senderRole = role, message = message.trim(), createdAt = System.currentTimeMillis())).await()
    }

    suspend fun getSettings(): Map<String, String> = runCatching {
        val snap = root.child("pengaturan").get().await()
        snap.children.associate { it.key.orEmpty() to (it.getValue(String::class.java).orEmpty()) }
    }.getOrDefault(emptyMap())
}
