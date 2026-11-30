package com.psj.community.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.psj.community.data.model.PSJOrganization
import com.psj.community.data.repository.PSJOrganizationRepository

@Composable
fun OrganizationScreen(
    onBack: () -> Unit = {}
) {
    val repository = remember { PSJOrganizationRepository() }

    var organization by remember {
        mutableStateOf<PSJOrganization?>(null)
    }

    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        repository.getOrganization()
            .onSuccess {
                organization = it
                error = null
            }
            .onFailure {
                error = it.message ?: "Gagal memuat profil PSJ."
            }

        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Button(onClick = onBack) {
            Text("KEMBALI")
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "PROFIL ORGANISASI",
            style = MaterialTheme.typography.headlineSmall
        )

        Spacer(modifier = Modifier.height(16.dp))

        when {
            loading -> {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            error != null -> {
                Text(text = error ?: "Terjadi kesalahan.")
            }

            organization != null -> {
                val data = organization!!

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(
                        defaultElevation = 4.dp
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = data.name,
                            style = MaterialTheme.typography.titleLarge
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Berdiri: ${data.formedDate}")

                        Divider(
                            modifier = Modifier.padding(vertical = 12.dp)
                        )

                        Text("TENTANG PSJ")
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(data.description)

                        Divider(
                            modifier = Modifier.padding(vertical = 12.dp)
                        )

                        Text("VISI")
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(data.vision)

                        Divider(
                            modifier = Modifier.padding(vertical = 12.dp)
                        )

                        Text("MISI")
                        Spacer(modifier = Modifier.height(6.dp))

                        data.missions.forEachIndexed { index, mission ->
                            Text("${index + 1}. $mission")
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }
            }
        }
    }
}
