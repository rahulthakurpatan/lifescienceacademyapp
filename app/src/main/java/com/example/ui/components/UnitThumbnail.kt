package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.example.R

private object UnitArtworkImageLoader {
    @Volatile
    private var instance: ImageLoader? = null

    fun get(context: Context): ImageLoader = instance ?: synchronized(this) {
        instance ?: ImageLoader.Builder(context.applicationContext)
            .components { add(ImageDecoderDecoder.Factory()) }
            .build()
            .also { instance = it }
    }
}

/**
 * Offline unit artwork. Coil's ImageDecoder decoder plays animated WebP on
 * Android 9+; static WebP assets and older Android versions remain supported.
 * Resource names map one-to-one to the 14 canonical syllabus unit IDs.
 */
@Composable
fun UnitThumbnail(unitId: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val imageLoader = remember(context.applicationContext) {
        UnitArtworkImageLoader.get(context.applicationContext)
    }
    val imageRes = when (unitId) {
        1 -> R.drawable.unit_01_molecules
        2 -> R.drawable.unit_02_cellular_organization
        3 -> R.drawable.unit_03_fundamental_processes
        4 -> R.drawable.unit_04_cell_signaling
        5 -> R.drawable.unit_05_developmental_biology
        6 -> R.drawable.unit_06_plant_physiology
        7 -> R.drawable.unit_07_animal_physiology
        8 -> R.drawable.unit_08_inheritance_biology
        9 -> R.drawable.unit_09_diversity_of_life
        10 -> R.drawable.unit_10_ecology_behavioural_biology
        11 -> R.drawable.unit_11_bioinformatics_computational_biology
        12 -> R.drawable.unit_12_biochemical_engineering_industrial_biotechnology
        13 -> R.drawable.unit_13_advances_in_biotechnology
        14 -> R.drawable.unit_14_methods_in_biology
        else -> R.drawable.lsa_launcher_art
    }

    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(imageRes)
            .crossfade(220)
            .build(),
        imageLoader = imageLoader,
        contentDescription = "Scientific illustration for unit $unitId",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(14.dp))
    )
}

fun unitShortDescription(unitId: Int): String = when (unitId) {
    1 -> "Molecular structure, bonding and biomolecular function."
    2 -> "Membranes, organelles and cellular architecture."
    3 -> "DNA replication, gene expression and cellular processes."
    4 -> "Receptors, signaling pathways and cellular responses."
    5 -> "Embryogenesis, differentiation and developmental patterning."
    6 -> "Photosynthesis, transport and plant growth regulation."
    7 -> "Organ systems, physiology and homeostatic control."
    8 -> "Mendelian genetics, chromosomes and gene mapping."
    9 -> "Evolutionary mechanisms and biological diversity."
    10 -> "Ecosystems, population dynamics and animal behaviour."
    11 -> "Sequence analysis, databases and computational tools."
    12 -> "Bioprocess design, fermentation and downstream processing."
    13 -> "Genetic engineering, omics and emerging biotechnology."
    14 -> "Microscopy, separation, analytical and molecular methods."
    else -> "Explore the Life Science Academy curriculum."
}
