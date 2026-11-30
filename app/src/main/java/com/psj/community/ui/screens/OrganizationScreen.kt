package com.psj.community.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import com.psj.community.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Public

private val PsjNavy = Color(0xFF102B46)
private val PsjBlue = Color(0xFF174A70)
private val PsjGreen = Color(0xFF2E8B57)
private val PsjPale = Color(0xFFF3F7F5)
private val PsjText = Color(0xFF263746)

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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(PsjNavy, PsjBlue))
                )
                .padding(start = 12.dp, end = 20.dp, top = 12.dp, bottom = 28.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Kembali",
                            tint = Color.White
                        )
                    }
                    Text(
                        text = "PROFIL KOMUNITAS",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                }

                Spacer(Modifier.height(18.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(92.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White
                    ) {
                        Box(
                            modifier = Modifier.padding(7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.psj_logo),
                                contentDescription = "Logo PSJ Community",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PENCARI SPXINSTANT",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 22.sp
                        )
                        Text(
                            text = "JABODETABEK",
                            color = Color(0xFFBDE7CE),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = "SOLID • PROFESIONAL • MAJU",
                            color = Color.White.copy(alpha = 0.86f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.7.sp
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFE6F3EB),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = PsjGreen
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 13.dp)
                    ) {
                        Text(
                            "TANGGAL BERDIRI",
                            color = Color.Gray,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        Text(
                            "Sabtu, 25 Oktober 2025",
                            color = PsjNavy,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            ProfileSection(
                title = "SEJARAH SINGKAT",
                icon = { Icon(Icons.Default.History, null, tint = PsjGreen) }
            ) {
                Text(
                    text = "Pencari Spxinstant Jabodetabek (PSJ) berawal dari semangat untuk membangun ruang persaudaraan bagi para driver di wilayah Jabodetabek. PSJ menjadi wadah untuk saling mengenal, berbagi informasi, berkoordinasi, dan memberikan dukungan dalam suasana kekeluargaan.",
                    color = PsjText,
                    fontSize = 13.sp,
                    lineHeight = 21.sp
                )
            }

            ProfileSection(
                title = "IDENTITAS PSJ",
                icon = { Icon(Icons.Default.Groups, null, tint = PsjGreen) }
            ) {
                InfoLine("Nama komunitas", "Pencari Spxinstant Jabodetabek")
                InfoLine("Singkatan", "PSJ")
                InfoLine("Wilayah", "Jakarta, Bogor, Depok, Tangerang, Bekasi")
                InfoLine("Slogan", "Solid • Profesional • Maju")
            }

            ProfileSection(
                title = "VISI",
                icon = { Icon(Icons.Default.Lightbulb, null, tint = PsjGreen) }
            ) {
                Text(
                    text = "“Pencari Spxinstant Jabodetabek (PSJ) Komunitas yang solid, profesional dan saling mendukung.”",
                    color = PsjNavy,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 22.sp
                )
            }

            ProfileSection(
                title = "LIMA MISI PSJ",
                icon = { Icon(Icons.Default.Flag, null, tint = PsjGreen) }
            ) {
                missions.forEachIndexed { index, mission ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            modifier = Modifier.size(28.dp),
                            shape = CircleShape,
                            color = Color(0xFFE6F3EB)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = (index + 1).toString(),
                                    color = PsjGreen,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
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

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = PsjNavy)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.Public,
                        contentDescription = null,
                        tint = Color(0xFFBDE7CE),
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "KELUARGA BESAR PSJ",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        letterSpacing = 1.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Satu keluarga, saling menguatkan, tumbuh dan maju bersama.",
                        color = Color.White.copy(alpha = 0.88f),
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
private fun ProfileSection(
    title: String,
    icon: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                icon()
                Text(
                    text = title,
                    modifier = Modifier.padding(start = 9.dp),
                    color = PsjNavy,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    letterSpacing = 0.6.sp
                )
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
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
