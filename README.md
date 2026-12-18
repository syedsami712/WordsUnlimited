# WordsUnlimited

**WordsUnlimited** is an Android 5-letter word-guessing puzzle game inspired by Wordle, built with **Kotlin**, **Jetpack Compose**, and **Firebase**. Unlike daily single-puzzle word games, WordsUnlimited lets players progress continuously through thousands of sequential word levels with points scoring, local session recovery, and cloud statistics syncing.

---

## What the App Does

### 1. Core Word Puzzle Gameplay
- **5×6 Letter Grid & Custom Keyboard**: Players have **6 tries** to guess a hidden 5-letter word using an interactive on-screen QWERTY keyboard (`ENTER` and `⌫` backspace included).
- **Color-Coded Feedback**: Each submitted guess is evaluated with a two-pass algorithm (correctly handling duplicate letters) and updates both the grid tiles and keyboard keys:
  - 🟩 **Green** (`#538D4E`): Letter is in the word and in the exact spot.
  - 🟨 **Yellow** (`#B59F3B`): Letter is in the word but in a different spot.
  - ⬛ **Gray** (`#3A3A3C`): Letter is not in the word (or its occurrences are already matched).
- **Dictionary Validation**: Guesses are validated against a bundled list of **12,972** 5-letter words (`guesses.csv`). Invalid entries trigger a `"Not in word list"` toast notification.

### 2. Unlimited Level Progression
- Instead of waiting for a daily reset, the app tracks a **Game Level** (`Game : <level>`) and draws each round's target word sequentially from **2,315** level-mapped words in `solutions_level.json`.
- Completing a round (win or loss) advances the player to the next level and opens the next puzzle via **Play Next**.

### 3. Point Scoring System
Points are awarded based on how quickly the word is solved:
| Attempt | Points |
| :--- | :--- |
| 1st Try | 1,000 pts |
| 2nd Try | 500 pts |
| 3rd Try | 400 pts |
| 4th Try | 300 pts |
| 5th Try | 200 pts |
| 6th Try | 100 pts |
| Loss | 0 pts |

### 4. Session Persistence
- Active guesses and game-over state are stored locally in `SharedPreferences` (`WordleData`), allowing players to close and reopen the app without losing their in-progress board.

### 5. Google Sign-In, Cloud Sync & Scoreboard
- **Anonymous or Google Account Play**: Players can start immediately with an auto-generated local `PlayerId` UUID, or tap the header sync button (`🔄`) to sign in with **Google Sign-In / Firebase Authentication** (`✅` once signed in).
- **Cloud Firestore Sync**: At the end of each round, stats are synced to two Firestore collections:
  - `users_stats`: Tracks `gamesPlayed`, `wins`, `losses`, `totalScore`, `level`, and `wordsPlayed`.
  - `word_stats`: Tracks global `totalPlays`, per-attempt win counts (`tries_1`–`tries_6`), `fails`, `highestScore` (`scoreHolder`), and `leastAttempts` (`attemptsHolder`), with local caching in `GameStatsPrefs`.
- **Player Scoreboard**: Tapping the menu icon (`☰`) opens the **STATISTICS** dialog showing `Played`, `Wins`, `Losses`, `Score`, and `Level` for signed-in users.

### 6. End-of-Game Results, Distribution & Sharing
- **Game Results Dialog**: Displays the target word (if lost), points earned, and a **Global Guess Distribution** bar chart fetched from Firestore.
- **Clipboard Sharing**: Tapping **Share 🔗** copies a spoiler-free emoji grid summary (e.g., `Wordle WORD 3/6` followed by 🟩/🟨/⬛ rows) to the clipboard.
- **How to Play**: Tapping `❓` in the header opens a quick-reference dialog explaining tile colors and the point system.

---

## Project Structure

```text
app/src/main/
├── AndroidManifest.xml
├── assets/
│   ├── guesses.csv                  # 12,972 valid 5-letter guess words
│   └── solutions_level.json         # 2,315 level-indexed target words
└── java/com/example/wordsunlimited/
    ├── MainActivity.kt              # Firebase/Google Sign-In, game loop, state persistence & guess evaluation
    ├── GameComponents.kt            # Header bar, 5x6 grid tiles, on-screen QWERTY keyboard & StatBox
    ├── GameDialogs.kt               # HowToPlayDialog, GameResultsDialog & emoji clipboard sharing
    ├── ScoreboardDialog.kt          # Player statistics dialog backed by Firestore
    └── WordleTheme.kt               # Color palette, Material 3 theme & debug logging utilities
```

---

## Tech Stack

- **Language & UI**: Kotlin (`2.2.10`), Jetpack Compose with Material 3 (`androidx.compose.material3`)
- **Backend & Auth**: Firebase BOM (`34.15.0`) — Firebase Authentication, Cloud Firestore, Firebase Analytics, and Google Play Services Auth (`21.6.0`)
- **Build Configuration**: Android Gradle Plugin `9.2.1`, `minSdk 24`, `compileSdk 37`, `targetSdk 37`

---

## Getting Started

1. **Clone the repository** and open it in **Android Studio**.
2. **Firebase Configuration**: Ensure `app/google-services.json` is connected to your Firebase project with **Google Sign-In** enabled in Firebase Authentication and **Cloud Firestore** initialized (`users_stats` and `word_stats` collections).
3. **Build & Run**: Sync Gradle and run the `:app` configuration on an Android emulator or device (API 24+).
