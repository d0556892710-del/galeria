package com.galeria.app.glass

import com.galeria.app.glass.lens.LensConfig

/**
 * The lens values every glass surface reads: the defaults. The bubble's springs use them; the optics
 * only on surfaces in light mode (the fitted glass has its own, see [FittedGlass]).
 */
object SystemLens {
    val config = LensConfig()
}
