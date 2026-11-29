import { create } from 'zustand';
import { MaterialYou, type MediaState, type SystemNotification } from '../../modules/material-you';
import { useSettings } from './settings';
import { useUI } from './ui';
import {
  cancelScheduledNotification,
  scheduleTimerNotification,
} from '../services/notifications';

export type IslandNotification = SystemNotification & {
  receivedAt: number;
  expired: boolean;
  dismissed: boolean;
  demo?: boolean;
};

export type IslandTimer = {
  id: string;
  label: string;
  durationMs: number;
  endAt: number | null;
  remainingMs: number;
  running: boolean;
  createdAt: number;
  finishedAt: number | null;
  notificationId: string | null;
};

export type BatteryEventKind = 'charging' | 'unplugged' | 'full' | 'low';

export type BatteryEvent = {
  id: number;
  kind: BatteryEventKind;
  level: number;
  at: number;
};

export type DemoMedia = {
  title: string;
  artist: string;
  album: string;
  duration: number;
  position: number;
  updatedAt: number;
  isPlaying: boolean;
};

export type ActivityState = {
  systemMedia: MediaState | null;
  mediaUpdatedAt: number;
  demo: DemoMedia | null;
  notifications: IslandNotification[];
  timers: IslandTimer[];
  battery: { level: number; state: number; lowPower: boolean };
  batteryEvent: BatteryEvent | null;
  listenerConnected: boolean;
  lastNotificationAt: number;

  setSystemMedia: (media: MediaState | null) => void;
  setListenerConnected: (connected: boolean) => void;

  startDemo: () => void;
  toggleDemo: () => void;
  stopDemo: () => void;
  seekDemo: (position: number) => void;

  pushNotification: (notification: SystemNotification, demo?: boolean) => void;
  expireNotification: (key: string) => void;
  dismissNotification: (key: string) => void;
  removeNotification: (key: string) => void;
  replayNotification: (key: string) => void;
  clearNotifications: () => void;

  startTimer: (label: string, durationMs: number) => string;
  pauseTimer: (id: string) => void;
  resumeTimer: (id: string) => void;
  addMinute: (id: string) => void;
  cancelTimer: (id: string) => void;
  dismissFinishedTimer: (id: string) => void;
  tickTimers: (now: number) => void;

  setBattery: (level: number, state: number, lowPower: boolean) => void;
  triggerBatteryEvent: (kind: BatteryEventKind) => void;
  clearBatteryEvent: (id?: number) => void;

  resetAll: () => void;
};

let batteryEventId = 0;
let lowBatteryWarned = false;

const DEMO_TRACK = {
  title: 'Aurora Drift',
  artist: 'Material Sound',
  album: 'Tonal Sessions',
  duration: 214000,
};

function demoAt(demo: DemoMedia, now: number): number {
  if (!demo.isPlaying) return demo.position;
  return Math.min(demo.duration, demo.position + (now - demo.updatedAt));
}

