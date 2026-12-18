import { FieldValue } from "firebase-admin/firestore";
import { NextResponse } from "next/server";
import { getAdminDb, verifyAuth } from "@/lib/firebaseAdmin";
import { ApiError, handleRouteError } from "@/lib/gameStats";

export async function POST(request: Request) {
  try {
    const { uid } = await verifyAuth(request);
    const db = getAdminDb();
    const sessionRef = db.collection("active_sessions").doc(uid);

    const nextBoard = await db.runTransaction(async (transaction) => {
      const sessionSnap = await transaction.get(sessionRef);
      if (!sessionSnap.exists) {
        throw new ApiError("No active session found. Fetch current game first.", 400);
      }

      const data = sessionSnap.data() ?? {};
      const status = typeof data.status === "string" ? data.status : "IN_PROGRESS";
      const currentLevel =
        typeof data.level === "number" && data.level >= 1 ? data.level : 1;

      if (status !== "WON" && status !== "LOST") {
        throw new ApiError(
          "Cannot advance to the next level while the current round is in progress.",
          400
        );
      }

      const nextLevel = currentLevel + 1;

      transaction.set(sessionRef, {
        level: nextLevel,
        guesses: [],
        status: "IN_PROGRESS",
        createdAt: data.createdAt ?? FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });

      return {
        level: nextLevel,
        status: "IN_PROGRESS" as const,
        attempts: [],
        keyboardState: {},
      };
    });

    return NextResponse.json(nextBoard);
  } catch (error) {
    return handleRouteError(error);
  }
}
