import * as Battery from 'expo-battery';
import React, { useCallback, useEffect, useState } from 'react';
import {
  AppState,
  ScrollView,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import { MaterialYou } from '../../modules/material-you';
import { FilledButton, TextButton, TonalButton } from '../components/Buttons';
import { Card } from '../components/Card';
import { Icon } from '../components/Icon';
import { SectionHeader } from '../components/SectionHeader';
import { useActivity } from '../state/activity';
import { useSettings } from '../state/settings';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useTopInset } from '../hooks/useTopInset';
import { useUI } from '../state/ui';
import { useTheme } from '../theme/ThemeProvider';
import { withAlpha } from '../theme/color';
import { type } from '../theme/typography';
import {
  getNotificationPermission,
  requestNotificationPermission,
  scheduleTestSystemNotification,
} from '../services/notifications';
import { haptic } from '../utils/haptics';

function StatusPill({ ok, label }: { ok: boolean; label: string }) {
  const { scheme } = useTheme();
  return (
    <View
      style={[
        styles.statusPill,
        {
          backgroundColor: ok
            ? withAlpha(scheme.success, 0.16)
            : withAlpha(scheme.error, 0.12),
        },
      ]}
    >
      <View
        style={[
          styles.statusDot,
          { backgroundColor: ok ? scheme.success : scheme.error },
        ]}
      />
      <Text
        style={[
          type.labelSmall,
          { color: ok ? scheme.success : scheme.error, fontSize: 10 },
        ]}
      >
        {label}
      </Text>
    </View>
  );
}

function PermissionCard({
  icon,
  title,
  description,
  granted,
  grantedLabel,
  missingLabel,
  actionLabel,
  onAction,
  extra,
}: {
  icon: string;
  title: string;
  description: string;
  granted: boolean;
  grantedLabel: string;
  missingLabel: string;
  actionLabel: string;
  onAction: () => void;
  extra?: React.ReactNode;
}) {
  const { scheme } = useTheme();
  return (
    <Card style={{ marginBottom: 10 }}>
      <View style={styles.permissionTop}>
        <View
          style={[
            styles.permissionIcon,
            {
              backgroundColor: granted ? scheme.primaryContainer : scheme.errorContainer,
            },
          ]}
        >
          <Icon
            name={granted ? 'check_circle' : icon}
            size={22}
            color={granted ? scheme.onPrimaryContainer : scheme.onErrorContainer}
            filled
          />
        </View>
        <View style={{ flex: 1 }}>
          <Text style={[type.titleSmall, { color: scheme.onSurface }]}>{title}</Text>
          <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant, marginTop: 2, lineHeight: 17 }]}>
            {description}
          </Text>
        </View>
        <StatusPill ok={granted} label={granted ? grantedLabel : missingLabel} />
      </View>
      <View style={styles.permissionActions}>
        {granted ? (
          <TextButton label={actionLabel} icon="settings" onPress={onAction} />
        ) : (
          <FilledButton
            label={actionLabel}
            icon="arrow_forward"
            onPress={onAction}
            style={{ height: 38, paddingHorizontal: 16 }}
          />
        )}
        {extra}
      </View>
    </Card>
  );
}

function CapabilityRow({ icon, title, subtitle }: { icon: string; title: string; subtitle: string }) {
  const { scheme } = useTheme();
  return (
    <View style={styles.capabilityRow}>
      <View style={[styles.capabilityIcon, { backgroundColor: scheme.surfaceContainerHighest }]}>
        <Icon name={icon} size={18} color={scheme.primary} />
      </View>
      <View style={{ flex: 1 }}>
        <Text style={[type.titleSmall, { color: scheme.onSurface, fontSize: 13 }]}>{title}</Text>
        <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant, fontSize: 11 }]}>
          {subtitle}
        </Text>
      </View>
    </View>
  );
}

