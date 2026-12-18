import { describe, expect, it } from "vitest";
import {
  aggregateKeyboardState,
  calculateScore,
  evaluateBoard,
  evaluateGuess,
} from "./wordleEngine";
import {
  getDictionaryStats,
  getTargetWordForLevel,
  isValidGuess,
} from "./wordLists";

describe("wordleEngine - evaluateGuess", () => {
  it("marks all letters GREEN on an exact match and normalizes case/whitespace", () => {
    expect(evaluateGuess(" crane ", "CRANE")).toEqual([
      "GREEN",
      "GREEN",
      "GREEN",
      "GREEN",
      "GREEN",
    ]);
  });

  it("marks all letters GRAY when there are no matches", () => {
    expect(evaluateGuess("PLUMB", "CRANE")).toEqual([
      "GRAY",
      "GRAY",
      "GRAY",
      "GRAY",
      "GRAY",
    ]);
  });

  it("handles mixed GREEN, YELLOW, and GRAY positions", () => {
    expect(evaluateGuess("REACT", "CRANE")).toEqual([
      "YELLOW",
      "YELLOW",
      "GREEN",
      "YELLOW",
      "GRAY",
    ]);
  });

  it("handles duplicate letters: target ABBEY, guess BABES", () => {
    expect(evaluateGuess("BABES", "ABBEY")).toEqual([
      "YELLOW",
      "YELLOW",
      "GREEN",
      "GREEN",
      "GRAY",
    ]);
  });

  it("handles duplicate letters: target ABBEY, guess KEBAB", () => {
    expect(evaluateGuess("KEBAB", "ABBEY")).toEqual([
      "GRAY",
      "YELLOW",
      "GREEN",
      "YELLOW",
      "YELLOW",
    ]);
  });

  it("does not over-credit extra guessed duplicates when exact match consumes the only target letter", () => {
    // CRANE has a single E at index 4; EERIE has E at 0, 1, 4
    expect(evaluateGuess("EERIE", "CRANE")).toEqual([
      "GRAY",
      "GRAY",
      "YELLOW",
      "GRAY",
      "GREEN",
    ]);
  });

  it("handles duplicate letters across GREEN and YELLOW counts (target SPEED, guess EPEES)", () => {
    // SPEED has P at 1, E at 2, E at 3 -> both Es are GREEN, so leading E is GRAY
    expect(evaluateGuess("EPEES", "SPEED")).toEqual([
      "GRAY",
      "GREEN",
      "GREEN",
      "GREEN",
      "YELLOW",
    ]);
  });

  it("handles duplicate letters in target when guess has fewer or different positions (target APPLE, guess PAPAL)", () => {
    expect(evaluateGuess("PAPAL", "APPLE")).toEqual([
      "YELLOW",
      "YELLOW",
      "GREEN",
      "GRAY",
      "YELLOW",
    ]);
  });

  it("throws when guess or target is not 5 letters", () => {
    expect(() => evaluateGuess("CAT", "CRANE")).toThrow();
    expect(() => evaluateGuess("CRANES", "CRANE")).toThrow();
  });
});

describe("wordleEngine - aggregateKeyboardState", () => {
  it("upgrades key colors with priority GREEN > YELLOW > GRAY and never downgrades", () => {
    const keyboard = aggregateKeyboardState([
      { word: "EERIE", colors: ["GRAY", "GRAY", "YELLOW", "GRAY", "GREEN"] },
      { word: "CRANE", colors: ["GREEN", "GREEN", "GREEN", "GREEN", "GREEN"] },
      { word: "ROATE", colors: ["YELLOW", "GRAY", "YELLOW", "GRAY", "GREEN"] },
    ]);

    // E was GRAY at idx 0/1 and GREEN at idx 4 -> must stay GREEN
    expect(keyboard.E).toBe("GREEN");
    // R was YELLOW in EERIE, upgraded to GREEN in CRANE, then YELLOW in ROATE -> must stay GREEN
    expect(keyboard.R).toBe("GREEN");
    // I was GRAY in EERIE
    expect(keyboard.I).toBe("GRAY");
    // O and T were GRAY in ROATE
    expect(keyboard.O).toBe("GRAY");
    expect(keyboard.T).toBe("GRAY");
  });
});

describe("wordleEngine - calculateScore", () => {
  it("awards expected points for attempts 1 through 6 and 0 on loss", () => {
    expect(calculateScore(true, 1)).toBe(1000);
    expect(calculateScore(true, 2)).toBe(500);
    expect(calculateScore(true, 3)).toBe(400);
    expect(calculateScore(true, 4)).toBe(300);
    expect(calculateScore(true, 5)).toBe(200);
    expect(calculateScore(true, 6)).toBe(100);
    expect(calculateScore(false, 6)).toBe(0);
    expect(calculateScore(false, 1)).toBe(0);
  });
});

describe("wordleEngine - evaluateBoard", () => {
  it("returns IN_PROGRESS with 0 points when under 6 failed attempts", () => {
    const board = evaluateBoard(["SLATE", "BRICK"], "CRANE");
    expect(board.status).toBe("IN_PROGRESS");
    expect(board.attempts).toHaveLength(2);
    expect(board.pointsEarned).toBe(0);
  });

  it("returns WON with attempt-based points when target is guessed", () => {
    const board = evaluateBoard(["SLATE", "BRICK", "CRANE"], "CRANE");
    expect(board.status).toBe("WON");
    expect(board.pointsEarned).toBe(400);
    expect(board.keyboardState.C).toBe("GREEN");
  });

  it("returns LOST with 0 points on 6th failed attempt", () => {
    const board = evaluateBoard(
      ["SLATE", "BRICK", "MOUND", "FIGHT", "PLUMB", "SHARK"],
      "CRANE"
    );
    expect(board.status).toBe("LOST");
    expect(board.attempts).toHaveLength(6);
    expect(board.pointsEarned).toBe(0);
  });
});

describe("wordLists - server dictionaries", () => {
  it("loads 12,972 valid guesses and 2,315 level solutions", () => {
    const stats = getDictionaryStats();
    expect(stats.validGuessesCount).toBe(12972);
    expect(stats.solutionsCount).toBe(2315);
    expect(stats.maxLevel).toBe(2315);
  });

  it("resolves level words accurately and wraps beyond max level", () => {
    expect(getTargetWordForLevel(1)).toBe("DECAL");
    expect(getTargetWordForLevel(2315)).toBe("SKULK");
    expect(getTargetWordForLevel(2316)).toBe("DECAL");
  });

  it("validates dictionary membership case-insensitively", () => {
    expect(isValidGuess("crane")).toBe(true);
    expect(isValidGuess("ZZZZZ")).toBe(false);
    expect(isValidGuess("CAT")).toBe(false);
  });
});
