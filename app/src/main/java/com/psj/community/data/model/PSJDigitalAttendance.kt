package com.psj.community.data.model

import com.google.firebase.database.IgnoreExtraProperties

@IgnoreExtraProperties
data class PSJDigitalAttendanceSession(
    val id: String = "",
    val title: String = "",
    val date: String = "",
    val location: String = "",
    val bannerUrl: String = "",
    val status: String = "DIBUKA",
    val createdBy: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@IgnoreExtraProperties
data class PSJDigitalAttendanceRecord(
    val sessionId: String = "",
    val memberId: String = "",
    val memberName: String = "",
    val status: String = "HADIR",
    val submittedAt: Long = 0L
)
