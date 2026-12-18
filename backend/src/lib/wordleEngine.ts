export type TileColor = "GREEN" | "YELLOW" | "GRAY";
export type GameStatus = "IN_PROGRESS" | "WON" | "LOST";

export interface EvaluatedAttempt {
  word: string;
  colors: TileColor[];
}

export type KeyboardState = Record<string, TileColor>;

export const MAX_ATTEMPTS = 6;
export const WORD_LENGTH = 5;

const COLOR_PRIORITY: Record<TileColor, number> = {
  GRAY: 1,
  YELLOW: 2,
  GREEN: 3,
};

const SCORE_BY_ATTEMPT: Record<number, number> = {
  1: 1000,
  2: 500,
  3: 400,
  4: 300,
  5: 200,
  6: 100,
};

/**
 * Evaluates a 5-letter guess against the 5-letter target word using the
 * standard two-pass Wordle algorithm so duplicate letters are handled accurately.
 */
export function evaluateGuess(guessInput: string, targetInput: string): TileColor[] {
  const guess = guessInput.trim().toUpperCase();
  const target = targetInput.trim().toUpperCase();

  if (guess.length !== WORD_LENGTH || target.length !== WORD_LENGTH) {
    throw new Error(`Both guess and target must be ${WORD_LENGTH} letters.`);
  }

  const colors: TileColor[] = Array<TileColor>(WORD_LENGTH).fill("GRAY");
  const remainingCounts: Record<string, number> = {};

  for (let i = 0; i < WORD_LENGTH; i++) {
    const ch = target[i];
    remainingCounts[ch] = (remainingCounts[ch] ?? 0) + 1;
  }

  // Pass 1: Exact position matches (GREEN)
  for (let i = 0; i < WORD_LENGTH; i++) {
    if (guess[i] === target[i]) {
      colors[i] = "GREEN";
      remainingCounts[guess[i]] -= 1;
    }
  }

  // Pass 2: Misplaced letters respecting remaining unmatched counts (YELLOW)
  for (let i = 0; i < WORD_LENGTH; i++) {
    if (colors[i] === "GREEN") continue;

    const ch = guess[i];
    if ((remainingCounts[ch] ?? 0) > 0) {
      colors[i] = "YELLOW";
      remainingCounts[ch] -= 1;
    }
  }

  return colors;
}

/**
 * Aggregates letter states across all attempts in a round.
 * Priority: GREEN > YELLOW > GRAY.
 */
export function aggregateKeyboardState(attempts: EvaluatedAttempt[]): KeyboardState {
  const keyboard: KeyboardState = {};

  for (const attempt of attempts) {
    for (let i = 0; i < attempt.word.length; i++) {
      const letter = attempt.word[i].toUpperCase();
      const nextColor = attempt.colors[i];
      const existingColor = keyboard[letter];

      if (!existingColor || COLOR_PRIORITY[nextColor] > COLOR_PRIORITY[existingColor]) {
        keyboard[letter] = nextColor;
      }
    }
  }

  return keyboard;
}

/**
 * Calculates points awarded for a finished round.
 * 1st try: 1000, 2nd: 500, 3rd: 400, 4th: 300, 5th: 200, 6th: 100, Loss: 0.
 */
export function calculateScore(won: boolean, attemptNumber: number): number {
  if (!won) return 0;
  return SCORE_BY_ATTEMPT[attemptNumber] ?? 0;
}

export function isWinningAttempt(colors: TileColor[]): boolean {
  return colors.length === WORD_LENGTH && colors.every((color) => color === "GREEN");
}

export function determineGameStatus(
  attempts: EvaluatedAttempt[],
  targetWord: string
): GameStatus {
  const normalizedTarget = targetWord.trim().toUpperCase();
  if (attempts.some((attempt) => attempt.word.toUpperCase() === normalizedTarget)) {
    return "WON";
  }
  if (attempts.length >= MAX_ATTEMPTS) {
    return "LOST";
  }
  return "IN_PROGRESS";
}

export function evaluateBoard(
  guesses: string[],
  targetWord: string
): {
  attempts: EvaluatedAttempt[];
  keyboardState: KeyboardState;
  status: GameStatus;
  pointsEarned: number;
} {
  const normalizedTarget = targetWord.trim().toUpperCase();
  const attempts: EvaluatedAttempt[] = guesses.slice(0, MAX_ATTEMPTS).map((rawGuess) => {
    const word = rawGuess.trim().toUpperCase();
    return {
      word,
      colors: evaluateGuess(word, normalizedTarget),
    };
  });

  const keyboardState = aggregateKeyboardState(attempts);
  const status = determineGameStatus(attempts, normalizedTarget);
  const pointsEarned =
    status === "WON" ? calculateScore(true, attempts.length) : 0;

  return {
    attempts,
    keyboardState,
    status,
    pointsEarned,
  };
}
