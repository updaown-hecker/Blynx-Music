import { formatHour, type WrappedSummary } from './summarize';

function roundRect(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
) {
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.arcTo(x + w, y, x + w, y + h, r);
  ctx.arcTo(x + w, y + h, x, y + h, r);
  ctx.arcTo(x, y + h, x, y, r);
  ctx.arcTo(x, y, x + w, y, r);
  ctx.closePath();
}

function truncate(ctx: CanvasRenderingContext2D, text: string, maxWidth: number): string {
  if (ctx.measureText(text).width <= maxWidth) return text;
  let out = text;
  while (out.length > 1 && ctx.measureText(`${out}…`).width > maxWidth) {
    out = out.slice(0, -1);
  }
  return `${out}…`;
}

/**
 * Draws a crisp 1080×1920 shareable Wrapped poster onto a canvas and returns a PNG Blob.
 */
export async function renderWrappedPoster(
  summary: WrappedSummary,
  titleLabel: string,
  isPreview: boolean,
): Promise<Blob | null> {
  const width = 1080;
  const height = 1920;
  const canvas = document.createElement('canvas');
  canvas.width = width;
  canvas.height = height;
  const ctx = canvas.getContext('2d');
  if (!ctx) return null;

  // Flat editorial field matching the ink/cream/terracotta story palette.
  ctx.fillStyle = '#141414';
  ctx.fillRect(0, 0, width, height);

  // Decorative coral sun & sage ring.
  ctx.fillStyle = '#E2583E';
  ctx.beginPath();
  ctx.arc(width - 140, 180, 340, 0, Math.PI * 2);
  ctx.fill();

  ctx.strokeStyle = '#A7C4A0';
  ctx.lineWidth = 36;
  ctx.beginPath();
  ctx.arc(160, height - 180, 290, 0, Math.PI * 2);
  ctx.stroke();

  // Header
  ctx.fillStyle = '#F3EDE2';
  ctx.font = '700 32px system-ui, -apple-system, sans-serif';
  ctx.fillText(`BLYNX MUSIC · WRAPPED ${titleLabel.toUpperCase()}`, 84, 130);
  if (isPreview) {
    ctx.fillStyle = '#F4D35E';
    ctx.font = '600 26px system-ui, -apple-system, sans-serif';
    ctx.fillText('SAMPLE PREVIEW', 84, 174);
  }

  // Hero stat: minutes listened
  ctx.fillStyle = '#F3EDE2';
  ctx.font = '800 184px system-ui, -apple-system, sans-serif';
  ctx.fillText(summary.minutes.toLocaleString(), 80, 410);
  ctx.fillStyle = '#A7C4A0';
  ctx.font = '600 44px system-ui, -apple-system, sans-serif';
  ctx.fillText('minutes listened', 84, 476);

  // Mini stat chips
  const chips = [
    { label: 'PLAYS', value: summary.plays.toLocaleString() },
    { label: 'SONGS', value: summary.uniqueSongs.toLocaleString() },
    { label: 'ARTISTS', value: summary.uniqueArtists.toLocaleString() },
    { label: 'STREAK', value: `${summary.streakDays}d` },
  ];
  chips.forEach((chip, i) => {
    const cx = 84 + i * 232;
    const cy = 540;
    ctx.fillStyle = 'rgba(243, 237, 226, 0.08)';
    roundRect(ctx, cx, cy, 212, 126, 24);
    ctx.fill();
    ctx.fillStyle = '#F3EDE2';
    ctx.font = '800 44px system-ui, -apple-system, sans-serif';
    ctx.fillText(chip.value, cx + 24, cy + 66);
    ctx.fillStyle = 'rgba(243, 237, 226, 0.65)';
    ctx.font = '700 20px system-ui, -apple-system, sans-serif';
    ctx.fillText(chip.label, cx + 24, cy + 102);
  });

  // Top Artists
  let y = 760;
  ctx.fillStyle = '#E2583E';
  ctx.font = '700 26px system-ui, -apple-system, sans-serif';
  ctx.fillText('TOP ARTISTS', 84, y);
  y += 56;
  summary.topArtists.slice(0, 5).forEach((entry, i) => {
    ctx.fillStyle = 'rgba(243, 237, 226, 0.5)';
    ctx.font = '800 38px system-ui, -apple-system, sans-serif';
    ctx.fillText(`${i + 1}`, 84, y);
    ctx.fillStyle = '#F3EDE2';
    ctx.font = '700 40px system-ui, -apple-system, sans-serif';
    ctx.fillText(truncate(ctx, entry.title, 780), 144, y);
    y += 64;
  });

  // Top Songs
  y += 50;
  ctx.fillStyle = '#F4D35E';
  ctx.font = '700 26px system-ui, -apple-system, sans-serif';
  ctx.fillText('TOP SONGS', 84, y);
  y += 56;
  summary.topSongs.slice(0, 5).forEach((entry, i) => {
    ctx.fillStyle = 'rgba(243, 237, 226, 0.5)';
    ctx.font = '800 38px system-ui, -apple-system, sans-serif';
    ctx.fillText(`${i + 1}`, 84, y);
    ctx.fillStyle = '#F3EDE2';
    ctx.font = '700 38px system-ui, -apple-system, sans-serif';
    ctx.fillText(truncate(ctx, entry.title, 780), 144, y);
    ctx.fillStyle = 'rgba(243, 237, 226, 0.6)';
    ctx.font = '500 26px system-ui, -apple-system, sans-serif';
    ctx.fillText(truncate(ctx, `${entry.subtitle} · ${entry.plays} plays`, 780), 144, y + 32);
    y += 90;
  });

  // Listening personality footer
  ctx.fillStyle = 'rgba(243, 237, 226, 0.08)';
  roundRect(ctx, 84, height - 300, width - 168, 146, 28);
  ctx.fill();
  ctx.fillStyle = '#F3EDE2';
  ctx.font = '800 42px system-ui, -apple-system, sans-serif';
  ctx.fillText(summary.clock.title, 124, height - 226);
  ctx.fillStyle = 'rgba(243, 237, 226, 0.72)';
  ctx.font = '500 28px system-ui, -apple-system, sans-serif';
  ctx.fillText(`${summary.clock.line} · Peak at ${formatHour(summary.peakHour)}`, 124, height - 184);

  ctx.fillStyle = 'rgba(243, 237, 226, 0.45)';
  ctx.font = '600 24px system-ui, -apple-system, sans-serif';
  ctx.fillText('blynx music · generated on this device', 84, height - 86);

  return new Promise((resolve) => canvas.toBlob((blob) => resolve(blob), 'image/png'));
}
