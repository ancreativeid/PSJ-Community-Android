package com.psj.community.data.remote

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

object CloudinaryUploader {

    private const val CLOUD_NAME = "c87qsnqe"
    private const val UPLOAD_PRESET = "psj_member_photo"

    suspend fun uploadImage(
        contentResolver: ContentResolver,
        imageUri: Uri
    ): String = withContext(Dispatchers.IO) {

        val boundary = "PSJ-${UUID.randomUUID()}"
        val connection = URL(
            "https://api.cloudinary.com/v1_1/$CLOUD_NAME/image/upload"
        ).openConnection() as HttpURLConnection

        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 30000
            connection.readTimeout = 60000
            connection.setRequestProperty(
                "Content-Type",
                "multipart/form-data; boundary=$boundary"
            )

            connection.outputStream.use { output ->

                fun writeField(name: String, value: String) {
                    output.write(
                        "--$boundary\r\n".toByteArray()
                    )
                    output.write(
                        "Content-Disposition: form-data; name=\"$name\"\r\n\r\n"
                            .toByteArray()
                    )
                    output.write(value.toByteArray())
                    output.write("\r\n".toByteArray())
                }

                writeField("upload_preset", UPLOAD_PRESET)

                val mimeType =
                    contentResolver.getType(imageUri) ?: "image/jpeg"

                val fileName = contentResolver.query(
                    imageUri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0)
                    } else {
                        "psj_member_photo.jpg"
                    }
                } ?: "psj_member_photo.jpg"

                output.write("--$boundary\r\n".toByteArray())
                output.write(
                    "Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\n"
                        .toByteArray()
                )
                output.write(
                    "Content-Type: $mimeType\r\n\r\n".toByteArray()
                )

                contentResolver.openInputStream(imageUri)?.use { input ->
                    input.copyTo(output)
                } ?: throw Exception("Foto tidak dapat dibaca.")

                output.write("\r\n".toByteArray())
                output.write("--$boundary--\r\n".toByteArray())
                output.flush()
            }

            val responseCode = connection.responseCode

            val responseText = (
                if (responseCode in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }
            )?.bufferedReader()?.use { it.readText() }.orEmpty()

            val json = JSONObject(responseText)

            if (responseCode !in 200..299) {
                throw Exception(
                    json.optJSONObject("error")
                        ?.optString("message")
                        ?: "Upload foto gagal."
                )
            }

            json.getString("secure_url")

        } finally {
            connection.disconnect()
        }
    }
}
