package com.psj.community.data.model

import com.google.firebase.database.IgnoreExtraProperties

@IgnoreExtraProperties
data class PSJEvent(

    val id: String = "",
    val title: String = "",
    val description: String = "",

    val date: String = "",
    val startTime: String = "",
    val endTime: String = "",

    val location: String = "",
    val flyerUrl: String = "",

    val attendanceEnabled: Boolean = true,

    val createdBy: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)
