package com.example.ui.screens

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import com.example.PremiumPricing
import com.example.R

/**
 * One-time welcome video.
 *
 * If Firebase Remote Config contains an HTTPS intro_video_url, stream that
 * video. Otherwise use the packaged video. If remote playback fails, fall
 * back to the packaged video without blocking the first-launch flow.
 * The video view is created only while this screen is composed (lazy loading).
 */
@Composable
fun IntroVideoScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val remoteVideoUrl by PremiumPricing.introVideoUrl.collectAsState()
    val finished = rememberSaveable { mutableStateOf(false) }
    val finishOnce = remember {
        {
            if (!finished.value) {
                finished.value = true
                onFinished()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFFFDF7))
    ) {
        key(remoteVideoUrl) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    val localUri = Uri.parse(
                        "android.resource://${viewContext.packageName}/${R.raw.intro_video}"
                    )
                    val remoteUri = remoteVideoUrl
                        .takeIf { it.startsWith("https://", ignoreCase = true) }
                        ?.let(Uri::parse)

                    VideoView(viewContext).apply {
                        var triedLocalFallback = remoteUri == null

                        setOnPreparedListener { player ->
                            player.isLooping = false
                            start()
                        }
                        setOnCompletionListener { finishOnce() }
                        setOnErrorListener { _, _, _ ->
                            if (!triedLocalFallback) {
                                triedLocalFallback = true
                                setVideoURI(localUri)
                            } else {
                                finishOnce()
                            }
                            true
                        }

                        setVideoURI(remoteUri ?: localUri)
                    }
                }
            )
        }

        TextButton(
            onClick = { finishOnce() },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 36.dp, end = 16.dp)
        ) {
            Text(
                text = "Skip",
                color = Color(0xFF176B45),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}
