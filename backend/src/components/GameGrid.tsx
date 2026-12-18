"use client";

import { EvaluatedAttempt, TileColor } from "@/lib/apiClient";

const MAX_ROWS = 6;
const WORD_LENGTH = 5;

interface GameGridProps {
  attempts: EvaluatedAttempt[];
  currentGuess: string;
  shakeTrigger: number;
  lastRevealedRow: number | null;
}

function getTileBgClass(color?: TileColor): string {
  switch (color) {
    case "GREEN":
      return "bg-[#538D4E] border-[#538D4E] text-white";
    case "YELLOW":
      return "bg-[#B59F3B] border-[#B59F3B] text-white";
    case "GRAY":
      return "bg-[#3A3A3C] border-[#3A3A3C] text-white";
    default:
      return "bg-[#121213] text-[#D7DADC]";
  }
}

export function GameGrid({
  attempts,
  currentGuess,
  shakeTrigger,
  lastRevealedRow,
}: GameGridProps) {
  const activeRowIndex = attempts.length;

  return (
    <div
      className="mx-auto flex w-full max-w-[340px] flex-col gap-1.5 px-2 sm:max-w-[360px]"
      role="grid"
      aria-label="Wordle game board"
    >
      {Array.from({ length: MAX_ROWS }).map((_, rowIdx) => {
        const submittedAttempt = attempts[rowIdx];
        const isActiveRow = rowIdx === activeRowIndex && rowIdx < MAX_ROWS;
        const rowShouldShake = isActiveRow && shakeTrigger > 0;

        return (
          <div
            key={rowShouldShake ? `row-${rowIdx}-shake-${shakeTrigger}` : `row-${rowIdx}`}
            role="row"
            className={`grid grid-cols-5 gap-1.5 ${
              rowShouldShake ? "animate-row-shake" : ""
            }`}
          >
            {Array.from({ length: WORD_LENGTH }).map((__, colIdx) => {
              let letter = "";
              let tileColor: TileColor | undefined;
              let borderClass = "border border-[#3A3A3C]";
              let animClass = "";
              let animDelay: string | undefined;

              if (submittedAttempt) {
                letter = submittedAttempt.word[colIdx] ?? "";
                tileColor = submittedAttempt.colors[colIdx];
                borderClass = "border";
                if (lastRevealedRow === rowIdx) {
                  animClass = "animate-tile-flip";
                  animDelay = `${colIdx * 75}ms`;
                }
              } else if (isActiveRow) {
                letter = currentGuess[colIdx] ?? "";
                if (letter) {
                  borderClass = "border-2 border-[#565758]";
                  animClass = "animate-tile-pop";
                }
              }

              return (
                <div
                  key={`${rowIdx}-${colIdx}-${letter}-${tileColor ?? "empty"}`}
                  role="gridcell"
                  style={animDelay ? { animationDelay: animDelay } : undefined}
                  className={`flex aspect-square w-full select-none items-center justify-center rounded-[2px] text-2xl font-extrabold uppercase transition-colors sm:text-3xl ${borderClass} ${getTileBgClass(
                    tileColor
                  )} ${animClass}`}
                >
                  {letter}
                </div>
              );
            })}
          </div>
        );
      })}
    </div>
  );
}
