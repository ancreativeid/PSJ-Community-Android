package com.psj.community.data.model

import com.google.firebase.database.IgnoreExtraProperties

@IgnoreExtraProperties
data class PSJProposal(

    val id: String = "",
    val proposalNumber: String = "",

    val title: String = "",
    val eventName: String = "",
    val theme: String = "",
    val background: String = "",
    val objectives: String = "",

    val date: String = "",
    val startTime: String = "",
    val location: String = "",

    val schedule: String = "",
    val participants: String = "",

    val budgetDetails: String = "",
    val totalBudget: Double = 0.0,
    val fundingSource: String = "",

    val closing: String = "",

    val status: String = "draft",
    val createdBy: String = "",

    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)
