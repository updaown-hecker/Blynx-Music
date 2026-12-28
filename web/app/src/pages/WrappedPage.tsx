import {
  Check,
  ChevronLeft,
  ChevronRight,
  Copy,
  Download,
  Pause,
  Play,
  RotateCcw,
  Share2,
  Sparkles,
  Trash2,
  X,
} from 'lucide-react';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { toast } from '@/components/Toast';
import { artworkAtPixels } from '@/lib/artwork';
import { usePlayer } from '@/state/player';
import { recordToTrack, useWrappedHistory } from '@/wrapped/historyStore';
import { renderWrappedPoster } from '@/wrapped/poster';
import {
  buildSampleRecords,
  formatHour,
  formatMinutes,
  periodSinceMs,
  summarizeWrapped,
  type WrappedEntry,
  type WrappedPeriod,
  type WrappedSummary,
} from '@/wrapped/summarize';
import '@/wrapped/wrapped.css';

interface Look {
  field: string;
  shape: string;
  accent: string;
  ink: string;
}

// Same editorial flat-field palette as the Android app's WrappedScreen.kt
const LOOKS: Look[] = [
  { field: '#F3EDE2', shape: '#E2583E', accent: '#2F5D50', ink: '#1C1A17' }, // cream, terracotta
  { field: '#16302B', shape: '#A7C4A0', accent: '#F2C14E', ink: '#F3EDE2' }, // forest, sage
  { field: '#CDBDF2', shape: '#2D2A6E', accent: '#F6F1E7', ink: '#16153A' }, // lilac, indigo
  { field: '#F4D35E', shape: '#EE6C3B', accent: '#3A2A1A', ink: '#2A1A0A' }, // butter, tangerine
  { field: '#151A2E', shape: '#FF7E6B', accent: '#B9D7F0', ink: '#F5F1EA' }, // midnight, coral
  { field: '#F5CAC3', shape: '#5A2346', accent: '#E2583E', ink: '#2B0F20' }, // blush, plum
  { field: '#AED6EE', shape: '#1F4FBF', accent: '#F3EDE2', ink: '#0D1A33' }, // sky, cobalt
  { field: '#141414', shape: '#F3EDE2', accent: '#E2583E', ink: '#F3EDE2' }, // ink, cream
];

type SlideId =
  | 'intro'
  | 'minutes'
  | 'top-artist'
  | 'artists'
  | 'top-song'
  | 'songs'
  | 'clock'
  | 'months'
  | 'repeat'
  | 'summary';

const SLIDE_MS = 7_000;

const PERIODS: Array<{ id: WrappedPeriod; label: string }> = [
  { id: 'year', label: 'This year' },
  { id: 'month', label: 'Last 30 days' },
  { id: 'all', label: 'All time' },
];

function ArtBadge({
  entry,
  size = 128,
  round = false,
}: {
  entry: WrappedEntry;
  size?: number;
  round?: boolean;
}) {
  const src = entry.artworkUrl ? artworkAtPixels(entry.artworkUrl, size * 2) : null;
  const initials = entry.title
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((w) => w[0]?.toUpperCase() ?? '')
    .join('');

  return (
    <div
      style={{
        width: size,
        height: size,
        borderRadius: round ? '50%' : Math.max(14, size * 0.14),
        background: 'color-mix(in srgb, var(--w-ink) 16%, transparent)',
        color: 'var(--w-ink)',
        overflow: 'hidden',
        flexShrink: 0,
        display: 'grid',
        placeItems: 'center',
        border: '1.5px solid color-mix(in srgb, var(--w-ink) 20%, transparent)',
        boxShadow: '0 18px 42px rgba(0,0,0,0.18)',
      }}
    >
      {src ? (
        <img
          src={src}
          alt={entry.title}
          className="size-full object-cover"
          loading="eager"
          draggable={false}
        />
      ) : (
        <span style={{ fontSize: Math.max(18, size * 0.3), fontWeight: 800, letterSpacing: '-0.03em' }}>
          {initials || '♪'}
        </span>
      )}
    </div>
  );
}

