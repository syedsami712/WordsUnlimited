"use client";

interface GameHeaderProps {
  level: number | null;
  isGoogleLinked: boolean;
  isSyncing: boolean;
  userLabel?: string | null;
  onOpenStats: () => void;
  onOpenHelp: () => void;
  onSyncGoogle: () => void;
}

export function GameHeader({
  level,
  isGoogleLinked,
  isSyncing,
  userLabel,
  onOpenStats,
  onOpenHelp,
  onSyncGoogle,
}: GameHeaderProps) {
  return (
    <header className="w-full border-b border-[#3A3A3C] bg-[#121213]">
      <div className="mx-auto flex h-14 max-w-lg items-center justify-between px-3 sm:h-16 sm:px-4">
        <div className="flex items-center gap-1">
          <button
            type="button"
            onClick={onOpenStats}
            aria-label="Statistics"
            title="Statistics"
            className="flex h-10 w-10 items-center justify-center rounded-md text-xl text-[#D7DADC] transition-colors hover:bg-[#272729] active:scale-95"
          >
            ☰
          </button>
          <button
            type="button"
            onClick={onOpenHelp}
            aria-label="How to Play"
            title="How to Play"
            className="flex h-10 w-10 items-center justify-center rounded-md text-lg transition-colors hover:bg-[#272729] active:scale-95"
          >
            ❓
          </button>
        </div>

        <div className="flex flex-col items-center text-center">
          <h1 className="text-xl font-extrabold tracking-tight text-[#D7DADC] sm:text-2xl">
            WordsUnlimited
          </h1>
          <span className="text-xs font-bold tracking-wide text-[#D7DADC]/85 sm:text-sm">
            {level !== null ? `Game : ${level}` : "Game : ..."}
          </span>
        </div>

        <div className="flex w-20 items-center justify-end">
          <button
            type="button"
            onClick={onSyncGoogle}
            disabled={isGoogleLinked || isSyncing}
            aria-label={
              isGoogleLinked
                ? `Signed in with Google${userLabel ? ` (${userLabel})` : ""}`
                : "Sign in with Google to sync stats"
            }
            title={
              isGoogleLinked
                ? `Synced with Google${userLabel ? ` (${userLabel})` : ""}`
                : "Sign in with Google to sync stats"
            }
            className={`flex h-10 w-10 items-center justify-center rounded-md text-lg transition-colors ${
              isGoogleLinked
                ? "cursor-default opacity-95"
                : "hover:bg-[#272729] active:scale-95"
            } ${isSyncing ? "animate-spin" : ""}`}
          >
            {isGoogleLinked ? "✅" : "🔄"}
          </button>
        </div>
      </div>
    </header>
  );
}
