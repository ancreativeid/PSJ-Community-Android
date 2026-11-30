```kotlin
package com.psj.community.data.repository

import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.PSJMemberProfile
import kotlinx.coroutines.tasks.await

class MemberRepository {

    private val database = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference

    /**
     * Mengambil seluruh anggota aktif dari:
     * members/active
     */
    suspend fun getActiveMembers(): Result<List<PSJMemberProfile>> {
        return try {
            val snapshot = database
                .child("members")
                .child("active")
                .get()
                .await()

            val members = snapshot.children.mapNotNull { child ->
                val memberId = child.key ?: return@mapNotNull null

                if (!memberId.matches(Regex("PSJ-\\d{3}"))) {
                    return@mapNotNull null
                }

                val profile = child.getValue(PSJMemberProfile::class.java)
                    ?: return@mapNotNull null

                profile.copy(
                    id = memberId,
                    name = profile.name.ifBlank { memberId }
                )
            }.sortedBy { member ->
                member.id.substringAfter("-").toIntOrNull() ?: Int.MAX_VALUE
            }

            Result.success(members)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Mengambil satu anggota aktif berdasarkan ID.
     */
    suspend fun getActiveMember(memberId: String): Result<PSJMemberProfile?> {
        return try {
            val snapshot = database
                .child("members")
                .child("active")
                .child(memberId)
                .get()
                .await()

            val member = if (snapshot.exists()) {
                snapshot.getValue(PSJMemberProfile::class.java)?.copy(
                    id = memberId,
                    name = snapshot.child("name").getValue(String::class.java)
                        ?: memberId
                )
            } else {
                null
            }

            Result.success(member)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
```
