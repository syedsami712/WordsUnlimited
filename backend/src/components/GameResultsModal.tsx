"use client";

import { useEffect } from "react";
import {
  EvaluatedAttempt,
  GameStatus,
  GlobalDistribution,
} from "@/lib/apiClient";

interface GameResultsModalProps {
  isOpen: boolean;
  level: number;
  status: GameStatus;
  attempts: EvaluatedAttempt[];
  targetWord?: string;
  pointsEarned?: number;
  globalDistribution?: GlobalDistribution;
  isAdvancing: boolean;
  onPlayNext: () => void;
  onShare: (shareText: string) => void;
  onClose: () => void;
}

export function buildShareText(
  targetWord: string,
  status: GameStatus,
  attempts: EvaluatedAttempt[]
): string {
  const tries = status === "WON" ? String(attempts.length) : "X";
  const rows = attempts
    .map((attempt) =>
      attempt.colors
        .map((color) => {
          if (color === "GREEN") return "🟩";
          if (color === "YELLOW") return "🟨";
          return "⬛";
        })
        .join("")
    )
    .join("\n");

  return `Wordle ${targetWord} ${tries}/6\n\n${rows}`;
}

export function GameResultsModal({
  isOpen,
  level,
  status,
  attempts,
  targetWord = "",
  pointsEarned = 0,
  globalDistribution,
  isAdvancing,
  onPlayNext,
  onShare,
  onClose,
}: GameResultsModalProps) {
  useEffect(() => {
    if (!isOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [isOpen, onClose]);

  if (!isOpen || status === "IN_PROGRESS") return null;

  const isWin = status === "WON";
  const triesCounts = ([1, 2, 3, 4, 5, 6] as const).map((tryNum) => {
    const key = String(tryNum) as "1" | "2" | "3" | "4" | "5" | "6";
    return {
      tryNum,
      count: globalDistribution?.tries[key] ?? 0,
    };
  });
  const maxCount = Math.max(1, ...triesCounts.map((t) => t.count));

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-labelledby="results-title"
    >
      <div
        className="relative w-full max-w-sm rounded-xl border border-[#3A3A3C] bg-[#121213] p-6 text-[#D7DADC] shadow-2xl"
        onClick={(e) => e.stopPropagation()}
      >
        <button
          type="button"
          onClick={onClose}
          aria-label="Close results"
          className="absolute right-3 top-3 flex h-8 w-8 items-center justify-center rounded text-sm text-[#818384] transition-colors hover:bg-[#272729] hover:text-white"
        >
          ✕
        </button>

        <div className="flex flex-col items-center text-center">
          <h2 id="results-title" className="text-lg font-extrabold text-white">
            {isWin ? `Level ${level} Complete!` : `Level ${level} — Out of Tries`}
          </h2>

          {!isWin && targetWord && (
            <div className="mt-2 rounded bg-[#3A3A3C] px-3 py-1 text-base font-extrabold tracking-widest text-white">
              {targetWord}
            </div>
          )}

          <p className="mt-3 text-base font-extrabold text-[#538D4E]">
            Points +{pointsEarned}
          </p>
        </div>

        <div className="mt-5">
          <h3 className="text-center text-xs font-bold tracking-wider text-white">
            GLOBAL GUESS DISTRIBUTION
          </h3>

          <div className="mt-3 space-y-1.5">
            {triesCounts.map(({ tryNum, count }) => {
              const isCurrentWinRow = isWin && attempts.length === tryNum;
              const barColor = isCurrentWinRow
                ? "bg-[#538D4E]"
                : "bg-[#3A3A3C]";
              const widthPct = Math.max(10, Math.round((count / maxCount) * 100));

              return (
                <div key={tryNum} className="flex items-center gap-2 text-xs">
                  <span className="w-3 font-bold text-white">{tryNum}</span>
                  <div className="flex-1">
                    <div
                      style={{ width: `${widthPct}%` }}
                      className={`flex h-6 items-center justify-end px-2 font-bold text-white transition-all duration-300 ${barColor}`}
                    >
                      {count}
                    </div>
                  </div>
                </div>
              );
            })}
          </div>

          {globalDistribution && (
            <div className="mt-3 flex justify-center gap-4 text-[11px] text-[#818384]">
              <span>Total Plays: {globalDistribution.totalPlays}</span>
              <span>Fails: {globalDistribution.fails}</span>
            </div>
          )}
        </div>

        <div className="mt-6 grid grid-cols-2 gap-3">
          <button
            type="button"
            disabled={isAdvancing}
            onClick={onPlayNext}
            className="flex h-12 items-center justify-center rounded-lg bg-[#3A3A3C] text-sm font-bold text-white transition-colors hover:bg-[#49494c] active:scale-[0.99] disabled:cursor-not-allowed disabled:opacity-60"
          >
            {isAdvancing ? "Loading..." : "Play Next"}
          </button>
          <button
            type="button"
            onClick={() => onShare(buildShareText(targetWord, status, attempts))}
            className="flex h-12 items-center justify-center rounded-lg bg-[#538D4E] text-sm font-bold text-white transition-colors hover:bg-[#5e9e58] active:scale-[0.99]"
          >
            Share 🔗
          </button>
        </div>
      </div>
    </div>
  );
}
