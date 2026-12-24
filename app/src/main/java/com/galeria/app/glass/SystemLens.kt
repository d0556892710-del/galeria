package com.galeria.app.glass

import com.galeria.app.glass.lens.LensConfig

/**
 * The one glass config of the whole app: the tab-bar and segment lenses and the optics of every
 * glass surface read it while drawing, so a change on the Glass page shows everywhere at once.
 */
object SystemLens {
    val config = LensConfig()
    @Volatile var loaded = false
}
