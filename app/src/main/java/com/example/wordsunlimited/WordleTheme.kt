package com.sami.wordsunlimited

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

internal const val TAG = "WordsUnlimited"

/**
 * GLOBAL DEBUG FLAG
 * Set to 'true' to enable console logs in Logcat under the "WordsUnlimited" tag.
 * Set to 'false' before releasing to production to optimize performance.
 */
const val DEBUG_ENABLED = true

/**
 * Helper function for conditional logging.
 * Prevents string evaluation and logging overhead when debugging is disabled.
 * * @param message The message to log to Logcat.
 */
fun logDebug(message: String) {
    if (DEBUG_ENABLED) {
        android.util.Log.d(TAG, message)
    }
}

/**
 * --- THEME & CONSTANTS ---
 *
 * Centralized object holding all UI colors used by the Wordle-style interface.
 * Using a centralized object makes it easy to change the game's color palette globally.
 */
object WordleColors {
    val bgDark = Color.Black
    val gridEmpty = Color.Black
    val gridBorder = Color(0xFF3A3A3C)
    val keyDefault = Color(0xFF818384)
    val correctGreen = Color(0xFF538D4E)

    val lostGame = Color(0xFFFF0000)
    val presentYellow = Color(0xFFB59F3B)
    val absentGray = Color(0xFF3A3A3C)
    val textColor = Color(0xFFD7DADC)
    val dialogBg = Color(0xFF272729)
    val pitchBlack = Color(0xFF121213)
    val activeBorder = Color(0xFF565758)
}

/**
 * Main application theme wrapper.
 * Adapts to the system's dark/light mode preference.
 */
@Composable
fun WordsUnlimitedTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = WordleColors.correctGreen,
            background = WordleColors.bgDark,
            surface = WordleColors.dialogBg
        )
    } else {
        lightColorScheme(
            primary = WordleColors.correctGreen,
            background = Color.White,
            surface = Color.White
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}