import React from 'react';
import {
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import { MaterialYou } from '../../modules/material-you';
import { Artwork } from '../components/Artwork';
import { IconButton, PlayButton, TextButton, TonalButton } from '../components/Buttons';
import { Card } from '../components/Card';
import { Chip } from '../components/Chip';
import { Equalizer } from '../components/Equalizer';
import { Icon } from '../components/Icon';
import { LinearProgress } from '../components/LinearProgress';
import { MarqueeText } from '../components/MarqueeText';
import { ProgressRing } from '../components/ProgressRing';
import { SectionHeader } from '../components/SectionHeader';
import { useLiveMedia } from '../hooks/useLiveMedia';
import { useNow } from '../hooks/useNow';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useTopInset } from '../hooks/useTopInset';
import { useActivity, type IslandTimer } from '../state/activity';
import { useSettings } from '../state/settings';
import { useUI } from '../state/ui';
import { useTheme } from '../theme/ThemeProvider';
import { withAlpha } from '../theme/color';
import { type } from '../theme/typography';
import { formatBattery, formatClock, formatDuration, formatRelative, formatTrackTime, greeting } from '../utils/time';
import { haptic } from '../utils/haptics';

function QuickCard({
  icon,
  title,
  subtitle,
  onPress,
  width,
}: {
  icon: string;
  title: string;
  subtitle: string;
  onPress: () => void;
  width: number;
}) {
  const { scheme } = useTheme();
  return (
    <Pressable
      onPress={() => {
        haptic('light');
        onPress();
      }}
      android_ripple={{ color: withAlpha(scheme.primary, 0.1) }}
      style={({ pressed }) => [
        styles.quickCard,
        {
          width,
          backgroundColor: scheme.surfaceContainerLow,
          borderColor: withAlpha(scheme.outlineVariant, 0.5),
          opacity: pressed ? 0.9 : 1,
        },
      ]}
    >
      <View style={[styles.quickIcon, { backgroundColor: scheme.primaryContainer }]}>
        <Icon name={icon} size={21} color={scheme.onPrimaryContainer} filled />
      </View>
      <Text style={[type.titleSmall, { color: scheme.onSurface, marginTop: 9 }]}>{title}</Text>
      <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant, marginTop: 1 }]}>
        {subtitle}
      </Text>
    </Pressable>
  );
}

function TimerHomeRow({ timer, now }: { timer: IslandTimer; now: number }) {
  const { scheme } = useTheme();
  const pauseTimer = useActivity((state) => state.pauseTimer);
  const resumeTimer = useActivity((state) => state.resumeTimer);
  const cancelTimer = useActivity((state) => state.cancelTimer);
  const dismissFinished = useActivity((state) => state.dismissFinishedTimer);
  const remaining = timer.running ? Math.max(0, (timer.endAt ?? now) - now) : timer.remainingMs;
  const finished = !timer.running && timer.finishedAt !== null;
  const progress = timer.durationMs > 0 ? 1 - remaining / timer.durationMs : 0;

  return (
    <View style={[styles.timerRow, { borderBottomColor: withAlpha(scheme.outlineVariant, 0.4) }]}>
      <ProgressRing
        size={38}
        strokeWidth={3}
        progress={finished ? 1 : Math.max(0.01, progress)}
        color={finished ? scheme.success : scheme.primary}
        trackColor={scheme.surfaceContainerHighest}
      >
        <Icon
          name={finished ? 'check' : timer.running ? 'timer' : 'pause'}
          size={16}
          color={finished ? scheme.success : scheme.primary}
        />
      </ProgressRing>
      <View style={{ flex: 1, minWidth: 0 }}>
        <Text
          numberOfLines={1}
          style={[type.titleSmall, { color: scheme.onSurface, fontSize: 13.5 }]}
        >
          {timer.label}
        </Text>
        <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant, fontSize: 11.5 }]}>
          {finished ? 'Finished' : formatDuration(remaining)}
          {!timer.running && !finished ? ' · paused' : ''}
        </Text>
      </View>
      {finished ? (
        <IconButton
          icon="close"
          size={32}
          iconSize={17}
          color={scheme.onSurfaceVariant}
          onPress={() => dismissFinished(timer.id)}
        />
      ) : (
        <>
          <IconButton
            icon={timer.running ? 'pause' : 'play_arrow'}
            size={32}
            iconSize={18}
            color={scheme.primary}
            background={scheme.secondaryContainer}
            onPress={() => (timer.running ? pauseTimer(timer.id) : resumeTimer(timer.id))}
          />
          <IconButton
            icon="close"
            size={32}
            iconSize={17}
            color={scheme.onSurfaceVariant}
            onPress={() => cancelTimer(timer.id)}
          />
        </>
      )}
    </View>
  );
}

