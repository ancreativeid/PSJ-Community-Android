package com.psj.community.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.Card
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Divider
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.psj.community.data.model.PSJOrganization
import com.psj.community.data.repository.PSJOrganizationRepository
import kotlinx.coroutines.launch

@Composable
fun OrganizationScreen(
    onBack: () -> Unit = {}
) {
    val repository = remember { PSJOrganizationRepository() }
    val scope = rememberCoroutineScope()

    var organization by remember {
        mutableStateOf<PSJOrganization?>(null)
    }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        scope.launch {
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
            style = MaterialTheme.typography.h5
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
                Text(text = error ?: "")
            }

            organization != null -> {
                val data = organization!!

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = 4.dp
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = data.name,
                            style = MaterialTheme.typography.h6
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Berdiri: ${data.formedDate}")

                        Divider(modifier = Modifier.padding(vertical = 12.dp))

                        Text("TENTANG PSJ")
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(data.description)

                        Divider(modifier = Modifier.padding(vertical = 12.dp))

                        Text("VISI")
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(data.vision)

                        Divider(modifier = Modifier.padding(vertical = 12.dp))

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
