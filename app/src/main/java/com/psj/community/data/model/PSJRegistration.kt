package com.psj.community.data.model

import com.google.firebase.database.IgnoreExtraProperties

@IgnoreExtraProperties
data class PSJRegistration(

    val id: String = "",
    val requestType: String = "",
    val memberId: String = "",

    val name: String = "",
    val nickname: String = "",
    val whatsapp: String = "",
    val email: String = "",
    val address: String = "",

    val birthDate: String = "",
    val gender: String = "",
    val region: String = "",

    val emergencyContact: String = "",
    val reason: String = "",

    val status: String = "pending_admin",

    val adminNote: String = "",
    val superAdminNote: String = "",

    val submittedAt: Long = 0L,
    val verifiedAt: Long = 0L,
    val approvedAt: Long = 0L,
    val superAdminDecision: String = "",
    val superAdminApprovedBy: String = "",
    val superAdminDecidedAt: Long = 0L
)
