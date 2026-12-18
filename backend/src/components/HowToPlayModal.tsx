"use client";

import { useEffect } from "react";

interface HowToPlayModalProps {
  isOpen: boolean;
  onClose: () => void;
}

const EXAMPLES = [
  { letter: "W", colorClass: "bg-[#538D4E]", label: "Correct spot" },
  { letter: "I", colorClass: "bg-[#B59F3B]", label: "Wrong spot" },
  { letter: "U", colorClass: "bg-[#3A3A3C]", label: "Not in word" },
] as const;

const POINT_ROWS = [
  { label: "1st Try:", points: "1,000 pts" },
  { label: "2nd Try:", points: "500 pts" },
  { label: "3rd Try:", points: "400 pts" },
  { label: "4th Try:", points: "300 pts" },
  { label: "5th Try:", points: "200 pts" },
  { label: "6th Try:", points: "100 pts" },
] as const;

export function HowToPlayModal({ isOpen, onClose }: HowToPlayModalProps) {
  useEffect(() => {
    if (!isOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [isOpen, onClose]);

  if (!isOpen) return null;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-labelledby="how-to-play-title"
    >
      <div
        className="w-full max-w-sm rounded-xl border border-[#3A3A3C] bg-[#272729] p-6 text-[#D7DADC] shadow-2xl"
        onClick={(e) => e.stopPropagation()}
      >
        <h2
          id="how-to-play-title"
          className="text-center text-2xl font-bold text-white"
        >
          How to Play
        </h2>

        <p className="mt-4 text-sm text-[#D7DADC]">
          Guess the word in 6 tries. Colors indicate how close you are.
        </p>

        <hr className="my-4 border-[#3A3A3C]" />

        <div className="space-y-2.5">
          {EXAMPLES.map((item) => (
            <div key={item.letter} className="flex items-center gap-3">
              <div
                className={`flex h-10 w-10 items-center justify-center rounded ${item.colorClass} text-xl font-extrabold text-white`}
              >
                {item.letter}
              </div>
              <span className="text-sm text-[#D7DADC]">{item.label}</span>
            </div>
          ))}
        </div>

        <hr className="my-4 border-[#3A3A3C]" />

        <div className="flex items-center justify-center gap-1.5 text-base font-bold text-[#538D4E]">
          <span>🏆</span>
          <span>Point System</span>
        </div>

        <div className="mt-3 rounded-lg border border-[#3A3A3C] p-4">
          <div className="space-y-1 text-sm">
            {POINT_ROWS.map((row) => (
              <div key={row.label} className="flex items-center justify-between">
                <span className="font-bold text-white">{row.label}</span>
                <span className="text-white">{row.points}</span>
              </div>
            ))}
          </div>
        </div>

        <button
          type="button"
          onClick={onClose}
          className="mt-6 w-full rounded-lg bg-[#538D4E] py-2.5 text-sm font-bold text-white transition-colors hover:bg-[#5e9e58] active:scale-[0.99]"
        >
          Got it!
        </button>
      </div>
    </div>
  );
}
