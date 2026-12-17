package com.psj.community.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.psj.community.R

private val PsjNavy = Color(0xFFF01868)
private val PsjBlue = Color(0xFFB80D50)
private val PsjGreen = Color(0xFFF5A12A)
private val PsjPale = Color(0xFFFFF5F8)
private val PsjText = Color(0xFF171317)

@Composable
fun OrganizationScreen(onBack: () -> Unit) {

    val missions = listOf(
        "Membangun persaudaraan yang solid, kompak, dan saling menghargai.",
        "Berbagi informasi yang bermanfaat seputar pekerjaan dan perkopian.",
        "Saling membantu dan hadir ketika sesama anggota membutuhkan dukungan.",
        "Menjaga etika, sikap, serta nama baik komunitas di mana pun berada.",
        "Menjalin silaturahmi dan hubungan baik antaranggota maupun antarkomunitas."
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PsjPale)
    ) {

        // HEADER PROFIL PSJ
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(PsjNavy, PsjBlue)
                    )
                )
                .padding(18.dp)
        ) {
            Column {

                Text(
                    text = "‹   KEMBALI",
                    modifier = Modifier
                        .clickable { onBack() }
                        .padding(vertical = 8.dp),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(18.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(88.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White
                    ) {
                        Image(
                            painter = painterResource(
                                id = R.drawable.psj_logo
                            ),
                            contentDescription = "Logo Resmi PSJ",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp),
                            contentScale = ContentScale.Fit
                        )
                    }

                    Spacer(Modifier.width(16.dp))

                    Column {
                        Text(
                            text = "PENCARI SPXINSTANT",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold
                        )

                        Text(
                            text = "JABODETABEK",
                            color = Color(0xFFBDE7CE),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(6.dp))

                        Text(
                            text = "SOLID • PROFESIONAL • MAJU",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {

            // TANGGAL BERDIRI
            ProfileCard("TANGGAL BERDIRI", "▦") {
                Text(
                    text = "Sabtu, 25 Oktober 2025",
                    color = PsjNavy,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // SEJARAH
            ProfileCard("SEJARAH SINGKAT", "◷") {
                Text(
                    text = "Pencari Spxinstant Jabodetabek (PSJ) berawal dari semangat untuk membangun ruang persaudaraan bagi para driver di wilayah Jabodetabek. PSJ menjadi wadah untuk saling mengenal, berbagi informasi, berkoordinasi, dan memberikan dukungan dalam suasana kekeluargaan.",
                    color = PsjText,
                    fontSize = 13.sp,
                    lineHeight = 21.sp
                )
            }

            // IDENTITAS
            ProfileCard("IDENTITAS PSJ", "●") {
                InfoLine("Nama Komunitas", "Pencari Spxinstant Jabodetabek")
                InfoLine("Singkatan", "PSJ")
                InfoLine("Wilayah", "Jakarta, Bogor, Depok, Tangerang, Bekasi")
                InfoLine("Slogan", "Solid • Profesional • Maju")
            }

            // VISI
            ProfileCard("VISI", "✦") {
                Text(
                    text = "“Pencari Spxinstant Jabodetabek (PSJ) Komunitas yang solid, profesional dan saling mendukung.”",
                    color = PsjNavy,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 22.sp
                )
            }

            // MISI
            ProfileCard("LIMA MISI PSJ", "⚑") {
                missions.forEachIndexed { index, mission ->

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            modifier = Modifier.size(28.dp),
                            shape = CircleShape,
                            color = Color(0xFFE6F3EB)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    color = PsjGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Text(
                            text = mission,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 11.dp, top = 3.dp),
                            color = PsjText,
                            fontSize = 13.sp,
                            lineHeight = 20.sp
                        )
                    }

                    if (index != missions.lastIndex) {
                        Divider(color = Color(0xFFE8EEEB))
                    }
                }
            }

            // PENUTUP
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = PsjNavy
                )
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "✧",
                        color = Color(0xFFBDE7CE),
                        fontSize = 28.sp
                    )

                    Text(
                        text = "KELUARGA BESAR PSJ",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        text = "Satu keluarga, saling menguatkan, tumbuh dan maju bersama.",
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        fontSize = 12.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileCard(
    title: String,
    symbol: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(19.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = PsjNavy.copy(alpha = 0.10f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            symbol,
                            color = PsjNavy,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
                Text(
                    title,
                    modifier = Modifier.padding(start = 11.dp),
                    color = PsjText,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                )
            }
            Spacer(Modifier.height(13.dp))
            Box(
                modifier = Modifier.fillMaxWidth().height(1.dp)
                    .background(Color(0xFFF7E8EE))
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun InfoLine(
    label: String,
    value: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = Color.Gray,
            fontSize = 11.sp
        )

        Text(
            text = value,
            color = PsjText,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
