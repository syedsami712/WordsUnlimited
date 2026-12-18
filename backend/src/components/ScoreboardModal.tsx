"use client";

import { useEffect, useState } from "react";
import { fetchMyStats, UserStatsResponse } from "@/lib/apiClient";

interface ScoreboardModalProps {
  isOpen: boolean;
  isGoogleLinked: boolean;
  onClose: () => void;
}

export function ScoreboardModal({
  isOpen,
  isGoogleLinked,
  onClose,
}: ScoreboardModalProps) {
  if (!isOpen) return null;

  return (
    <ScoreboardModalContent
      isGoogleLinked={isGoogleLinked}
      onClose={onClose}
    />
  );
}

function ScoreboardModalContent({
  isGoogleLinked,
  onClose,
}: Omit<ScoreboardModalProps, "isOpen">) {
  const [stats, setStats] = useState<UserStatsResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;

    fetchMyStats()
      .then((data) => {
        if (!cancelled) {
          setStats(data);
        }
      })
      .catch((err) => {
        if (!cancelled) {
          setError(
            err instanceof Error ? err.message : "Failed to load statistics."
          );
        }
      })
      .finally(() => {
        if (!cancelled) {
          setIsLoading(false);
        }
      });

    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKeyDown);

    return () => {
      cancelled = true;
      window.removeEventListener("keydown", onKeyDown);
    };
  }, [onClose]);

  const statItems = stats
    ? [
        { value: stats.gamesPlayed, label: "Played" },
        { value: stats.wins, label: "Wins" },
        { value: stats.losses, label: "Losses" },
        { value: stats.totalScore, label: "Score" },
        { value: stats.level, label: "Level" },
      ]
    : [];

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-labelledby="scoreboard-title"
    >
      <div
        className="w-full max-w-sm rounded-xl border border-[#3A3A3C] bg-[#272729] p-6 text-[#D7DADC] shadow-2xl"
        onClick={(e) => e.stopPropagation()}
      >
        <h2
          id="scoreboard-title"
          className="text-center text-xl font-extrabold tracking-wide text-white"
        >
          STATISTICS
        </h2>

        <div className="mt-6 min-h-[76px]">
          {isLoading ? (
            <div className="flex items-center justify-center py-4">
              <div className="h-8 w-8 animate-spin rounded-full border-3 border-[#3A3A3C] border-t-[#538D4E]" />
            </div>
          ) : error ? (
            <p className="text-center text-sm text-red-400">{error}</p>
          ) : (
            <div className="grid grid-cols-5 gap-2 text-center">
              {statItems.map((item) => (
                <div key={item.label} className="flex flex-col items-center">
                  <span className="text-2xl font-bold text-white">
                    {item.value}
                  </span>
                  <span className="text-[11px] text-[#818384]">
                    {item.label}
                  </span>
                </div>
              ))}
            </div>
          )}
        </div>

        {!isGoogleLinked && (
          <p className="mt-4 text-center text-xs text-[#818384]">
            Playing anonymously. Tap 🔄 in the header to link Google and keep
            your stats across devices.
          </p>
        )}

        <button
          type="button"
          onClick={onClose}
          className="mt-6 w-full rounded-lg bg-[#538D4E] py-2.5 text-sm font-bold text-white transition-colors hover:bg-[#5e9e58] active:scale-[0.99]"
        >
          Close
        </button>
      </div>
    </div>
  );
}
