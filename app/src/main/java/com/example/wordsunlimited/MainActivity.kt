package com.sami.wordsunlimited

import android.content.Context
import android.content.Context.MODE_PRIVATE
import android.content.SharedPreferences
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.sami.wordsunlimited.ui.theme.WordsUnlimitedTheme
import org.json.JSONArray
import java.util.UUID
import androidx.core.content.edit
import kotlin.collections.set
import kotlin.text.contains

/**
 * Entry point of the application.
 * Handles Firebase initialization, Google Sign-In, and hosts the main Jetpack Compose UI.
 */
class MainActivity : ComponentActivity() {

    private lateinit var auth: FirebaseAuth

    // ActivityResultLauncher to handle the Google Sign-In intent callback
    private val googleSignInLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                try {
                    val account = task.getResult(ApiException::class.java)!!
                    logDebug("Google Sign-In successful, authenticating with Firebase...")
                    firebaseAuthWithGoogle(account.idToken!!)
                } catch (e: ApiException) {
                    logDebug("Google Auth Error: ${e.statusCode}")
                    Toast.makeText(this, "Google Auth Error: ${e.statusCode}", Toast.LENGTH_LONG).show()
                }
            } else {
                logDebug("Google Sign-In cancelled by user.")
                Toast.makeText(this, "Sign In Cancelled", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        logDebug("MainActivity onCreate initialized.")
        FirebaseApp.initializeApp(this)
        auth = FirebaseAuth.getInstance()
        logAllSharedPreferences(context = this)

        setContent {
            WordsUnlimitedTheme {
                val isLoggedIn = remember { mutableStateOf(auth.currentUser != null) }
                val prefs = remember { getSharedPreferences("WordleData", MODE_PRIVATE) }
                var userLevel by remember { mutableIntStateOf(prefs.getInt("UserLevel", 1)) }


                // Fetch user level from Firestore if logged in
                LaunchedEffect(isLoggedIn.value) {
                    val user = auth.currentUser
                    if (user != null) {
                        logDebug("User is logged in (UID: ${user.uid}), fetching stats...")
                        FirebaseFirestore.getInstance()
                            .collection("users_stats")
                            .document(user.uid)
                            .get()
                            .addOnSuccessListener { doc ->
                                val level = doc.getLong("level")?.toInt()
                                level?.let {
                                    userLevel = it
                                    prefs.edit { putInt("UserLevel", it) }
                                    logDebug("Fetched user level: $userLevel")
                                }
                            }
                    } else {
                        logDebug("User is not logged in.")
                    }
                }

                WordsUnlimited(
                    isLoggedIn = isLoggedIn.value,
                    userLevel = userLevel,
                    onSyncClick = {
                        logDebug("Sync/Login button clicked.")
                        startGoogleLogin()
                    },
                    onGameEnd = { isWin, points, word, currentRow ->
                        logDebug("Game Ended. Win: $isWin, Points: $points, Word: $word, Tries: $currentRow, UserLevel: $userLevel")
                        userLevel++
                        prefs.edit { putInt("UserLevel", userLevel) }
                        logDebug("UserLevel Incremented to: $userLevel")
                        syncStatsToFirebase(isWin, points, word, currentRow)
                    }
                )
            }
        }
    }

    private fun logDebug(message: String) {
        Log.d("WordsUnlimited", message)
    }


    fun logAllSharedPreferences(context: Context) {
        // 1. Open your specific SharedPreferences file
        val prefs = context.getSharedPreferences("WordleData", Context.MODE_PRIVATE)

        // 2. Get the map of all key-value pairs
        val allEntries: Map<String, *> = prefs.all

        // 3. Check if it's empty
        if (allEntries.isEmpty()) {
            Log.d("PrefsDebug", "SharedPreferences is completely empty.")
            return
        }

        // 4. Loop through and log every single entry
        Log.d("PrefsDebug", "=== START SHARED PREFERENCES DUMP ===")
        for ((key, value) in allEntries) {
            Log.d("PrefsDebug", "Key: '$key' | Value: '$value' | Type: ${value?.javaClass?.simpleName}")
        }
        Log.d("PrefsDebug", "=== END SHARED PREFERENCES DUMP ===")
    }

    private fun startGoogleLogin() {
        logDebug("Starting Google Login flow...")
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        val googleSignInClient = GoogleSignIn.getClient(this, gso)
        googleSignInLauncher.launch(googleSignInClient.signInIntent)
    }

    private fun firebaseAuthWithGoogle(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        auth.signInWithCredential(credential)
            .addOnCompleteListener(this) { task ->
                if (task.isSuccessful) {
                    logDebug("Firebase Auth with Google successful. Recreating activity.")
                    recreate()
                } else {
                    logDebug("Firebase Auth with Google failed.")
                    Toast.makeText(this, "Authentication Failed.", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun getPlayerId(): String {
        val prefs = getSharedPreferences("WordleData", MODE_PRIVATE)
        var id = prefs.getString("PlayerId", null)
        if (id == null) {
            id = UUID.randomUUID().toString()
            prefs.edit { putString("PlayerId", id) }
            logDebug("Generated new anonymous Player ID: $id")
        }
        return id
    }

    /**
     * Synchronizes game statistics to Firebase Firestore for both the player and the specific word.
     *
     * This function updates two collections:
     * 1. `users_stats`: Increments total games, score, and wins/losses/level for the player.
     * 2. `word_stats`: Tracks global performance data for the specific word, including
     *    win/loss ratios and the specific row (tier) where the word was successfully guessed.
     *
     * @param isWin Boolean indicating if the player successfully guessed the word.
     * @param scoreEarned The number of points awarded to the player for this session.
     * @param targetWord The 5-letter word that was being played.
     * @param currentRow The 1-based index of the row where the game ended (used for tier win stats).
     */


    private fun syncStatsToFirebase(
        isWin: Boolean,
        scoreEarned: Int,
        targetWord: String,
        currentRow: Int,
    ) {
        val db = FirebaseFirestore.getInstance()
        val playerId = auth.currentUser?.uid ?: getPlayerId()
        if (targetWord.isBlank()) return

        logDebug("Syncing stats to Firebase for player: $playerId, word: $targetWord")

        // 1. Update Player Stats
        val userRef = db.collection("users_stats").document(playerId)
        val playerUpdates = hashMapOf<String, Any>(
            "gamesPlayed" to FieldValue.increment(1),
            "totalScore" to FieldValue.increment(scoreEarned.toLong()),
            "wordsPlayed" to FieldValue.arrayUnion(targetWord),
            "level" to FieldValue.increment(1) // Level increments unconditionally on game end
        )

        if (isWin) {
            playerUpdates["wins"] = FieldValue.increment(1)
        } else {
            playerUpdates["losses"] = FieldValue.increment(1)
        }
        userRef.set(playerUpdates, SetOptions.merge())

        // 2. Transaction for Word Stats (Read, Compare, Update)
        val wordRef = db.collection("word_stats").document(targetWord)

        db.runTransaction { transaction ->
            val snapshot = transaction.get(wordRef)

            // Extract current records (default to worst-case scenarios if the word is new)
            val currentHighestScore = snapshot.getLong("highestScore") ?: 0L
            val currentLeastAttempts = snapshot.getLong("leastAttempts") ?: 7L

            val wordUpdates = hashMapOf<String, Any>()
            wordUpdates["totalPlays"] = FieldValue.increment(1)

            // Mutable map to hold the final latest state for SharedPreferences
            val latestLocalData = mutableMapOf<String, Any>(
                "highestScore" to currentHighestScore,
                "scoreHolder" to (snapshot.getString("scoreHolder") ?: ""),
                "leastAttempts" to currentLeastAttempts,
                "attemptsHolder" to (snapshot.getString("attemptsHolder") ?: "")
            )

            if (isWin) {
                // Log the attempt distribution (e.g., tries_1, tries_2)
                wordUpdates["tries_$currentRow"] = FieldValue.increment(1)

                // Check and update Highest Score
                if (scoreEarned > currentHighestScore) {
                    wordUpdates["highestScore"] = scoreEarned.toLong()
                    wordUpdates["scoreHolder"] = playerId
                    latestLocalData["highestScore"] = scoreEarned.toLong()
                    latestLocalData["scoreHolder"] = playerId
                }
                
                // Check and update Least Attempts
                if (currentRow < currentLeastAttempts) {
                    wordUpdates["leastAttempts"] = currentRow.toLong()
                    wordUpdates["attemptsHolder"] = playerId
                    latestLocalData["leastAttempts"] = currentRow.toLong()
                    latestLocalData["attemptsHolder"] = playerId
                }
            } else {
                wordUpdates["fails"] = FieldValue.increment(1)
            }

            // Apply the updates to Firestore
            transaction.set(wordRef, wordUpdates, SetOptions.merge())

            // Return the locally calculated latest data to the success listener
            latestLocalData
        }.addOnSuccessListener { latestData ->
            // 3. Save a copy of the latest records to SharedPreferences
            latestData?.let {
                saveWordStatsToPrefs(this@MainActivity, targetWord, it)
            }
            logDebug("Successfully synced and stored local prefs for: $targetWord")
        }.addOnFailureListener { e ->
            logDebug("Transaction failed for word stats: ${e.message}")
        }
    }

    private fun saveWordStatsToPrefs(context: Context, word: String, stats: Map<String, Any>) {
        val sharedPref = context.getSharedPreferences("GameStatsPrefs", Context.MODE_PRIVATE)
        sharedPref.edit {
            putLong("${word}_highestScore", stats["highestScore"] as? Long ?: 0L)
            putString("${word}_scoreHolder", stats["scoreHolder"] as? String ?: "")

            val bestTime = stats["bestTime"] as? Long ?: Long.MAX_VALUE
            if (bestTime != Long.MAX_VALUE) {
                putLong("${word}_bestTime", bestTime)
            }
            putString("${word}_timeHolder", stats["timeHolder"] as? String ?: "")

            val leastAttempts = stats["leastAttempts"] as? Long ?: 7L
            if (leastAttempts != 7L) {
                putLong("${word}_leastAttempts", leastAttempts)
            }
            putString("${word}_attemptsHolder", stats["attemptsHolder"] as? String ?: "")

        }
    }




/**
 * The core game UI and logic engine.
 * Handles the grid state, keyboard input, dictionary loading, and word evaluation.
 */
@Composable
fun WordsUnlimited(
    isLoggedIn: Boolean,
    userLevel: Int,
    onSyncClick: () -> Unit,
    onGameEnd: (isWin: Boolean, score: Int, word: String, currentRow: Int) -> Unit
) {
    val context = LocalContext.current

    // Game State Variables
    var currentGuess by remember { mutableStateOf("") }
    var currentRow by remember { mutableIntStateOf(0) }
    var isGameOver by remember { mutableStateOf(false) }
    var lastWordPlayed by remember { mutableStateOf("") }

    var pointsScored by remember { mutableIntStateOf(0) }
    var showHowToPlay by remember { mutableStateOf(false) }
    var showScoreboard by remember { mutableStateOf(false) }

    // Dictionary State
    var validGuesses by remember { mutableStateOf(setOf<String>()) }
    var targetWord by remember { mutableStateOf("") }
    var currentWord by remember { mutableStateOf("") }

    // Visual State
    val gridColors = remember {
        mutableStateListOf<List<Color>>().apply {
            repeat(6) { add(List(5) { WordleColors.gridEmpty }) }
        }
    }
    val keyColors = remember { mutableStateMapOf<Char, Color>() }
    val guessHistory = remember { mutableStateListOf("", "", "", "", "", "") }

    // Initialization: Load dictionaries and pick a word
    LaunchedEffect(Unit, userLevel) {
        try {
            logDebug("Loading word dictionaries...")
            val guesses = mutableSetOf<String>()
            context.assets.open("guesses.csv").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val word = line.filter { it.isLetter() }.uppercase()
                    if (word.length == 5) guesses.add(word)
                }
            }
            validGuesses = guesses

            val solutionsJson = context.assets.open("solutions_level.json").bufferedReader().use { it.readText() }
            val solutionArray = JSONArray(solutionsJson)
            for (i in 0 until solutionArray.length()) {
                val levelObject = solutionArray.getJSONObject(i)
                if (levelObject.getInt("Level") == userLevel) {
                    targetWord = levelObject.getString("Word").uppercase()
                    if (i > 0) {
                        val prevLevelObj = solutionArray.getJSONObject(i - 1)
                        currentWord = prevLevelObj.getString("Word").uppercase()
                    }
                    break
                }
            }
            logDebug("New Word : $targetWord")

            // --- SESSION RESTORATION LOGIC ---
            val prefs = context.getSharedPreferences("WordleData", Context.MODE_PRIVATE)
            val gameIsOver = prefs.getBoolean("isGameOver", true)

            if (!gameIsOver) {
                val playedWordsStr = prefs.getString("CurrentGameSession", "") ?: ""
                if (playedWordsStr.isNotEmpty()) {
                    val playedWordsList = playedWordsStr.split(",")
                    var restoredRowIndex = 0

                    playedWordsList.forEach { savedGuess ->
                        if (restoredRowIndex >= 6) return@forEach // Failsafe

                        logDebug("Restoring previous guess: $savedGuess at row $restoredRowIndex")
                        guessHistory[restoredRowIndex] = savedGuess

                        val colors = mutableListOf(
                            WordleColors.absentGray, WordleColors.absentGray, WordleColors.absentGray,
                            WordleColors.absentGray, WordleColors.absentGray
                        )
                        val targetCharCount = targetWord.groupingBy { it }.eachCount().toMutableMap()

                        // Pass 1: Find Exact Matches (Greens)
                        for (i in 0..4) {
                            if (savedGuess[i] == targetWord[i]) {
                                colors[i] = WordleColors.correctGreen
                                targetCharCount[savedGuess[i]] = targetCharCount[savedGuess[i]]!! - 1
                            }
                        }

                        // Pass 2: Find Partial Matches (Yellows)
                        for (i in 0..4) {
                            if (colors[i] == WordleColors.absentGray) {
                                if (targetWord.contains(savedGuess[i]) && targetCharCount[savedGuess[i]]!! > 0) {
                                    colors[i] = WordleColors.presentYellow
                                    targetCharCount[savedGuess[i]] = targetCharCount[savedGuess[i]]!! - 1
                                }
                            }
                        }

                        // Apply restored colors to the grid state
                        gridColors[restoredRowIndex] = colors

                        // Apply restored colors to the keyboard state
                        for (i in 0..4) {
                            val char = savedGuess[i]
                            val color = colors[i]
                            val existingColor = keyColors[char]

                            if (existingColor == null || existingColor == WordleColors.keyDefault ||
                                (existingColor == WordleColors.presentYellow && color == WordleColors.correctGreen)) {
                                keyColors[char] = color
                            }
                        }
                        restoredRowIndex++
                    }

                    // Crucial: Update the current row so the user starts typing on the next blank line
                    currentRow = restoredRowIndex
                }
            }

            logDebug("Dictionaries loaded. Target word selected: $targetWord")
        } catch (e: Exception) {
            logDebug("Failed to load word assets: ${e.message}")
        }
    }

    fun resetGame() {
        logDebug("Resetting game board...Step 1 : Get Last Game Status")
//        val prefs = context.getSharedPreferences("WordleData", MODE_PRIVATE)
//        var isWin = prefs.getBoolean("LastGameIsWin",false)
//        var userLevel = prefs.getInt("UserLevel",1)
//        logDebug("GOT RESULTS : isWin : $isWin userLevel: $userLevel")
//        if(isWin){prefs.edit { putInt("UserLevel", userLevel++) }}
        logDebug("Resetting game board...Step 1 : Get Last Game Status")
        isGameOver = false
        currentGuess = ""
        currentRow = 0
        keyColors.clear()
        repeat(6) { i -> gridColors[i] = List(5) { WordleColors.gridEmpty } }
        repeat(6) { i -> guessHistory[i] = "" }
        logDebug("New target word selected: $targetWord")
    }

    fun clearCurrentGameSession() {
        val prefs = context.getSharedPreferences("WordleData", Context.MODE_PRIVATE)
        prefs.edit {
            remove("CurrentGameSession")
            putBoolean("isGameOver", true)
        }
        logDebug("Played words list has been completely cleared!")
    }

    fun addWordCurrentGameSession(wordToSave: String) {
        val prefs = context.getSharedPreferences("WordleData", Context.MODE_PRIVATE)
        // Retrieve the current comma-separated list of words
        val playedWordsStr = prefs.getString("CurrentGameSession", "") ?: ""
        // Append the new word
        val newList = if (playedWordsStr.isEmpty()) wordToSave else "$playedWordsStr,$wordToSave"

        prefs.edit {
            putString("CurrentGameSession", newList)
            putBoolean("isGameOver", false)
        }
        logDebug("Saved '$wordToSave' to SharedPreferences. Played words: $newList")
    }






    /**
     * Evaluates the current guess against the target word.
     * Applies coloring logic (Green, Yellow, Gray) to the grid and keyboard.
     */
    fun evaluateGuess() {
        logDebug("=== STARTING EVALUATION ===")
        logDebug("Current Guess: '$currentGuess' | Target Word: '$targetWord' | Row: $currentRow")

        if (currentGuess.length != 5) {
            logDebug("Evaluation aborted: Guess length is ${currentGuess.length}, requires 5.")
            return
        }

        if (!validGuesses.contains(currentGuess)) {
            logDebug("Evaluation aborted: '$currentGuess' is not in the valid dictionary list.")
            Toast.makeText(context, "Not in word list", Toast.LENGTH_SHORT).show()
            return
        }

        val colors = mutableListOf(
            WordleColors.absentGray, WordleColors.absentGray, WordleColors.absentGray,
            WordleColors.absentGray, WordleColors.absentGray
        )

        // Track how many times each character appears in the target word
        // This is crucial for handling duplicate letters properly (e.g. guessing "APPLE" when target is "PAPER")
        val targetCharCount = targetWord.groupingBy { it }.eachCount().toMutableMap()
        logDebug("Initial Target Char Counts: $targetCharCount")
        addWordCurrentGameSession(currentGuess)
        // Pass 1: Find Exact Matches (Greens)
        logDebug("--- Pass 1: Checking Exact Matches (Greens) ---")
        for (i in 0..4) {
            if (currentGuess[i] == targetWord[i]) {
                colors[i] = WordleColors.correctGreen
                targetCharCount[currentGuess[i]] = targetCharCount[currentGuess[i]]!! - 1
                logDebug("Index $i: '${currentGuess[i]}' -> Exact match! Marked GREEN. (Remaining available in target: ${targetCharCount[currentGuess[i]]})")
            }
        }

        // Pass 2: Find Partial Matches (Yellows)
        logDebug("--- Pass 2: Checking Partial Matches (Yellows) ---")
        for (i in 0..4) {
            // Only process if it wasn't already marked Green
            if (colors[i] == WordleColors.absentGray) {
                if (targetWord.contains(currentGuess[i]) && targetCharCount[currentGuess[i]]!! > 0) {
                    colors[i] = WordleColors.presentYellow
                    targetCharCount[currentGuess[i]] = targetCharCount[currentGuess[i]]!! - 1
                    logDebug("Index $i: '${currentGuess[i]}' -> Wrong spot match! Marked YELLOW. (Remaining available in target: ${targetCharCount[currentGuess[i]]})")
                } else {
                    logDebug("Index $i: '${currentGuess[i]}' -> Not in word or exhausted. Marked GRAY.")
                }
            }
        }

        // Apply colors to grid
        gridColors[currentRow] = colors
        guessHistory[currentRow] = currentGuess
        logDebug("Final Grid Colors for Row $currentRow calculated.")

        // Apply colors to keyboard
        logDebug("--- Pass 3: Updating Keyboard Colors ---")
        for (i in 0..4) {
            val char = currentGuess[i]
            val color = colors[i]
            val existingColor = keyColors[char]

            // Only upgrade keyboard colors (e.g., Default -> Gray -> Yellow -> Green)
            if (existingColor == null || existingColor == WordleColors.keyDefault || (existingColor == WordleColors.presentYellow && color == WordleColors.correctGreen)) {
                keyColors[char] = color
                logDebug("Keyboard Key '$char' updated to new color.")
            } else {
                logDebug("Keyboard Key '$char' kept its existing color priority.")
            }
        }

        // Check Win/Loss conditions
        if (currentGuess == targetWord) {
            lastWordPlayed = targetWord
            logDebug("=== EVALUATION RESULT: WIN ===")
            isGameOver = true
            pointsScored = (6 - currentRow) * 100
            if(currentRow == 0){pointsScored += 400}
            clearCurrentGameSession()
            onGameEnd(true, pointsScored, targetWord, currentRow + 1)
        } else if (currentRow == 5) {
            logDebug("=== EVALUATION RESULT: LOSS (Exhausted all rows) ===")
            lastWordPlayed = targetWord
            isGameOver = true
            pointsScored = 0
            clearCurrentGameSession()
            onGameEnd(false, 0, targetWord, 6)
        } else {
            currentRow++
            currentGuess = ""
            logDebug("=== EVALUATION RESULT: NEXT ROW ($currentRow) ===")
        }
    }

    // UI Layout
    Scaffold(
        topBar = {
            WordleHeader(
                isLoggedIn = isLoggedIn,
                gameTier = userLevel,
                onMenuClick = {
                    logDebug("Scoreboard menu clicked.")
                    showScoreboard = true
                },
                onHelpClick = {
                    logDebug("Help menu clicked.")
                    showHowToPlay = true
                },
                onSyncClick = onSyncClick
            )
        },
        containerColor = WordleColors.bgDark
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Main Game Grid
            Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(6) { rowIdx ->
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(horizontal = 20.dp)) {
                        repeat(5) { colIdx ->
                            val letter = if (rowIdx == currentRow) {
                                if (colIdx < currentGuess.length) currentGuess[colIdx].toString() else ""
                            } else {
                                if (colIdx < guessHistory[rowIdx].length) guessHistory[rowIdx][colIdx].toString() else ""
                            }
                            GridTile(letter, gridColors[rowIdx][colIdx])
                        }
                    }
                }
            }

            // Interactive Keyboard
            WordleKeyboard(
                keyColors = keyColors,
                isLoggedIn = isLoggedIn,
                isGameOver = isGameOver,
                onKey = {
                    logDebug("Keyboard pressed: '$it'")
                    if (currentGuess.length < 5) {
                        currentGuess += it
                        logDebug("Current guess updated to: '$currentGuess'")
                    } else {
                        logDebug("Current guess is full (5 letters). Ignoring input '$it'")
                    }
                },
                onDelete = {
                    logDebug("Keyboard pressed: '⌫' (Delete)")
                    if (currentGuess.isNotEmpty()) {
                        currentGuess = currentGuess.dropLast(1)
                        logDebug("Current guess updated to: '$currentGuess'")
                    } else {
                        logDebug("Current guess is already empty. Ignoring delete.")
                    }
                },
                onEnter = {
                    logDebug("Keyboard pressed: 'ENTER'")
                    evaluateGuess()
                }
            )
        }
    }

    // Dialog Overlays
    if (showHowToPlay) HowToPlayDialog { showHowToPlay = false }
    if (showScoreboard) ScoreboardDialog(isLoggedIn) { showScoreboard = false }
    if (isGameOver) {
        GameResultsDialog(
            context = context,
            targetWord = lastWordPlayed,
            pointsScored = pointsScored,
            isWin = currentGuess == targetWord,
            userLevel = userLevel ,
            currentRow = currentRow + 1,
            gridColors = gridColors,
            onPlayNext = { resetGame() }
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun WordlePreview() {
    WordsUnlimitedTheme {
        WordsUnlimited(false, 1, {}, { _, _, _, _ -> })
    }
}
}