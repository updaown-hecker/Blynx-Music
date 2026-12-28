import { create } from 'zustand';
import { persist } from 'zustand/middleware';
import type { Track } from '@/data/music/types';
import { getAudio, usePlayer } from '@/state/player';

/** One locally recorded play in the browser. Nothing is sent to any server. */
export interface PlayRecord {
  id: string;
  videoId: string;
  title: string;
  artist: string;
  album: string | null;
  artworkUrl: string | null;
  durationSec: number;
  listenedMs: number;
  playedAt: number;
}

const STORAGE_KEY = 'opentune:wrapped-history';
const MAX_RECORDS = 10_000;
const MIN_LISTEN_TO_COUNT_MS = 5_000;
const TICK_MS = 2_000;

interface WrappedHistoryState {
  records: PlayRecord[];
  addOrUpdate: (record: PlayRecord) => void;
  clear: () => void;
}

export const useWrappedHistory = create<WrappedHistoryState>()(
  persist(
    (set) => ({
      records: [],
      addOrUpdate: (record) =>
        set((state) => {
          const existingIndex = state.records.findIndex((r) => r.id === record.id);
          if (existingIndex >= 0) {
            const next = state.records.slice();
            next[existingIndex] = record;
            return { records: next };
          }
          const next = [...state.records, record];
          return { records: next.length > MAX_RECORDS ? next.slice(next.length - MAX_RECORDS) : next };
        }),
      clear: () => set({ records: [] }),
    }),
    {
      name: STORAGE_KEY,
      version: 1,
      partialize: (state) => ({ records: state.records }),
    },
  ),
);

/** Converts a PlayRecord back into a playable Track shape for the player queue. */
export function recordToTrack(record: PlayRecord): Track {
  return {
    videoId: record.videoId,
    title: record.title,
    artists: record.artist
      ? record.artist.split(/,|&/).map((name) => ({ name: name.trim(), id: null })).filter((a) => a.name.length > 0)
      : [],
    album: record.album ? { name: record.album, id: null } : null,
    durationSec: record.durationSec > 0 ? record.durationSec : null,
    explicit: false,
    thumbnail: record.artworkUrl,
    index: null,
    plays: null,
  };
}

interface ActiveSession {
  id: string;
  videoId: string;
  title: string;
  artist: string;
  album: string | null;
  artworkUrl: string | null;
  durationSec: number;
  playedAt: number;
  listenedMs: number;
  committed: boolean;
  lastTickMs: number;
}

function makeId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `p_${Date.now()}_${Math.random().toString(36).slice(2, 10)}`;
}

/**
 * Observes playback and records listens locally for Wrapped.
 * Purely passive: never alters playback, queues, or YouTube history reporting.
 */
export function startWrappedTracking(): () => void {
  let session: ActiveSession | null = null;

  const commitIfReady = (s: ActiveSession) => {
    if (s.listenedMs < MIN_LISTEN_TO_COUNT_MS) return;
    s.committed = true;
    try {
      useWrappedHistory.getState().addOrUpdate({
        id: s.id,
        videoId: s.videoId,
        title: s.title,
        artist: s.artist,
        album: s.album,
        artworkUrl: s.artworkUrl,
        durationSec: s.durationSec,
        listenedMs: Math.round(s.listenedMs),
        playedAt: s.playedAt,
      });
    } catch {
      // Ignore storage quota or serialization issues; never interrupt playback.
    }
  };

  const flush = () => {
    if (!session) return;
    const now = Date.now();
    const audio = getAudio();
    const state = usePlayer.getState();
    const isPlaying = state.status === 'playing' && (!audio || !audio.paused);
    if (isPlaying) {
      const delta = Math.max(0, Math.min(now - session.lastTickMs, TICK_MS * 2.5));
      session.listenedMs += delta;
    }
    session.lastTickMs = now;
    if (session.committed || session.listenedMs >= MIN_LISTEN_TO_COUNT_MS) {
      commitIfReady(session);
    }
  };

  const syncTrack = () => {
    const state = usePlayer.getState();
    const current = state.nowPlaying;
    if (!current || !current.videoId) {
      flush();
      session = null;
      return;
    }
    const queueItem = state.index >= 0 ? state.queue[state.index] : undefined;
    const album = queueItem?.track.album?.name ?? null;
    if (!session || session.videoId !== current.videoId) {
      flush();
      session = {
        id: makeId(),
        videoId: current.videoId,
        title: current.title || queueItem?.track.title || 'Untitled',
        artist: current.artist || queueItem?.track.artists.map((a) => a.name).join(', ') || 'Unknown artist',
        album,
        artworkUrl: current.artworkUrl ?? queueItem?.track.thumbnail ?? null,
        durationSec: current.durationSec || queueItem?.track.durationSec || 0,
        playedAt: Date.now(),
        listenedMs: 0,
        committed: false,
        lastTickMs: Date.now(),
      };
    } else {
      // Keep metadata fresh as it resolves during playback.
      if (current.title) session.title = current.title;
      if (current.artist) session.artist = current.artist;
      if (current.artworkUrl) session.artworkUrl = current.artworkUrl;
      if (current.durationSec > 0) session.durationSec = current.durationSec;
      if (album && !session.album) session.album = album;
    }
  };

  syncTrack();
  const unsub = usePlayer.subscribe(syncTrack);
  const timer = window.setInterval(flush, TICK_MS);
  const onBeforeUnload = () => flush();
  window.addEventListener('beforeunload', onBeforeUnload);

  return () => {
    flush();
    unsub();
    window.clearInterval(timer);
    window.removeEventListener('beforeunload', onBeforeUnload);
  };
}
