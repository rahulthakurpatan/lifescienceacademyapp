package com.example.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.PremiumPricing
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal val PremiumPriceGreen = Color(0xFF69F0AE)
internal val PremiumPriceBlack = Color(0xFF000000)

@Composable
internal fun PremiumPriceChip(modifier: Modifier = Modifier) {
    val price by PremiumPricing.priceRupees.collectAsState()
    Surface(modifier=modifier, color=PremiumPriceBlack, contentColor=PremiumPriceGreen, shape=RoundedCornerShape(9.dp)) {
        Text("₹299", modifier=Modifier.padding(horizontal=12.dp, vertical=6.dp),
            color=PremiumPriceGreen, style=MaterialTheme.typography.titleLarge, fontWeight=FontWeight.Bold)
    }
}