function SlideBackground({ slide }: { slide: SlideId }) {
  if (slide === 'clock' || slide === 'months') {
    return (
      <div className="wrapped-bg" aria-hidden="true">
        <div className="wrapped-shape wrapped-shape-stripes" />
        <div className="wrapped-shape wrapped-shape-ring" />
      </div>
    );
  }
  if (slide === 'top-artist' || slide === 'repeat') {
    return (
      <div className="wrapped-bg" aria-hidden="true">
        <div className="wrapped-shape wrapped-shape-arc" />
        <div className="wrapped-shape wrapped-shape-ring" />
      </div>
    );
  }
  return (
    <div className="wrapped-bg" aria-hidden="true">
      <div className="wrapped-shape wrapped-shape-sun" />
      <div className="wrapped-shape wrapped-shape-ring" />
    </div>
  );
}

function formatSummaryText(summary: WrappedSummary, titleLabel: string, isPreview: boolean): string {
  const lines = [
    `Blynx Music Wrapped ${titleLabel}${isPreview ? ' (Preview)' : ''}`,
    `${summary.minutes.toLocaleString()} minutes listened · ${summary.plays.toLocaleString()} plays · ${summary.uniqueArtists} artists`,
  ];
  if (summary.topArtists.length > 0) {
    lines.push('', 'Top Artists:');
    summary.topArtists.slice(0, 5).forEach((a, i) => lines.push(`${i + 1}. ${a.title}`));
  }
  if (summary.topSongs.length > 0) {
    lines.push('', 'Top Songs:');
    summary.topSongs.slice(0, 5).forEach((s, i) => lines.push(`${i + 1}. ${s.title} — ${s.subtitle}`));
  }
  lines.push('', `${summary.clock.title} · Peak at ${formatHour(summary.peakHour)}`);
  return lines.join('\n');
}

