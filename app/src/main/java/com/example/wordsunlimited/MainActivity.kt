package com.sami.wordsunlimited

import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException as GoogleApiException
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.sami.wordsunlimited.ui.theme.WordsUnlimitedTheme
import kotlinx.coroutines.launch

/**
 * Entry point of the WordsUnlimited thin-client application.
 * Handles Firebase Anonymous/Google Auth and hosts the Compose UI backed by the REST API.
 */
class MainActivity : ComponentActivity() {

    private lateinit var auth: FirebaseAuth
    private var currentUserUidState = mutableStateOf<String?>(null)
    private var isGoogleLinkedState = mutableStateOf(false)

    // ActivityResultLauncher to handle the Google Sign-In intent callback
    private val googleSignInLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                try {
                    val account = task.getResult(GoogleApiException::class.java)!!
                    val idToken = account.idToken
                    if (idToken.isNullOrBlank()) {
                        Toast.makeText(this, "Missing Google ID token", Toast.LENGTH_LONG).show()
                        return@registerForActivityResult
                    }
                    logDebug("Google Sign-In successful, linking/signing in with Firebase...")
                    authenticateWithGoogle(idToken)
                } catch (e: GoogleApiException) {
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
        refreshAuthState()

        setContent {
            WordsUnlimitedTheme {
                val currentUserUid by currentUserUidState
                val isGoogleLinked by isGoogleLinkedState

                LaunchedEffect(Unit) {
                    if (auth.currentUser == null) {
                        try {
                            AuthManager.ensureSignedIn(auth)
                            refreshAuthState()
                            logDebug("Anonymous Firebase session established: ${auth.currentUser?.uid}")
                        } catch (e: Exception) {
                            logDebug("Anonymous sign-in failed: ${e.message}")
                            Toast.makeText(
                                this@MainActivity,
                                "Sign-in failed. Check your connection.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }

                WordsUnlimited(
                    userUid = currentUserUid,
                    isGoogleLinked = isGoogleLinked,
                    onSyncClick = {
                        logDebug("Sync/Login button clicked.")
                        startGoogleLogin()
                    }
                )
            }
        }
    }

    private fun refreshAuthState() {
        val user = auth.currentUser
        currentUserUidState.value = user?.uid
        isGoogleLinkedState.value = AuthManager.isGoogleLinked(user)
    }

    private fun logDebug(message: String) {
        Log.d("WordsUnlimited", message)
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

    private fun authenticateWithGoogle(idToken: String) {
        lifecycleScope.launch {
            try {
                AuthManager.linkOrSignInWithGoogle(idToken, auth)
                refreshAuthState()
                Toast.makeText(this@MainActivity, "Synced with Google", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                logDebug("Firebase Auth with Google failed: ${e.message}")
                Toast.makeText(
                    this@MainActivity,
                    e.message ?: "Authentication Failed.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}

/**
 * Thin-client game UI powered exclusively by the WordsUnlimited server API.
 * Typing and backspace are handled locally; ENTER and Play Next call the backend.
 */
@Composable
fun WordsUnlimited(
    userUid: String?,
    isGoogleLinked: Boolean,
    onSyncClick: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Board & UI State
    var userLevel by remember { mutableIntStateOf(1) }
    var currentGuess by remember { mutableStateOf("") }
    var gameStatus by remember { mutableStateOf("IN_PROGRESS") }
    var attemptsCount by remember { mutableIntStateOf(0) }
    var lastWordPlayed by remember { mutableStateOf("") }
    var pointsScored by remember { mutableIntStateOf(0) }
    var globalDistribution by remember { mutableStateOf<GlobalDistributionDto?>(null) }

    var isInitialLoading by remember { mutableStateOf(true) }
    var loadErrorMessage by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }
    var isAdvancing by remember { mutableStateOf(false) }

    var showHowToPlay by remember { mutableStateOf(false) }
    var showScoreboard by remember { mutableStateOf(false) }

    val gridColors = remember {
        mutableStateListOf<List<Color>>().apply {
            repeat(6) { add(List(5) { WordleColors.gridEmpty }) }
        }
    }
    val keyColors = remember { mutableStateMapOf<Char, Color>() }
    val guessHistory = remember { mutableStateListOf("", "", "", "", "", "") }

    fun applyGameState(
        level: Int,
        status: String,
        attempts: List<AttemptDto>,
        keyboardState: Map<String, String>,
        targetWord: String?,
        pointsEarned: Int?,
        distribution: GlobalDistributionDto?
    ) {
        userLevel = level
        gameStatus = status
        attemptsCount = attempts.size
        lastWordPlayed = targetWord ?: ""
        pointsScored = pointsEarned ?: 0
        globalDistribution = distribution

        repeat(6) { rowIdx ->
            val attempt = attempts.getOrNull(rowIdx)
            if (attempt != null) {
                guessHistory[rowIdx] = attempt.word
                gridColors[rowIdx] = List(5) { colIdx ->
                    ApiClient.mapTileColor(attempt.colors.getOrNull(colIdx))
                }
            } else {
                guessHistory[rowIdx] = ""
                gridColors[rowIdx] = List(5) { WordleColors.gridEmpty }
            }
        }

        keyColors.clear()
        keyboardState.forEach { (letter, colorName) ->
            val ch = letter.firstOrNull()?.uppercaseChar() ?: return@forEach
            keyColors[ch] = ApiClient.mapTileColor(colorName)
        }
    }

    suspend fun showOfflineRetrySnackbar(message: String, onRetry: () -> Unit) {
        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = "Retry",
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) {
            onRetry()
        }
    }

    fun fetchCurrentBoard() {
        coroutineScope.launch {
            isInitialLoading = true
            loadErrorMessage = null
            try {
                AuthManager.ensureSignedIn()
                val state = ApiClient.getCurrentGame()
                applyGameState(
                    level = state.level,
                    status = state.status,
                    attempts = state.attempts,
                    keyboardState = state.keyboardState,
                    targetWord = state.targetWord,
                    pointsEarned = state.pointsEarned,
                    distribution = state.globalDistribution
                )
                currentGuess = ""
            } catch (e: OfflineException) {
                loadErrorMessage = e.message
                coroutineScope.launch {
                    showOfflineRetrySnackbar(e.message) { fetchCurrentBoard() }
                }
            } catch (e: Exception) {
                loadErrorMessage = e.message ?: "Failed to load game."
            } finally {
                isInitialLoading = false
            }
        }
    }

    LaunchedEffect(userUid) {
        if (userUid != null) {
            fetchCurrentBoard()
        }
    }

    fun submitCurrentGuess() {
        if (isSubmitting || gameStatus != "IN_PROGRESS") return

        if (currentGuess.length != 5) {
            Toast.makeText(context, "Not enough letters", Toast.LENGTH_SHORT).show()
            return
        }

        coroutineScope.launch {
            isSubmitting = true
            try {
                val response = ApiClient.submitGuess(currentGuess)
                applyGameState(
                    level = response.level,
                    status = response.status,
                    attempts = response.attempts,
                    keyboardState = response.keyboardState,
                    targetWord = response.targetWord,
                    pointsEarned = response.pointsEarned,
                    distribution = response.globalDistribution
                )
                currentGuess = ""
            } catch (e: ApiException) {
                Toast.makeText(context, e.message, Toast.LENGTH_SHORT).show()
            } catch (e: OfflineException) {
                Toast.makeText(context, e.message, Toast.LENGTH_SHORT).show()
                showOfflineRetrySnackbar(e.message) { submitCurrentGuess() }
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    e.message ?: "Failed to submit guess.",
                    Toast.LENGTH_SHORT
                ).show()
            } finally {
                isSubmitting = false
            }
        }
    }

    fun advanceToNextLevel() {
        if (isAdvancing) return
        coroutineScope.launch {
            isAdvancing = true
            try {
                val nextState = ApiClient.nextLevel()
                applyGameState(
                    level = nextState.level,
                    status = nextState.status,
                    attempts = nextState.attempts,
                    keyboardState = nextState.keyboardState,
                    targetWord = nextState.targetWord,
                    pointsEarned = nextState.pointsEarned,
                    distribution = nextState.globalDistribution
                )
                currentGuess = ""
            } catch (e: OfflineException) {
                Toast.makeText(context, e.message, Toast.LENGTH_SHORT).show()
                showOfflineRetrySnackbar(e.message) { advanceToNextLevel() }
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    e.message ?: "Failed to load next level.",
                    Toast.LENGTH_SHORT
                ).show()
            } finally {
                isAdvancing = false
            }
        }
    }

    val isGameOver = gameStatus == "WON" || gameStatus == "LOST"

    Scaffold(
        topBar = {
            WordleHeader(
                isLoggedIn = isGoogleLinked,
                gameTier = userLevel,
                onMenuClick = { showScoreboard = true },
                onHelpClick = { showHowToPlay = true },
                onSyncClick = onSyncClick
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = WordleColors.bgDark
    ) { padding ->
        when {
            isInitialLoading -> {
                Box(
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = WordleColors.correctGreen)
                }
            }

            loadErrorMessage != null -> {
                Column(
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = loadErrorMessage ?: "Unable to connect to server.",
                        color = WordleColors.textColor,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { fetchCurrentBoard() },
                        colors = ButtonDefaults.buttonColors(WordleColors.correctGreen)
                    ) {
                        Text("Retry", color = Color.White)
                    }
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Main Game Grid
                    Column(
                        Modifier.padding(top = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        repeat(6) { rowIdx ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 20.dp)
                            ) {
                                repeat(5) { colIdx ->
                                    val letter = if (rowIdx == attemptsCount && !isGameOver) {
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
                        isLoggedIn = isGoogleLinked,
                        isGameOver = isGameOver,
                        isSubmitting = isSubmitting,
                        onKey = {
                            if (!isSubmitting && gameStatus == "IN_PROGRESS" && currentGuess.length < 5) {
                                currentGuess += it
                            }
                        },
                        onDelete = {
                            if (!isSubmitting && gameStatus == "IN_PROGRESS" && currentGuess.isNotEmpty()) {
                                currentGuess = currentGuess.dropLast(1)
                            }
                        },
                        onEnter = {
                            submitCurrentGuess()
                        }
                    )
                }
            }
        }
    }

    // Dialog Overlays
    if (showHowToPlay) HowToPlayDialog { showHowToPlay = false }
    if (showScoreboard) ScoreboardDialog(isLoggedIn = true) { showScoreboard = false }
    if (isGameOver) {
        GameResultsDialog(
            context = context,
            targetWord = lastWordPlayed,
            pointsScored = pointsScored,
            isWin = gameStatus == "WON",
            userLevel = userLevel,
            currentRow = attemptsCount,
            gridColors = gridColors,
            globalDistribution = globalDistribution,
            onPlayNext = { advanceToNextLevel() }
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun WordlePreview() {
    WordsUnlimitedTheme {
        WordsUnlimited(userUid = null, isGoogleLinked = false, onSyncClick = {})
    }
}
