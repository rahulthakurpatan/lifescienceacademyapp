package com.example.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.PremiumPricing
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// Public shared colors retained for compatibility with the legacy payment sheet.
val PremiumPriceBlack = Color(0xFF000000)
val PremiumPriceGreen = Color(0xFF69F0AE)

@Composable
internal fun PremiumPriceChip(modifier: Modifier = Modifier) {
    val price by PremiumPricing.priceRupees.collectAsState()
    Text(
        "₹$price",
        modifier = modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        color = PremiumPriceGreen,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold
    )
}
