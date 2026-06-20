package com.sami.wordsunlimited

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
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
import java.util.UUID

/**
 * Central log tag used throughout the app.
 *
 * Why it is used:
 * - Makes Logcat filtering easier.
 * - Keeps logging consistent across the whole file.
 */
private const val TAG = "WordsUnlimited"

/**
 * --- THEME & CONSTANTS ---
 *
 * Holds all UI colors used by the Wordle-style interface.
 *
 * Why it is used:
 * - Keeps color definitions centralized.
 * - Avoids hardcoding color values throughout composables.
 * - Makes theme changes easier and safer.
 */
object WordleColors {
    val bgDark = Color.Black
    val gridEmpty = Color.Black
    val gridBorder = Color(0xFF3A3A3C)
    val keyDefault = Color(0xFF818384)
    val correctGreen = Color(0xFF538D4E)
    val presentYellow = Color(0xFFB59F3B)
    val absentGray = Color(0xFF3A3A3C)
    val textColor = Color(0xFFD7DADC)
    val dialogBg = Color(0xFF272729)
    val pitchBlack = Color(0xFF121213)
    val activeBorder = Color(0xFF565758)
}

/**
 * MainActivity is the app entry point.
 *
 * Responsibilities:
 * - Initializes Firebase.
 * - Handles Google Sign-In flow.
 * - Loads local and remote user data.
 * - Hosts the top-level Compose UI.
 *
 * Why it is used:
 * - Acts as the Android lifecycle owner.
 * - Bridges platform APIs (Firebase/Auth/Activity Result APIs) with Compose UI.
 */
class MainActivity : ComponentActivity() {

    private lateinit var auth: FirebaseAuth

    /**
     * Handles the result of the Google Sign-In activity.
     *
     * Why it is used:
     * - Launching Google Sign-In returns asynchronously.
     * - This callback receives the result and converts it into Firebase authentication.
     *
     * Debugging:
     * - Logs success, cancellation, and auth errors.
     */
    private val googleSignInLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            Log.d(TAG, "Google Sign-In activity returned. resultCode=${result.resultCode}")

