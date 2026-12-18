import { unstable_rethrow } from "next/navigation";
import { NextResponse } from "next/server";
import { AuthError } from "@/lib/firebaseAdmin";

export class ApiError extends Error {
  readonly status: number;

  constructor(message: string, status = 400) {
    super(message);
    this.name = "ApiError";
    this.status = status;
  }
}

export interface GlobalDistribution {
  tries: Record<1 | 2 | 3 | 4 | 5 | 6, number>;
  fails: number;
  totalPlays: number;
  highestScore: number;
  leastAttempts: number | null;
}

export interface ActiveSessionDoc {
  level: number;
  guesses: string[];
  status: "IN_PROGRESS" | "WON" | "LOST";
  pointsEarned?: number;
  createdAt?: unknown;
  updatedAt?: unknown;
}

export function buildGlobalDistribution(
  data?: Record<string, unknown>
): GlobalDistribution {
  const tierWins =
    data?.tierWins && typeof data.tierWins === "object"
      ? (data.tierWins as Record<string, unknown>)
      : undefined;

  const getTryCount = (n: 1 | 2 | 3 | 4 | 5 | 6): number => {
    const direct = data?.[`tries_${n}`];
    if (typeof direct === "number") return direct;
    const legacy = tierWins?.[String(n)];
    return typeof legacy === "number" ? legacy : 0;
  };

  const leastAttemptsRaw = data?.leastAttempts;
  const leastAttempts =
    typeof leastAttemptsRaw === "number" && leastAttemptsRaw >= 1 && leastAttemptsRaw <= 6
      ? leastAttemptsRaw
      : null;

  return {
    tries: {
      1: getTryCount(1),
      2: getTryCount(2),
      3: getTryCount(3),
      4: getTryCount(4),
      5: getTryCount(5),
      6: getTryCount(6),
    },
    fails: typeof data?.fails === "number" ? data.fails : 0,
    totalPlays: typeof data?.totalPlays === "number" ? data.totalPlays : 0,
    highestScore: typeof data?.highestScore === "number" ? data.highestScore : 0,
    leastAttempts,
  };
}

export function handleRouteError(error: unknown): NextResponse {
  unstable_rethrow(error);
  if (error instanceof AuthError) {
    return NextResponse.json({ error: error.message }, { status: error.status });
  }
  if (error instanceof ApiError) {
    return NextResponse.json({ error: error.message }, { status: error.status });
  }

  console.error("[WordsUnlimited API Error]", error);
  return NextResponse.json(
    { error: "Internal server error" },
    { status: 500 }
  );
}
