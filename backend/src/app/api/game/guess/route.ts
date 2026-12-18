import { FieldValue } from "firebase-admin/firestore";
import { NextResponse } from "next/server";
import { getAdminDb, verifyAuth } from "@/lib/firebaseAdmin";
import {
  ApiError,
  buildGlobalDistribution,
  GlobalDistribution,
  handleRouteError,
} from "@/lib/gameStats";
import { evaluateBoard, MAX_ATTEMPTS, WORD_LENGTH } from "@/lib/wordleEngine";
import { getTargetWordForLevel, isValidGuess } from "@/lib/wordLists";

interface GuessRequestBody {
  word?: unknown;
}

export async function POST(request: Request) {
  try {
    const { uid } = await verifyAuth(request);

    let body: GuessRequestBody;
    try {
      body = (await request.json()) as GuessRequestBody;
    } catch {
      throw new ApiError("Invalid JSON request body.", 400);
    }

    if (typeof body.word !== "string") {
      throw new ApiError("Missing 'word' field.", 400);
    }

    const normalizedGuess = body.word.trim().toUpperCase();
    if (normalizedGuess.length !== WORD_LENGTH || !/^[A-Z]{5}$/.test(normalizedGuess)) {
      throw new ApiError("Word must be exactly 5 letters.", 400);
    }

    if (!isValidGuess(normalizedGuess)) {
      throw new ApiError("Not in word list", 400);
    }

    const db = getAdminDb();
    const sessionRef = db.collection("active_sessions").doc(uid);
    const userStatsRef = db.collection("users_stats").doc(uid);

    const result = await db.runTransaction(async (transaction) => {
      const sessionSnap = await transaction.get(sessionRef);

      const sessionData = sessionSnap.exists ? sessionSnap.data() ?? {} : {};
      const level =
        typeof sessionData.level === "number" && sessionData.level >= 1
          ? sessionData.level
          : 1;
      const existingGuesses = Array.isArray(sessionData.guesses)
        ? sessionData.guesses.filter((g: unknown): g is string => typeof g === "string")
        : [];
      const existingStatus =
        typeof sessionData.status === "string" ? sessionData.status : "IN_PROGRESS";

      if (existingStatus !== "IN_PROGRESS" || existingGuesses.length >= MAX_ATTEMPTS) {
        throw new ApiError("Current round is already finished.", 400);
      }

      const targetWord = getTargetWordForLevel(level);
      const preCheckBoard = evaluateBoard(existingGuesses, targetWord);
      if (preCheckBoard.status !== "IN_PROGRESS") {
        throw new ApiError("Current round is already finished.", 400);
      }

      const updatedGuesses = [...existingGuesses, normalizedGuess];
      const board = evaluateBoard(updatedGuesses, targetWord);
      const latestAttempt = board.attempts[board.attempts.length - 1];

      const isGameOver = board.status === "WON" || board.status === "LOST";
      const wordStatsRef = db.collection("word_stats").doc(targetWord);

      let globalDistribution: GlobalDistribution | undefined;

      if (isGameOver) {
        // Firestore requires all reads before any writes in a transaction.
        const [userStatsSnap, wordStatsSnap] = await Promise.all([
          transaction.get(userStatsRef),
          transaction.get(wordStatsRef),
        ]);

        const wordData = wordStatsSnap.exists ? wordStatsSnap.data() ?? {} : {};
        const currentTotalPlays =
          typeof wordData.totalPlays === "number" ? wordData.totalPlays : 0;
        const currentFails =
          typeof wordData.fails === "number" ? wordData.fails : 0;
        const currentHighestScore =
          typeof wordData.highestScore === "number" ? wordData.highestScore : 0;
        const currentLeastAttempts =
          typeof wordData.leastAttempts === "number" ? wordData.leastAttempts : 7;

        const nextWordData: Record<string, unknown> = {
          ...wordData,
          totalPlays: currentTotalPlays + 1,
        };

        const wordUpdates: Record<string, unknown> = {
          totalPlays: FieldValue.increment(1),
        };

        if (board.status === "WON") {
          const attemptNumber = board.attempts.length;
          const tryKey = `tries_${attemptNumber}`;
          const prevTryCount =
            typeof wordData[tryKey] === "number" ? (wordData[tryKey] as number) : 0;

          wordUpdates[tryKey] = FieldValue.increment(1);
          nextWordData[tryKey] = prevTryCount + 1;

          if (board.pointsEarned > currentHighestScore) {
            wordUpdates.highestScore = board.pointsEarned;
            wordUpdates.scoreHolder = uid;
            nextWordData.highestScore = board.pointsEarned;
            nextWordData.scoreHolder = uid;
          }

          if (attemptNumber < currentLeastAttempts) {
            wordUpdates.leastAttempts = attemptNumber;
            wordUpdates.attemptsHolder = uid;
            nextWordData.leastAttempts = attemptNumber;
            nextWordData.attemptsHolder = uid;
          }
        } else {
          wordUpdates.fails = FieldValue.increment(1);
          nextWordData.fails = currentFails + 1;
        }

        const userData = userStatsSnap.exists ? userStatsSnap.data() ?? {} : {};
        const currentUserLevel =
          typeof userData.level === "number" ? userData.level : 1;

        const userUpdates: Record<string, unknown> = {
          gamesPlayed: FieldValue.increment(1),
          totalScore: FieldValue.increment(board.pointsEarned),
          wordsPlayed: FieldValue.arrayUnion(targetWord),
          level: Math.max(currentUserLevel, level + 1),
          ...(board.status === "WON"
            ? { wins: FieldValue.increment(1) }
            : { losses: FieldValue.increment(1) }),
        };

        transaction.set(userStatsRef, userUpdates, { merge: true });
        transaction.set(wordStatsRef, wordUpdates, { merge: true });

        globalDistribution = buildGlobalDistribution(nextWordData);
      }

      transaction.set(
        sessionRef,
        {
          level,
          guesses: updatedGuesses,
          status: board.status,
          ...(isGameOver ? { pointsEarned: board.pointsEarned } : {}),
          ...(!sessionSnap.exists ? { createdAt: FieldValue.serverTimestamp() } : {}),
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );

      return {
        level,
        attempt: latestAttempt,
        attempts: board.attempts,
        keyboardState: board.keyboardState,
        status: board.status,
        ...(isGameOver
          ? {
              pointsEarned: board.pointsEarned,
              targetWord,
              globalDistribution,
            }
          : {}),
      };
    });

    return NextResponse.json(result);
  } catch (error) {
    return handleRouteError(error);
  }
}
