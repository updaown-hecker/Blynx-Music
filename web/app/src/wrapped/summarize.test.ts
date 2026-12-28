import { describe, expect, it } from 'vitest';
import type { PlayRecord } from './historyStore';
import {
  buildSampleRecords,
  formatHour,
  formatMinutes,
  mainArtist,
  periodSinceMs,
  summarizeWrapped,
} from './summarize';

const rec = (overrides: Partial<PlayRecord> = {}): PlayRecord => ({
  id: `id-${Math.random()}`,
  videoId: 'vid-1',
  title: 'Song One',
  artist: 'Artist A',
  album: 'Album X',
  artworkUrl: null,
  durationSec: 180,
  listenedMs: 180_000,
  playedAt: new Date(2026, 5, 10, 22, 0, 0).getTime(),
  ...overrides,
});

describe('summarizeWrapped', () => {
  it('returns an empty summary when no records fall in the window', () => {
    const summary = summarizeWrapped([], 0, Date.now());
    expect(summary.isEmpty).toBe(true);
    expect(summary.plays).toBe(0);
    expect(summary.minutes).toBe(0);
    expect(summary.topSongs).toEqual([]);
    expect(summary.streakDays).toBe(0);
    expect(summary.onRepeat).toBeNull();
  });

  it('splits collaborative artists to the main artist', () => {
    expect(mainArtist('Arijit Singh, Shreya Ghoshal')).toBe('Arijit Singh');
    expect(mainArtist('Sora & Kin')).toBe('Sora');
    expect(mainArtist('Radiohead')).toBe('Radiohead');
  });

  it('ranks top songs, artists, album, streak, clock, and onRepeat', () => {
    const now = new Date(2026, 5, 12, 23, 0, 0).getTime();
    const records: PlayRecord[] = [
      rec({ videoId: 'a', title: 'Alpha', artist: 'One, Two', album: 'First LP', playedAt: new Date(2026, 5, 10, 22, 5).getTime() }),
      rec({ videoId: 'a', title: 'Alpha', artist: 'One', album: 'First LP', playedAt: new Date(2026, 5, 10, 22, 15).getTime() }),
      rec({ videoId: 'a', title: 'Alpha', artist: 'One', album: 'First LP', playedAt: new Date(2026, 5, 11, 23, 0).getTime() }),
      rec({ videoId: 'b', title: 'Beta', artist: 'Three', album: 'Second LP', playedAt: new Date(2026, 5, 12, 22, 30).getTime(), listenedMs: 240_000 }),
    ];

    const summary = summarizeWrapped(records, periodSinceMs('year', now), now);
    expect(summary.isEmpty).toBe(false);
    expect(summary.plays).toBe(4);
    expect(summary.minutes).toBe(13); // 3*3 + 4
    expect(summary.uniqueSongs).toBe(2);
    expect(summary.uniqueArtists).toBe(2);
    expect(summary.topSongs[0]?.title).toBe('Alpha');
    expect(summary.topSongs[0]?.plays).toBe(3);
    expect(summary.topArtists[0]?.title).toBe('One');
    expect(summary.topAlbum?.title).toBe('First LP');
    expect(summary.streakDays).toBe(3);
    expect(summary.clock.id).toBe('night');
    expect(summary.onRepeat?.title).toBe('Alpha');
    expect(summary.onRepeat?.plays).toBe(2);
    expect(summary.months).toHaveLength(12);
  });

  it('produces rich sample preview records', () => {
    const now = new Date(2026, 5, 15, 12, 0, 0).getTime();
    const samples = buildSampleRecords(now);
    const summary = summarizeWrapped(samples, 0, now);
    expect(summary.isEmpty).toBe(false);
    expect(summary.topArtists.length).toBeGreaterThanOrEqual(3);
    expect(summary.topSongs.length).toBeGreaterThanOrEqual(3);
    expect(summary.onRepeat).not.toBeNull();
  });

  it('formats hours and minutes cleanly', () => {
    expect(formatHour(0)).toBe('12 AM');
    expect(formatHour(12)).toBe('12 PM');
    expect(formatHour(21)).toBe('9 PM');
    expect(formatMinutes(42)).toBe('42 min');
    expect(formatMinutes(125)).toBe('2h 5m');
  });
});
