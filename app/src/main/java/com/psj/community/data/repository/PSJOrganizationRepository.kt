package com.psj.community.data.repository

import com.google.firebase.database.FirebaseDatabase
import com.psj.community.data.model.PSJOrganization
import kotlinx.coroutines.tasks.await

class PSJOrganizationRepository {

    private val database = FirebaseDatabase.getInstance(
        "https://psj-community-v2-default-rtdb.asia-southeast1.firebasedatabase.app"
    ).reference

    suspend fun getOrganization(): Result<PSJOrganization> {
        return try {
            val snapshot = database
                .child("organization")
                .get()
                .await()

            val organization = snapshot.getValue(PSJOrganization::class.java)
                ?: PSJOrganization()

            Result.success(organization)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
