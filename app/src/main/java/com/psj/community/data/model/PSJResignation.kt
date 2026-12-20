package com.psj.community.data.model

import com.google.firebase.database.IgnoreExtraProperties

@IgnoreExtraProperties
data class PSJResignation(

    val id: String = "",

    val memberId: String = "",
    val memberName: String = "",
    val email: String = "",

    val resignationDate: String = "",
    val reason: String = "",
    val description: String = "",

    val status: String = "pending_admin",\n    val requestType: String = "member_resignation",

    val adminNote: String = "",
    val superAdminNote: String = "",

    val submittedAt: Long = 0L,
    val verifiedAt: Long = 0L,
    val decidedAt: Long = 0L
)