            if (result.resultCode == RESULT_OK) {
                val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                try {
                    val account = task.getResult(ApiException::class.java)!!
                    Log.i(TAG, "Google account selected: email=${account.email}, id=${account.id}")
                    firebaseAuthWithGoogle(account.idToken!!)
                } catch (e: ApiException) {
                    Log.e(TAG, "Google Sign-In failed with statusCode=${e.statusCode}", e)
                    Toast.makeText(this, "Google Auth Error: ${e.statusCode}", Toast.LENGTH_LONG).show()
                }
            } else {
                Log.w(TAG, "Google Sign-In cancelled by user or interrupted.")
                Toast.makeText(this, "Sign In Cancelled", Toast.LENGTH_SHORT).show()
            }
        }

    /**
     * Android lifecycle callback called when the activity is created.
     *
     * Why it is used:
     * - Initializes Firebase and authentication.
     * - Sets the Compose content tree.
     * - Loads local user level and attempts to sync with Firestore if signed in.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Log.i(TAG, "MainActivity.onCreate called")

        FirebaseApp.initializeApp(this)
        auth = FirebaseAuth.getInstance()

        Log.d(TAG, "Firebase initialized. currentUser=${auth.currentUser?.uid}")

        setContent {
            WordsUnlimitedTheme {
                val isLoggedIn = remember { mutableStateOf(auth.currentUser != null) }

                val prefs = remember { getSharedPreferences("WordleData", MODE_PRIVATE) }
                var userLevel by remember { mutableIntStateOf(prefs.getInt("UserLevel", 1)) }

                /**
                 * Syncs level from Firestore whenever login state changes.
                 *
                 * Why it is used:
                 * - Ensures the UI reflects the latest cloud-backed player level.
                 * - Falls back to shared preferences for offline/local persistence.
                 */
                LaunchedEffect(isLoggedIn.value) {
                    Log.d(TAG, "Login state changed. isLoggedIn=${isLoggedIn.value}")

                    val user = auth.currentUser
                    if (user != null) {
                        FirebaseFirestore.getInstance()
                            .collection("users_stats")
                            .document(user.uid)
                            .get()
                            .addOnSuccessListener { doc ->
                                val level = doc.getLong("level")?.toInt()
                                Log.d(TAG, "Fetched level from Firestore: level=$level for uid=${user.uid}")

                                level?.let {
                                    userLevel = it
                                    prefs.edit().putInt("UserLevel", it).apply()
                                }
                            }
                            .addOnFailureListener { e ->
                                Log.e(TAG, "Failed to fetch user level from Firestore", e)
                            }
                    }
                }

                WordsUnlimited(
                    isLoggedIn = isLoggedIn.value,
                    userLevel = userLevel,
                    onSyncClick = {
                        Log.d(TAG, "Sync button clicked")
                        startGoogleLogin()
                    },
                    onGameEnd = { isWin, points, word, currentRow ->
                        Log.i(
                            TAG,
                            "Game ended. isWin=$isWin, points=$points, word=$word, currentRow=$currentRow"
                        )

                        if (isWin) {
                            userLevel++
                            prefs.edit().putInt("UserLevel", userLevel).apply()
                            Log.d(TAG, "Local level incremented after win. New level=$userLevel")
                        }

                        syncStatsToFirebase(isWin, points, word, currentRow)
                    }
                )
            }
        }
    }

    /**
     * Starts the Google Sign-In flow.
     *
     * Why it is used:
     * - Creates Google Sign-In options.
     * - Requests an ID token needed for Firebase authentication.
     * - Launches the Google account picker UI.
     */
    private fun startGoogleLogin() {
        Log.d(TAG, "Starting Google Sign-In flow")

        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()

        val googleSignInClient = GoogleSignIn.getClient(this, gso)
        googleSignInLauncher.launch(googleSignInClient.signInIntent)
    }

    /**
     * Exchanges a Google ID token for a Firebase credential and signs the user in.
     *
     * Why it is used:
     * - Firebase authentication requires a Firebase credential.
     * - Google provides an ID token that is converted into that credential.
     */
    private fun firebaseAuthWithGoogle(idToken: String) {
        Log.d(TAG, "Authenticating with Firebase using Google ID token")

        val credential = GoogleAuthProvider.getCredential(idToken, null)
        auth.signInWithCredential(credential)
            .addOnCompleteListener(this) { task ->
                if (task.isSuccessful) {
                    Log.i(TAG, "Firebase authentication successful. uid=${auth.currentUser?.uid}")
                    Toast.makeText(this, "Welcome! Stats are now syncing.", Toast.LENGTH_SHORT).show()
                    recreate()
                } else {
                    Log.e(TAG, "Firebase authentication failed", task.exception)
                    Toast.makeText(this, "Authentication Failed.", Toast.LENGTH_SHORT).show()
                }
            }
    }

    /**
     * Returns a persistent anonymous player ID stored locally.
     *
     * Why it is used:
     * - Allows guest users to have a stable identifier.
     * - Makes it possible to store stats even when a user is not signed in.
     */
    private fun getPlayerId(): String {
        val prefs = getSharedPreferences("WordleData", MODE_PRIVATE)
        var id = prefs.getString("PlayerId", null)

        if (id == null) {
            id = UUID.randomUUID().toString()
            prefs.edit().putString("PlayerId", id).apply()
            Log.i(TAG, "Generated new local PlayerId=$id")
        } else {
            Log.d(TAG, "Using existing local PlayerId=$id")
        }

        return id
    }

    /**
     * Syncs completed game results to Firebase.
     *
     * Parameters:
     * - isWin: whether the player won the round.
     * - scoreEarned: points earned in the round.
     * - targetWord: the solution word for the round.
     * - currentRow: which attempt the user finished on.
     *
     * Why it is used:
     * - Updates per-player statistics.
     * - Updates global word-level analytics.
     * - Tracks tier-based win distribution for each word.
     */
    private fun syncStatsToFirebase(
        isWin: Boolean,
        scoreEarned: Int,
        targetWord: String,
        currentRow: Int
    ) {
        val db = FirebaseFirestore.getInstance()
        val playerId = auth.currentUser?.uid ?: getPlayerId()

        if (targetWord.isBlank()) {
            Log.w(TAG, "syncStatsToFirebase skipped because targetWord is blank")
            return
        }

        Log.i(
            TAG,
            "Syncing game stats. playerId=$playerId, isWin=$isWin, scoreEarned=$scoreEarned, targetWord=$targetWord, currentRow=$currentRow"
        )

        // 1. Update player statistics.
        val userRef = db.collection("users_stats").document(playerId)
        val playerUpdates = hashMapOf<String, Any>(
            "gamesPlayed" to FieldValue.increment(1),
            "totalScore" to FieldValue.increment(scoreEarned.toLong()),
            "wordsPlayed" to FieldValue.arrayUnion(targetWord),
        )

        if (isWin) {
            playerUpdates["wins"] = FieldValue.increment(1)
            playerUpdates["level"] = FieldValue.increment(1)
        } else {
            playerUpdates["losses"] = FieldValue.increment(1)
        }

        userRef.set(playerUpdates, SetOptions.merge())
            .addOnSuccessListener {
                Log.d(TAG, "Player stats synced successfully for playerId=$playerId")
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to sync player stats for playerId=$playerId", e)
            }

        // 2. Update global statistics for the specific target word.
        val wordRef = db.collection("word_stats").document(targetWord)
        val wordUpdates = hashMapOf<String, Any>(
            "timesPlayedGlobally" to FieldValue.increment(1)
        )

        if (isWin) {
            wordUpdates["globalWins"] = FieldValue.increment(1)
            wordUpdates["tierWins.$currentRow"] = FieldValue.increment(1)
        } else {
            wordUpdates["globalLosses"] = FieldValue.increment(1)
        }

        wordRef.set(wordUpdates, SetOptions.merge())
            .addOnSuccessListener {
                Log.d(TAG, "Word stats synced successfully for word=$targetWord")
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to sync word stats for word=$targetWord", e)
            }
    }
}

