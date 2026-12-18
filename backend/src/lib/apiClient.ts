"use client";

import { getFirebaseClientAuth } from "@/lib/firebaseClient";

export type TileColor = "GREEN" | "YELLOW" | "GRAY";
export type GameStatus = "IN_PROGRESS" | "WON" | "LOST";
export type KeyboardState = Record<string, TileColor>;

export interface EvaluatedAttempt {
  word: string;
  colors: TileColor[];
}

export interface GlobalDistribution {
  tries: Record<"1" | "2" | "3" | "4" | "5" | "6", number>;
  fails: number;
  totalPlays: number;
  highestScore: number;
  leastAttempts: number | null;
}

export interface CurrentGameResponse {
  level: number;
  status: GameStatus;
  attempts: EvaluatedAttempt[];
  keyboardState: KeyboardState;
  targetWord?: string;
  pointsEarned?: number;
  globalDistribution?: GlobalDistribution;
}

export interface GuessResponse extends CurrentGameResponse {
  attempt: EvaluatedAttempt;
}

export interface UserStatsResponse {
  gamesPlayed: number;
  wins: number;
  losses: number;
  totalScore: number;
  level: number;
  wordsPlayed: string[];
}

export class ApiClientError extends Error {
  readonly status: number;

  constructor(message: string, status: number) {
    super(message);
    this.name = "ApiClientError";
    this.status = status;
  }
}

async function apiFetch<T>(
  path: string,
  options: { method?: "GET" | "POST"; body?: unknown } = {}
): Promise<T> {
  const auth = getFirebaseClientAuth();
  const user = auth.currentUser;

  if (!user) {
    throw new ApiClientError("Authentication not ready yet.", 401);
  }

  const idToken = await user.getIdToken();
  const headers: Record<string, string> = {
    Authorization: `Bearer ${idToken}`,
  };

  if (options.body !== undefined) {
    headers["Content-Type"] = "application/json";
  }

  const response = await fetch(path, {
    method: options.method ?? "GET",
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    cache: "no-store",
  });

  let payload: unknown = null;
  try {
    payload = await response.json();
  } catch {
    payload = null;
  }

  if (!response.ok) {
    const errorMessage =
      payload &&
      typeof payload === "object" &&
      "error" in payload &&
      typeof (payload as { error: unknown }).error === "string"
        ? (payload as { error: string }).error
        : `Request failed with status ${response.status}`;

    throw new ApiClientError(errorMessage, response.status);
  }

  return payload as T;
}

export function fetchCurrentGame(): Promise<CurrentGameResponse> {
  return apiFetch<CurrentGameResponse>("/api/game/current", { method: "GET" });
}

export function submitGuess(word: string): Promise<GuessResponse> {
  return apiFetch<GuessResponse>("/api/game/guess", {
    method: "POST",
    body: { word },
  });
}

export function advanceNextLevel(): Promise<CurrentGameResponse> {
  return apiFetch<CurrentGameResponse>("/api/game/next", { method: "POST" });
}

export function fetchMyStats(): Promise<UserStatsResponse> {
  return apiFetch<UserStatsResponse>("/api/stats/me", { method: "GET" });
}
