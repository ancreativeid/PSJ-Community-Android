```kotlin
package com.psj.community.data.model

import com.google.firebase.database.IgnoreExtraProperties

@IgnoreExtraProperties
data class PSJDocumentation(

    val id: String = "",
    val title: String = "",
    val eventName: String = "",

    val date: String = "",
    val location: String = "",

    val photo1Url: String = "",
    val photo2Url: String = "",
    val photo3Url: String = "",

    val description: String = "",

    val createdBy: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)
```
