import { App, cert, getApps, initializeApp } from "firebase-admin/app";
import { Auth, getAuth } from "firebase-admin/auth";
import { Firestore, getFirestore } from "firebase-admin/firestore";

if (typeof window !== "undefined") {
  throw new Error("firebaseAdmin must only be imported on the server.");
}

export class AuthError extends Error {
  readonly status = 401;

  constructor(message = "Unauthorized") {
    super(message);
    this.name = "AuthError";
  }
}

export interface AuthenticatedUser {
  uid: string;
  displayName: string | null;
}

const globalForFirebase = globalThis as unknown as {
  __wordsUnlimitedFirebaseApp?: App;
};

function getPrivateKey(): string {
  const raw = process.env.FIREBASE_PRIVATE_KEY;
  if (!raw) {
    throw new Error("Missing FIREBASE_PRIVATE_KEY environment variable.");
  }
  return raw.replace(/^"|"$/g, "").replace(/\\n/g, "\n");
}

export function getFirebaseAdminApp(): App {
  if (globalForFirebase.__wordsUnlimitedFirebaseApp) {
    return globalForFirebase.__wordsUnlimitedFirebaseApp;
  }

  const existingApps = getApps();
  if (existingApps.length > 0 && existingApps[0]) {
    globalForFirebase.__wordsUnlimitedFirebaseApp = existingApps[0];
    return existingApps[0];
  }

  const projectId = process.env.FIREBASE_PROJECT_ID;
  const clientEmail = process.env.FIREBASE_CLIENT_EMAIL;

  if (!projectId || !clientEmail) {
    throw new Error(
      "Missing FIREBASE_PROJECT_ID or FIREBASE_CLIENT_EMAIL environment variables."
    );
  }

  const app = initializeApp({
    credential: cert({
      projectId,
      clientEmail,
      privateKey: getPrivateKey(),
    }),
  });

  globalForFirebase.__wordsUnlimitedFirebaseApp = app;
  return app;
}

export function getAdminAuth(): Auth {
  return getAuth(getFirebaseAdminApp());
}

export function getAdminDb(): Firestore {
  return getFirestore(getFirebaseAdminApp());
}

/**
 * Extracts and verifies a Firebase ID token from the Authorization Bearer header.
 * Returns `{ uid, displayName }` or throws an `AuthError` (HTTP 401).
 */
export async function verifyAuth(request: Request): Promise<AuthenticatedUser> {
  const authHeader =
    request.headers.get("authorization") ?? request.headers.get("Authorization");

  if (!authHeader) {
    throw new AuthError("Missing Authorization header.");
  }

  const match = authHeader.match(/^Bearer\s+(.+)$/i);
  if (!match || !match[1]) {
    throw new AuthError(
      "Invalid Authorization header format. Expected Bearer <token>."
    );
  }

  const idToken = match[1].trim();
  if (!idToken) {
    throw new AuthError("Empty bearer token.");
  }

  try {
    const decoded = await getAdminAuth().verifyIdToken(idToken);
    return {
      uid: decoded.uid,
      displayName:
        typeof decoded.name === "string" && decoded.name.trim()
          ? decoded.name
          : null,
    };
  } catch (error) {
    if (error instanceof AuthError) {
      throw error;
    }
    throw new AuthError("Invalid or expired Firebase ID token.");
  }
}
