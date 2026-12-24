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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import com.example.R

/**
 * One-time welcome video.
 *
 * The primary copy is hosted in the public Life Science Academy Host GitHub
 * repository. The packaged resource remains as an offline/network-error
 * fallback, so first launch still works without an internet connection.
 */
@Composable
fun IntroVideoScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val finished = rememberSaveable { mutableStateOf(false) }
    val usingLocalFallback = rememberSaveable { mutableStateOf(false) }
    val localVideoUri = remember(context) {
        Uri.parse("android.resource://${context.packageName}/${R.raw.intro_video}")
    }
    val remoteVideoUri = remember {
        Uri.parse(
            "https://raw.githubusercontent.com/rahulthakurpatan/lifescienceacademyhost/main/media/intro_video.mp4"
        )
    }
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
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                VideoView(viewContext).apply {
                    setOnPreparedListener { player ->
                        player.isLooping = false
                        start()
                    }
                    setOnCompletionListener { finishOnce() }
                    setOnErrorListener { _, _, _ ->
                        if (!usingLocalFallback.value) {
                            usingLocalFallback.value = true
                            setVideoURI(localVideoUri)
                        } else {
                            finishOnce()
                        }
                        true
                    }
                    setVideoURI(remoteVideoUri)
                }
            }
        )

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
