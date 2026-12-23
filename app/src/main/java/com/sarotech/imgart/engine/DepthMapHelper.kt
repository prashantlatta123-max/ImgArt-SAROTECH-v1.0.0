package com.sarotech.imgart.engine

object DepthMapHelper {
    fun fStopToApertureRadius(fStop: Float): Float =
        (1.6f / fStop.coerceIn(1.2f, 16f)).coerceIn(0.08f, 1.35f)
}
