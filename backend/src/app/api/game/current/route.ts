import { FieldValue } from "firebase-admin/firestore";
import { NextResponse } from "next/server";
import { getAdminDb, verifyAuth } from "@/lib/firebaseAdmin";
import {
  ActiveSessionDoc,
  buildGlobalDistribution,
  handleRouteError,
} from "@/lib/gameStats";
import { evaluateBoard } from "@/lib/wordleEngine";
import { getTargetWordForLevel } from "@/lib/wordLists";

export async function GET(request: Request) {
  try {
    const { uid } = await verifyAuth(request);
    const db = getAdminDb();
    const sessionRef = db.collection("active_sessions").doc(uid);

    const sessionSnap = await sessionRef.get();
    let level = 1;
    let guesses: string[] = [];

    if (!sessionSnap.exists) {
      const initialSession: ActiveSessionDoc = {
        level: 1,
        guesses: [],
        status: "IN_PROGRESS",
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      };
      await sessionRef.set(initialSession);
    } else {
      const data = sessionSnap.data() ?? {};
      level = typeof data.level === "number" && data.level >= 1 ? data.level : 1;
      guesses = Array.isArray(data.guesses)
        ? data.guesses.filter((g: unknown): g is string => typeof g === "string")
        : [];
    }

    const targetWord = getTargetWordForLevel(level);
    const board = evaluateBoard(guesses, targetWord);

    if (board.status === "IN_PROGRESS") {
      return NextResponse.json({
        level,
        status: board.status,
        attempts: board.attempts,
        keyboardState: board.keyboardState,
      });
    }

    const wordStatsSnap = await db.collection("word_stats").doc(targetWord).get();
    const globalDistribution = buildGlobalDistribution(
      wordStatsSnap.exists ? wordStatsSnap.data() : undefined
    );

    return NextResponse.json({
      level,
      status: board.status,
      attempts: board.attempts,
      keyboardState: board.keyboardState,
      targetWord,
      pointsEarned: board.pointsEarned,
      globalDistribution,
    });
  } catch (error) {
    return handleRouteError(error);
  }
}
