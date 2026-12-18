import { NextResponse } from "next/server";
import { getAdminDb, verifyAuth } from "@/lib/firebaseAdmin";
import { handleRouteError } from "@/lib/gameStats";

export async function GET(request: Request) {
  try {
    const { uid } = await verifyAuth(request);
    const db = getAdminDb();
    const userStatsSnap = await db.collection("users_stats").doc(uid).get();

    const data = userStatsSnap.exists ? userStatsSnap.data() ?? {} : {};

    return NextResponse.json({
      gamesPlayed: typeof data.gamesPlayed === "number" ? data.gamesPlayed : 0,
      wins: typeof data.wins === "number" ? data.wins : 0,
      losses: typeof data.losses === "number" ? data.losses : 0,
      totalScore: typeof data.totalScore === "number" ? data.totalScore : 0,
      level: typeof data.level === "number" ? data.level : 1,
      wordsPlayed: Array.isArray(data.wordsPlayed)
        ? data.wordsPlayed.filter((w: unknown): w is string => typeof w === "string")
        : [],
    });
  } catch (error) {
    return handleRouteError(error);
  }
}
