package com.sami.wordsunlimited

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.tasks.await

/**
 * Manages Firebase Authentication for the thin-client app.
 * Automatically signs in anonymously on first launch and supports linking/signing in with Google.
 */
object AuthManager {

    suspend fun ensureSignedIn(
        auth: FirebaseAuth = FirebaseAuth.getInstance()
    ): FirebaseUser {
        auth.currentUser?.let { return it }
        val result = auth.signInAnonymously().await()
        return result.user ?: throw IllegalStateException("Anonymous sign-in returned no user.")
    }

    fun isGoogleLinked(user: FirebaseUser?): Boolean {
        if (user == null || user.isAnonymous) return false
        return user.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }
    }

    suspend fun getIdToken(forceRefresh: Boolean = false): String? {
        val auth = FirebaseAuth.getInstance()
        val user = auth.currentUser ?: ensureSignedIn(auth)
        return user.getIdToken(forceRefresh).await()?.token
    }

    suspend fun linkOrSignInWithGoogle(
        idToken: String,
        auth: FirebaseAuth = FirebaseAuth.getInstance()
    ): FirebaseUser {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val currentUser = auth.currentUser

        if (currentUser != null && currentUser.isAnonymous) {
            return try {
                val linked = currentUser.linkWithCredential(credential).await()
                linked.user ?: auth.currentUser!!
            } catch (_: FirebaseAuthUserCollisionException) {
                // Google account already belongs to an existing Firebase user; switch to it.
                val signedIn = auth.signInWithCredential(credential).await()
                signedIn.user ?: auth.currentUser!!
            }
        }

        val signedIn = auth.signInWithCredential(credential).await()
        return signedIn.user ?: auth.currentUser!!
    }
}
