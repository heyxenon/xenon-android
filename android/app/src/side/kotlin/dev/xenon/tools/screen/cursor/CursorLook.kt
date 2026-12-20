package dev.xenon.tools.screen.cursor

// CursorLook is the cursor's look in dp and milliseconds, the same numbers on
// every platform.
object CursorLook {
    // The colours ignore light and dark, since the cursor sits over other apps.
    const val ACCENT = 0xFF5B8CFF.toInt()
    const val RIM = 0xFFFFFFFF.toInt()
    const val CHIP = 0xEB1E1F23.toInt()
    const val CHIP_TEXT = 0xFFE8E9ED.toInt()

    const val DOT_RADIUS = 8f
    const val RIM_WIDTH = 2f
    const val HALO_RADIUS = 20f
    const val HALO_ALPHA = 0.35f

    const val RIPPLE_END_RADIUS = 32f
    const val RIPPLE_WIDTH = 3f

    const val TRAIL_WIDTH = 4f
    const val TRAIL_ALPHA = 0.6f

    const val PINCH_DOT_RADIUS = 6f
    const val PINCH_NEAR = 12f
    const val PINCH_FAR = 48f

    const val CHIP_HEIGHT = 24f
    const val CHIP_PADDING = 8f
    const val CHIP_RADIUS = 8f
    const val CHIP_TEXT_SIZE = 13f
    const val CHIP_OFFSET = 12f
    const val CARET_WIDTH = 2f
    const val CARET_HEIGHT = 14f

    const val FRAME_WIDTH = 3f
    const val FRAME_ALPHA = 0.8f
    const val FRAME_GLOW = 24f
    const val FRAME_GLOW_ALPHA = 0.3f

    const val GLIDE_SHORTEST_MS = 250L
    const val GLIDE_LONGEST_MS = 400L
    const val GLIDE_MS_PER_DP = 0.25f

    const val APPEAR_MS = 150L
    const val RIPPLE_MS = 400L
    const val TRAIL_FADE_MS = 250L
    const val CHIP_FADE_MS = 150L
    const val CHIP_STAY_MS = 800L
    const val CARET_BLINK_MS = 400L

    const val IDLE_MS = 1_000L
    const val FADE_MS = 380L
}
