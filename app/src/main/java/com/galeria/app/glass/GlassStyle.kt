package com.galeria.app.glass

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Which glass the app draws: [before] = the glass of version 4.12 (light blur, a dark tint, a rim
 * that folds in what lies outside, a clear resting pill), otherwise the glass fitted to the iPhone
 * recording (heavy blur, iPhone's tone curve, a rim that magnifies, a dark pill). A setting, so the
 * two can be compared on the phone. Read in drawing code, so a change redraws every glass surface.
 */
object GlassStyle {
    var before by mutableStateOf(false)
}