/**
 * Main game composable.
 *
 * Responsibilities:
 * - Holds the core game state.
 * - Loads word data from assets.
 * - Evaluates guesses.
 * - Displays the board, keyboard, dialogs, and end-game stats.
 *
 * Why it is used:
 * - This is the primary screen of the application.
 * - It centralizes state and renders the full gameplay UI.
 */
@Composable
fun WordsUnlimited(
    isLoggedIn: Boolean,
    userLevel: Int,
    onSyncClick: () -> Unit,
    onGameEnd: (isWin: Boolean, score: Int, word: String, currentRow: Int) -> Unit
) {
    val context = LocalContext.current

    // Core game state.
    var currentGuess by remember { mutableStateOf("") }
    var currentRow by remember { mutableIntStateOf(0) }
    var isGameOver by remember { mutableStateOf(false) }
    var gameOverMessage by remember { mutableStateOf("") }
    var startTimeMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var timeTakenToSolve by remember { mutableStateOf(0L) }
    var pointsScored by remember { mutableIntStateOf(0) }

    // Dialog visibility state.
    var showHowToPlay by remember { mutableStateOf(false) }
    var showScoreboard by remember { mutableStateOf(false) }

    // Dictionary and target word state.
    var validGuesses by remember { mutableStateOf(setOf<String>()) }
    var validSolutions by remember { mutableStateOf(listOf<String>()) }
    var targetWord by remember { mutableStateOf("") }

    // Grid and keyboard state.
    val gridColors = remember {
        mutableStateListOf<List<Color>>().apply {
            repeat(6) { add(List(5) { WordleColors.gridEmpty }) }
        }
    }
    val keyColors = remember { mutableStateMapOf<Char, Color>() }
    val guessHistory = remember { mutableStateListOf("", "", "", "", "", "") }

    /**
     * Loads solution and guess dictionaries from assets.
     *
     * Why it is used:
     * - Separates valid answer words from valid guess words.
     * - Randomly selects a target word that has not been played yet if possible.
     */
    LaunchedEffect(Unit) {
        try {
            Log.d(TAG, "Loading words from assets")

            val solutions = mutableListOf<String>()
            val guesses = mutableSetOf<String>()

            context.assets.open("solutions.csv").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val word = line.filter { it.isLetter() }.uppercase()
                    if (word.length == 5) {
                        solutions.add(word)
                        guesses.add(word)
                    }
                }
            }

            context.assets.open("guesses.csv").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val word = line.filter { it.isLetter() }.uppercase()
                    if (word.length == 5) guesses.add(word)
                }
            }

            validSolutions = solutions
            validGuesses = guesses

            Log.i(
                TAG,
                "Loaded dictionaries successfully. solutions=${solutions.size}, guesses=${guesses.size}"
            )

            val prefs = context.getSharedPreferences("WordleData", Context.MODE_PRIVATE)
            val playedWords = prefs.getStringSet("PlayedWordsList", setOf()) ?: setOf()
            val unplayed = solutions.filter { !playedWords.contains(it) }

            targetWord = if (unplayed.isNotEmpty()) unplayed.random() else solutions.random()
            Log.i(TAG, "Selected targetWord=$targetWord")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load word assets", e)
        }
    }

    /**
     * Placeholder function for future level-based word selection.
     *
     * Why it is used:
     * - Intended to support difficulty progression by user level.
     * - Currently incomplete and unused.
     */
    fun getTargetWord(userLevel: Int) {
        Log.d(TAG, "getTargetWord called for userLevel=$userLevel")
        val db = FirebaseFirestore.getInstance()
        Log.d(TAG, "Firestore reference created for future target word lookup: $db")
    }

    /**
     * Resets all gameplay state for a new round.
     *
     * Why it is used:
     * - Clears board, keyboard, guess, and timer state.
     * - Chooses a fresh target word.
     */
    fun resetGame() {
        Log.i(TAG, "Resetting game")

        isGameOver = false
        currentGuess = ""
        currentRow = 0
        keyColors.clear()

        repeat(6) { i -> gridColors[i] = List(5) { WordleColors.gridEmpty } }
        repeat(6) { i -> guessHistory[i] = "" }

        startTimeMillis = System.currentTimeMillis()

        val prefs = context.getSharedPreferences("WordleData", Context.MODE_PRIVATE)
        val playedWords = prefs.getStringSet("PlayedWordsList", setOf()) ?: setOf()
        val unplayed = validSolutions.filter { !playedWords.contains(it) }

        targetWord = if (unplayed.isNotEmpty()) unplayed.random() else validSolutions.random()
        Log.i(TAG, "New targetWord selected after reset: $targetWord")
    }

    /**
     * Evaluates the current guess against the target word.
     *
     * Why it is used:
     * - Validates guess length and dictionary presence.
     * - Applies Wordle coloring rules.
     * - Updates keyboard coloring.
     * - Determines win/loss state.
     * - Triggers persistence and stat sync on game completion.
     */
    fun evaluateGuess() {
        Log.d(TAG, "Evaluating guess='$currentGuess' at row=$currentRow targetWord=$targetWord")

        if (currentGuess.length != 5) {
            Log.w(TAG, "Guess rejected: not enough letters")
            Toast.makeText(context, "Not enough letters", Toast.LENGTH_SHORT).show()
            return
        }

        if (!validGuesses.contains(currentGuess)) {
            Log.w(TAG, "Guess rejected: word not in dictionary -> $currentGuess")
            Toast.makeText(context, "Not in word list", Toast.LENGTH_SHORT).show()
            return
        }

        guessHistory[currentRow] = currentGuess

        val targetArr = targetWord.toCharArray()
        val guessArr = currentGuess.toCharArray()
        val rowResult = MutableList(5) { WordleColors.absentGray }

        // Pass 1: mark correct letters in correct positions.
        for (i in 0..4) {
            if (guessArr[i] == targetArr[i]) {
                rowResult[i] = WordleColors.correctGreen
                targetArr[i] = '*'
                guessArr[i] = '_'
            }
        }

        // Pass 2: mark correct letters in wrong positions.
        for (i in 0..4) {
            if (guessArr[i] != '_') {
                val matchIdx = targetArr.indexOf(guessArr[i])
                if (matchIdx != -1) {
                    rowResult[i] = WordleColors.presentYellow
                    targetArr[matchIdx] = '*'
                }
            }
        }

        gridColors[currentRow] = rowResult
        Log.d(TAG, "Row result calculated: $rowResult")

        // Update the keyboard colors while preserving higher-priority colors.
        for (i in 0..4) {
            val char = currentGuess[i]
            val color = rowResult[i]
            val existing = keyColors[char]

            if (existing != WordleColors.correctGreen) {
                if (existing != WordleColors.presentYellow || color == WordleColors.correctGreen) {
                    keyColors[char] = color
                }
            }
        }

        // Determine win or loss.
        if (currentGuess == targetWord) {
            val points = 6000 - (currentRow * 1000)
            pointsScored = points
            timeTakenToSolve = System.currentTimeMillis() - startTimeMillis
            gameOverMessage = "Splendid!\n+$points pts"

            Log.i(
                TAG,
                "Player won. word=$targetWord, row=${currentRow + 1}, points=$points, timeTaken=$timeTakenToSolve"
            )

            updatePlayedWords(context, targetWord)
            onGameEnd(true, points, targetWord, currentRow + 1)
            isGameOver = true
        } else if (currentRow == 5) {
            pointsScored = 0
            gameOverMessage = "Game Over!\nWord was $targetWord"

            Log.i(TAG, "Player lost. word=$targetWord")

            updatePlayedWords(context, targetWord)
            onGameEnd(false, 0, targetWord, currentRow + 1)
            isGameOver = true
        } else {
            currentRow++
            currentGuess = ""
            Log.d(TAG, "Moving to next row. currentRow=$currentRow")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WordleColors.bgDark)
            .padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        WordleHeader(
            isLoggedIn = isLoggedIn,
            userLevel = userLevel,
            onMenuClick = {
                Log.d(TAG, "Menu clicked - opening scoreboard dialog")
                showScoreboard = true
            },
            onHelpClick = {
                Log.d(TAG, "Help clicked - opening how-to-play dialog")
                showHowToPlay = true
            },
            onSyncClick = onSyncClick
        )

        Spacer(modifier = Modifier.height(32.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 40.dp)
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(6) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    repeat(5) { col ->
                        val letter = when {
                            row == currentRow && col < currentGuess.length -> currentGuess[col].toString()
                            row < currentRow -> guessHistory[row][col].toString()
                            else -> ""
                        }
                        GridTile(letter, gridColors[row][col])
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        WordleKeyboard(
            keyColors = keyColors,
            isLoggedIn = isLoggedIn,
            isGameOver = isGameOver,
            onKey = {
                if (currentGuess.length < 5) {
                    currentGuess += it
                    Log.v(TAG, "Key pressed: $it -> currentGuess=$currentGuess")
                }
            },
            onDelete = {
                if (currentGuess.isNotEmpty()) {
                    currentGuess = currentGuess.dropLast(1)
                    Log.v(TAG, "Delete pressed -> currentGuess=$currentGuess")
                }
            },
            onEnter = { evaluateGuess() }
        )
    }

    if (showHowToPlay) HowToPlayDialog { showHowToPlay = false }
    if (showScoreboard) ScoreboardDialog(isLoggedIn) { showScoreboard = false }

    if (isGameOver) {
        Log.d(TAG, "Showing end-game dialog. gameOverMessage=$gameOverMessage")

        NYTStatsDialog(
            context = context,
            targetWord = targetWord,
            pointsScored = pointsScored,
            isWin = currentGuess == targetWord,
            userLevel = userLevel,
            currentRow = currentRow,
            timeTakenMillis = timeTakenToSolve,
            gridColors = gridColors,
            onPlayNext = { resetGame() }
        )
    }
}

/**
 * Header composable shown at the top of the game screen.
 *
 * Why it is used:
 * - Displays the app title.
 * - Exposes menu/help/sync actions.
 * - Displays the current user level.
 */
@Composable
fun WordleHeader(
    isLoggedIn: Boolean,
    userLevel: Int,
    onMenuClick: () -> Unit,
    onHelpClick: () -> Unit,
    onSyncClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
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

        HorizontalDivider(color = WordleColors.gridBorder, thickness = 1.dp)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Level $userLevel",
                color = WordleColors.textColor,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.SansSerif
            )
        }
    }
}

