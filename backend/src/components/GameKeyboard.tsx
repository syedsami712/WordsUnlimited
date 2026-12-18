"use client";

import { useEffect } from "react";
import { KeyboardState, TileColor } from "@/lib/apiClient";

const KEYBOARD_ROWS = [
  ["Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"],
  ["A", "S", "D", "F", "G", "H", "J", "K", "L"],
  ["ENTER", "Z", "X", "C", "V", "B", "N", "M", "⌫"],
] as const;

interface GameKeyboardProps {
  keyboardState: KeyboardState;
  disabled: boolean;
  onKey: (letter: string) => void;
  onDelete: () => void;
  onEnter: () => void;
}

function getKeyColorClass(color?: TileColor): string {
  switch (color) {
    case "GREEN":
      return "bg-[#538D4E] text-white hover:bg-[#5e9e58]";
    case "YELLOW":
      return "bg-[#B59F3B] text-white hover:bg-[#c4ad43]";
    case "GRAY":
      return "bg-[#3A3A3C] text-white hover:bg-[#474749]";
    default:
      return "bg-[#818384] text-white hover:bg-[#919394]";
  }
}

export function GameKeyboard({
  keyboardState,
  disabled,
  onKey,
  onDelete,
  onEnter,
}: GameKeyboardProps) {
  useEffect(() => {
    const handleKeyDown = (event: KeyboardEvent) => {
      if (disabled) return;
      if (event.ctrlKey || event.metaKey || event.altKey) return;

      const target = event.target as HTMLElement | null;
      if (
        target &&
        (target.tagName === "INPUT" ||
          target.tagName === "TEXTAREA" ||
          target.isContentEditable)
      ) {
        return;
      }

      if (event.key === "Enter") {
        event.preventDefault();
        onEnter();
        return;
      }

      if (event.key === "Backspace") {
        event.preventDefault();
        onDelete();
        return;
      }

      if (/^[a-zA-Z]$/.test(event.key)) {
        event.preventDefault();
        onKey(event.key.toUpperCase());
      }
    };

    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [disabled, onDelete, onEnter, onKey]);

  return (
    <div
      className="mx-auto flex w-full max-w-lg flex-col gap-1.5 px-1.5 pb-2 sm:px-3 sm:pb-4"
      role="group"
      aria-label="On-screen keyboard"
    >
      {KEYBOARD_ROWS.map((row, rowIndex) => (
        <div key={rowIndex} className="flex w-full justify-center gap-1 sm:gap-1.5">
          {rowIndex === 1 && <div className="flex-[0.5]" aria-hidden="true" />}

          {row.map((keyLabel) => {
            const isAction = keyLabel === "ENTER" || keyLabel === "⌫";
            const colorClass = isAction
              ? getKeyColorClass(undefined)
              : getKeyColorClass(keyboardState[keyLabel]);
            const flexClass = isAction ? "flex-[1.5]" : "flex-1";
            const textSizeClass =
              keyLabel === "ENTER"
                ? "text-[11px] sm:text-xs"
                : keyLabel === "⌫"
                ? "text-base sm:text-lg"
                : "text-sm sm:text-base";

            return (
              <button
                key={keyLabel}
                type="button"
                disabled={disabled}
                onClick={() => {
                  if (keyLabel === "ENTER") {
                    onEnter();
                  } else if (keyLabel === "⌫") {
                    onDelete();
                  } else {
                    onKey(keyLabel);
                  }
                }}
                aria-label={keyLabel === "⌫" ? "Backspace" : keyLabel}
                className={`${flexClass} ${colorClass} ${textSizeClass} flex h-13 select-none items-center justify-center rounded font-bold uppercase transition-transform active:scale-95 disabled:cursor-not-allowed disabled:opacity-60 sm:h-14`}
              >
                {keyLabel}
              </button>
            );
          })}

          {rowIndex === 1 && <div className="flex-[0.5]" aria-hidden="true" />}
        </div>
      ))}
    </div>
  );
}
