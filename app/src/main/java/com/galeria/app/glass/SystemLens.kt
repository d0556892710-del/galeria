package com.galeria.app.glass

import com.galeria.app.glass.lens.LensConfig

/**
 * The lens values every glass surface reads: the defaults. The bubble's springs use them in both
 * styles; the optics only in the "before" glass, in light mode and with Tinted or Frosted glass
 * (the fitted glass has its own, see [FittedGlass]).
 */
object SystemLens {
    val config = LensConfig()
}