export default function WrappedPage() {
  const navigate = useNavigate();
  const realRecords = useWrappedHistory((s) => s.records);
  const clearHistory = useWrappedHistory((s) => s.clear);

  const [period, setPeriod] = useState<WrappedPeriod>('year');
  const [previewMode, setPreviewMode] = useState(false);
  const [index, setIndex] = useState(0);
  const [paused, setPaused] = useState(false);
  const [progress, setProgress] = useState(0);
  const [copied, setCopied] = useState(false);
  const [savingPoster, setSavingPoster] = useState(false);
  const [confirmClear, setConfirmClear] = useState(false);

  const nowMs = useMemo(() => Date.now(), [period, previewMode, realRecords.length]);
  const sampleRecords = useMemo(() => buildSampleRecords(nowMs), [nowMs]);
  const activeRecords = previewMode ? sampleRecords : realRecords;
  const sinceMs = useMemo(() => periodSinceMs(period, nowMs), [period, nowMs]);
  const summary = useMemo(() => summarizeWrapped(activeRecords, sinceMs, nowMs), [activeRecords, sinceMs, nowMs]);

  const slides = useMemo<SlideId[]>(() => {
    const list: SlideId[] = ['intro'];
    if (!summary.isEmpty) {
      list.push('minutes');
      if (summary.topArtists.length > 0) list.push('top-artist');
      if (summary.topArtists.length >= 3) list.push('artists');
      if (summary.topSongs.length > 0) list.push('top-song');
      if (summary.topSongs.length >= 3) list.push('songs');
      list.push('clock');
      if (period !== 'month') list.push('months');
      if (summary.onRepeat || summary.first) list.push('repeat');
      list.push('summary');
    }
    return list;
  }, [summary, period]);

  const safeIndex = Math.min(index, slides.length - 1);
  const currentSlide = slides[safeIndex] ?? 'intro';
  const look = LOOKS[safeIndex % LOOKS.length]!;
  const year = new Date(nowMs).getFullYear();
  const titleLabel = period === 'year' ? String(year) : period === 'month' ? '30 Days' : 'All Time';

  const close = useCallback(() => {
    if ((window.history.state as { idx?: number } | null)?.idx) navigate(-1);
    else navigate('/home');
  }, [navigate]);

  const go = useCallback(
    (next: number) => {
      const clamped = Math.max(0, Math.min(slides.length - 1, next));
      setIndex(clamped);
      setProgress(0);
    },
    [slides.length],
  );

  // Reset slide index when switching period or preview mode.
  useEffect(() => {
    setIndex(0);
    setProgress(0);
  }, [period, previewMode]);

  // Auto-advance timer (stops on the summary slide or when paused/reduced-motion/empty).
  const reducedMotionRef = useRef(false);
  useEffect(() => {
    reducedMotionRef.current = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false;
  }, []);

  useEffect(() => {
    if (paused || reducedMotionRef.current || slides.length <= 1 || currentSlide === 'summary') {
      return;
    }
    let raf = 0;
    let last = performance.now();
    let elapsed = progress * SLIDE_MS;

    const tick = (now: number) => {
      elapsed += now - last;
      last = now;
      const next = Math.min(1, elapsed / SLIDE_MS);
      setProgress(next);
      if (next >= 1) {
        setIndex((i) => Math.min(slides.length - 1, i + 1));
        setProgress(0);
        return;
      }
      raf = requestAnimationFrame(tick);
    };

    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [safeIndex, paused, slides.length, currentSlide]);

  // Keyboard controls: Left/Right arrows, Space to pause/resume, Escape to close.
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        e.preventDefault();
        close();
      } else if (e.key === 'ArrowRight') {
        e.preventDefault();
        go(safeIndex + 1);
      } else if (e.key === 'ArrowLeft') {
        e.preventDefault();
        go(safeIndex - 1);
      } else if (e.key === ' ') {
        e.preventDefault();
        setPaused((p) => !p);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [close, go, safeIndex]);

  const playEntry = (entry: WrappedEntry) => {
    if (previewMode) {
      toast('Sample preview songs are not playable. Listen to your own tracks to unlock playback.');
      return;
    }
    const track = recordToTrack(entry.record);
    usePlayer.getState().playTrack(track, { title: `Wrapped ${titleLabel}`, type: 'library', id: 'wrapped' });
    toast(`Playing “${entry.title}”`);
  };

  const playTopSongs = () => {
    if (previewMode) {
      toast('Start listening to your own music to play your Top Songs.');
      return;
    }
    const tracks = summary.topSongs.map((entry) => recordToTrack(entry.record));
    if (!tracks.length) return;
    usePlayer.getState().playTracks(tracks, 0, { title: `Top Songs · ${titleLabel}`, type: 'library', id: 'wrapped' });
    toast(`Playing your Top ${tracks.length} songs`);
  };

  const handleDownloadPoster = async () => {
    setSavingPoster(true);
    try {
      const blob = await renderWrappedPoster(summary, titleLabel, previewMode);
      if (!blob) throw new Error('Could not generate poster');
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `blynx-wrapped-${titleLabel.toLowerCase().replace(/\s+/g, '-')}.png`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
      toast('Saved Wrapped poster');
    } catch {
      toast('Could not save poster image');
    } finally {
      setSavingPoster(false);
    }
  };

  const handleShare = async () => {
    const text = formatSummaryText(summary, titleLabel, previewMode);
    if (typeof navigator !== 'undefined' && typeof navigator.share === 'function') {
      try {
        await navigator.share({ title: `Blynx Music Wrapped ${titleLabel}`, text });
        return;
      } catch {
        // Fall through to clipboard copy.
      }
    }
    try {
      await navigator.clipboard.writeText(text);
      setCopied(true);
      toast('Copied Wrapped summary to clipboard');
      window.setTimeout(() => setCopied(false), 2000);
    } catch {
      toast('Could not copy summary');
    }
  };

  const handleClear = () => {
    clearHistory();
    setConfirmClear(false);
    setIndex(0);
    toast('Cleared local Wrapped history');
  };

  const maxHourMinutes = Math.max(1, ...summary.hours);
  const maxMonthMinutes = Math.max(1, ...summary.months.map((m) => m.minutes));
  const maxArtistPlays = Math.max(1, ...(summary.topArtists.map((a) => a.plays)));
  const maxSongPlays = Math.max(1, ...(summary.topSongs.map((s) => s.plays)));

  return (
    <div
      className="wrapped-root"
      style={
        {
          '--w-field': look.field,
          '--w-shape': look.shape,
          '--w-accent': look.accent,
          '--w-ink': look.ink,
        } as React.CSSProperties
      }
      role="dialog"
      aria-modal="true"
      aria-label={`Blynx Music Wrapped ${titleLabel}`}
    >
      <SlideBackground slide={currentSlide} />

      {/* Top chrome: progress bars + period pills + controls */}
      <header className="relative z-10 mx-auto flex w-full max-w-3xl flex-col gap-3 px-4 pt-4 pb-2 sm:px-6">
        <div className="flex items-center gap-1.5" aria-label="Story progress">
          {slides.map((s, i) => {
            const fillScale = i < safeIndex ? 1 : i === safeIndex ? (currentSlide === 'summary' ? 1 : progress) : 0;
            return (
              <button
                key={s}
                type="button"
                className="wrapped-progress-track"
                onClick={() => go(i)}
                aria-label={`Go to slide ${i + 1} of ${slides.length}`}
              >
                <div className="wrapped-progress-fill" style={{ transform: `scaleX(${fillScale})` }} />
              </button>
            );
          })}
        </div>

        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex flex-wrap items-center gap-1.5">
            {PERIODS.map((p) => (
              <button
                key={p.id}
                type="button"
                className="wrapped-pill"
                data-active={period === p.id}
                onClick={() => setPeriod(p.id)}
              >
                {p.label}
              </button>
            ))}
            {previewMode && (
              <button
                type="button"
                className="wrapped-pill"
                style={{ borderStyle: 'dashed' }}
                onClick={() => setPreviewMode(false)}
              >
                Preview · Exit
              </button>
            )}
          </div>

          <div className="flex items-center gap-2">
            {slides.length > 1 && currentSlide !== 'summary' && (
              <button
                type="button"
                className="wrapped-icon-btn"
                onClick={() => setPaused((p) => !p)}
                aria-label={paused ? 'Resume story' : 'Pause story'}
                title={paused ? 'Resume (Space)' : 'Pause (Space)'}
              >
                {paused ? <Play size={16} /> : <Pause size={16} />}
              </button>
            )}
            <button
              type="button"
              className="wrapped-icon-btn"
              onClick={close}
              aria-label="Close Wrapped"
              title="Close (Esc)"
            >
              <X size={18} />
            </button>
          </div>
        </div>
      </header>

      {/* Main slide stage */}
      <main className="relative z-10 mx-auto flex min-h-0 w-full max-w-3xl flex-1 flex-col justify-center overflow-y-auto px-5 py-4 sm:px-8">
        <div key={`${currentSlide}-${period}-${previewMode}`} className="wrapped-slide-enter flex w-full flex-col gap-5">
          {currentSlide === 'intro' && (
            <div className="flex flex-col items-start gap-5">
              <div className="inline-flex items-center gap-2 text-xs font-bold tracking-[0.16em] uppercase opacity-80">
                <Sparkles size={14} />
                <span>Blynx Music · {previewMode ? 'Sample Preview' : 'On This Device'}</span>
              </div>
              <h1 className="text-[clamp(2.8rem,9vw,5.4rem)] leading-[0.94] font-black tracking-[-0.04em]">
                Your {titleLabel}
                <br />
                Wrapped.
              </h1>
              <p className="max-w-lg text-[clamp(1.05rem,2.4vw,1.25rem)] leading-relaxed opacity-85">
                {summary.isEmpty
                  ? 'Every song you play in this browser is counted privately on this device. Start playing music to build your story — or preview how it looks right now.'
                  : previewMode
                    ? 'You are exploring a sample listening story so you can see every slide. Play a few real songs and your own stats will replace this.'
                    : `${summary.plays.toLocaleString()} plays across ${summary.uniqueArtists.toLocaleString()} artists. Here is how you listened.`}
              </p>

              <div className="mt-2 flex flex-wrap items-center gap-3">
                {!summary.isEmpty ? (
                  <button type="button" className="wrapped-primary-btn" onClick={() => go(1)}>
                    <span>Start story</span>
                    <ChevronRight size={18} />
                  </button>
                ) : (
                  <>
                    <button type="button" className="wrapped-primary-btn" onClick={() => setPreviewMode(true)}>
                      <Sparkles size={16} />
                      <span>Preview with sample data</span>
                    </button>
                    <button type="button" className="wrapped-secondary-btn" onClick={close}>
                      <span>Go listen to music</span>
                    </button>
                  </>
                )}
              </div>
            </div>
          )}

          {currentSlide === 'minutes' && (
            <div className="flex flex-col gap-6">
              <p className="text-xs font-bold tracking-[0.16em] uppercase opacity-75">Time well spent</p>
              <div>
                <div className="text-[clamp(3.6rem,13vw,6.8rem)] leading-[0.9] font-black tracking-[-0.05em]">
                  {summary.minutes.toLocaleString()}
                </div>
                <div className="mt-2 text-2xl font-bold opacity-90 sm:text-3xl">
                  minutes listened {summary.minutes >= 60 ? `(${formatMinutes(summary.minutes)})` : ''}
                </div>
              </div>
              <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                <div className="wrapped-card">
                  <div className="text-3xl font-black">{summary.plays.toLocaleString()}</div>
                  <div className="mt-1 text-xs font-bold tracking-wider uppercase opacity-70">Plays</div>
                </div>
                <div className="wrapped-card">
                  <div className="text-3xl font-black">{summary.uniqueSongs.toLocaleString()}</div>
                  <div className="mt-1 text-xs font-bold tracking-wider uppercase opacity-70">Songs</div>
                </div>
                <div className="wrapped-card">
                  <div className="text-3xl font-black">{summary.uniqueArtists.toLocaleString()}</div>
                  <div className="mt-1 text-xs font-bold tracking-wider uppercase opacity-70">Artists</div>
                </div>
                <div className="wrapped-card">
                  <div className="text-3xl font-black">{summary.streakDays}d</div>
                  <div className="mt-1 text-xs font-bold tracking-wider uppercase opacity-70">Best streak</div>
                </div>
              </div>
            </div>
          )}

          {currentSlide === 'top-artist' && summary.topArtists[0] && (
            <div className="flex flex-col gap-6">
              <p className="text-xs font-bold tracking-[0.16em] uppercase opacity-75">Your #1 Artist</p>
              <div className="flex flex-col items-start gap-6 sm:flex-row sm:items-center">
                <ArtBadge entry={summary.topArtists[0]} size={156} round />
                <div className="flex flex-col gap-2">
                  <h2 className="text-[clamp(2.2rem,7vw,4rem)] leading-[0.98] font-black tracking-[-0.03em]">
                    {summary.topArtists[0].title}
                  </h2>
                  <p className="text-lg font-semibold opacity-85">
                    {summary.topArtists[0].plays.toLocaleString()} plays · {formatMinutes(summary.topArtists[0].minutes)}
                  </p>
                  <p className="text-sm opacity-75">
                    You played {summary.topArtists[0].subtitle} by them in this period.
                  </p>
                </div>
              </div>
            </div>
          )}

          {currentSlide === 'artists' && (
            <div className="flex flex-col gap-5">
              <p className="text-xs font-bold tracking-[0.16em] uppercase opacity-75">Your Top Artists</p>
              <h2 className="text-3xl font-black tracking-[-0.03em] sm:text-4xl">The voices you came back to.</h2>
              <ol className="flex flex-col gap-2.5">
                {summary.topArtists.map((entry, i) => (
                  <li key={entry.key} className="wrapped-card flex items-center gap-3.5 py-3">
                    <span className="w-7 text-center text-2xl font-black opacity-60">{i + 1}</span>
                    <ArtBadge entry={entry} size={46} round />
                    <div className="min-w-0 flex-1">
                      <div className="truncate text-lg font-bold">{entry.title}</div>
                      <div className="mt-1.5 h-1.5 w-full overflow-hidden rounded-full bg-current/15">
                        <div
                          className="h-full rounded-full bg-current"
                          style={{ width: `${Math.max(12, Math.round((entry.plays / maxArtistPlays) * 100))}%` }}
                        />
                      </div>
                    </div>
                    <div className="text-right text-sm font-bold whitespace-nowrap opacity-80">
                      {entry.plays} plays
                    </div>
                  </li>
                ))}
              </ol>
            </div>
          )}

          {currentSlide === 'top-song' && summary.topSongs[0] && (
            <div className="flex flex-col gap-6">
              <p className="text-xs font-bold tracking-[0.16em] uppercase opacity-75">Your #1 Song</p>
              <div className="flex flex-col items-start gap-6 sm:flex-row sm:items-center">
                <ArtBadge entry={summary.topSongs[0]} size={160} />
                <div className="flex flex-col gap-2">
                  <h2 className="text-[clamp(2rem,6vw,3.6rem)] leading-[0.98] font-black tracking-[-0.03em]">
                    {summary.topSongs[0].title}
                  </h2>
                  <p className="text-xl font-semibold opacity-85">{summary.topSongs[0].subtitle}</p>
                  <p className="text-sm opacity-75">
                    Played {summary.topSongs[0].plays.toLocaleString()} times ({formatMinutes(summary.topSongs[0].minutes)})
                  </p>
                  <div className="mt-2">
                    <button
                      type="button"
                      className="wrapped-primary-btn"
                      onClick={() => playEntry(summary.topSongs[0]!)}
                    >
                      <Play size={16} fill="currentColor" />
                      <span>Play song</span>
                    </button>
                  </div>
                </div>
              </div>
            </div>
          )}

          {currentSlide === 'songs' && (
            <div className="flex flex-col gap-5">
              <div className="flex flex-wrap items-end justify-between gap-3">
                <div>
                  <p className="text-xs font-bold tracking-[0.16em] uppercase opacity-75">Your Top Songs</p>
                  <h2 className="mt-1 text-3xl font-black tracking-[-0.03em] sm:text-4xl">On heavy rotation.</h2>
                </div>
                <button type="button" className="wrapped-secondary-btn py-2 text-xs" onClick={playTopSongs}>
                  <Play size={14} fill="currentColor" />
                  <span>Play all</span>
                </button>
              </div>
              <ol className="flex flex-col gap-2.5">
                {summary.topSongs.map((entry, i) => (
                  <li key={entry.key} className="wrapped-card flex items-center gap-3.5 py-2.5">
                    <span className="w-7 text-center text-2xl font-black opacity-60">{i + 1}</span>
                    <ArtBadge entry={entry} size={46} />
                    <div className="min-w-0 flex-1">
                      <div className="truncate text-base font-bold sm:text-lg">{entry.title}</div>
                      <div className="truncate text-xs opacity-75">{entry.subtitle}</div>
                      <div className="mt-1.5 h-1.5 w-full overflow-hidden rounded-full bg-current/15">
                        <div
                          className="h-full rounded-full bg-current"
                          style={{ width: `${Math.max(12, Math.round((entry.plays / maxSongPlays) * 100))}%` }}
                        />
                      </div>
                    </div>
                    <button
                      type="button"
                      className="wrapped-icon-btn"
                      onClick={() => playEntry(entry)}
                      aria-label={`Play ${entry.title}`}
                    >
                      <Play size={14} fill="currentColor" />
                    </button>
                  </li>
                ))}
              </ol>
            </div>
          )}

          {currentSlide === 'clock' && (
            <div className="flex flex-col gap-5">
              <p className="text-xs font-bold tracking-[0.16em] uppercase opacity-75">Your Listening Clock</p>
              <div>
                <h2 className="text-[clamp(2.4rem,8vw,4.4rem)] leading-[0.95] font-black tracking-[-0.04em]">
                  {summary.clock.title}.
                </h2>
                <p className="mt-2 text-lg opacity-85">
                  {summary.clock.line}. Peak hour: <strong>{formatHour(summary.peakHour)}</strong>.
                </p>
              </div>
              <div className="wrapped-card flex flex-col gap-3">
                <div className="flex h-36 items-end gap-1 sm:h-44 sm:gap-1.5">
                  {summary.hours.map((mins, hour) => {
                    const pct = mins > 0 ? Math.max(8, Math.round((mins / maxHourMinutes) * 100)) : 4;
                    const isPeak = hour === summary.peakHour;
                    return (
                      <div
                        key={hour}
                        className="flex h-full flex-1 flex-col items-center justify-end"
                        title={`${formatHour(hour)}: ${mins} min`}
                      >
                        <div
                          className="w-full rounded-t-sm transition-all"
                          style={{
                            height: `${pct}%`,
                            background: 'var(--w-ink)',
                            opacity: isPeak ? 1 : mins > 0 ? 0.55 : 0.16,
                          }}
                        />
                      </div>
                    );
                  })}
                </div>
                <div className="flex justify-between text-[11px] font-bold tracking-wider uppercase opacity-65">
                  <span>12 AM</span>
                  <span>6 AM</span>
                  <span>12 PM</span>
                  <span>6 PM</span>
                  <span>11 PM</span>
                </div>
              </div>
            </div>
          )}

          {currentSlide === 'months' && (
            <div className="flex flex-col gap-5">
              <p className="text-xs font-bold tracking-[0.16em] uppercase opacity-75">Month by Month</p>
              <h2 className="text-3xl font-black tracking-[-0.03em] sm:text-4xl">Your year in sound.</h2>
              <div className="wrapped-card flex flex-col gap-3">
                <div className="flex h-44 items-end gap-2 sm:h-52">
                  {summary.months.map((m, i) => {
                    const pct = m.minutes > 0 ? Math.max(10, Math.round((m.minutes / maxMonthMinutes) * 100)) : 4;
                    return (
                      <div
                        key={`${m.label}-${i}`}
                        className="flex h-full flex-1 flex-col items-center justify-end gap-1.5"
                        title={`${m.label}: ${m.minutes} min`}
                      >
                        <div
                          className="w-full rounded-t-md"
                          style={{
                            height: `${pct}%`,
                            background: 'var(--w-ink)',
                            opacity: m.minutes === maxMonthMinutes && m.minutes > 0 ? 1 : m.minutes > 0 ? 0.55 : 0.15,
                          }}
                        />
                        <span className="text-[10px] font-bold uppercase opacity-70">{m.label.slice(0, 3)}</span>
                      </div>
                    );
                  })}
                </div>
              </div>
              {summary.busiestDayMs !== null && (
                <p className="text-base opacity-85">
                  Busiest day:{' '}
                  <strong>
                    {new Date(summary.busiestDayMs).toLocaleDateString(undefined, {
                      month: 'long',
                      day: 'numeric',
                      year: 'numeric',
                    })}
                  </strong>{' '}
                  ({formatMinutes(summary.busiestDayMinutes)}).
                </p>
              )}
            </div>
          )}

          {currentSlide === 'repeat' && (
            <div className="flex flex-col gap-5">
              <p className="text-xs font-bold tracking-[0.16em] uppercase opacity-75">Obsession Level</p>
              {summary.onRepeat && (
                <div className="wrapped-card flex flex-col items-start gap-4 sm:flex-row sm:items-center">
                  <ArtBadge entry={summary.onRepeat} size={112} />
                  <div className="flex-1">
                    <div className="text-xs font-bold tracking-wider uppercase opacity-70">Most played in one day</div>
                    <h2 className="mt-1 text-2xl font-black sm:text-3xl">{summary.onRepeat.title}</h2>
                    <p className="text-base opacity-80">{summary.onRepeat.subtitle}</p>
                    <p className="mt-1.5 text-sm font-bold">
                      {summary.onRepeat.plays} plays in a single day!
                    </p>
                  </div>
                  <button
                    type="button"
                    className="wrapped-icon-btn"
                    onClick={() => playEntry(summary.onRepeat!)}
                    aria-label={`Play ${summary.onRepeat.title}`}
                  >
                    <Play size={16} fill="currentColor" />
                  </button>
                </div>
              )}

              {summary.first && (
                <div className="wrapped-card flex items-center gap-4">
                  <ArtBadge entry={summary.first} size={64} />
                  <div className="min-w-0 flex-1">
                    <div className="text-xs font-bold tracking-wider uppercase opacity-70">Where it all started</div>
                    <div className="truncate text-lg font-bold">{summary.first.title}</div>
                    <div className="truncate text-sm opacity-75">{summary.first.subtitle}</div>
                  </div>
                </div>
              )}

              {summary.topAlbum && (
                <div className="wrapped-card flex items-center gap-4">
                  <ArtBadge entry={summary.topAlbum} size={64} />
                  <div className="min-w-0 flex-1">
                    <div className="text-xs font-bold tracking-wider uppercase opacity-70">Top Album</div>
                    <div className="truncate text-lg font-bold">{summary.topAlbum.title}</div>
                    <div className="truncate text-sm opacity-75">
                      {summary.topAlbum.subtitle} · {summary.topAlbum.plays} plays
                    </div>
                  </div>
                </div>
              )}
            </div>
          )}

          {currentSlide === 'summary' && (
            <div className="flex flex-col gap-5">
              <div className="flex items-center justify-between gap-2">
                <span className="text-xs font-bold tracking-[0.16em] uppercase opacity-75">
                  Blynx Music · Wrapped {titleLabel} {previewMode ? '(Preview)' : ''}
                </span>
                <button
                  type="button"
                  className="wrapped-pill flex items-center gap-1.5"
                  onClick={() => go(0)}
                >
                  <RotateCcw size={13} />
                  <span>Replay</span>
                </button>
              </div>

              <div className="wrapped-card grid gap-5 sm:grid-cols-2">
                <div>
                  <div className="text-xs font-bold tracking-wider uppercase opacity-65">Top Artists</div>
                  <ol className="mt-2 flex flex-col gap-1.5">
                    {summary.topArtists.slice(0, 5).map((a, i) => (
                      <li key={a.key} className="flex items-center gap-2 text-sm font-bold">
                        <span className="w-4 opacity-55">{i + 1}</span>
                        <span className="truncate">{a.title}</span>
                      </li>
                    ))}
                  </ol>
                </div>
                <div>
                  <div className="text-xs font-bold tracking-wider uppercase opacity-65">Top Songs</div>
                  <ol className="mt-2 flex flex-col gap-1.5">
                    {summary.topSongs.slice(0, 5).map((s, i) => (
                      <li key={s.key} className="flex items-center gap-2 text-sm font-bold">
                        <span className="w-4 opacity-55">{i + 1}</span>
                        <span className="truncate">{s.title}</span>
                      </li>
                    ))}
                  </ol>
                </div>
                <div className="flex flex-wrap items-center gap-5 border-t border-current/15 pt-4 sm:col-span-2">
                  <div>
                    <div className="text-3xl font-black">{summary.minutes.toLocaleString()}</div>
                    <div className="text-[11px] font-bold tracking-wider uppercase opacity-65">Minutes</div>
                  </div>
                  <div>
                    <div className="text-3xl font-black">{summary.plays.toLocaleString()}</div>
                    <div className="text-[11px] font-bold tracking-wider uppercase opacity-65">Plays</div>
                  </div>
                  <div>
                    <div className="text-3xl font-black">{summary.clock.title}</div>
                    <div className="text-[11px] font-bold tracking-wider uppercase opacity-65">
                      Peak {formatHour(summary.peakHour)}
                    </div>
                  </div>
                </div>
              </div>

              <div className="flex flex-wrap items-center gap-2.5">
                <button
                  type="button"
                  className="wrapped-primary-btn"
                  onClick={() => void handleDownloadPoster()}
                  disabled={savingPoster}
                >
                  <Download size={16} />
                  <span>{savingPoster ? 'Creating poster…' : 'Save poster PNG'}</span>
                </button>
                <button type="button" className="wrapped-secondary-btn" onClick={() => void handleShare()}>
                  {copied ? <Check size={16} /> : typeof navigator !== 'undefined' && typeof navigator.share === 'function' ? <Share2 size={16} /> : <Copy size={16} />}
                  <span>{copied ? 'Copied' : 'Share summary'}</span>
                </button>
                {!previewMode && summary.topSongs.length > 0 && (
                  <button type="button" className="wrapped-secondary-btn" onClick={playTopSongs}>
                    <Play size={15} fill="currentColor" />
                    <span>Play top songs</span>
                  </button>
                )}
              </div>

              {!previewMode && realRecords.length > 0 && (
                <div className="pt-1">
                  {confirmClear ? (
                    <div className="flex flex-wrap items-center gap-2 text-xs">
                      <span className="opacity-80">Clear all local Wrapped plays?</span>
                      <button type="button" className="wrapped-pill" onClick={handleClear}>
                        Yes, clear
                      </button>
                      <button type="button" className="wrapped-pill" onClick={() => setConfirmClear(false)}>
                        Cancel
                      </button>
                    </div>
                  ) : (
                    <button
                      type="button"
                      className="inline-flex cursor-pointer items-center gap-1.5 border-none bg-transparent text-xs font-semibold opacity-65 hover:opacity-100"
                      style={{ color: 'var(--w-ink)' }}
                      onClick={() => setConfirmClear(true)}
                    >
                      <Trash2 size={13} />
                      <span>Clear local Wrapped history</span>
                    </button>
                  )}
                </div>
              )}
            </div>
          )}
        </div>
      </main>

      {/* Bottom navigation controls */}
      {slides.length > 1 && (
        <footer className="relative z-10 mx-auto flex w-full max-w-3xl items-center justify-between px-5 pb-5 sm:px-8">
          <button
            type="button"
            className="wrapped-icon-btn"
            onClick={() => go(safeIndex - 1)}
            disabled={safeIndex === 0}
            style={{ opacity: safeIndex === 0 ? 0.35 : 1 }}
            aria-label="Previous slide"
          >
            <ChevronLeft size={18} />
          </button>
          <span className="text-xs font-bold tracking-widest uppercase opacity-65">
            {safeIndex + 1} / {slides.length}
          </span>
          <button
            type="button"
            className="wrapped-icon-btn"
            onClick={() => go(safeIndex + 1)}
            disabled={safeIndex === slides.length - 1}
            style={{ opacity: safeIndex === slides.length - 1 ? 0.35 : 1 }}
            aria-label="Next slide"
          >
            <ChevronRight size={18} />
          </button>
        </footer>
      )}
    </div>
  );
}
