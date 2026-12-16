package com.sami.wordsunlimited


import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

/**
 * Displays the static instructional dialog showing users the rules of the game.
 */
@Composable
fun HowToPlayDialog(onDismiss: () -> Unit) {
    logDebug("Displaying HowToPlayDialog")
    Dialog(onDismissRequest = onDismiss) {
        HowToPlayDialogContent(onDismiss = onDismiss)
    }
}

@Composable
fun HowToPlayDialogContent(onDismiss: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = WordleColors.dialogBg),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(Modifier.padding(24.dp)) {
            Text(
                text = "How to Play",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            Spacer(Modifier.height(16.dp))

            Text(
                "Guess the word in 6 tries. Colors indicate how close you are.",
                color = WordleColors.textColor,
                fontSize = 14.sp
            )

            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = WordleColors.absentGray)

            ExampleRow("W", WordleColors.correctGreen, "Correct spot")
            ExampleRow("I", WordleColors.presentYellow, "Wrong spot")
            ExampleRow("U", WordleColors.absentGray, "Not in word")

            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = WordleColors.absentGray)

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🏆 ", fontSize = 18.sp)
                Text(
                    "Point System",
                    color = WordleColors.correctGreen,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }

            Spacer(Modifier.height(12.dp))

            Box(
                Modifier
                    .fillMaxWidth()
                    .border(1.dp, WordleColors.absentGray, RoundedCornerShape(8.dp))
                    .padding(16.dp)
            ) {
                Column {
                    PointRow("1st Try:", "1000 pts")
                    PointRow("2nd Try:", "500 pts")
                    PointRow("3rd Try:", "400 pts")
                    PointRow("4th Try:", "300 pts")
                    PointRow("5th Try:", "200 pts")
                    PointRow("6th Try:", "100 pts")
                }
            }

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = {
                    logDebug("HowToPlayDialog dismissed by user.")
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(WordleColors.correctGreen),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Got it!", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Advanced Game Over screen that fetches global guess distribution from Firestore.
 * Calculates if the current user set a world record (fastest time) for the target word.
 *
 * This composable owns all Firebase/IO side effects. It delegates rendering to
 * [GameResultsDialogContent], which is pure UI and safe to use in @Preview.
 */
@Composable
fun GameResultsDialog(
    context: Context,
    targetWord: String,
    pointsScored: Int,
    isWin: Boolean,
    userLevel: Int,
    currentRow: Int,
    gridColors: List<List<Color>>,
    onPlayNext: () -> Unit
) {
    val db = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }

    // Placeholder data (Could be dynamic in future iterations)
    val gamesPlayed = 15
    val winPercentage = 85
    val currentStreak = 4
    val maxStreak = 9

    val globalGuessDistribution = remember { mutableStateListOf(0L, 0L, 0L, 0L, 0L, 0L) }
    var maxDistribution by remember { mutableStateOf(1L) }
    var isWorldRecord by remember { mutableStateOf(false) }

    // Fetch Global Word Stats
    LaunchedEffect(targetWord) {
        logDebug("GameResultsDialog: Fetching global stats for word '$targetWord'")
        val wordRef = db.collection("word_stats").document(targetWord)
        wordRef.get().addOnSuccessListener { document ->
            if (document != null && document.exists()) {
                logDebug("Global stats retrieved successfully.")

                // Check for World Record Fastest Time


                // Parse guess distribution graph data
                val tierWinsMap = document.get("tierWins") as? Map<String, Long> ?: emptyMap()
                for (i in 1..6) {
                    globalGuessDistribution[i - 1] = tierWinsMap[i.toString()] ?: 0L
                }
                maxDistribution = globalGuessDistribution.maxOrNull()?.coerceAtLeast(1L) ?: 1L
            } else {
                logDebug("No global stats found for word '$targetWord' yet.")
            }
        }.addOnFailureListener {
            logDebug("Error fetching global stats: ${it.message}")
        }
    }

    GameResultsDialogContent(
        targetWord = targetWord,
        pointsScored = pointsScored,
        isWin = isWin,
        userLevel = userLevel,
        currentRow = currentRow,
        gamesPlayed = gamesPlayed,
        winPercentage = winPercentage,
        currentStreak = currentStreak,
        maxStreak = maxStreak,
        isWorldRecord = isWorldRecord,
        globalGuessDistribution = globalGuessDistribution,
        maxDistribution = maxDistribution,
        onPlayNext = onPlayNext,
        onShare = {
            val shareText = generateShareText(targetWord, currentRow, isWin, gridColors)
            copyToClipboard(context, shareText)
            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
        }
    )
}

