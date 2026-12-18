import fs from "node:fs";
import path from "node:path";

if (typeof window !== "undefined") {
  throw new Error("wordLists must only be imported on the server.");
}

interface SolutionLevelEntry {
  Level: number;
  Word: string;
}

interface WordListsCache {
  validGuesses: Set<string>;
  solutionsByLevel: Map<number, string>;
  maxLevel: number;
}

const globalForWordLists = globalThis as unknown as {
  __wordsUnlimitedWordLists?: WordListsCache;
};

function loadWordLists(): WordListsCache {
  if (globalForWordLists.__wordsUnlimitedWordLists) {
    return globalForWordLists.__wordsUnlimitedWordLists;
  }

  const dataDir = path.join(process.cwd(), "src", "data");
  const guessesPath = path.join(dataDir, "guesses.csv");
  const solutionsPath = path.join(dataDir, "solutions_level.json");

  const guessesRaw = fs.readFileSync(guessesPath, "utf8");
  const validGuesses = new Set<string>();

  for (const line of guessesRaw.split(/\r?\n/)) {
    const normalized = line.trim().replace(/[^a-zA-Z]/g, "").toUpperCase();
    if (normalized.length === 5) {
      validGuesses.add(normalized);
    }
  }

  const solutionsRaw = fs.readFileSync(solutionsPath, "utf8");
  const parsedSolutions = JSON.parse(solutionsRaw) as SolutionLevelEntry[];
  const solutionsByLevel = new Map<number, string>();
  let maxLevel = 0;

  for (const entry of parsedSolutions) {
    const level = Number(entry.Level);
    const word = String(entry.Word).trim().toUpperCase();
    if (Number.isInteger(level) && level > 0 && word.length === 5) {
      solutionsByLevel.set(level, word);
      if (level > maxLevel) {
        maxLevel = level;
      }
    }
  }

  if (validGuesses.size === 0 || solutionsByLevel.size === 0) {
    throw new Error("Failed to load word dictionaries from src/data.");
  }

  const cache: WordListsCache = {
    validGuesses,
    solutionsByLevel,
    maxLevel,
  };

  globalForWordLists.__wordsUnlimitedWordLists = cache;
  return cache;
}

export function getValidGuesses(): Set<string> {
  return loadWordLists().validGuesses;
}

export function isValidGuess(word: string): boolean {
  const normalized = word.trim().toUpperCase();
  return /^[A-Z]{5}$/.test(normalized) && loadWordLists().validGuesses.has(normalized);
}

export function getTargetWordForLevel(level: number): string {
  if (!Number.isInteger(level) || level < 1) {
    throw new Error(`Invalid level: ${level}`);
  }

  const { solutionsByLevel, maxLevel } = loadWordLists();
  const direct = solutionsByLevel.get(level);
  if (direct) {
    return direct;
  }

  // Support unlimited progression beyond the 2,315 curated entries deterministically.
  const wrappedLevel = ((level - 1) % maxLevel) + 1;
  const wrappedWord = solutionsByLevel.get(wrappedLevel);
  if (!wrappedWord) {
    throw new Error(`No target word found for level ${level}`);
  }
  return wrappedWord;
}

export function getDictionaryStats(): {
  validGuessesCount: number;
  solutionsCount: number;
  maxLevel: number;
} {
  const { validGuesses, solutionsByLevel, maxLevel } = loadWordLists();
  return {
    validGuessesCount: validGuesses.size,
    solutionsCount: solutionsByLevel.size,
    maxLevel,
  };
}
