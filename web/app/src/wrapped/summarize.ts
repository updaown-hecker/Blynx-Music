import type { PlayRecord } from './historyStore';

/** Which stretch of listening history the Wrapped story covers. */
export type WrappedPeriod = 'year' | 'month' | 'all';

export interface WrappedEntry {
  key: string;
  title: string;
  subtitle: string;
  artworkUrl: string | null;
  plays: number;
  minutes: number;
  record: PlayRecord;
}

export type ClockPersonalityId = 'night' | 'morning' | 'day' | 'evening';

export interface ClockPersonality {
  id: ClockPersonalityId;
  title: string;
  line: string;
}

export const CLOCK_PERSONALITIES: Record<ClockPersonalityId, ClockPersonality> = {
  night: { id: 'night', title: 'Night owl', line: 'Your music comes alive after dark' },
  morning: { id: 'morning', title: 'Early bird', line: 'You start the day with a soundtrack' },
  day: { id: 'day', title: 'Daydreamer', line: 'Your music keeps you company all day' },
  evening: { id: 'evening', title: 'Sunset chaser', line: 'Evenings are when you press play' },
};

export interface WrappedSummary {
  sinceMs: number;
  minutes: number;
  plays: number;
  uniqueSongs: number;
  uniqueArtists: number;
  topSongs: WrappedEntry[];
  topArtists: WrappedEntry[];
  topAlbum: WrappedEntry | null;
  /** Minutes listened in each hour of the day, 0 to 23. */
  hours: number[];
  peakHour: number;
  clock: ClockPersonality;
  /** Minutes in each of the last twelve months, oldest first. */
  months: Array<{ label: string; minutes: number }>;
  busiestDayMs: number | null;
  busiestDayMinutes: number;
  streakDays: number;
  /** The song played most times in one day (when >= 2 plays). */
  onRepeat: WrappedEntry | null;
  first: WrappedEntry | null;
  isEmpty: boolean;
}

/** A record with no measured listen counts as 3 minutes. */
const GUESSED_MS = 3 * 60_000;

export function mainArtist(artist: string): string {
  return artist.split(',')[0]?.split(' & ')[0]?.trim() ?? '';
}

export function listenedMsOf(record: PlayRecord): number {
  if (record.listenedMs > 0) return record.listenedMs;
  if (record.durationSec > 0) return record.durationSec * 1000;
  return GUESSED_MS;
}

export function periodSinceMs(period: WrappedPeriod, nowMs: number = Date.now()): number {
  if (period === 'all') return 0;
  if (period === 'month') return nowMs - 30 * 24 * 60 * 60 * 1000;
  const d = new Date(nowMs);
  return new Date(d.getFullYear(), 0, 1, 0, 0, 0, 0).getTime();
}

function startOfDayMs(ms: number): number {
  const d = new Date(ms);
  return new Date(d.getFullYear(), d.getMonth(), d.getDate(), 0, 0, 0, 0).getTime();
}

function isNextLocalDay(aMs: number, bMs: number): boolean {
  const a = new Date(aMs);
  a.setDate(a.getDate() + 1);
  const b = new Date(bMs);
  return a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
}

function sumMinutes(list: PlayRecord[]): number {
  let total = 0;
  for (const r of list) total += listenedMsOf(r);
  return Math.floor(total / 60_000);
}

function makeEntry(key: string, list: PlayRecord[], title: string, subtitle: string): WrappedEntry {
  const withArt = list.find((r) => r.artworkUrl) ?? list[0]!;
  return {
    key,
    title,
    subtitle,
    artworkUrl: withArt.artworkUrl,
    plays: list.length,
    minutes: sumMinutes(list),
    record: withArt,
  };
}

function rankGroups(map: Map<string, PlayRecord[]>): Array<[string, PlayRecord[]]> {
  return [...map.entries()].sort((a, b) => {
    if (b[1].length !== a[1].length) return b[1].length - a[1].length;
    const msA = a[1].reduce((acc, r) => acc + listenedMsOf(r), 0);
    const msB = b[1].reduce((acc, r) => acc + listenedMsOf(r), 0);
    return msB - msA;
  });
}

function groupBy<T>(items: T[], keyFn: (item: T) => string): Map<string, T[]> {
  const map = new Map<string, T[]>();
  for (const item of items) {
    const key = keyFn(item);
    const bucket = map.get(key);
    if (bucket) bucket.push(item);
    else map.set(key, [item]);
  }
  return map;
}

/**
 * Summarizes local PlayRecords into everything needed for the Wrapped story.
 */
