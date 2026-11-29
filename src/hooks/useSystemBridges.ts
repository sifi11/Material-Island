import * as Battery from 'expo-battery';
import { useEffect } from 'react';
import { AppState } from 'react-native';
import { MaterialYou } from '../../modules/material-you';
import { useActivity } from '../state/activity';
import { useSettings } from '../state/settings';
import { configureNotifications } from '../services/notifications';

/**
 * Wires the native notification listener, media sessions, battery and timer
 * ticker into the activity store. Mount exactly once, at the app root.
 */
export function useSystemBridges(): void {
  const samsungHideMedia = useSettings((state) => state.samsungHideMedia);

  useEffect(() => {
    void configureNotifications();
  }, []);

  useEffect(() => {
    try {
      MaterialYou?.setHideMediaNotification(samsungHideMedia);
    } catch {
      // Native module unavailable.
    }
  }, [samsungHideMedia]);

  useEffect(() => {
    const applyPower = (power: Battery.PowerState) => {
      const prev = useActivity.getState().battery.state;
      useActivity.getState().setBattery(
        power.batteryLevel,
        power.batteryState,
        power.lowPowerMode
      );
      if (prev === 0 || prev === power.batteryState) {
        return;
      }
      const wasPlugged =
        prev === Battery.BatteryState.CHARGING ||
        prev === Battery.BatteryState.FULL ||
        prev === Battery.BatteryState.NOT_CHARGING;

      if (power.batteryState === Battery.BatteryState.CHARGING) {
        useActivity.getState().triggerBatteryEvent('charging');
      } else if (power.batteryState === Battery.BatteryState.FULL) {
        useActivity.getState().triggerBatteryEvent('full');
      } else if (
        power.batteryState === Battery.BatteryState.UNPLUGGED &&
        wasPlugged
      ) {
        useActivity.getState().triggerBatteryEvent('unplugged');
      } else if (
        power.batteryState === Battery.BatteryState.NOT_CHARGING &&
        prev === Battery.BatteryState.CHARGING
      ) {
        // Battery protection paused charging while still plugged in.
        useActivity.getState().triggerBatteryEvent('charging');
      }
    };

    void Battery.getPowerStateAsync()
      .then(applyPower)
      .catch(() => undefined);

    const stateSub = Battery.addBatteryStateListener(() => {
      void Battery.getPowerStateAsync()
        .then(applyPower)
        .catch(() => undefined);
    });

    const levelSub = Battery.addBatteryLevelListener(({ batteryLevel }) => {
      const battery = useActivity.getState().battery;
      useActivity.getState().setBattery(batteryLevel, battery.state, battery.lowPower);
    });

    const mediaSub = MaterialYou?.addListener('onMediaChanged', (payload) => {
      useActivity.getState().setSystemMedia(payload);
    });

    const notificationSub = MaterialYou?.addListener('onNotificationPosted', (payload) => {
      useActivity.getState().pushNotification(payload);
    });

    const removedSub = MaterialYou?.addListener('onNotificationRemoved', (payload) => {
      useActivity.getState().removeNotification(payload.key);
    });

    const listenerSub = MaterialYou?.addListener('onListenerStateChanged', (payload) => {
      useActivity.getState().setListenerConnected(payload.connected);
    });

    try {
      useActivity
        .getState()
        .setListenerConnected(MaterialYou?.isNotificationListenerConnected() ?? false);
      void MaterialYou?.getMediaState()
        .then((media) => useActivity.getState().setSystemMedia(media))
        .catch(() => undefined);
    } catch {
      // Native module unavailable.
    }

    const timer = setInterval(() => {
      const now = Date.now();
      useActivity.getState().tickTimers(now);
      const timers = useActivity.getState().timers;
      const stale = timers.filter(
        (item) => item.finishedAt !== null && now - item.finishedAt > 60000
      );
      if (stale.length > 0) {
        const staleIds = new Set(stale.map((item) => item.id));
        useActivity.setState((state) => ({
          timers: state.timers.filter((item) => !staleIds.has(item.id)),
        }));
      }
    }, 1000);

    const appStateSub = AppState.addEventListener('change', (next) => {
      if (next !== 'active') return;
      void Battery.getPowerStateAsync()
        .then(applyPower)
        .catch(() => undefined);
      try {
        useActivity
          .getState()
          .setListenerConnected(MaterialYou?.isNotificationListenerConnected() ?? false);
        void MaterialYou?.getMediaState()
          .then((media) => useActivity.getState().setSystemMedia(media))
          .catch(() => undefined);
      } catch {
        // Native module unavailable.
      }
      useActivity.getState().tickTimers(Date.now());
    });

    return () => {
      stateSub.remove();
      levelSub.remove();
      mediaSub?.remove();
      notificationSub?.remove();
      removedSub?.remove();
      listenerSub?.remove();
      appStateSub.remove();
      clearInterval(timer);
    };
  }, []);
}
