package com.psj.community.data.model

data class PSJNotification(
    var id: String = "",
    var title: String = "",
    var message: String = "",
    var type: String = "general",
    var targetMenu: String = "Beranda",
    var createdAt: Long = 0L,
    var isRead: Boolean = false,
    var createdBy: String = ""
)