export function SetupScreen() {
  const { scheme, source } = useTheme();
  const insets = useSafeAreaInsets();
  const topInset = useTopInset();
  const { width: screenWidth } = useWindowDimensions();
  const settings = useSettings();
  const listenerConnected = useActivity((state) => state.listenerConnected);
  const pushNotification = useActivity((state) => state.pushNotification);
  const setTab = useUI((state) => state.setTab);
  const showToast = useUI((state) => state.showToast);

  const [hasAccess, setHasAccess] = useState<boolean | null>(null);
  const [notificationsGranted, setNotificationsGranted] = useState<boolean | null>(null);
  const [batteryOptimized, setBatteryOptimized] = useState<boolean | null>(null);
  const [device, setDevice] = useState<ReturnType<NonNullable<typeof MaterialYou>['getDeviceInfo']> | null>(null);

  const refresh = useCallback(async () => {
    try {
      setHasAccess((await MaterialYou?.hasNotificationAccess()) ?? false);
    } catch {
      setHasAccess(false);
    }
    try {
      setNotificationsGranted(await getNotificationPermission());
    } catch {
      setNotificationsGranted(false);
    }
    try {
      setBatteryOptimized(await Battery.isBatteryOptimizationEnabledAsync());
    } catch {
      setBatteryOptimized(null);
    }
    try {
      setDevice(MaterialYou?.getDeviceInfo() ?? null);
    } catch {
      setDevice(null);
    }
  }, []);

  useEffect(() => {
    void refresh();
    const sub = AppState.addEventListener('change', (state) => {
      if (state === 'active') void refresh();
    });
    const timer = setInterval(() => void refresh(), 5000);
    return () => {
      sub.remove();
      clearInterval(timer);
    };
  }, [refresh]);

  const topPad = topInset + settings.topOffset + settings.compactHeight + 30;

  return (
    <ScrollView
      style={{ flex: 1 }}
      contentContainerStyle={{
        paddingTop: topPad,
        paddingHorizontal: 20,
        paddingBottom: insets.bottom + 120,
      }}
      showsVerticalScrollIndicator={false}
    >
      <Text style={[type.labelMedium, { color: scheme.primary, letterSpacing: 1.4 }]}>
        SETUP
      </Text>
      <Text style={[type.displaySmall, { color: scheme.onSurface, marginTop: 3 }]}>
        Make it system-aware
      </Text>
      <Text style={[type.bodyMedium, { color: scheme.onSurfaceVariant, marginTop: 3, marginBottom: 20 }]}>
        Three permissions unlock the full island. Everything stays on this device.
      </Text>

      <View style={styles.section}>
        <SectionHeader title="Permissions" subtitle="Tap a card to grant access" />
        <PermissionCard
          icon="notifications_active"
          title="Notification access"
          description="Required to mirror alerts and read the active media session. Android routes music through this permission."
          granted={Boolean(hasAccess || listenerConnected)}
          grantedLabel="Granted"
          missingLabel="Needed"
          actionLabel={hasAccess || listenerConnected ? 'Manage' : 'Grant access'}
          onAction={() => {
            MaterialYou?.openNotificationAccessSettings();
            haptic('light');
          }}
        />
        <PermissionCard
          icon="notifications"
          title="Notifications"
          description="Lets the island alert you when a timer finishes, even while the app is in the background."
          granted={Boolean(notificationsGranted)}
          grantedLabel="Allowed"
          missingLabel="Off"
          actionLabel={notificationsGranted ? 'Review' : 'Allow notifications'}
          onAction={async () => {
            if (notificationsGranted) {
              MaterialYou?.openAppSettings();
              return;
            }
            const granted = await requestNotificationPermission();
            setNotificationsGranted(granted);
            showToast(
              granted ? 'Notifications allowed' : 'Notifications are still off',
              granted ? 'check_circle' : 'notifications_off'
            );
          }}
        />
        <PermissionCard
          icon="battery_saver"
          title="Battery optimization"
          description="Optional. Unrestricted battery keeps the island's listener and timer alerts responsive on aggressive OEM builds."
          granted={batteryOptimized === false}
          grantedLabel="Unrestricted"
          missingLabel="Optimized"
          actionLabel={batteryOptimized === false ? 'Review' : 'Open battery settings'}
          onAction={() => {
            MaterialYou?.openBatteryOptimizationSettings();
            haptic('light');
          }}
        />
      </View>

      <View style={styles.section}>
        <SectionHeader title="Samsung / One UI" subtitle="About the built-in media chip" />
        <Card>
          <View style={styles.samsungHeader}>
            <View style={[styles.samsungIcon, { backgroundColor: scheme.secondaryContainer }]}>
              <Icon name="smartphone" size={22} color={scheme.onSecondaryContainer} filled />
            </View>
            <View style={{ flex: 1 }}>
              <Text style={[type.titleSmall, { color: scheme.onSurface }]}>
                Hide the media indicator
              </Text>
              <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant, marginTop: 2 }]}>
                Best effort, controlled from Style.
              </Text>
            </View>
          </View>
          <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant, marginTop: 10, lineHeight: 18 }]}>
            One UI owns the music chip in the top-left corner. With notification access, Material
            Island can dismiss clearable media notifications, which hides the chip for paused tracks.
            Android blocks ongoing playback notifications, so a playing track may keep its icon. To
            remove every status-bar icon, use One UI Settings → Notifications → Advanced settings →
            Notification icons.
          </Text>
          <View style={styles.samsungActions}>
            <TonalButton
              label={settings.samsungHideMedia ? 'Samsung mode on' : 'Enable in Style'}
              icon="music_off"
              onPress={() => setTab('settings')}
              style={{ height: 36, paddingHorizontal: 14 }}
            />
            <TextButton
              label="One UI settings"
              icon="open_in_new"
              onPress={() => MaterialYou?.openAppSettings()}
            />
          </View>
        </Card>
      </View>

      <View style={styles.section}>
        <SectionHeader title="What the island does" subtitle="Live, on this device" />
        <Card>
          <CapabilityRow
            icon="music_note"
            title="Now playing"
            subtitle="Artwork, title, progress, play, pause and skip from any media app."
          />
          <CapabilityRow
            icon="notifications"
            title="Notifications"
            subtitle="App icon, title, body, dismiss and open — as alerts arrive."
          />
          <CapabilityRow
            icon="timer"
            title="Timers"
            subtitle="Multiple timers with rings, pause, +1 minute and background alerts."
          />
          <CapabilityRow
            icon="bolt"
            title="Battery moments"
            subtitle="Plug in, unplug, full and low battery animations."
          />
          <CapabilityRow
            icon="palette"
            title="Material You"
            subtitle="Wallpaper tonal palettes on Android 12+, or pick your own accent."
          />
        </Card>
      </View>

      <View style={styles.section}>
        <SectionHeader title="Try it" subtitle="No other apps needed" />
        <Card>
          <View style={styles.tryRow}>
            <FilledButton
              label="Test alert"
              icon="notifications"
              onPress={() => {
                pushNotification(
                  {
                    key: `demo-${Date.now()}`,
                    packageName: '',
                    appName: 'Messages',
                    title: 'Maya',
                    text: 'Dinner at 7? I grabbed the corner table.',
                    time: Date.now(),
                    category: 'msg',
                    isClearable: true,
                    isOngoing: false,
                    icon: null,
                  },
                  true
                );
                showToast('Test alert sent to the island', 'notifications');
              }}
              style={{ flex: 1 }}
            />
            <TonalButton
              label="System test"
              icon="campaign"
              onPress={async () => {
                const ok = await scheduleTestSystemNotification();
                showToast(
                  ok ? 'System notification in 1 second' : 'Allow notifications first',
                  ok ? 'check_circle' : 'notifications_off'
                );
              }}
              style={{ flex: 1 }}
            />
          </View>
          <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant, marginTop: 10, lineHeight: 17 }]}>
            The test alert is simulated inside the island. The system test verifies the notification
            permission and channel.
          </Text>
        </Card>
      </View>

      <View style={styles.section}>
        <SectionHeader title="Device" subtitle="Diagnostics" />
        <Card>
          <View style={styles.deviceGrid}>
            <View style={styles.deviceItem}>
              <Text style={[type.labelSmall, { color: scheme.onSurfaceVariant, fontSize: 9.5 }]}>
                DEVICE
              </Text>
              <Text style={[type.titleSmall, { color: scheme.onSurface, fontSize: 12.5 }]}>
                {device ? `${device.manufacturer} ${device.model}` : 'Unknown'}
              </Text>
            </View>
            <View style={styles.deviceItem}>
              <Text style={[type.labelSmall, { color: scheme.onSurfaceVariant, fontSize: 9.5 }]}>
                ANDROID
              </Text>
              <Text style={[type.titleSmall, { color: scheme.onSurface, fontSize: 12.5 }]}>
                {device ? `${device.release} · API ${device.sdkInt}` : '—'}
              </Text>
            </View>
            <View style={styles.deviceItem}>
              <Text style={[type.labelSmall, { color: scheme.onSurfaceVariant, fontSize: 9.5 }]}>
                COLOR SOURCE
              </Text>
              <Text style={[type.titleSmall, { color: scheme.onSurface, fontSize: 12.5 }]}>
                {source === 'system' ? 'Wallpaper' : 'Custom seed'}
              </Text>
            </View>
            <View style={styles.deviceItem}>
              <Text style={[type.labelSmall, { color: scheme.onSurfaceVariant, fontSize: 9.5 }]}>
                LISTENER
              </Text>
              <Text style={[type.titleSmall, { color: scheme.onSurface, fontSize: 12.5 }]}>
                {listenerConnected ? 'Connected' : 'Not connected'}
              </Text>
            </View>
          </View>
          <View style={styles.diagnosticsRow}>
            <TextButton
              label="Refresh"
              icon="refresh"
              onPress={() => {
                void refresh();
                showToast('Status refreshed', 'refresh');
              }}
            />
            <TextButton
              label="Open style"
              icon="tune"
              onPress={() => setTab('settings')}
            />
          </View>
        </Card>
      </View>

      <Text
        style={[
          type.labelSmall,
          {
            color: withAlpha(scheme.onSurfaceVariant, 0.7),
            textAlign: 'center',
            fontSize: 10,
            lineHeight: 16,
          },
        ]}
      >
        MATERIAL ISLAND 1.0 · EXPO SDK 58{'\n'}
        {screenWidth < 360 ? 'COMPACT LAYOUT · ' : ''}MADE WITH MATERIAL YOU
      </Text>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  section: {
    marginBottom: 24,
  },
  statusPill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    paddingHorizontal: 8,
    height: 24,
    borderRadius: 12,
  },
  statusDot: {
    width: 5,
    height: 5,
    borderRadius: 2.5,
  },
  permissionTop: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: 12,
  },
  permissionIcon: {
    width: 42,
    height: 42,
    borderRadius: 14,
    alignItems: 'center',
    justifyContent: 'center',
  },
  permissionActions: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'flex-end',
    gap: 8,
    marginTop: 12,
  },
  capabilityRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
    paddingVertical: 7,
  },
  capabilityIcon: {
    width: 36,
    height: 36,
    borderRadius: 12,
    alignItems: 'center',
    justifyContent: 'center',
  },
  samsungHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  samsungIcon: {
    width: 44,
    height: 44,
    borderRadius: 14,
    alignItems: 'center',
    justifyContent: 'center',
  },
  samsungActions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: 4,
    marginTop: 10,
    marginLeft: -8,
  },
  tryRow: {
    flexDirection: 'row',
    gap: 10,
  },
  deviceGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 12,
  },
  deviceItem: {
    width: '46%',
    gap: 2,
  },
  diagnosticsRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 4,
    marginTop: 12,
    marginLeft: -8,
  },
});
