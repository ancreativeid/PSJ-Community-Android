
package com.psj.community.data.model

import com.google.firebase.database.IgnoreExtraProperties

@IgnoreExtraProperties
data class PSJEmergencyReport(

    val id: String = "",

    val memberId: String = "",
    val memberName: String = "",
    val whatsapp: String = "",

    val emergencyType: String = "",
    val location: String = "",
    val locationNote: String = "",
    val urgency: String = "Mendesak — perlu bantuan secepatnya",
    val peopleCount: Int = 1,
    val description: String = "",
    val emergencyContact: String = "",

    val status: String = "Menunggu Respons",

    val handlerId: String = "",
    val handlerName: String = "",
    val responseNote: String = "",

    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)
