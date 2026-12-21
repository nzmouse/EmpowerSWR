package com.empowerswr.luksave

/**
 * In-app push snackbar sizing. Standard Material 3 body text is 16sp;
 * 1.5x (1.5em) is 24sp so the alert is easy to read on a phone.
 */
object PushNotificationStyle {
    const val FONT_SCALE = 1.5f
    const val BASE_BODY_SP = 16f
    const val TITLE_SP = BASE_BODY_SP * FONT_SCALE
    const val BODY_SP = BASE_BODY_SP * FONT_SCALE
    const val ACTION_SP = 18f
    const val TITLE_LINE_HEIGHT_SP = 32f
    const val BODY_LINE_HEIGHT_SP = 32f
    const val HORIZONTAL_PADDING_DP = 20
    const val VERTICAL_PADDING_DP = 18
}
