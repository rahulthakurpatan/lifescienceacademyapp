package com.example.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal val PremiumPriceGreen = Color(0xFF69F0AE)
internal val PremiumPriceBlack = Color(0xFF000000)

@Composable
internal fun PremiumPriceChip(modifier: Modifier = Modifier) {
    Surface(modifier=modifier, color=PremiumPriceBlack, contentColor=PremiumPriceGreen, shape=RoundedCornerShape(9.dp)) {
        Text(if (com.example.BuildConfig.PAYU_LINKS) "₹1" else "₹299", modifier=Modifier.padding(horizontal=12.dp, vertical=6.dp),
            color=PremiumPriceGreen, style=MaterialTheme.typography.titleLarge, fontWeight=FontWeight.Bold)
    }
}
