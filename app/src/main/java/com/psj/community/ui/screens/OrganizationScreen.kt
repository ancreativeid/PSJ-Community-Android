package com.psj.community.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import com.psj.community.R

private val PsjInk = Color(0xFF111014)
private val PsjBlack = Color(0xFF1A171C)
private val PsjPink = Color(0xFFE6005C)
private val PsjPinkDark = Color(0xFFB90049)
private val PsjOrange = Color(0xFFFF9A2E)
private val PsjPale = Color(0xFFFFF4F7)
private val PsjText = Color(0xFF262129)
private val PsjMuted = Color(0xFF625B65)
private val PsjLine = Color(0xFFF0DDE4)

private val PsjFontFamily = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold)
)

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
        // Header mengikuti warna utama logo PSJ: hitam, fuchsia, dan oranye.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(PsjInk, PsjPinkDark, PsjPink)
                    )
                )
                .padding(horizontal = 18.dp, vertical = 18.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onBack() }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "‹",
                        color = Color.White,
                        fontFamily = PsjFontFamily,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "KEMBALI",
                        color = Color.White,
                        fontFamily = PsjFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(Modifier.height(18.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier.size(88.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.psj_logo),
                            contentDescription = "Logo Resmi PSJ",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp),
                            contentScale = ContentScale.Fit
                        )
                    }

                    Spacer(Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PENCARI SPXINSTANT",
                            color = Color.White,
                            fontFamily = PsjFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 22.sp
                        )
                        Text(
                            text = "JABODETABEK",
                            color = PsjOrange,
                            fontFamily = PsjFontFamily,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 25.sp
                        )
                        Spacer(Modifier.height(7.dp))
                        Text(
                            text = "SOLID • PROFESIONAL • MAJU",
                            color = Color.White,
                            fontFamily = PsjFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            ProfileCard("TANGGAL BERDIRI", Icons.Filled.CalendarToday) {
                Text(
                    text = "Sabtu, 25 Oktober 2025",
                    color = PsjInk,
                    fontFamily = PsjFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 23.sp
                )
            }

            ProfileCard("SEJARAH SINGKAT", Icons.Filled.History) {
                Text(
                    text = "Pencari Spxinstant Jabodetabek (PSJ) berawal dari semangat untuk membangun ruang persaudaraan bagi para driver di wilayah Jabodetabek. PSJ menjadi wadah untuk saling mengenal, berbagi informasi, berkoordinasi, dan memberikan dukungan dalam suasana kekeluargaan.",
                    color = PsjText,
                    fontFamily = PsjFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 22.sp
                )
            }

            ProfileCard("IDENTITAS PSJ", Icons.Filled.Groups) {
                InfoLine("Nama Komunitas", "Pencari Spxinstant Jabodetabek")
                InfoLine("Singkatan", "PSJ")
                InfoLine("Wilayah", "Jakarta, Bogor, Depok, Tangerang, Bekasi")
                InfoLine("Slogan", "Solid • Profesional • Maju")
            }

            ProfileCard("VISI", Icons.Filled.Visibility) {
                Text(
                    text = "“Pencari Spxinstant Jabodetabek (PSJ) Komunitas yang solid, profesional dan saling mendukung.”",
                    color = PsjInk,
                    fontFamily = PsjFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 23.sp
                )
            }

            ProfileCard("LIMA MISI PSJ", Icons.Filled.Flag) {
                missions.forEachIndexed { index, mission ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            modifier = Modifier.size(30.dp),
                            shape = CircleShape,
                            color = PsjPink.copy(alpha = 0.10f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${index + 1}",
                                    color = PsjPinkDark,
                                    fontFamily = PsjFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Text(
                            text = mission,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 11.dp, top = 2.dp),
                            color = PsjText,
                            fontFamily = PsjFontFamily,
                            fontSize = 13.sp,
                            lineHeight = 21.sp
                        )
                    }

                    if (index != missions.lastIndex) {
                        Divider(color = PsjLine)
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = PsjInk),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = "Ikon kebersamaan PSJ",
                        tint = PsjOrange,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(Modifier.height(9.dp))
                    Text(
                        text = "KELUARGA BESAR PSJ",
                        color = Color.White,
                        fontFamily = PsjFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Satu keluarga, saling menguatkan, tumbuh dan maju bersama.",
                        color = Color.White,
                        fontFamily = PsjFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun ProfileCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = PsjPink.copy(alpha = 0.10f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = PsjPinkDark,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Text(
                    text = title,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                    color = PsjInk,
                    fontFamily = PsjFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )

                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height(26.dp)
                        .background(PsjOrange, RoundedCornerShape(3.dp))
                )
            }

            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = PsjMuted,
            fontFamily = PsjFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 18.sp
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            color = PsjText,
            fontFamily = PsjFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 21.sp
        )
    }
}
