"use client";

import { FirebaseApp, getApps, initializeApp } from "firebase/app";
import {
  Auth,
  getAuth,
  GoogleAuthProvider,
  linkWithPopup,
  onAuthStateChanged,
  signInAnonymously,
  signInWithCredential,
  signInWithPopup,
  User,
} from "firebase/auth";

let cachedApp: FirebaseApp | null = null;
let cachedAuth: Auth | null = null;

function getFirebaseConfig() {
  return {
    apiKey: process.env.NEXT_PUBLIC_FIREBASE_API_KEY,
    authDomain: process.env.NEXT_PUBLIC_FIREBASE_AUTH_DOMAIN,
    projectId: process.env.NEXT_PUBLIC_FIREBASE_PROJECT_ID,
    storageBucket: process.env.NEXT_PUBLIC_FIREBASE_STORAGE_BUCKET,
    messagingSenderId: process.env.NEXT_PUBLIC_FIREBASE_MESSAGING_SENDER_ID,
    appId: process.env.NEXT_PUBLIC_FIREBASE_APP_ID,
  };
}

export function getFirebaseClientApp(): FirebaseApp {
  if (typeof window === "undefined") {
    throw new Error("Firebase client SDK can only be used in the browser.");
  }

  if (cachedApp) return cachedApp;

  const existing = getApps();
  if (existing.length > 0 && existing[0]) {
    cachedApp = existing[0];
    return cachedApp;
  }

  const config = getFirebaseConfig();
  if (!config.apiKey || !config.projectId) {
    throw new Error(
      "Missing NEXT_PUBLIC_FIREBASE_* environment variables for Firebase Web SDK."
    );
  }

  cachedApp = initializeApp(config);
  return cachedApp;
}

export function getFirebaseClientAuth(): Auth {
  if (cachedAuth) return cachedAuth;
  cachedAuth = getAuth(getFirebaseClientApp());
  return cachedAuth;
}

/**
 * Ensures there is an authenticated Firebase user, signing in anonymously on
 * first load if no existing session is present.
 */
export function ensureAnonymousOrExistingUser(
  onUserChanged: (user: User | null) => void,
  onError?: (error: Error) => void
): () => void {
  const auth = getFirebaseClientAuth();
  let attemptedAnonSignIn = false;

  return onAuthStateChanged(auth, async (user) => {
    if (user) {
      onUserChanged(user);
      return;
    }

    if (!attemptedAnonSignIn) {
      attemptedAnonSignIn = true;
      try {
        await signInAnonymously(auth);
      } catch (err) {
        const error =
          err instanceof Error ? err : new Error("Failed to sign in anonymously.");
        onError?.(error);
      }
    } else {
      onUserChanged(null);
    }
  });
}

/**
 * Links an anonymous user to Google, or signs into an existing Google-backed
 * Firebase account if that Google account is already registered.
 */
export async function syncWithGoogle(): Promise<User> {
  const auth = getFirebaseClientAuth();
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: "select_account" });

  const currentUser = auth.currentUser;

  if (currentUser && currentUser.isAnonymous) {
    try {
      const result = await linkWithPopup(currentUser, provider);
      return result.user;
    } catch (err: unknown) {
      const code =
        typeof err === "object" && err !== null && "code" in err
          ? String((err as { code: unknown }).code)
          : "";

      if (code === "auth/credential-already-in-use") {
        const credential = GoogleAuthProvider.credentialFromError(
          err as Parameters<typeof GoogleAuthProvider.credentialFromError>[0]
        );
        if (credential) {
          const result = await signInWithCredential(auth, credential);
          return result.user;
        }
        const result = await signInWithPopup(auth, provider);
        return result.user;
      }
      throw err;
    }
  }

  const result = await signInWithPopup(auth, provider);
  return result.user;
}
