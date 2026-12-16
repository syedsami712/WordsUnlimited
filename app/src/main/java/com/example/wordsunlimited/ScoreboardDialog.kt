package com.sami.wordsunlimited

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

/**
 * ScoreboardDialog provides a modal interface for users to view their historical game statistics.
 * * Data Flow:
 * 1. Checks if a user is currently signed in via FirebaseAuth.
 * 2. If signed in, fetches user-specific statistics (gamesPlayed, wins, losses, totalScore, level) from Firestore.
 * 3. Displays a loading indicator while data is being fetched.
 * 4. Renders the statistics using [ScoreboardDialogContent] and [StatBox] components.
 * 5. If not signed in, prompts the user to sign in to track stats.
 *
 * @param isLoggedIn Indicates if the user is currently authenticated.
 * @param onDismiss Callback function to close the dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoreboardDialog(isLoggedIn: Boolean, onDismiss: () -> Unit) {
    var stats by remember { mutableStateOf<UserStats?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        logDebug("Opening ScoreboardDialog - isLoggedIn: $isLoggedIn")

        val user = FirebaseAuth.getInstance().currentUser
        if (user != null) {
            logDebug("Fetching stats for user UID: ${user.uid}")

            FirebaseFirestore.getInstance().collection("users_stats").document(user.uid).get()
                .addOnSuccessListener { doc ->
                    stats = UserStats(
                        played = doc.getLong("gamesPlayed") ?: 0,
                        wins = doc.getLong("wins") ?: 0,
                        losses = doc.getLong("losses") ?: 0,
                        score = doc.getLong("totalScore") ?: 0,
                        level = doc.getLong("level") ?: 1,
                    )
                    isLoading = false
                    logDebug("Successfully loaded scoreboard stats: $stats")
                }
                .addOnFailureListener { e ->
                    isLoading = false
                    logDebug("Failed to load scoreboard stats: ${e.message}")
                }
        } else {
            isLoading = false
            logDebug("No signed-in user found. Displaying sign-in prompt.")
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        ScoreboardDialogContent(
            isLoggedIn = isLoggedIn,
            isLoading = isLoading,
            stats = stats,
            onDismiss = onDismiss
        )
    }
}

/**
 * The visual representation of the Scoreboard Dialog.
 * Extracted from [ScoreboardDialog] to allow for easier testing and Compose Previews without triggering Firebase queries.
 *
 * @param isLoggedIn Whether the user is signed in.
 * @param isLoading Whether data is currently being fetched.
 * @param stats The user's statistics to display.
 * @param onDismiss Callback for the close button.
 */
@Composable
fun ScoreboardDialogContent(
    isLoggedIn: Boolean,
    isLoading: Boolean,
    stats: UserStats?,
    onDismiss: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(WordleColors.dialogBg), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {

            Text(
                text = "STATISTICS",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Spacer(Modifier.height(24.dp))

            when {
                !isLoggedIn -> {
                    Text(
                        "Sign in to track your stats!",
                        color = WordleColors.keyDefault,
                        textAlign = TextAlign.Center
                    )
                }
                isLoading -> {
                    CircularProgressIndicator(color = WordleColors.correctGreen)
                }
                else -> {
                    stats?.let {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            StatBox(it.played.toString(), "Played")
                            StatBox(it.wins.toString(), "Wins")
                            StatBox(it.losses.toString(), "Losses")
                            StatBox(it.score.toString(), "Score")
                            StatBox(it.level.toString(), "Level")
                        }
                    }
                }
            }

            Spacer(Modifier.height(32.dp))

            Button(
                onClick = {
                    logDebug("Scoreboard closed by user.")
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(WordleColors.correctGreen),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = "Close", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121213)
@Composable
fun ScoreboardDialogPreview() {
    val sampleStats = UserStats(
        played = 42,
        wins = 30,
        losses = 12,
        score = 850,
        level = 3
    )
    WordsUnlimitedTheme {
        ScoreboardDialogContent(
            isLoggedIn = true,
            isLoading = false,
            stats = sampleStats,
            onDismiss = {}
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121213)
@Composable
fun ScoreboardDialogNotLoggedInPreview() {
    WordsUnlimitedTheme {
        ScoreboardDialogContent(
            isLoggedIn = false,
            isLoading = false,
            stats = null,
            onDismiss = {}
        )
    }
}