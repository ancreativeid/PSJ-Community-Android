package com.psj.community.data.model

import com.google.firebase.database.IgnoreExtraProperties

@IgnoreExtraProperties
data class PSJAttendance(

    val eventId: String = "",
    val memberId: String = "",
    val memberName: String = "",

    val status: String = "",
    val reason: String = "",

    val submittedAt: Long = 0L,
    val updatedAt: Long = 0L
)
