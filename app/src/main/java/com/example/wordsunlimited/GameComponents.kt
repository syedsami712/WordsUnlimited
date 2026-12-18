package com.sami.wordsunlimited

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.compose.ui.tooling.preview.Preview
import com.sami.wordsunlimited.ui.theme.WordsUnlimitedTheme

/**
 * Top App Bar / Header composable shown at the top of the game screen.
 * Displays the game title, current level, and utility buttons (Menu, Help, Sync).
 * Uses `statusBarsPadding()` to avoid overlapping with system UI elements like cameras.
 */
@Composable
fun WordleHeader(
    isLoggedIn: Boolean,
    gameTier: Int,
    onMenuClick: () -> Unit,
    onHelpClick: () -> Unit,
    onSyncClick: () -> Unit
) {
    Column(modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding())
    {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            IconButton(onClick = onMenuClick, modifier = Modifier.align(Alignment.CenterStart)) {
                Icon(Icons.Default.Menu, contentDescription = "Menu", tint = WordleColors.textColor)
            }

            Text(
                "Words Unlimited",
                color = WordleColors.textColor,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.SansSerif
            )

            Row(modifier = Modifier.align(Alignment.CenterEnd)) {
                TextButton(onClick = onHelpClick) { Text("❓", fontSize = 18.sp) }
                TextButton(onClick = onSyncClick, enabled = !isLoggedIn) {
                    Text(if (isLoggedIn) "✅" else "🔄", fontSize = 18.sp)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Game : $gameTier",
                color = WordleColors.textColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.SansSerif
            )
        }

        HorizontalDivider(color = WordleColors.gridBorder, thickness = 1.dp)
    }
}

/**
 * Individual tile for the 5x6 letter grid.
 * Dynamically adjusts its border thickness/color based on whether it is active (currently being typed in) or evaluated.
 * * @param letter The character displayed inside the tile.
 * @param bgColor The background color (Gray, Yellow, Green, or Empty).
 */
@Composable
fun RowScope.GridTile(letter: String, bgColor: Color) {
    val borderCol =
        if (letter.isNotEmpty() && bgColor == WordleColors.gridEmpty) WordleColors.activeBorder
        else WordleColors.gridBorder

    val borderWidth =
        if (letter.isNotEmpty() && bgColor == WordleColors.gridEmpty) 2.dp
        else 1.dp

    Box(
        modifier = Modifier
            .weight(1f)
            .aspectRatio(1f)
            .background(bgColor)
            .border(borderWidth, borderCol),
        contentAlignment = Alignment.Center
    ) {
        Text(
            letter,
            color = WordleColors.textColor,
            fontSize = 32.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

/**
 * Renders the interactive on-screen keyboard at the bottom of the screen.
 * Tracks character states to color keys appropriately based on previous guesses.
 */
@Composable
fun WordleKeyboard(
    keyColors: Map<Char, Color>,
    isLoggedIn: Boolean,
    isGameOver: Boolean,
    isSubmitting: Boolean = false,
    onKey: (Char) -> Unit,
    onDelete: () -> Unit,
    onEnter: () -> Unit
) {
    if (isGameOver) return

    val context = LocalContext.current
    val rows = listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")

    Column(
        modifier = Modifier.padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        rows.forEachIndexed { idx, rowChars ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Add spacing for alignment on middle and bottom rows
                if (idx == 1) Spacer(Modifier.weight(0.5f))

                // Enter Key
                if (idx == 2) {
                    KeyboardKey(
                        text = if (isSubmitting) "..." else "ENTER",
                        bgColor = WordleColors.keyDefault,
                        modifier = Modifier.weight(1.5f),
                        fontSize = 12.sp,
                        enabled = !isSubmitting
                    ) {
                        logDebug("Keyboard action: ENTER pressed")
                        onEnter()
                    }
                }

                // Standard Character Keys
                rowChars.forEach { char ->
                    KeyboardKey(
                        text = char.toString(),
                        bgColor = keyColors[char] ?: WordleColors.keyDefault,
                        modifier = Modifier.weight(1f)
                    ) {
                        onKey(char)
                    }
                }

                // End spacing / Backspace key
                if (idx == 1) Spacer(Modifier.weight(0.5f))
                if (idx == 2) {
                    KeyboardKey("⌫", WordleColors.keyDefault, Modifier.weight(1.5f), 18.sp) {
                        onDelete()
                    }
                }
            }
        }
    }
}

/**
 * A single key within the [WordleKeyboard].
 */
@Composable
fun KeyboardKey(
    text: String,
    bgColor: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(58.dp)
            .background(bgColor, RoundedCornerShape(4.dp))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = fontSize)
    }
}

/**
 * A reusable small UI component that displays a stat number above a small label.
 * Used inside the Scoreboard and NYTStats dialogues.
 */
@Composable
fun StatBox(number: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(number, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(label, fontSize = 12.sp, color = WordleColors.keyDefault)
    }
}

