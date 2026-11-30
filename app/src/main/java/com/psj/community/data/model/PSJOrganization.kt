package com.psj.community.data.model

import com.google.firebase.database.IgnoreExtraProperties

@IgnoreExtraProperties
data class PSJOrganization(

    val name: String = "Pencari Spxinstant Jabodetabek (PSJ)",

    val formedDate: String = "Sabtu, 25 Oktober 2025",

    val description: String =
        "Forum persaudaraan, solidaritas, dan koordinasi antar pengemudi di wilayah Jabodetabek.",

    val vision: String =
        "Pencari Spxinstant Jabodetabek (PSJ), komunitas yang solid, profesional, dan saling mendukung.",

    val missions: List<String> = listOf(
        "Solid dan kompak.",
        "Berbagi informasi.",
        "Saling membantu.",
        "Menjaga etika dan nama baik komunitas.",
        "Menjalin silaturahmi antar komunitas."
    )
)
