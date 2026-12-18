"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { User } from "firebase/auth";
import { GameGrid } from "@/components/GameGrid";
import { GameHeader } from "@/components/GameHeader";
import { GameKeyboard } from "@/components/GameKeyboard";
import { GameResultsModal } from "@/components/GameResultsModal";
import { HowToPlayModal } from "@/components/HowToPlayModal";
import { ScoreboardModal } from "@/components/ScoreboardModal";
import {
  advanceNextLevel,
  ApiClientError,
  CurrentGameResponse,
  fetchCurrentGame,
  submitGuess,
} from "@/lib/apiClient";
import {
  ensureAnonymousOrExistingUser,
  syncWithGoogle,
} from "@/lib/firebaseClient";

export function WordsUnlimitedGame() {
  const [user, setUser] = useState<User | null>(null);
  const [game, setGame] = useState<CurrentGameResponse | null>(null);
  const [isLoadingGame, setIsLoadingGame] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [currentGuess, setCurrentGuess] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isAdvancing, setIsAdvancing] = useState(false);
  const [isSyncingGoogle, setIsSyncingGoogle] = useState(false);

  const [shakeTrigger, setShakeTrigger] = useState(0);
  const [lastRevealedRow, setLastRevealedRow] = useState<number | null>(null);

  const [showHowToPlay, setShowHowToPlay] = useState(false);
  const [showScoreboard, setShowScoreboard] = useState(false);
  const [showResults, setShowResults] = useState(false);

  const [toastMessage, setToastMessage] = useState<string | null>(null);
  const toastTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const resultsTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  const showToast = useCallback((message: string) => {
    setToastMessage(message);
    if (toastTimerRef.current) {
      clearTimeout(toastTimerRef.current);
    }
    toastTimerRef.current = setTimeout(() => {
      setToastMessage(null);
    }, 2200);
  }, []);

  useEffect(() => {
    return () => {
      if (toastTimerRef.current) clearTimeout(toastTimerRef.current);
      if (resultsTimerRef.current) clearTimeout(resultsTimerRef.current);
    };
  }, []);

  const applyCurrentGame = useCallback((current: CurrentGameResponse) => {
    setGame(current);
    setCurrentGuess("");
    setLastRevealedRow(null);
    setShowResults(current.status !== "IN_PROGRESS");
  }, []);

  const loadBoard = useCallback(async () => {
    setIsLoadingGame(true);
    setLoadError(null);
    try {
      const current = await fetchCurrentGame();
      applyCurrentGame(current);
    } catch (err) {
      setLoadError(
        err instanceof Error ? err.message : "Failed to load current game."
      );
    } finally {
      setIsLoadingGame(false);
    }
  }, [applyCurrentGame]);

  useEffect(() => {
    const unsubscribe = ensureAnonymousOrExistingUser(
      (nextUser) => {
        setUser(nextUser);
      },
      (err) => {
        setLoadError(err.message);
        setIsLoadingGame(false);
      }
    );
    return unsubscribe;
  }, []);

  const activeUid = user?.uid ?? null;
  useEffect(() => {
    if (!activeUid) return;
    let cancelled = false;

    fetchCurrentGame()
      .then((current) => {
        if (!cancelled) {
          setLoadError(null);
          applyCurrentGame(current);
        }
      })
      .catch((err) => {
        if (!cancelled) {
          setLoadError(
            err instanceof Error ? err.message : "Failed to load current game."
          );
        }
      })
      .finally(() => {
        if (!cancelled) {
          setIsLoadingGame(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [activeUid, applyCurrentGame]);

  const isGoogleLinked = Boolean(
    user &&
      !user.isAnonymous &&
      user.providerData.some((provider) => provider.providerId === "google.com")
  );

  const handleKey = useCallback(
    (letter: string) => {
      if (isSubmitting || game?.status !== "IN_PROGRESS") return;
      setCurrentGuess((prev) => (prev.length < 5 ? prev + letter : prev));
    },
    [game?.status, isSubmitting]
  );

  const handleDelete = useCallback(() => {
    if (isSubmitting || game?.status !== "IN_PROGRESS") return;
    setCurrentGuess((prev) => (prev.length > 0 ? prev.slice(0, -1) : prev));
  }, [game?.status, isSubmitting]);

  const handleEnter = useCallback(async () => {
    if (isSubmitting || !game || game.status !== "IN_PROGRESS") return;

    if (currentGuess.length < 5) {
      setShakeTrigger((prev) => prev + 1);
      showToast("Not enough letters");
      return;
    }

    setIsSubmitting(true);
    try {
      const response = await submitGuess(currentGuess);
      const revealedIndex = response.attempts.length - 1;

      setGame({
        level: response.level,
        status: response.status,
        attempts: response.attempts,
        keyboardState: response.keyboardState,
        targetWord: response.targetWord,
        pointsEarned: response.pointsEarned,
        globalDistribution: response.globalDistribution,
      });
      setCurrentGuess("");
      setLastRevealedRow(revealedIndex);

      if (response.status !== "IN_PROGRESS") {
        if (resultsTimerRef.current) clearTimeout(resultsTimerRef.current);
        resultsTimerRef.current = setTimeout(() => {
          setShowResults(true);
        }, 550);
      }
    } catch (err) {
      setShakeTrigger((prev) => prev + 1);
      if (err instanceof ApiClientError) {
        showToast(err.message);
      } else {
        showToast("Failed to submit guess");
      }
    } finally {
      setIsSubmitting(false);
    }
  }, [currentGuess, game, isSubmitting, showToast]);

  const handlePlayNext = useCallback(async () => {
    if (isAdvancing) return;
    setIsAdvancing(true);
    try {
      const nextGame = await advanceNextLevel();
      setGame(nextGame);
      setCurrentGuess("");
      setLastRevealedRow(null);
      setShowResults(false);
    } catch (err) {
      showToast(
        err instanceof Error ? err.message : "Failed to load next level."
      );
    } finally {
      setIsAdvancing(false);
    }
  }, [isAdvancing, showToast]);

  const handleSyncGoogle = useCallback(async () => {
    if (isGoogleLinked || isSyncingGoogle) return;
    setIsSyncingGoogle(true);
    try {
      const syncedUser = await syncWithGoogle();
      setUser(syncedUser);
      showToast("Synced with Google");
    } catch (err: unknown) {
      const code =
        typeof err === "object" && err !== null && "code" in err
          ? String((err as { code: unknown }).code)
          : "";
      if (
        code !== "auth/popup-closed-by-user" &&
        code !== "auth/cancelled-popup-request"
      ) {
        showToast(
          err instanceof Error ? err.message : "Google Sign-In failed."
        );
      }
    } finally {
      setIsSyncingGoogle(false);
    }
  }, [isGoogleLinked, isSyncingGoogle, showToast]);

  const handleShare = useCallback(
    async (shareText: string) => {
      try {
        if (navigator.clipboard?.writeText) {
          await navigator.clipboard.writeText(shareText);
        } else {
          const textarea = document.createElement("textarea");
          textarea.value = shareText;
          textarea.style.position = "fixed";
          textarea.style.opacity = "0";
          document.body.appendChild(textarea);
          textarea.select();
          document.execCommand("copy");
          document.body.removeChild(textarea);
        }
        showToast("Copied to clipboard");
      } catch {
        showToast("Unable to copy to clipboard");
      }
    },
    [showToast]
  );

  const isModalOpen = showHowToPlay || showScoreboard || showResults;
  const isKeyboardDisabled =
    isLoadingGame ||
    isSubmitting ||
    isModalOpen ||
    !game ||
    game.status !== "IN_PROGRESS";

  return (
    <div className="flex min-h-dvh flex-col bg-[#121213] text-[#D7DADC]">
      <GameHeader
        level={game?.level ?? null}
        isGoogleLinked={isGoogleLinked}
        isSyncing={isSyncingGoogle}
        userLabel={user?.displayName ?? user?.email ?? null}
        onOpenStats={() => setShowScoreboard(true)}
        onOpenHelp={() => setShowHowToPlay(true)}
        onSyncGoogle={handleSyncGoogle}
      />

      {toastMessage && (
        <div
          role="status"
          aria-live="polite"
          className="pointer-events-none fixed left-1/2 top-16 z-50 -translate-x-1/2 rounded-md bg-white px-4 py-2 text-sm font-bold text-[#121213] shadow-lg"
        >
          {toastMessage}
        </div>
      )}

      <main className="mx-auto flex w-full max-w-lg flex-1 flex-col items-center justify-between py-3 sm:py-5">
        {isLoadingGame ? (
          <div className="flex flex-1 flex-col items-center justify-center gap-3">
            <div className="h-9 w-9 animate-spin rounded-full border-3 border-[#3A3A3C] border-t-[#538D4E]" />
            <p className="text-sm text-[#818384]">Loading level...</p>
          </div>
        ) : loadError ? (
          <div className="flex flex-1 flex-col items-center justify-center gap-4 px-6 text-center">
            <p className="text-sm text-red-400">{loadError}</p>
            <button
              type="button"
              onClick={() => void loadBoard()}
              className="rounded-lg bg-[#538D4E] px-5 py-2.5 text-sm font-bold text-white hover:bg-[#5e9e58]"
            >
              Retry
            </button>
          </div>
        ) : (
          <>
            <div className="flex flex-1 items-center justify-center w-full">
              <GameGrid
                attempts={game?.attempts ?? []}
                currentGuess={currentGuess}
                shakeTrigger={shakeTrigger}
                lastRevealedRow={lastRevealedRow}
              />
            </div>

            {game && game.status !== "IN_PROGRESS" ? (
              <div className="flex w-full max-w-sm items-center justify-center gap-3 px-4 py-3">
                <button
                  type="button"
                  onClick={() => setShowResults(true)}
                  className="flex-1 rounded-lg bg-[#3A3A3C] py-3 text-sm font-bold text-white hover:bg-[#49494c]"
                >
                  View Results
                </button>
                <button
                  type="button"
                  disabled={isAdvancing}
                  onClick={() => void handlePlayNext()}
                  className="flex-1 rounded-lg bg-[#538D4E] py-3 text-sm font-bold text-white hover:bg-[#5e9e58] disabled:opacity-60"
                >
                  {isAdvancing ? "Loading..." : "Play Next"}
                </button>
              </div>
            ) : (
              <GameKeyboard
                keyboardState={game?.keyboardState ?? {}}
                disabled={isKeyboardDisabled}
                onKey={handleKey}
                onDelete={handleDelete}
                onEnter={() => void handleEnter()}
              />
            )}
          </>
        )}
      </main>

      <HowToPlayModal
        isOpen={showHowToPlay}
        onClose={() => setShowHowToPlay(false)}
      />

      <ScoreboardModal
        isOpen={showScoreboard}
        isGoogleLinked={isGoogleLinked}
        onClose={() => setShowScoreboard(false)}
      />

      {game && (
        <GameResultsModal
          isOpen={showResults}
          level={game.level}
          status={game.status}
          attempts={game.attempts}
          targetWord={game.targetWord}
          pointsEarned={game.pointsEarned}
          globalDistribution={game.globalDistribution}
          isAdvancing={isAdvancing}
          onPlayNext={() => void handlePlayNext()}
          onShare={(text) => void handleShare(text)}
          onClose={() => setShowResults(false)}
        />
      )}
    </div>
  );
}
