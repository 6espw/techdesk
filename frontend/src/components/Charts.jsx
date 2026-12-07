import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router';

/*
 * Small SVG charts without a chart library. Colors come from the theme tokens, so they follow
 * light and dark mode. Every chart also has a text alternative for screen readers.
 */

const BAR_COLORS = {
  neutral: 'bg-slate-400',
  blue: 'bg-corporate',
  violet: 'bg-violet',
  green: 'bg-success',
  red: 'bg-crimson',
  primary: 'bg-primary-solid',
  orange: 'bg-orange',
  critical: 'bg-crimson-solid',
};

/**
 * Horizontal bars, each scaled to the largest value. Items with `to` are links (keyboard
 * accessible); hovering shows the share of the total as a tooltip.
 */
export function BarChart({ items, emptyMessage = 'No data yet.' }) {
  const total = items.reduce((sum, item) => sum + item.value, 0);
  const max = Math.max(1, ...items.map((item) => item.value));
  if (items.length === 0 || total === 0) {
    return <p className="py-6 text-center text-sm text-muted">{emptyMessage}</p>;
  }
  return (
    <ul className="space-y-3">
      {items.map((item) => {
        const share = Math.round((item.value / total) * 100);
        const tooltip = `${item.label}: ${item.value} (${share}%)`;
        const content = (
          <>
            <span className="flex items-center justify-between gap-3 text-sm">
              <span className="flex min-w-0 items-center gap-2">
                <span className={`h-2.5 w-2.5 shrink-0 rounded-sm ${BAR_COLORS[item.tone] ?? BAR_COLORS.primary}`} aria-hidden="true" />
                <span className="truncate text-ink group-hover:text-primary">{item.label}</span>
              </span>
              <span className="shrink-0 font-medium tabular-nums text-ink">
                {item.value}<span className="ml-1.5 text-xs font-normal text-muted">{share}%</span>
              </span>
            </span>
            <span className="mt-1.5 block h-2.5 rounded-full bg-canvas" aria-hidden="true">
              <span
                className={`block h-2.5 rounded-full transition-[width] duration-500 ${BAR_COLORS[item.tone] ?? BAR_COLORS.primary}`}
                style={{ width: `${Math.max((item.value / max) * 100, item.value ? 2 : 0)}%` }}
              />
            </span>
          </>
        );
        return (
          <li key={item.key} title={tooltip}>
            {item.to
              ? <Link to={item.to} className="group block rounded-sm" aria-label={`${tooltip}. Show tickets`}>{content}</Link>
              : <div>{content}</div>}
          </li>
        );
      })}
    </ul>
  );
}

const DEFAULT_WIDTH = 640;
const HEIGHT = 220;
const PAD = { left: 34, right: 12, top: 12, bottom: 28 };
const dayFormat = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short' });

function parseDay(value) {
  const [year, month, day] = value.split('-').map(Number);
  return new Date(year, month - 1, day);
}

const SERIES = [
  { key: 'created', label: 'Created', stroke: 'stroke-primary-solid', fill: 'fill-primary-solid', swatch: 'bg-primary-solid' },
  { key: 'resolved', label: 'Resolved', stroke: 'stroke-success', fill: 'fill-success', swatch: 'bg-success' },
];

/**
 * Created vs. resolved tickets over time. Hover (or focus and use the arrow keys) to see the
 * values of one day or week.
 */