export function summarizeWrapped(
  records: PlayRecord[],
  sinceMs: number,
  nowMs: number = Date.now(),
): WrappedSummary {
  const window = records.filter((r) => r.playedAt >= sinceMs && r.playedAt <= nowMs);

  const bySong = rankGroups(groupBy(window, (r) => r.videoId));
  const byArtist = rankGroups(
    groupBy(
      window.filter((r) => mainArtist(r.artist).length > 0),
      (r) => mainArtist(r.artist),
    ),
  );
  const byAlbum = rankGroups(
    groupBy(
      window.filter((r) => Boolean(r.album && r.album.trim().length > 0)),
      (r) => r.album!.trim(),
    ),
  );

  const hourMs = new Array<number>(24).fill(0);
  for (const r of window) {
    const h = new Date(r.playedAt).getHours();
    hourMs[h] = (hourMs[h] ?? 0) + listenedMsOf(r);
  }
  let peakHour = 20;
  let peakMs = -1;
  for (let h = 0; h < 24; h++) {
    if ((hourMs[h] ?? 0) > peakMs) {
      peakMs = hourMs[h] ?? 0;
      peakHour = h;
    }
  }

  const buckets: Array<[ClockPersonalityId, number[]]> = [
    ['night', [22, 23, 0, 1, 2, 3, 4]],
    ['morning', [5, 6, 7, 8, 9, 10]],
    ['day', [11, 12, 13, 14, 15, 16]],
    ['evening', [17, 18, 19, 20, 21]],
  ];
  let clockId: ClockPersonalityId = 'evening';
  let bestClockMs = -1;
  for (const [id, hoursList] of buckets) {
    const total = hoursList.reduce((acc, h) => acc + (hourMs[h] ?? 0), 0);
    if (total > bestClockMs) {
      bestClockMs = total;
      clockId = id;
    }
  }

  const byDay = new Map<number, PlayRecord[]>();
  for (const r of window) {
    const day = startOfDayMs(r.playedAt);
    const list = byDay.get(day);
    if (list) list.push(r);
    else byDay.set(day, [r]);
  }

  let busiestDayMs: number | null = null;
  let busiestDayMinutes = 0;
  let busiestMs = -1;
  for (const [day, list] of byDay.entries()) {
    const totalMs = list.reduce((acc, r) => acc + listenedMsOf(r), 0);
    if (totalMs > busiestMs) {
      busiestMs = totalMs;
      busiestDayMs = day;
      busiestDayMinutes = Math.floor(totalMs / 60_000);
    }
  }

  const sortedDays = [...byDay.keys()].sort((a, b) => a - b);
  let streakDays = 0;
  let run = 0;
  let prevDay: number | null = null;
  for (const day of sortedDays) {
    run = prevDay !== null && isNextLocalDay(prevDay, day) ? run + 1 : 1;
    if (run > streakDays) streakDays = run;
    prevDay = day;
  }

  let onRepeatList: PlayRecord[] | null = null;
  for (const list of byDay.values()) {
    const songsInDay = groupBy(list, (r) => r.videoId);
    for (const songPlays of songsInDay.values()) {
      if (songPlays.length < 2) continue;
      if (
        !onRepeatList ||
        songPlays.length > onRepeatList.length ||
        (songPlays.length === onRepeatList.length && (songPlays[0]?.playedAt ?? 0) < (onRepeatList[0]?.playedAt ?? 0))
      ) {
        onRepeatList = songPlays;
      }
    }
  }

  const months: Array<{ label: string; minutes: number }> = [];
  const monthFmt = new Intl.DateTimeFormat(undefined, { month: 'short' });
  const nowDate = new Date(nowMs);
  for (let back = 11; back >= 0; back--) {
    const target = new Date(nowDate.getFullYear(), nowDate.getMonth() - back, 1);
    const y = target.getFullYear();
    const m = target.getMonth();
    const matching = records.filter((r) => {
      const d = new Date(r.playedAt);
      return d.getFullYear() === y && d.getMonth() === m;
    });
    months.push({ label: monthFmt.format(target), minutes: sumMinutes(matching) });
  }

  let firstRecord: PlayRecord | null = null;
  for (const r of window) {
    if (!firstRecord || r.playedAt < firstRecord.playedAt) firstRecord = r;
  }

  return {
    sinceMs,
    minutes: sumMinutes(window),
    plays: window.length,
    uniqueSongs: bySong.length,
    uniqueArtists: byArtist.length,
    topSongs: bySong.slice(0, 5).map(([key, list]) => makeEntry(key, list, list[0]!.title, list[0]!.artist)),
    topArtists: byArtist.slice(0, 5).map(([name, list]) => {
      const distinctSongs = new Set(list.map((r) => r.videoId)).size;
      const label = distinctSongs === 1 ? '1 song' : `${distinctSongs} songs`;
      return makeEntry(name, list, name, label);
    }),
    topAlbum: byAlbum[0] ? makeEntry(byAlbum[0][0], byAlbum[0][1], byAlbum[0][0], mainArtist(byAlbum[0][1][0]!.artist)) : null,
    hours: hourMs.map((ms) => Math.floor(ms / 60_000)),
    peakHour,
    clock: CLOCK_PERSONALITIES[clockId],
    months,
    busiestDayMs,
    busiestDayMinutes,
    streakDays,
    onRepeat: onRepeatList ? makeEntry(onRepeatList[0]!.videoId, onRepeatList, onRepeatList[0]!.title, onRepeatList[0]!.artist) : null,
    first: firstRecord ? makeEntry(firstRecord.videoId, [firstRecord], firstRecord.title, firstRecord.artist) : null,
    isEmpty: window.length === 0,
  };
}