/**
 * Individual tile for the 5x6 letter grid.
 *
 * Why it is used:
 * - Encapsulates tile rendering.
 * - Dynamically changes border thickness and color depending on tile state.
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
 * Renders the on-screen keyboard.
 *
 * Why it is used:
 * - Provides input for letter selection, delete, and enter.
 * - Uses color feedback based on evaluated guesses.
 * - Disables itself when the game is over.
 */
@Composable
fun WordleKeyboard(
    keyColors: Map<Char, Color>,
    isLoggedIn: Boolean,
    isGameOver: Boolean,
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
                if (idx == 1) Spacer(Modifier.weight(0.5f))

                if (idx == 2) {
                    KeyboardKey("ENTER", WordleColors.keyDefault, Modifier.weight(1.5f), 12.sp) {
                        if (!isLoggedIn) {
                            Log.w(TAG, "Enter blocked because user is not logged in")
                            Toast.makeText(context, "Login required", Toast.LENGTH_SHORT).show()
                        } else {
                            onEnter()
                        }
                    }
                }

                rowChars.forEach { char ->
                    KeyboardKey(
                        text = char.toString(),
                        bgColor = keyColors[char] ?: WordleColors.keyDefault,
                        modifier = Modifier.weight(1f)
                    ) {
                        onKey(char)
                    }
                }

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
 * Reusable keyboard key composable.
 *
 * Why it is used:
 * - Avoids repeating key UI logic.
 * - Supports different sizes for ENTER and DELETE keys.
 */
@Composable
fun KeyboardKey(
    text: String,
    bgColor: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 14.sp,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(58.dp)
            .background(bgColor, RoundedCornerShape(4.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = fontSize)
    }
}

/**
 * Help dialog explaining gameplay rules and scoring.
 *
 * Why it is used:
 * - Introduces new users to the game.
 * - Explains color meanings and scoring system.
 */
@Composable
fun HowToPlayDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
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
                        PointRow("1st Try:", "6,000 pts")
                        PointRow("2nd Try:", "5,000 pts")
                        PointRow("3rd Try:", "4,000 pts")
                        PointRow("4th Try:", "3,000 pts")
                        PointRow("5th Try:", "2,000 pts")
                        PointRow("6th Try:", "1,000 pts")
                    }
                }

                Spacer(Modifier.height(24.dp))

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(WordleColors.correctGreen),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Got it!", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Scoreboard dialog for viewing player stats.
 *
 * Why it is used:
 * - Reads personal stats from Firestore for signed-in users.
 * - Provides a centralized stats summary screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoreboardDialog(isLoggedIn: Boolean, onDismiss: () -> Unit) {
    var stats by remember { mutableStateOf<UserStats?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        Log.d(TAG, "Opening ScoreboardDialog")

        val user = FirebaseAuth.getInstance().currentUser
        if (user != null) {
            FirebaseFirestore.getInstance().collection("users_stats").document(user.uid).get()
                .addOnSuccessListener { doc ->
                    stats = UserStats(
                        played = doc.getLong("gamesPlayed") ?: 0,
                        wins = doc.getLong("wins") ?: 0,
                        losses = doc.getLong("losses") ?: 0,
                        score = doc.getLong("totalScore") ?: 0,
                        level = doc.getLong("level") ?: 1
                    )
                    isLoading = false
                    Log.d(TAG, "Loaded scoreboard stats for uid=${user.uid}: $stats")
                }
                .addOnFailureListener { e ->
                    isLoading = false
                    Log.e(TAG, "Failed to load scoreboard stats", e)
                }
        } else {
            isLoading = false
            Log.d(TAG, "No signed-in user. Scoreboard will show sign-in prompt.")
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(colors = CardDefaults.cardColors(WordleColors.dialogBg), shape = RoundedCornerShape(12.dp)) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "STATISTICS",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Spacer(Modifier.height(24.dp))

                if (!isLoggedIn) {
                    Text(
                        "Sign in to track your stats!",
                        color = WordleColors.keyDefault,
                        textAlign = TextAlign.Center
                    )
                } else if (isLoading) {
                    CircularProgressIndicator(color = WordleColors.correctGreen)
                } else {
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

                Spacer(Modifier.height(32.dp))

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(WordleColors.correctGreen),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = "Close", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * End-game statistics dialog inspired by Wordle/NYT style.
 *
 * Responsibilities:
 * - Displays high-level statistics.
 * - Fetches and displays global guess distribution for the solved word.
 * - Detects and stores fastest solver records.
 * - Allows the player to continue or share results.
 */
@Composable
fun NYTStatsDialog(
    context: Context,
    targetWord: String,
    pointsScored: Int,
    isWin: Boolean,
    userLevel: Int,
    currentRow: Int,
    timeTakenMillis: Long,
    gridColors: List<List<Color>>,
    onPlayNext: () -> Unit
) {
    val db = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }

    val gamesPlayed = 15
    val winPercentage = 85
    val currentStreak = 4
    val maxStreak = 9

    val globalGuessDistribution = remember { mutableStateListOf(0L, 0L, 0L, 0L, 0L, 0L) }
    var maxDistribution by remember { mutableStateOf(1L) }
    var isWorldRecord by remember { mutableStateOf(false) }

    /**
     * Fetches global word stats when the dialog opens.
     *
     * Why it is used:
     * - Populates the guess distribution chart.
     * - Checks and updates global fastest-solve record.
     */
    LaunchedEffect(targetWord) {
        Log.d(TAG, "Loading NYTStatsDialog data for word=$targetWord")

        val wordRef = db.collection("word_stats").document(targetWord)

        wordRef.get().addOnSuccessListener { document ->
            if (document != null && document.exists()) {
                Log.d(TAG, "Fetched word_stats document for word=$targetWord")

                if (isWin) {
                    val currentFastest = document.getLong("fastestTimeMillis") ?: Long.MAX_VALUE
                    if (timeTakenMillis < currentFastest) {
                        isWorldRecord = true
                        val updates = hashMapOf<String, Any>(
                            "fastestTimeMillis" to timeTakenMillis,
                            "fastestPlayerId" to (auth.currentUser?.uid ?: "Anonymous")
                        )

                        wordRef.set(updates, SetOptions.merge())
                            .addOnSuccessListener {
                                Log.i(TAG, "New fastest record stored for word=$targetWord time=$timeTakenMillis")
                            }
                            .addOnFailureListener { e ->
                                Log.e(TAG, "Failed to store fastest record for word=$targetWord", e)
                            }
                    }
                }

                val tierWinsMap = document.get("tierWins") as? Map<String, Long> ?: emptyMap()

                for (i in 1..6) {
                    globalGuessDistribution[i - 1] = tierWinsMap[i.toString()] ?: 0L
                }

                maxDistribution = globalGuessDistribution.maxOrNull()?.coerceAtLeast(1L) ?: 1L

                Log.d(
                    TAG,
                    "Global guess distribution loaded: $globalGuessDistribution, maxDistribution=$maxDistribution"
                )
            } else {
                Log.w(TAG, "No word_stats document found for word=$targetWord")
            }
        }.addOnFailureListener { e ->
            Log.e(TAG, "Failed to fetch word_stats for word=$targetWord", e)
        }
    }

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

                Text(
                    "STATISTICS",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatBox(gamesPlayed.toString(), "Played")
                    StatBox(winPercentage.toString(), "Win %")
                    StatBox(userLevel.toString(), "Level")
                    StatBox(currentStreak.toString(), "Current\nStreak")
                    StatBox(maxStreak.toString(), "Max\nStreak")
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Points +$pointsScored",
                    color = WordleColors.correctGreen,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    "GLOBAL GUESS DISTRIBUTION",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                Column(modifier = Modifier.fillMaxWidth()) {
                    for (i in 0..5) {
                        val count = globalGuessDistribution[i]
                        val isCurrentGameScore = isWin && (currentRow - 1 == i)
                        val barColor =
                            if (isCurrentGameScore) Color(0xFF538D4E) else Color(0xFF3A3A3C)

                        val targetWidthPercentage =
                            (count.toFloat() / maxDistribution).coerceAtLeast(0.08f)

                        val animatedWidth by animateFloatAsState(
                            targetValue = targetWidthPercentage,
                            animationSpec = tween(durationMillis = 1000, delayMillis = i * 150),
                            label = "BarAnimation"
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${i + 1}",
                                color = Color.White,
                                fontSize = 14.sp,
                                modifier = Modifier.width(16.dp)
                            )

                            Spacer(modifier = Modifier.width(4.dp))

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedWidth)
                                    .height(24.dp)
                                    .background(barColor),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Text(
                                    text = count.toString(),
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onPlayNext,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A3A3C)),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Play Next", color = Color.White, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val shareText = generateShareText(targetWord, currentRow, isWin, gridColors)
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Wordle Share", shareText)
                            clipboard.setPrimaryClip(clip)

                            Log.d(TAG, "Share text copied to clipboard:\n$shareText")
                            Toast.makeText(context, "Copied results to clipboard", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF538D4E)),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Share 🔗", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Alternate game summary card preview component.
 *
 * Why it is used:
 * - Provides a reusable summary-style card.
 * - Useful for experimentation or future UI refactoring.
 *
 * Note:
 * - Currently not used in the main game flow.
 */
@Composable
fun GameStatsSummary(
    isWorldRecord: Boolean,
    points_scored: Int,
    onPlayNext: () -> Unit,
    onShare: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(WordleColors.pitchBlack), shape = RoundedCornerShape(8.dp)) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (isWorldRecord) {
                Text(
                    text = "👑 NEW WORLD RECORD! 👑",
                    color = WordleColors.presentYellow,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Text(
                text = "Points +$points_scored",
                color = WordleColors.correctGreen,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Spacer(Modifier.height(16.dp))

            Text(text = "STATISTICS", color = Color.White, fontWeight = FontWeight.Bold)

            Spacer(Modifier.height(24.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                StatBox("15", "Played")
                StatBox("85", "Win %")
                StatBox("4", "Streak")
            }

            Spacer(Modifier.height(32.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onPlayNext,
                    colors = ButtonDefaults.buttonColors(WordleColors.absentGray),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = "Next", color = Color.White)
                }

                Button(
                    onClick = onShare,
                    colors = ButtonDefaults.buttonColors(WordleColors.correctGreen),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = "Share 🔗", color = Color.White)
                }
            }
        }
    }
}

/**
 * Data model for user statistics loaded from Firestore.
 *
 * Why it is used:
 * - Groups related statistics into a strongly typed object.
 * - Simplifies passing stats into UI components.
 */
data class UserStats(
    val played: Long,
    val wins: Long,
    val losses: Long,
    val score: Long,
    val level: Long
)

/**
 * Simple UI component for displaying one numeric statistic and a label.
 *
 * Why it is used:
 * - Keeps stat presentation visually consistent.
 * - Avoids repeating the same Text styling code.
 */
@Composable
fun StatBox(number: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(number, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(label, fontSize = 12.sp, color = WordleColors.keyDefault)
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun PreviewStatBox() {
    WordsUnlimitedTheme {
        ScoreboardDialog(true, onDismiss = {})
    }
}

/**
 * Example row shown in the How To Play dialog.
 *
 * Why it is used:
 * - Demonstrates what tile colors mean to the player.
 */
@Composable
fun ExampleRow(letter: String, color: Color, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 8.dp)
    ) {
        Box(
            Modifier
                .size(40.dp)
                .background(color, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = letter,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 24.sp
            )
        }

        Spacer(Modifier.width(12.dp))
        Text(text = text, color = WordleColors.textColor, fontSize = 14.sp)
    }
}

/**
 * Displays a label-value scoring row inside the help dialog.
 *
 * Why it is used:
 * - Presents score rules in a structured and readable way.
 */
@Composable
fun PointRow(label: String, points: String, isHint: Boolean = false) {
    val color = if (isHint) WordleColors.presentYellow else Color.White

    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(points, color = color, fontSize = 14.sp)
    }
}

/**
 * Creates the shareable Wordle-style result string.
 *
 * Why it is used:
 * - Allows the player to share visual results without spoilers beyond the word name.
 * - Converts grid colors into emoji squares.
 *
 * Note:
 * - Review the 'tries' calculation depending on how currentRow is passed in.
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

    Log.d(TAG, "Generated share text for word=$word, row=$row, isWin=$isWin")
    return txt
}

/**
 * Saves a completed word into local SharedPreferences so it is not repeated too soon.
 *
 * Why it is used:
 * - Improves replayability by reducing duplicate target words.
 */
fun updatePlayedWords(context: Context, word: String) {
    val prefs = context.getSharedPreferences("WordleData", Context.MODE_PRIVATE)
    val set = prefs.getStringSet("PlayedWordsList", setOf())?.toMutableSet() ?: mutableSetOf()
    set.add(word)
    prefs.edit().putStringSet("PlayedWordsList", set).apply()

    Log.d(TAG, "Added word to played list: $word. totalPlayed=${set.size}")
}

/**
 * Utility helper to copy arbitrary text into the clipboard.
 *
 * Why it is used:
 * - Reusable clipboard functionality.
 * - Useful for sharing and debugging output.
 */
fun copyToClipboard(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("Results", text))
    Log.d(TAG, "Text copied to clipboard")
}

@Preview(showBackground = true)
@Composable
fun WordlePreview() {
    WordsUnlimitedTheme {
        WordsUnlimited(false, 1, {}, { _, _, _, _ -> })
    }
}

@Preview
@Composable
fun GameStatsDialogPreview() {
    WordsUnlimitedTheme {
        GameStatsSummary(
            isWorldRecord = true,
            points_scored = 1000,
            onPlayNext = {},
            onShare = {}
        )
    }
}