export function TrendChart({ points, unit }) {
  const [hovered, setHovered] = useState(null);
  // The SVG is drawn at the real container width, so labels keep their size on every screen.
  const containerRef = useRef(null);
  const [WIDTH, setWidth] = useState(DEFAULT_WIDTH);
  useEffect(() => {
    const element = containerRef.current;
    if (!element) {
      return undefined;
    }
    const observer = new ResizeObserver(([entry]) => setWidth(Math.max(280, Math.round(entry.contentRect.width))));
    observer.observe(element);
    return () => observer.disconnect();
  }, []);
  const empty = points.every((point) => point.created === 0 && point.resolved === 0);

  const max = Math.max(1, ...points.flatMap((point) => [point.created, point.resolved]));
  const step = Math.max(1, Math.ceil(max / 4));
  const top = step * 4;
  const plotWidth = WIDTH - PAD.left - PAD.right;
  const plotHeight = HEIGHT - PAD.top - PAD.bottom;
  const x = (index) => PAD.left + (points.length === 1 ? plotWidth / 2 : (index * plotWidth) / (points.length - 1));
  const y = (value) => PAD.top + plotHeight * (1 - value / top);
  const labelEvery = Math.ceil(points.length / Math.max(2, Math.floor(WIDTH / 90)));
  const periodLabel = (point) => (unit === 'WEEK' ? `Week of ${dayFormat.format(parseDay(point.date))}` : dayFormat.format(parseDay(point.date)));
  const band = plotWidth / Math.max(points.length, 1);
  const active = hovered === null ? null : points[hovered];

  function onKeyDown(event) {
    if (event.key === 'ArrowRight' || event.key === 'ArrowLeft') {
      event.preventDefault();
      const delta = event.key === 'ArrowRight' ? 1 : -1;
      setHovered((current) => Math.min(points.length - 1, Math.max(0, (current ?? (delta > 0 ? -1 : points.length)) + delta)));
    }
  }

  if (points.length === 0 || empty) {
    return <p ref={containerRef} className="py-10 text-center text-sm text-muted">No tickets were created or resolved in this period.</p>;
  }

  return (
    <div ref={containerRef}>
      <div className="mb-3 flex flex-wrap gap-4 text-xs text-muted" aria-hidden="true">
        {SERIES.map((series) => (
          <span key={series.key} className="inline-flex items-center gap-1.5">
            <span className={`h-2 w-4 rounded-sm ${series.swatch}`} />{series.label}
          </span>
        ))}
      </div>
      <div
        className="relative"
        tabIndex={0}
        role="img"
        aria-label={`Created and resolved tickets per ${unit === 'WEEK' ? 'week' : 'day'}. Use the arrow keys to read values.`}
        onKeyDown={onKeyDown}
        onBlur={() => setHovered(null)}
        onMouseLeave={() => setHovered(null)}
      >
        <svg viewBox={`0 0 ${WIDTH} ${HEIGHT}`} className="h-auto w-full overflow-visible" aria-hidden="true">
          {[0, 1, 2, 3, 4].map((tick) => (
            <g key={tick}>
              <line x1={PAD.left} x2={WIDTH - PAD.right} y1={y(tick * step)} y2={y(tick * step)} className="stroke-line" strokeDasharray={tick ? '3 4' : undefined} />
              <text x={PAD.left - 8} y={y(tick * step) + 4} textAnchor="end" className="fill-muted text-xs">{tick * step}</text>
            </g>
          ))}
          {points.map((point, index) => (index % labelEvery === 0 || index === points.length - 1) && (
            <text key={point.date} x={x(index)} y={HEIGHT - 8} textAnchor="middle" className="fill-muted text-xs">
              {dayFormat.format(parseDay(point.date))}
            </text>
          ))}
          {hovered !== null && <line x1={x(hovered)} x2={x(hovered)} y1={PAD.top} y2={PAD.top + plotHeight} className="stroke-muted" strokeDasharray="2 3" />}
          {SERIES.map((series) => (
            <g key={series.key}>
              <polyline
                points={points.map((point, index) => `${x(index)},${y(point[series.key])}`).join(' ')}
                className={`${series.stroke} fill-none`}
                strokeWidth="3"
                strokeLinejoin="round"
                strokeLinecap="round"
              />
              {points.map((point, index) => (points.length <= 31 || index === hovered) && (
                <circle key={point.date} cx={x(index)} cy={y(point[series.key])} r={index === hovered ? 4 : 2.5} className={`${series.fill} stroke-surface`} strokeWidth="1.5" />
              ))}
            </g>
          ))}
          {points.map((point, index) => (
            <rect
              key={point.date}
              x={x(index) - band / 2}
              y={PAD.top}
              width={band}
              height={plotHeight}
              fill="transparent"
              onMouseEnter={() => setHovered(index)}
            />
          ))}
        </svg>
        {active && (
          <div
            className="pointer-events-none absolute top-2 z-10 -translate-x-1/2 whitespace-nowrap rounded-md border border-line bg-surface px-3 py-2 text-xs shadow-lg"
            style={{ left: `${Math.min(88, Math.max(12, (x(hovered) / WIDTH) * 100))}%` }}
          >
            <p className="font-semibold text-ink">{periodLabel(active)}</p>
            {SERIES.map((series) => (
              <p key={series.key} className="mt-0.5 flex items-center gap-1.5 text-muted">
                <span className={`h-2 w-2 rounded-sm ${series.swatch}`} />{series.label}: <span className="font-medium text-ink">{active[series.key]}</span>
              </p>
            ))}
          </div>
        )}
      </div>
      <table className="sr-only">
        <caption>Created and resolved tickets</caption>
        <thead><tr><th>Period</th><th>Created</th><th>Resolved</th></tr></thead>
        <tbody>
          {points.map((point) => <tr key={point.date}><td>{periodLabel(point)}</td><td>{point.created}</td><td>{point.resolved}</td></tr>)}
        </tbody>
      </table>
    </div>
  );
}