export const useActivity = create<ActivityState>((set, get) => ({
  systemMedia: null,
  mediaUpdatedAt: 0,
  demo: null,
  notifications: [],
  timers: [],
  battery: { level: -1, state: 0, lowPower: false },
  batteryEvent: null,
  listenerConnected: false,
  lastNotificationAt: 0,

  setSystemMedia: (media) => {
    if (!media || !media.hasMedia) {
      if (get().systemMedia !== null) {
        set({ systemMedia: null, mediaUpdatedAt: Date.now() });
      }
      return;
    }
    set({ systemMedia: media, mediaUpdatedAt: Date.now() });
  },

  setListenerConnected: (connected) => set({ listenerConnected: connected }),

  startDemo: () =>
    set({
      demo: {
        ...DEMO_TRACK,
        position: 0,
        updatedAt: Date.now(),
        isPlaying: true,
      },
    }),

  toggleDemo: () => {
    const demo = get().demo;
    const now = Date.now();
    if (!demo) {
      get().startDemo();
      return;
    }
    const position = demoAt(demo, now);
    if (position >= demo.duration - 1000) {
      set({
        demo: { ...demo, position: 0, updatedAt: now, isPlaying: true },
      });
      return;
    }
    set({
      demo: { ...demo, position, updatedAt: now, isPlaying: !demo.isPlaying },
    });
  },

  stopDemo: () => set({ demo: null }),

  seekDemo: (position) => {
    const demo = get().demo;
    if (!demo) return;
    set({
      demo: {
        ...demo,
        position: Math.max(0, Math.min(demo.duration, position)),
        updatedAt: Date.now(),
      },
    });
  },

  pushNotification: (notification, demo) => {
    const now = Date.now();
    const entry: IslandNotification = {
      ...notification,
      receivedAt: now,
      expired: false,
      dismissed: false,
      demo,
    };
    set((state) => ({
      notifications: [entry, ...state.notifications.filter((n) => n.key !== entry.key)].slice(0, 12),
      lastNotificationAt: now,
    }));
    const duration = useSettings.getState().notificationDuration;
    setTimeout(() => get().expireNotification(entry.key), duration);
    if (useSettings.getState().autoExpandOnNotification && useUI.getState().tab === 'island') {
      useUI.getState().setIslandExpanded(true);
    }
  },

  expireNotification: (key) =>
    set((state) => ({
      notifications: state.notifications.map((n) => (n.key === key ? { ...n, expired: true } : n)),
    })),

  dismissNotification: (key) => {
    const entry = get().notifications.find((n) => n.key === key);
    if (entry && !entry.demo) {
      try {
        MaterialYou?.dismissNotification(key);
      } catch {
        // Native module unavailable.
      }
    }
    set((state) => ({
      notifications: state.notifications.map((n) =>
        n.key === key ? { ...n, dismissed: true, expired: true } : n
      ),
    }));
  },

  removeNotification: (key) =>
    set((state) => ({
      notifications: state.notifications.filter((n) => n.key !== key),
    })),

  replayNotification: (key) => {
    const now = Date.now();
    set((state) => ({
      notifications: state.notifications.map((n) =>
        n.key === key ? { ...n, expired: false, dismissed: false, receivedAt: now } : n
      ),
      lastNotificationAt: now,
    }));
    setTimeout(() => get().expireNotification(key), useSettings.getState().notificationDuration);
  },

  clearNotifications: () => set({ notifications: [] }),

  startTimer: (label, durationMs) => {
    const now = Date.now();
    const id = `timer-${now}-${Math.round(Math.random() * 9999)}`;
    const timer: IslandTimer = {
      id,
      label: label.trim() || 'Timer',
      durationMs,
      endAt: now + durationMs,
      remainingMs: durationMs,
      running: true,
      createdAt: now,
      finishedAt: null,
      notificationId: null,
    };
    set((state) => ({ timers: [...state.timers, timer] }));
    void scheduleTimerNotification({ label: timer.label, endAt: timer.endAt! }).then((notificationId) => {
      if (!notificationId) return;
      set((state) => ({
        timers: state.timers.map((t) => (t.id === id ? { ...t, notificationId } : t)),
      }));
    });
    return id;
  },

  pauseTimer: (id) => {
    const timer = get().timers.find((t) => t.id === id);
    if (!timer || !timer.running) return;
    const now = Date.now();
    const remaining = Math.max(0, (timer.endAt ?? now) - now);
    void cancelScheduledNotification(timer.notificationId);
    set((state) => ({
      timers: state.timers.map((t) =>
        t.id === id
          ? {
              ...t,
              running: false,
              remainingMs: remaining,
              endAt: null,
              notificationId: null,
            }
          : t
      ),
    }));
  },

  resumeTimer: (id) => {
    const timer = get().timers.find((t) => t.id === id);
    if (!timer || timer.running) return;
    const now = Date.now();
    const remaining = Math.max(1000, timer.remainingMs);
    set((state) => ({
      timers: state.timers.map((t) =>
        t.id === id
          ? {
              ...t,
              running: true,
              endAt: now + remaining,
              remainingMs: remaining,
              finishedAt: null,
              notificationId: null,
            }
          : t
      ),
    }));
    void scheduleTimerNotification({ label: timer.label, endAt: now + remaining }).then((notificationId) => {
      if (!notificationId) return;
      set((state) => ({
        timers: state.timers.map((t) => (t.id === id ? { ...t, notificationId } : t)),
      }));
    });
  },

  addMinute: (id) => {
    const timer = get().timers.find((t) => t.id === id);
    if (!timer) return;
    if (timer.running && timer.endAt) {
      const endAt = timer.endAt + 60000;
      void cancelScheduledNotification(timer.notificationId);
      set((state) => ({
        timers: state.timers.map((t) => (t.id === id ? { ...t, endAt } : t)),
      }));
      void scheduleTimerNotification({ label: timer.label, endAt }).then((notificationId) => {
        if (!notificationId) return;
        set((state) => ({
          timers: state.timers.map((t) => (t.id === id ? { ...t, notificationId } : t)),
        }));
      });
    } else {
      set((state) => ({
        timers: state.timers.map((t) =>
          t.id === id ? { ...t, remainingMs: t.remainingMs + 60000 } : t
        ),
      }));
    }
  },

  cancelTimer: (id) => {
    const timer = get().timers.find((t) => t.id === id);
    void cancelScheduledNotification(timer?.notificationId);
    set((state) => ({ timers: state.timers.filter((t) => t.id !== id) }));
  },

  dismissFinishedTimer: (id) => {
    set((state) => ({ timers: state.timers.filter((t) => t.id !== id) }));
  },

  tickTimers: (now) => {
    const due = get().timers.filter((t) => t.running && t.endAt !== null && t.endAt <= now);
    if (due.length === 0) return;
    set((state) => ({
      timers: state.timers.map((t) => {
        if (!t.running || t.endAt === null || t.endAt > now) return t;
        void cancelScheduledNotification(t.notificationId);
        return {
          ...t,
          running: false,
          remainingMs: 0,
          endAt: null,
          finishedAt: now,
          notificationId: null,
        };
      }),
    }));
  },

  setBattery: (level, state, lowPower) => {
    set({ battery: { level, state, lowPower } });
    if (!lowBatteryWarned && level >= 0 && level <= 0.15 && state === 1) {
      lowBatteryWarned = true;
      get().triggerBatteryEvent('low');
    }
    if (level > 0.25) lowBatteryWarned = false;
  },

  triggerBatteryEvent: (kind) => {
    if (!useSettings.getState().showBattery) return;
    if (kind !== 'low' && !useSettings.getState().showCharging) return;
    batteryEventId += 1;
    const id = batteryEventId;
    set({
      batteryEvent: {
        id,
        kind,
        level: get().battery.level,
        at: Date.now(),
      },
    });
    setTimeout(() => get().clearBatteryEvent(id), 7000);
  },

  clearBatteryEvent: (id) => {
    const current = get().batteryEvent;
    if (!current) return;
    if (id !== undefined && current.id !== id) return;
    set({ batteryEvent: null });
  },

  resetAll: () => {
    set({
      systemMedia: null,
      mediaUpdatedAt: 0,
      demo: null,
      notifications: [],
      timers: [],
      batteryEvent: null,
      lastNotificationAt: 0,
    });
  },
}));

/** Latest notification that should be shown in the island. */
export function activeNotification(
  notifications: IslandNotification[]
): IslandNotification | null {
  return notifications.find((n) => !n.dismissed && !n.expired) ?? null;
}

export function activeTimers(timers: IslandTimer[], now: number): IslandTimer[] {
  return timers
    .filter((t) => {
      if (t.running) return true;
      if (t.finishedAt) return now - t.finishedAt < 12000;
      return false;
    })
    .sort((a, b) => {
      const aEnd = a.running ? a.endAt ?? Infinity : a.finishedAt ?? 0;
      const bEnd = b.running ? b.endAt ?? Infinity : b.finishedAt ?? 0;
      return aEnd - bEnd;
    });
}

export function currentDemoPosition(state: ActivityState, now: number): number {
  if (!state.demo) return 0;
  return demoAt(state.demo, now);
}
