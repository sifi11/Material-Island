import * as Notifications from 'expo-notifications';
import { Platform } from 'react-native';

export const ISLAND_CHANNEL = 'island';

let configured = false;

export async function configureNotifications(): Promise<void> {
  if (configured) return;
  configured = true;

  Notifications.setNotificationHandler({
    handleNotification: async () => ({
      shouldShowBanner: true,
      shouldShowList: true,
      shouldPlaySound: true,
      shouldSetBadge: false,
    }),
  });

  if (Platform.OS === 'android') {
    try {
      await Notifications.setNotificationChannelAsync(ISLAND_CHANNEL, {
        name: 'Island timers',
        description: 'Timer finished alerts from Material Island',
        importance: Notifications.AndroidImportance.HIGH,
        vibrationPattern: [0, 180, 120, 180],
        lightColor: '#D0BCFF',
        lockscreenVisibility: Notifications.AndroidNotificationVisibility.PUBLIC,
      });
    } catch {
      // Channel setup can fail on unusual OEM builds; scheduling still works.
    }
  }
}

export async function getNotificationPermission(): Promise<boolean> {
  try {
    const settings = await Notifications.getPermissionsAsync();
    return settings.granted || settings.ios?.status === Notifications.IosAuthorizationStatus.PROVISIONAL;
  } catch {
    return false;
  }
}

export async function requestNotificationPermission(): Promise<boolean> {
  try {
    const existing = await Notifications.getPermissionsAsync();
    if (existing.granted) return true;
    const result = await Notifications.requestPermissionsAsync();
    return result.granted;
  } catch {
    return false;
  }
}

export async function scheduleTimerNotification(options: {
  label: string;
  endAt: number;
}): Promise<string | null> {
  try {
    const granted = await getNotificationPermission();
    if (!granted) return null;
    return await Notifications.scheduleNotificationAsync({
      content: {
        title: 'Timer finished',
        body: options.label || 'Your island timer is done',
        data: { kind: 'timer', endAt: options.endAt },
      },
      trigger: {
        type: Notifications.SchedulableTriggerInputTypes.DATE,
        date: new Date(options.endAt),
        channelId: ISLAND_CHANNEL,
      },
    });
  } catch {
    return null;
  }
}

export async function cancelScheduledNotification(id: string | null | undefined): Promise<void> {
  if (!id) return;
  try {
    await Notifications.cancelScheduledNotificationAsync(id);
  } catch {
    // Already fired or removed.
  }
}

export async function scheduleTestSystemNotification(): Promise<boolean> {
  try {
    const granted = await getNotificationPermission();
    if (!granted) return false;
    await Notifications.scheduleNotificationAsync({
      content: {
        title: 'Material Island',
        body: 'System notifications are working. Real alerts appear in the island.',
      },
      trigger: {
        type: Notifications.SchedulableTriggerInputTypes.TIME_INTERVAL,
        seconds: 1,
        channelId: ISLAND_CHANNEL,
      },
    });
    return true;
  } catch {
    return false;
  }
}
