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
import androidx.compose.material.icons.filled.Star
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

private data class StudentTestimonial(
    val name: String,
    val exam: String,
    val feedback: String
)

private val testimonialPages = listOf(
    listOf(
        StudentTestimonial(
            "Aman Chadar",
            "CSIR NET Aspirant",
            "Life Science Academy provides clear, well-organized notes that make even complex concepts easier to understand. The simple explanations make revision smooth and effective. These notes have been a valuable support throughout my CSIR NET preparation."
        ),
        StudentTestimonial(
            "Madhuri Gupta",
            "MP SET Aspirant",
            "The notes are concise, high-quality, and strongly focused on exam preparation. Important concepts and diagrams are presented clearly, making learning and revision much easier. They have been extremely useful for my MP SET preparation."
        )
    ),
    listOf(
        StudentTestimonial(
            "Swaji Joshi",
            "UP SET Aspirant",
            "I found Life Science Academy notes systematic, well-structured, and easy to understand. Topics are covered in simple language, making self-study more effective. These notes have been a great help in my UP SET preparation."
        ),
        StudentTestimonial(
            "Kapil Verma",
            "CSIR NET Aspirant",
            "The notes offer an excellent balance of detailed explanations and easy revision. Important topics are covered systematically, with concepts explained clearly. I found them highly useful for my CSIR NET preparation."
        )
    ),
    listOf(
        StudentTestimonial(
            "Sneha Pandey",
            "CSIR NET Aspirant",
            "The notes are thoughtfully organized, with simple explanations and clear diagrams. Their structured presentation makes independent learning easier and more effective. They have been a valuable resource for my CSIR NET preparation."
        ),
        StudentTestimonial(
            "Reena Thakur",
            "Kerala SET Aspirant",
            "Life Science Academy notes are clear, systematic, and exam-oriented. Concepts are explained in simple language, making revision easier and more efficient. These notes have been very useful for my Kerala SET preparation."
        )
    ),
    listOf(
        StudentTestimonial(
            "Sourabh Singh Thakur",
            "MP SET Aspirant",
            "The notes are concise, focused, and to the point. Important concepts are highlighted effectively, making quick revision easier. I would highly recommend these notes to students preparing for MP SET."
        ),
        StudentTestimonial(
            "Siddhi Thakur",
            "CSIR NET Aspirant",
            "The notes are systematically arranged and easy to follow. Clear diagrams and highlighted key points make understanding concepts much simpler. They have been extremely helpful in my CSIR NET preparation."
        )
    ),
    listOf(
        StudentTestimonial(
            "Aparna Mishra",
            "CG SET Aspirant",
            "Life Science Academy notes are concise, clearly explained, and focused on examination requirements. The systematic coverage of topics makes preparation and revision easier. They have been a great support for my CG SET preparation."
        ),
        StudentTestimonial(
            "Deepak",
            "AP SET Aspirant",
            "The notes are well-prepared, with simple explanations of important concepts. Their clear presentation makes them especially useful for revision and self-study. They have been a valuable support in my AP SET preparation."
        )
    )
)

private val pageBackground = Color(0xFFF6F8F5)
private val academyGreen = Color(0xFF285C43)
private val mutedText = Color(0xFF66756B)
private val starGold = Color(0xFFE0A52B)

/**
 * First-launch native testimonials introduction.
 * Displays only the ten student reviews supplied by the owner.
 * The existing Academy brand mark is repeated on every swipe page.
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
                        Spacer(modifier = Modifier.height(12.dp))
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
private fun StudentFeedbackCard(student: StudentTestimonial) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(horizontalArrangement = Arrangement.Center) {
                repeat(5) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = starGold,
                        modifier = Modifier.size(19.dp)
                    )
                    if (it < 4) Spacer(modifier = Modifier.width(3.dp))
                }
            }
            Text(
                text = student.feedback,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF34443A),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp, bottom = 12.dp)
            )
            Text(
                text = student.name,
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
