import { useMemo } from 'react';
import type { LiveMedia } from '../hooks/useLiveMedia';
import { useLiveMedia } from '../hooks/useLiveMedia';
import { useActivity, activeNotification, activeTimers, type BatteryEvent, type IslandNotification, type IslandTimer } from '../state/activity';
import { useSettings } from '../state/settings';
import { useUI } from '../state/ui';

export type IslandItem =
  | { kind: 'music'; media: LiveMedia }
  | { kind: 'timer'; timers: IslandTimer[] }
  | { kind: 'notification'; notification: IslandNotification; count: number }
  | { kind: 'battery'; event: BatteryEvent }
  | { kind: 'idle' };

export type IslandModel = {
  items: IslandItem[];
  compactItems: IslandItem[];
  expandedItems: IslandItem[];
  primary: IslandItem;
  isIdle: boolean;
};

const PREVIEW_DURATION = 214000;

function previewMusic(now: number): LiveMedia {
  return {
    source: 'demo',
    packageName: '',
    appName: 'Material Island',
    title: 'Aurora Drift',
    artist: 'Material Sound',
    album: 'Tonal Sessions',
    artwork: null,
    isPlaying: true,
    isBuffering: false,
    position: 84000,
    duration: PREVIEW_DURATION,
    canPlayPause: true,
    canSkipNext: true,
    canSkipPrevious: true,
    canSeek: true,
    updatedAt: now,
  };
}

function previewTimer(now: number): IslandTimer {
  return {
    id: 'preview-timer',
    label: 'Pasta',
    durationMs: 300000,
    endAt: now + 272000,
    remainingMs: 272000,
    running: true,
    createdAt: now - 28000,
    finishedAt: null,
    notificationId: null,
  };
}

function previewNotification(now: number): IslandNotification {
  return {
    key: 'preview-notification',
    packageName: '',
    appName: 'Messages',
    title: 'Maya',
    text: 'Dinner at 7? I grabbed the corner table.',
    subText: '',
    time: now - 120000,
    category: 'msg',
    isOngoing: false,
    isClearable: true,
    icon: null,
    receivedAt: now,
    expired: false,
    dismissed: false,
    demo: true,
  };
}

function previewBattery(now: number): BatteryEvent {
  return { id: -1, kind: 'charging', level: 0.82, at: now };
}

export function useIslandModel(now: number): IslandModel {
  const preview = useUI((state) => state.preview);
  const expanded = useUI((state) => state.islandExpanded);
  const settings = useSettings();
  const liveMedia = useLiveMedia(now);
  const notifications = useActivity((state) => state.notifications);
  const timers = useActivity((state) => state.timers);
  const batteryEvent = useActivity((state) => state.batteryEvent);
  const mediaUpdatedAt = useActivity((state) =>
    state.systemMedia ? state.mediaUpdatedAt : state.demo?.updatedAt ?? 0
  );

  return useMemo(() => {
    if (preview) {
      let items: IslandItem[] = [];
      if (preview === 'music') items = [{ kind: 'music', media: previewMusic(now) }];
      else if (preview === 'timer') items = [{ kind: 'timer', timers: [previewTimer(now)] }];
      else if (preview === 'notification') {
        items = [
          {
            kind: 'notification',
            notification: previewNotification(now),
            count: 1,
          },
        ];
      } else if (preview === 'charging') {
        items = [{ kind: 'battery', event: previewBattery(now) }];
      } else {
        items = [{ kind: 'idle' }];
      }
      return {
        items,
        compactItems: items,
        expandedItems: items,
        primary: items[0],
        isIdle: items[0].kind === 'idle',
      };
    }

    const notification = settings.showNotifications ? activeNotification(notifications) : null;
    const active = activeTimers(timers, now);
    const mediaVisible =
      Boolean(liveMedia) &&
      settings.showMusic &&
      (liveMedia!.isPlaying ||
        expanded ||
        now - mediaUpdatedAt < 15000);

    const all: IslandItem[] = [];
    if (notification) {
      const count = notifications.filter((n) => !n.dismissed && !n.expired).length;
      all.push({ kind: 'notification', notification, count });
    }
    if (
      batteryEvent &&
      settings.showBattery &&
      (batteryEvent.kind === 'low' || settings.showCharging)
    ) {
      all.push({ kind: 'battery', event: batteryEvent });
    }
    if (active.length > 0 && settings.showTimers) {
      all.push({ kind: 'timer', timers: active });
    }
    if (mediaVisible && liveMedia) {
      all.push({ kind: 'music', media: liveMedia });
    }

    const nonIdle = all.length > 0 ? all : [{ kind: 'idle' } as IslandItem];
    const primary = nonIdle[0];

    let compactItems: IslandItem[] = [primary];
    if (primary.kind !== 'notification' && primary.kind !== 'battery') {
      const timerItem = nonIdle.find((item) => item.kind === 'timer');
      const musicItem = nonIdle.find((item) => item.kind === 'music');
      if (timerItem && musicItem) {
        compactItems = [timerItem, musicItem];
      }
    }

    let expandedItems: IslandItem[] = [];
    if (notification) {
      expandedItems = [nonIdle[0]];
    } else {
      const battery = nonIdle.find((item) => item.kind === 'battery');
      const music = nonIdle.find((item) => item.kind === 'music');
      const timer = nonIdle.find((item) => item.kind === 'timer');
      expandedItems = [battery, music, timer].filter(Boolean) as IslandItem[];
      if (expandedItems.length === 0) expandedItems = [{ kind: 'idle' }];
    }

    return {
      items: nonIdle,
      compactItems,
      expandedItems,
      primary,
      isIdle: primary.kind === 'idle',
    };
  }, [
    preview,
    expanded,
    settings,
    liveMedia,
    notifications,
    timers,
    batteryEvent,
    mediaUpdatedAt,
    now,
  ]);
}