/**
 * Pure-UI version of the Game Over screen. Takes already-resolved data instead of
 * touching Firestore itself, so it can be safely rendered in @Preview functions.
 */
@Composable
fun GameResultsDialogContent(
    targetWord: String,
    pointsScored: Int,
    isWin: Boolean,
    userLevel: Int,
    currentRow: Int,
    gamesPlayed: Int,
    winPercentage: Int,
    currentStreak: Int,
    maxStreak: Int,
    isWorldRecord: Boolean,
    globalGuessDistribution: List<Long>,
    maxDistribution: Long,
    onPlayNext: () -> Unit,
    onShare: () -> Unit,
) {
    Dialog(onDismissRequest = {}) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF121213)),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isWorldRecord) {
                    Text(
                        text = "👑 FASTEST SOLVER IN THE WORLD! 👑",
                        color = Color(0xFFB59F3B),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (!isWin)
                {
                    Text(targetWord, color = WordleColors.textColor, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    StatBox(gamesPlayed.toString(), "Played")
                    StatBox(winPercentage.toString(), "Win %")
                    StatBox(userLevel.toString(), "Level")
                    StatBox(currentStreak.toString(), "Current\nStreak")
                    StatBox(maxStreak.toString(), "Max\nStreak")
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text("Points +$pointsScored", color = WordleColors.correctGreen, fontWeight = FontWeight.ExtraBold)
                Spacer(modifier = Modifier.height(24.dp))
                Text("GLOBAL GUESS DISTRIBUTION", color = Color.White, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(12.dp))

                // Render Bar Graph
                Column(modifier = Modifier.fillMaxWidth()) {
                    for (i in 0..5) {
                        val count = globalGuessDistribution.getOrElse(i) { 0L }
                        val isCurrentGameScore = isWin && (currentRow - 1 == i)
                        val barColor = if (isCurrentGameScore) Color(0xFF538D4E) else Color(0xFF3A3A3C)
                        val targetWidthPercentage = (count.toFloat() / maxDistribution).coerceAtLeast(0.08f)
                        val animatedWidth by animateFloatAsState(targetValue = targetWidthPercentage, label = "BarAnimation")

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "${i + 1}", color = Color.White, modifier = Modifier.width(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                modifier = Modifier.fillMaxWidth(animatedWidth).height(24.dp).background(barColor),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Text(text = count.toString(), color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 8.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            logDebug("Play Next clicked.")
                            onPlayNext()
                        },
                        modifier = Modifier.weight(1f).height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A3A3C))
                    ) {
                        Text("Play Next", color = Color.White)
                    }
                    Button(
                        onClick = {
                            logDebug("Share clicked. Generating text...")
                            onShare()
                        },
                        modifier = Modifier.weight(1f).height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF538D4E))
                    ) {
                        Text("Share 🔗", color = Color.White)
                    }
                }
            }
        }
    }
}

/**
 * Data class to easily bundle and pass around User Statistics.
 */
data class UserStats(
    val played: Long,
    val wins: Long,
    val losses: Long,
    val score: Long,
    val level: Long
)

/**
 * Helper composable for the HowToPlayDialog to show example row formatting.
 */
@Composable
fun ExampleRow(letter: String, color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
        Box(Modifier.size(40.dp).background(color, RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
            Text(text = letter, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
        }
        Spacer(Modifier.width(12.dp))
        Text(text = text, color = WordleColors.textColor, fontSize = 14.sp)
    }
}

/**
 * Helper composable for HowToPlayDialog points table.
 */
@Composable
fun PointRow(label: String, points: String, isHint: Boolean = false) {
    val color = if (isHint) WordleColors.presentYellow else Color.White
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(points, color = color, fontSize = 14.sp)
    }
}

/**
 * Generates the standard emoji-based text block used for sharing results on social media.
 */
