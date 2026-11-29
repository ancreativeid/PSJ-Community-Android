package com.psj.community.data.model

data class PSJMemberProfile(

    // IDENTITAS
    val id: String = "",
    val name: String = "",
    val nickname: String = "",
    val photoBase64: String = "",
    val photoUrl: String = "",
    val gender: String = "",
    val birthPlace: String = "",
    val birthDate: String = "",

    // KEANGGOTAAN
    val position: String = "",
    val division: String = "",
    val region: String = "",
    val joinDate: String = "",
    val status: String = "active",

    // KONTAK
    val email: String = "",
    val whatsapp: String = "",
    val address: String = "",
    val instagram: String = "",
    val tiktok: String = ""
)
