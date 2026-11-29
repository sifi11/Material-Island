import {
  formatBattery,
  formatClock,
  formatDuration,
  formatDurationLong,
  formatRelative,
  formatTrackTime,
  greeting,
} from '../time';

describe('time formatting', () => {
  it('formats countdowns with ceil seconds', () => {
    expect(formatDuration(0)).toBe('0:00');
    expect(formatDuration(999)).toBe('0:01');
    expect(formatDuration(65000)).toBe('1:05');
    expect(formatDuration(3661000)).toBe('1:01:01');
    expect(formatDuration(-5000)).toBe('0:00');
  });

  it('formats long durations for humans', () => {
    expect(formatDurationLong(9000)).toBe('9s');
    expect(formatDurationLong(125000)).toBe('2m 5s');
    expect(formatDurationLong(3 * 3600000 + 4 * 60000)).toBe('3h 4m');
  });

  it('formats track time without hours', () => {
    expect(formatTrackTime(0)).toBe('0:00');
    expect(formatTrackTime(84000)).toBe('1:24');
    expect(formatTrackTime(-1000)).toBe('0:00');
  });

  it('formats relative ages', () => {
    const now = 1_700_000_000_000;
    expect(formatRelative(now - 5000, now)).toBe('now');
    expect(formatRelative(now - 45000, now)).toBe('<1m');
    expect(formatRelative(now - 5 * 60000, now)).toBe('5m');
    expect(formatRelative(now - 3 * 3600000, now)).toBe('3h');
    expect(formatRelative(now - 2 * 86400000, now)).toBe('2d');
    expect(formatRelative(now + 10000, now)).toBe('now');
  });

  it('formats battery percentages', () => {
    expect(formatBattery(-1)).toBe('—');
    expect(formatBattery(0)).toBe('0%');
    expect(formatBattery(0.826)).toBe('83%');
    expect(formatBattery(1)).toBe('100%');
  });

  it('formats the clock in 24h style', () => {
    const date = new Date(2026, 0, 2, 9, 5);
    expect(formatClock(date.getTime())).toBe('9:05');
  });

  it('greets by time of day', () => {
    expect(greeting(new Date(2026, 0, 2, 3, 0))).toBe('Good night');
    expect(greeting(new Date(2026, 0, 2, 9, 0))).toBe('Good morning');
    expect(greeting(new Date(2026, 0, 2, 14, 0))).toBe('Good afternoon');
    expect(greeting(new Date(2026, 0, 2, 19, 0))).toBe('Good evening');
    expect(greeting(new Date(2026, 0, 2, 23, 0))).toBe('Good night');
  });
});
