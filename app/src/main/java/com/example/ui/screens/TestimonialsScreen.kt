package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R

private data class StudentProfile(
    val name: String?,
    val exam: String
)

private val testimonialPages = listOf(
    listOf(
        StudentProfile("Aman Chadar", "CSIR NET Aspirant"),
        StudentProfile("Madhuri Gupta", "MP SET Aspirant"),
        StudentProfile(null, "Awaiting verified student feedback")
    ),
    listOf(
        StudentProfile("Swaji Joshi", "UP SET Aspirant"),
        StudentProfile("Kapil Verma", "CSIR NET Aspirant"),
        StudentProfile(null, "Awaiting verified student feedback")
    ),
    listOf(
        StudentProfile("Sneha Pandey", "CSIR NET Aspirant"),
        StudentProfile("Reena Thakur", "Kerala SET Aspirant"),
        StudentProfile(null, "Awaiting verified student feedback")
    ),
    listOf(
        StudentProfile("Sourabh Singh Thakur", "MP SET Aspirant"),
        StudentProfile("Siddhi Thakur", "CSIR NET Aspirant"),
        StudentProfile(null, "Awaiting verified student feedback")
    ),
    listOf(
        StudentProfile("Aparna Mishra", "CG SET Aspirant"),
        StudentProfile("Deepak Chandel", "AP SET Aspirant"),
        StudentProfile(null, "Awaiting verified student feedback")
    )
)

private val pageBackground = Color(0xFFF6F8F5)
private val academyGreen = Color(0xFF285C43)
private val mutedText = Color(0xFF66756B)
private val starPending = Color(0xFFD5A84B)

/**
 * First-launch native testimonials introduction.
 *
 * Student feedback and ratings have not yet been supplied/confirmed. The screen
 * intentionally uses outlined stars and a neutral pending-feedback message so
 * no fabricated quote or five-star rating is attributed to a named student.
 */
@Composable
fun TestimonialsScreen(onContinue: () -> Unit) {
    val pagerState = rememberPagerState(pageCount = { testimonialPages.size })

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBackground)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 2.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_app_icon_mark_1796046779730),
                        contentDescription = "Life Science Academy logo",
                        modifier = Modifier.size(62.dp),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "What Students Say",
                        style = MaterialTheme.typography.headlineSmall,
                        color = academyGreen,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "for Life Science Academy",
                        style = MaterialTheme.typography.titleSmall,
                        color = mutedText,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    testimonialPages[page].forEach { student ->
                        StudentFeedbackCard(student = student)
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.padding(top = 8.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(testimonialPages.size) { index ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .size(if (pagerState.currentPage == index) 9.dp else 7.dp)
                            .background(
                                color = if (pagerState.currentPage == index) academyGreen else Color(0xFFC9D2CB),
                                shape = CircleShape
                            )
                    )
                }
            }

            if (pagerState.currentPage == testimonialPages.lastIndex) {
                Button(
                    onClick = onContinue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = academyGreen)
                ) {
                    Text(
                        text = "Continue to App",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Text(
                    text = "Swipe to see more",
                    color = mutedText,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun StudentFeedbackCard(student: StudentProfile) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(horizontalArrangement = Arrangement.Center) {
                repeat(5) {
                    Icon(
                        imageVector = Icons.Outlined.StarBorder,
                        contentDescription = null,
                        tint = starPending,
                        modifier = Modifier.size(19.dp)
                    )
                    if (it < 4) Spacer(modifier = Modifier.width(3.dp))
                }
            }
            Text(
                text = "Student feedback will appear here after it is confirmed.",
                style = MaterialTheme.typography.bodySmall,
                color = mutedText,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 7.dp, bottom = 7.dp)
            )
            Text(
                text = student.name ?: "Student review pending",
                style = MaterialTheme.typography.titleSmall,
                color = academyGreen,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Text(
                text = student.exam,
                style = MaterialTheme.typography.labelSmall,
                color = mutedText,
                textAlign = TextAlign.Center
            )
        }
    }
}