export function IslandScreen() {
  const { scheme } = useTheme();
  const insets = useSafeAreaInsets();
  const topInset = useTopInset();
  const { width: screenWidth } = useWindowDimensions();
  const now = useNow(1000);
  const settings = useSettings();
  const setTab = useUI((state) => state.setTab);
  const showToast = useUI((state) => state.showToast);
  const media = useLiveMedia(now);
  const timers = useActivity((state) => state.timers);
  const notifications = useActivity((state) => state.notifications);
  const listenerConnected = useActivity((state) => state.listenerConnected);
  const battery = useActivity((state) => state.battery);
  const toggleDemo = useActivity((state) => state.toggleDemo);
  const startDemo = useActivity((state) => state.startDemo);
  const stopDemo = useActivity((state) => state.stopDemo);
  const startTimer = useActivity((state) => state.startTimer);
  const pushNotification = useActivity((state) => state.pushNotification);
  const replayNotification = useActivity((state) => state.replayNotification);
  const dismissNotification = useActivity((state) => state.dismissNotification);
  const clearNotifications = useActivity((state) => state.clearNotifications);
  const triggerBatteryEvent = useActivity((state) => state.triggerBatteryEvent);

  const quickWidth = (screenWidth - 40 - 12) / 2;
  const topPad = topInset + settings.topOffset + settings.compactHeight + 30;
  const recent = notifications.slice(0, 4);
  const activeTimers = timers.filter((timer) => timer.running || timer.finishedAt !== null);

  const dateLabel = new Date().toLocaleDateString(undefined, {
    weekday: 'long',
    month: 'long',
    day: 'numeric',
  });

  const addQuickTimer = (minutes: number) => {
    startTimer(`${minutes} min`, minutes * 60 * 1000);
    showToast(`${minutes} min timer started`, 'timer');
    haptic('success');
  };

  const testNotification = () => {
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
    showToast('Test notification sent', 'notifications');
  };

  const toggleMusic = () => {
    if (!media) {
      startDemo();
      showToast('Demo track playing', 'music_note');
      return;
    }
    if (media.source === 'demo') toggleDemo();
    else MaterialYou?.mediaPlayPause();
  };

  const next = () => {
    if (!media) return;
    if (media.source === 'demo') {
      startDemo();
    } else {
      MaterialYou?.mediaNext();
    }
  };

  const previous = () => {
    if (!media) return;
    if (media.source === 'demo') {
      startDemo();
    } else {
      MaterialYou?.mediaPrevious();
    }
  };

  const batteryLabel =
    battery.state === 2
      ? 'Charging'
      : battery.state === 3
        ? 'Fully charged'
        : battery.state === 4
          ? 'Plugged in'
          : 'On battery';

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
      <View style={styles.header}>
        <View style={{ flex: 1 }}>
          <Text style={[type.labelMedium, { color: scheme.primary, letterSpacing: 1.4 }]}>
            MATERIAL YOU
          </Text>
          <Text style={[type.displaySmall, { color: scheme.onSurface, marginTop: 3 }]}>
            {greeting()}
          </Text>
          <Text style={[type.bodyMedium, { color: scheme.onSurfaceVariant, marginTop: 2 }]}>
            {dateLabel} · {formatClock(now)}
          </Text>
        </View>
        <Pressable
          onPress={() => setTab('settings')}
          style={[
            styles.themeChip,
            {
              backgroundColor: scheme.surfaceContainerLow,
              borderColor: withAlpha(scheme.outlineVariant, 0.55),
            },
          ]}
        >
          <View style={styles.swatches}>
            <View style={[styles.swatch, { backgroundColor: scheme.primary }]} />
            <View style={[styles.swatch, { backgroundColor: scheme.tertiary }]} />
            <View style={[styles.swatch, { backgroundColor: scheme.secondary }]} />
          </View>
          <Text style={[type.labelSmall, { color: scheme.onSurfaceVariant, fontSize: 10 }]}>
            {settings.useDynamicColor && !settings.seedColor ? 'DYNAMIC' : 'CUSTOM'}
          </Text>
        </Pressable>
      </View>

      <View style={styles.quickGrid}>
        <QuickCard
          icon="timer"
          title="Quick timer"
          subtitle="5 minutes"
          width={quickWidth}
          onPress={() => addQuickTimer(5)}
        />
        <QuickCard
          icon={media?.isPlaying ? 'pause' : 'play_arrow'}
          title={media ? (media.isPlaying ? 'Pause music' : 'Resume music') : 'Demo track'}
          subtitle="Music island"
          width={quickWidth}
          onPress={toggleMusic}
        />
        <QuickCard
          icon="notifications"
          title="Test alert"
          subtitle="Notification island"
          width={quickWidth}
          onPress={testNotification}
        />
        <QuickCard
          icon={battery.state === 2 ? 'power_off' : 'bolt'}
          title={battery.state === 2 ? 'Simulate unplug' : 'Simulate plug in'}
          subtitle="Battery island"
          width={quickWidth}
          onPress={() => {
            if (!settings.showBattery || !settings.showCharging) {
              showToast('Battery island is turned off in Style', 'battery_alert');
              return;
            }
            triggerBatteryEvent(battery.state === 2 ? 'unplugged' : 'charging');
            showToast(
              battery.state === 2 ? 'Unplugged preview' : 'Charging preview',
              'bolt'
            );
          }}
        />
      </View>

      <View style={styles.section}>
        <SectionHeader
          title="Now playing"
          subtitle="From any app with notification access"
          trailing={
            media ? (
              <Equalizer
                playing={media.isPlaying}
                color={scheme.primary}
                height={14}
                width={2.6}
                bars={4}
              />
            ) : undefined
          }
        />
        <Card padded={false} style={{ padding: 16 }}>
          {media ? (
            <>
              <View style={styles.mediaRow}>
                <Artwork artwork={media.artwork} size={58} radius={17} />
                <View style={{ flex: 1, minWidth: 0 }}>
                  <MarqueeText style={[type.titleMedium, { color: scheme.onSurface }]}>
                    {media.title}
                  </MarqueeText>
                  <Text
                    numberOfLines={1}
                    style={[type.bodySmall, { color: scheme.onSurfaceVariant, marginTop: 2 }]}
                  >
                    {media.artist || 'Unknown artist'}
                  </Text>
                  <Text
                    numberOfLines={1}
                    style={[
                      type.labelSmall,
                      {
                        color: scheme.primary,
                        fontSize: 9.5,
                        marginTop: 4,
                        letterSpacing: 0.5,
                      },
                    ]}
                  >
                    {(media.appName || 'NOW PLAYING').toUpperCase()}
                  </Text>
                </View>
                {media.source === 'demo' ? (
                  <IconButton
                    icon="stop_circle"
                    size={34}
                    iconSize={20}
                    color={scheme.onSurfaceVariant}
                    onPress={stopDemo}
                  />
                ) : (
                  <IconButton
                    icon="open_in_new"
                    size={34}
                    iconSize={19}
                    color={scheme.onSurfaceVariant}
                    onPress={() => media.packageName && MaterialYou?.openApp(media.packageName)}
                  />
                )}
              </View>
              <View style={{ marginTop: 14 }}>
                <LinearProgress
                  progress={media.duration > 0 ? media.position / media.duration : 0}
                  color={scheme.primary}
                  track={scheme.surfaceContainerHighest}
                />
                <View style={styles.times}>
                  <Text style={[type.labelSmall, { color: scheme.onSurfaceVariant, fontSize: 10 }]}>
                    {formatTrackTime(media.position)}
                  </Text>
                  <Text style={[type.labelSmall, { color: scheme.onSurfaceVariant, fontSize: 10 }]}>
                    {formatTrackTime(media.duration)}
                  </Text>
                </View>
              </View>
              <View style={styles.mediaControls}>
                <IconButton
                  icon="skip_previous"
                  size={38}
                  iconSize={23}
                  color={scheme.onSurfaceVariant}
                  onPress={previous}
                />
                <PlayButton playing={media.isPlaying} onPress={toggleMusic} size={46} />
                <IconButton
                  icon="skip_next"
                  size={38}
                  iconSize={23}
                  color={scheme.onSurfaceVariant}
                  onPress={next}
                />
              </View>
            </>
          ) : (
            <View style={styles.emptyMedia}>
              <Artwork size={58} radius={17} />
              <View style={{ flex: 1 }}>
                <Text style={[type.titleMedium, { color: scheme.onSurface }]}>
                  Nothing playing
                </Text>
                <Text
                  style={[
                    type.bodySmall,
                    { color: scheme.onSurfaceVariant, marginTop: 2, fontSize: 11.5 },
                  ]}
                >
                  Start a track anywhere and it shows up here.
                </Text>
              </View>
              <TonalButton
                label="Demo"
                icon="play_arrow"
                onPress={() => {
                  startDemo();
                  showToast('Demo track playing', 'music_note');
                }}
                style={{ height: 36, paddingHorizontal: 14 }}
              />
            </View>
          )}
        </Card>
      </View>

      <View style={styles.section}>
        <SectionHeader
          title="Timers"
          subtitle={`${activeTimers.length} active`}
          trailing={
            <TextButton
              label="5 min"
              icon="add"
              onPress={() => addQuickTimer(5)}
              style={{ height: 32 }}
            />
          }
        />
        <Card padded={false} style={{ paddingHorizontal: 16, paddingVertical: 4 }}>
          {activeTimers.length > 0 ? (
            activeTimers
              .slice(0, 4)
              .map((timer, index) => (
                <TimerHomeRow key={timer.id} timer={timer} now={now} />
              ))
          ) : (
            <View style={styles.emptyRow}>
              <Icon name="timer" size={20} color={scheme.onSurfaceVariant} />
              <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant }]}>
                No timers running. Start one below.
              </Text>
            </View>
          )}
        </Card>
        <View style={styles.chipRow}>
          {[1, 5, 10, 25].map((minutes) => (
            <Chip
              key={minutes}
              label={`${minutes} min`}
              icon="add"
              onPress={() => addQuickTimer(minutes)}
            />
          ))}
        </View>
      </View>

      <View style={styles.section}>
        <SectionHeader
          title="Notifications"
          subtitle={
            listenerConnected ? 'Live from notification access' : 'Notification access is off'
          }
          trailing={
            recent.length > 0 ? (
              <TextButton label="Clear" onPress={clearNotifications} style={{ height: 30 }} />
            ) : undefined
          }
        />
        {!listenerConnected ? (
          <Card
            tone="container"
            style={{ marginBottom: 10 }}
            onPress={() => setTab('setup')}
          >
            <View style={styles.accessRow}>
              <View style={[styles.accessIcon, { backgroundColor: scheme.tertiaryContainer }]}>
                <Icon name="notifications" size={20} color={scheme.onTertiaryContainer} filled />
              </View>
              <View style={{ flex: 1 }}>
                <Text style={[type.titleSmall, { color: scheme.onSurface }]}>
                  Enable notification access
                </Text>
                <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant }]}>
                  Mirror alerts and control music from any app.
                </Text>
              </View>
              <Icon name="chevron_right" size={20} color={scheme.onSurfaceVariant} />
            </View>
          </Card>
        ) : null}
        <Card padded={false} style={{ paddingHorizontal: 16, paddingVertical: 4 }}>
          {recent.length > 0 ? (
            recent.map((notification) => (
              <Pressable
                key={notification.key}
                onPress={() => {
                  replayNotification(notification.key);
                  showToast('Notification shown in island', 'notifications');
                }}
                style={[
                  styles.notificationRow,
                  { borderBottomColor: withAlpha(scheme.outlineVariant, 0.4) },
                ]}
              >
                {notification.icon ? (
                  <Artwork artwork={notification.icon} size={34} radius={10} />
                ) : (
                  <View
                    style={[
                      styles.notificationIcon,
                      { backgroundColor: scheme.secondaryContainer },
                    ]}
                  >
                    <Icon
                      name="notifications"
                      size={17}
                      color={scheme.onSecondaryContainer}
                      filled
                    />
                  </View>
                )}
                <View style={{ flex: 1, minWidth: 0 }}>
                  <Text
                    numberOfLines={1}
                    style={[type.titleSmall, { color: scheme.onSurface, fontSize: 12.5 }]}
                  >
                    {notification.title || notification.appName}
                  </Text>
                  <Text
                    numberOfLines={1}
                    style={[type.bodySmall, { color: scheme.onSurfaceVariant, fontSize: 11 }]}
                  >
                    {notification.appName} · {formatRelative(notification.receivedAt, now)}
                  </Text>
                </View>
                <IconButton
                  icon="close"
                  size={30}
                  iconSize={16}
                  color={scheme.onSurfaceVariant}
                  onPress={() => dismissNotification(notification.key)}
                />
              </Pressable>
            ))
          ) : (
            <View style={styles.emptyRow}>
              <Icon name="notifications_off" size={20} color={scheme.onSurfaceVariant} />
              <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant }]}>
                Nothing yet. Send a test alert.
              </Text>
            </View>
          )}
        </Card>
        <View style={styles.chipRow}>
          <Chip label="Test alert" icon="notifications" onPress={testNotification} />
          <Chip
            label={listenerConnected ? 'Access on' : 'Set up access'}
            icon={listenerConnected ? 'check_circle' : 'settings'}
            selected={listenerConnected}
            onPress={() => setTab('setup')}
          />
        </View>
      </View>

      <View style={styles.section}>
        <SectionHeader title="Battery" subtitle="Charging and unplugged moments" />
        <Card>
          <View style={styles.batteryRow}>
            <View
              style={[
                styles.batteryIcon,
                { backgroundColor: scheme.primaryContainer },
              ]}
            >
              <Icon
                name={battery.state === 2 ? 'battery_charging_full' : 'battery_full'}
                size={26}
                color={scheme.onPrimaryContainer}
                filled
              />
            </View>
            <View style={{ flex: 1 }}>
              <Text style={[type.titleMedium, { color: scheme.onSurface }]}>
                {formatBattery(battery.level)} · {batteryLabel}
              </Text>
              <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant, marginTop: 2 }]}>
                {settings.showBattery && settings.showCharging
                  ? 'The island reacts when power changes.'
                  : 'Battery island is disabled in Style.'}
              </Text>
            </View>
            <TonalButton
              label={battery.state === 2 ? 'Unplug' : 'Plug in'}
              icon="bolt"
              onPress={() => {
                if (!settings.showBattery || !settings.showCharging) {
                  showToast('Battery island is turned off in Style', 'battery_alert');
                  return;
                }
                triggerBatteryEvent(battery.state === 2 ? 'unplugged' : 'charging');
                showToast('Battery island preview', 'bolt');
              }}
              style={{ height: 34, paddingHorizontal: 12 }}
            />
          </View>
          <View style={{ marginTop: 12 }}>
            <LinearProgress
              progress={battery.level > 0 ? battery.level : 0}
              color={battery.level <= 0.15 ? scheme.error : scheme.primary}
              track={scheme.surfaceContainerHighest}
              height={6}
            />
          </View>
        </Card>
      </View>

      <View style={styles.footer}>
        <Icon name="touch_app" size={15} color={scheme.onSurfaceVariant} />
        <Text style={[type.labelSmall, { color: scheme.onSurfaceVariant, fontSize: 10.5 }]}>
          TAP THE ISLAND TO EXPAND · TAP OUTSIDE TO CLOSE
        </Text>
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  header: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: 12,
    marginBottom: 20,
  },
  themeChip: {
    borderWidth: 1,
    borderRadius: 14,
    paddingHorizontal: 9,
    paddingVertical: 7,
    alignItems: 'center',
    gap: 5,
    marginTop: 4,
  },
  swatches: {
    flexDirection: 'row',
    gap: 3,
  },
  swatch: {
    width: 9,
    height: 9,
    borderRadius: 4.5,
  },
  quickGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 12,
    marginBottom: 24,
  },
  quickCard: {
    borderRadius: 20,
    padding: 14,
    borderWidth: StyleSheet.hairlineWidth,
    minHeight: 104,
  },
  quickIcon: {
    width: 38,
    height: 38,
    borderRadius: 13,
    alignItems: 'center',
    justifyContent: 'center',
  },
  section: {
    marginBottom: 24,
  },
  mediaRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  times: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    marginTop: 4,
  },
  mediaControls: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 20,
    marginTop: 10,
  },
  emptyMedia: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  emptyRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    paddingVertical: 16,
    paddingHorizontal: 2,
  },
  timerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
    paddingVertical: 10,
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  chipRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
    marginTop: 10,
  },
  accessRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  accessIcon: {
    width: 38,
    height: 38,
    borderRadius: 13,
    alignItems: 'center',
    justifyContent: 'center',
  },
  notificationRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    paddingVertical: 10,
    borderBottomWidth: StyleSheet.hairlineWidth,
  },
  notificationIcon: {
    width: 34,
    height: 34,
    borderRadius: 10,
    alignItems: 'center',
    justifyContent: 'center',
  },
  batteryRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  batteryIcon: {
    width: 46,
    height: 46,
    borderRadius: 15,
    alignItems: 'center',
    justifyContent: 'center',
  },
  footer: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 7,
    marginTop: 4,
    opacity: 0.8,
  },
});
