package com.psj.community.data.model

data class AdminManagedMember(
    val memberId: String = "",
    val name: String = "",
    val role: String = "member",
    val active: Boolean = false
)
