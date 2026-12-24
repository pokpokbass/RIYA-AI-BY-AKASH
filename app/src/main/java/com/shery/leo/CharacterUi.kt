package com.shery.leo

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource

/** The character's picture, cut to fill the space it is given (a wide photo in a tall space keeps the face in view). */
@Composable
fun HeroImage(ch: Character, modifier: Modifier = Modifier) {
    val alignment = BiasAlignment(ch.focusX, -0.3f)
    if (ch.thumbRes != 0) {
        Image(painterResource(ch.thumbRes), contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop, alignment = alignment)
    } else {
        ImageFromFile(ch.thumbPath.ifBlank { ch.path }, modifier, maxSide = 1400, alignment = alignment)
    }
}