fun generateShareText(word: String, row: Int, isWin: Boolean, colors: List<List<Color>>): String {
    val tries = if (isWin) (row + 1).toString() else "X"
    var txt = "Wordle $word $tries/6\n\n"
    for (r in 0..row) {
        for (c in 0..4) {
            txt += when (colors[r][c]) {
                WordleColors.correctGreen -> "🟩"
                WordleColors.presentYellow -> "🟨"
                else -> "⬛"
            }
        }
        txt += "\n"
    }
    return txt
}

/**
 * Copies a given string to the system clipboard.
 */
@RequiresApi(Build.VERSION_CODES.HONEYCOMB)
fun copyToClipboard(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("Results", text))
    logDebug("Content copied to clipboard.")
}

// ──────────────────────────────────────────────────────────────────────────
// PREVIEWS — one per scenario
// ──────────────────────────────────────────────────────────────────────────

@RequiresApi(Build.VERSION_CODES.HONEYCOMB)
@Preview(showBackground = true)
@Composable
fun HowToPlayDialogPreview() {
    WordsUnlimitedTheme {
        HowToPlayDialogContent(onDismiss = {})
    }
}

/** Scenario: player wins on guess 3, global distribution has healthy data, no record set. */
@RequiresApi(Build.VERSION_CODES.HONEYCOMB)
@Preview(showBackground = false, name = "Results - Win", showSystemUi = true)
@Composable
fun GameResultsDialogWinPreview() {
    WordsUnlimitedTheme {
        GameResultsDialogContent(
            targetWord = "CRANE",
            pointsScored = 4000,
            isWin = true,
            userLevel = 12,
            currentRow = 3, // solved on 3rd try (index 2 -> row 3 in display)
            gamesPlayed = 15,
            winPercentage = 85,
            currentStreak = 4,
            maxStreak = 9,
            isWorldRecord = false,
            globalGuessDistribution = listOf(12L, 48L, 96L, 60L, 20L, 5L),
            maxDistribution = 96L,
            onPlayNext = {},
            onShare = {},
        )
    }
}

/** Scenario: player wins AND sets a new world-record fastest solve time. */
@Preview(showBackground = true, name = "Results - World Record", showSystemUi = true)
@Composable
fun GameResultsDialogWorldRecordPreview() {
    WordsUnlimitedTheme {
        GameResultsDialogContent(
            targetWord = "PIXEL",
            pointsScored = 6000,
            isWin = true,
            userLevel = 27,
            currentRow = 1, // first-try solve
            gamesPlayed = 42,
            winPercentage = 91,
            currentStreak = 11,
            maxStreak = 11,
            isWorldRecord = true,
            globalGuessDistribution = listOf(3L, 10L, 22L, 14L, 6L, 1L),
            maxDistribution = 22L,
            onPlayNext = {},
            onShare = {},
            )
    }
}

/** Scenario: player runs out of guesses (loss) — no row is highlighted in the distribution. */
@Preview(showBackground = false, name = "Results - Loss", showSystemUi = true)
@Composable
fun GameResultsDialogLossPreview() {
    WordsUnlimitedTheme {
        GameResultsDialogContent(
            targetWord = "GHOST",
            pointsScored = 0,
            isWin = false,
            userLevel = 8,
            currentRow = 6,
            gamesPlayed = 23,
            winPercentage = 70,
            currentStreak = 0,
            maxStreak = 6,
            isWorldRecord = false,
            globalGuessDistribution = listOf(5L, 18L, 40L, 35L, 22L, 14L),
            maxDistribution = 40L,
            onPlayNext = {},
            onShare = {},
        )
    }
}

/** Scenario: brand-new word with no Firestore document yet — distribution is all zeros. */
@Preview(showBackground = true, name = "Results - No Stats Yet", showSystemUi = true)
@Composable
fun GameResultsDialogNoStatsPreview() {
    WordsUnlimitedTheme {
        GameResultsDialogContent(
            targetWord = "QUIRK",
            pointsScored = 5000,
            isWin = true,
            userLevel = 3,
            currentRow = 2,
            gamesPlayed = 1,
            winPercentage = 100,
            currentStreak = 1,
            maxStreak = 1,
            isWorldRecord = false,
            globalGuessDistribution = listOf(0L, 0L, 0L, 0L, 0L, 0L),
            maxDistribution = 1L,
            onPlayNext = {},
            onShare = {},
        )
    }
}