export function formatHour(hour: number): string {
  const h = ((hour % 24) + 24) % 24;
  if (h === 0) return '12 AM';
  if (h < 12) return `${h} AM`;
  if (h === 12) return '12 PM';
  return `${h - 12} PM`;
}

export function formatMinutes(minutes: number): string {
  if (minutes < 60) return `${minutes.toLocaleString()} min`;
  const hrs = Math.floor(minutes / 60);
  const rem = minutes % 60;
  return rem > 0 ? `${hrs.toLocaleString()}h ${rem}m` : `${hrs.toLocaleString()}h`;
}

/** Clearly-labeled sample dataset so new listeners can preview the Wrapped story immediately. */
export function buildSampleRecords(nowMs: number = Date.now()): PlayRecord[] {
  const catalog = [
    { videoId: 'sample-1', title: 'Midnight Static', artist: 'Luna Vale', album: 'After Hours Neon', durationSec: 224, plays: 28 },
    { videoId: 'sample-2', title: 'Golden Hour Drive', artist: 'The Harbor Club', album: 'Coastal Tapes', durationSec: 198, plays: 22 },
    { videoId: 'sample-3', title: 'Velvet Echoes', artist: 'Luna Vale', album: 'After Hours Neon', durationSec: 242, plays: 19 },
    { videoId: 'sample-4', title: 'City Lights Fade', artist: 'Devon Park', album: 'Night Commute', durationSec: 185, plays: 16 },
    { videoId: 'sample-5', title: 'Paper Satellites', artist: 'Sora & Kin', album: 'Orbit', durationSec: 210, plays: 14 },
    { videoId: 'sample-6', title: 'Rain on Glass', artist: 'Milo Reed', album: 'Quiet Rooms', durationSec: 236, plays: 11 },
    { videoId: 'sample-7', title: 'Electric Shoreline', artist: 'The Harbor Club', album: 'Coastal Tapes', durationSec: 204, plays: 9 },
    { videoId: 'sample-8', title: 'Amber Skyline', artist: 'Nadia Cross', album: 'Late Trains', durationSec: 192, plays: 8 },
  ];

  const records: PlayRecord[] = [];
  const dayMs = 24 * 60 * 60 * 1000;
  let counter = 0;

  for (const song of catalog) {
    for (let i = 0; i < song.plays; i++) {
      counter++;
      const daysAgo = (counter * 3) % 180;
      const d = new Date(nowMs - daysAgo * dayMs);
      // Skew slightly toward late evenings so the sample feels natural.
      const hour = [21, 22, 23, 20, 19, 14, 9, 22, 23, 21][counter % 10] ?? 21;
      d.setHours(hour, (counter * 13) % 60, 0, 0);
      records.push({
        id: `sample-${counter}`,
        videoId: song.videoId,
        title: song.title,
        artist: song.artist,
        album: song.album,
        artworkUrl: null,
        durationSec: song.durationSec,
        listenedMs: song.durationSec * 1000,
        playedAt: d.getTime(),
      });
    }
  }

  // Create a clear "On Repeat" burst on one day so that slide always shines in preview.
  const repeatDay = new Date(nowMs - 4 * dayMs);
  for (let i = 0; i < 6; i++) {
    repeatDay.setHours(21, 10 + i * 5, 0, 0);
    records.push({
      id: `sample-repeat-${i}`,
      videoId: 'sample-1',
      title: 'Midnight Static',
      artist: 'Luna Vale',
      album: 'After Hours Neon',
      artworkUrl: null,
      durationSec: 224,
      listenedMs: 224 * 1000,
      playedAt: repeatDay.getTime(),
    });
  }

  return records;
}
