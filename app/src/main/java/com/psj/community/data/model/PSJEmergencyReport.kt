package com.psj.community.data.model

import com.google.firebase.database.IgnoreExtraProperties

@IgnoreExtraProperties
data class PSJEmergencyReport(
    val id: String = "",
    val ticketNumber: String = "",
    val memberUid: String = "",
    val memberId: String = "",
    val memberName: String = "",
    val whatsapp: String = "",
    val emergencyType: String = "BIASA",
    val incidentType: String = "",
    val location: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val description: String = "",
    val photoUrl: String = "",
    val emergencyContact: String = "",
    val status: String = "Menunggu Petugas",
    val handlerUid: String = "",
    val handlerId: String = "",
    val handlerName: String = "",
    val responseNote: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)
