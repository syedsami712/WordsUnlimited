//private fun syncStatsToFirebase(isWin: Boolean, scoreEarned: Int, targetWord: String, currentRow: Int) {
//    val db = FirebaseFirestore.getInstance()
//    val playerId = auth.currentUser?.uid ?: getPlayerId()
//    if (targetWord.isBlank()) return
//
//    logDebug("Syncing stats to Firebase for player: $playerId, word: $targetWord")
//
//    val userRef = db.collection("users_stats").document(playerId)
//    val playerUpdates = hashMapOf<String, Any>(
//        "gamesPlayed" to FieldValue.increment(1),
//        "totalScore" to FieldValue.increment(scoreEarned.toLong()),
//        "wordsPlayed" to FieldValue.arrayUnion(targetWord),
//    )
//    if (isWin) {
//        playerUpdates["wins"] = FieldValue.increment(1)
//        playerUpdates["level"] = FieldValue.increment(1)
//    } else {
//        playerUpdates["losses"] = FieldValue.increment(1)
//    }
//    userRef.set(playerUpdates, SetOptions.merge())
//
//    val wordRef = db.collection("word_stats").document(targetWord)
//    val wordUpdates = hashMapOf<String, Any>("timesPlayedGlobally" to FieldValue.increment(1))
//    if (isWin) {
//        wordUpdates["globalWins"] = FieldValue.increment(1)
//        wordUpdates["tierWins.$currentRow"] = FieldValue.increment(1)
//    } else {
//        wordUpdates["globalLosses"] = FieldValue.increment(1)
//    }
//    wordRef.set(wordUpdates, SetOptions.merge())
//}
//}