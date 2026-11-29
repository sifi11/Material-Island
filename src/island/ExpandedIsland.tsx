import React, { useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { MaterialYou } from '../../modules/material-you';
import { Artwork } from '../components/Artwork';
import { IconButton } from '../components/Buttons';
import { Equalizer } from '../components/Equalizer';
import { Icon } from '../components/Icon';
import { MarqueeText } from '../components/MarqueeText';
import { ProgressRing } from '../components/ProgressRing';
import { useActivity, type IslandTimer } from '../state/activity';
import { useUI } from '../state/ui';
import { useTheme } from '../theme/ThemeProvider';
import { withAlpha } from '../theme/color';
import { type } from '../theme/typography';
import { formatBattery, formatDuration, formatRelative, formatTrackTime } from '../utils/time';
import { haptic } from '../utils/haptics';
import type { IslandItem } from './useIslandModel';

type Props = {
  items: IslandItem[];
  now: number;
  width: number;
  maxHeight: number;
  onClose: () => void;
};

function headerLabel(items: IslandItem[]): string {
  if (items.length === 0) return 'Material Island';
  if (items[0].kind === 'notification') return 'Notification';
  if (items.length > 1) return 'Live activities';
  switch (items[0].kind) {
    case 'music':
      return 'Now playing';
    case 'timer':
      return 'Timer';
    case 'battery':
      return 'Battery';
    default:
      return 'Material Island';
  }
}

function SeekBar({
  position,
  duration,
  color,
  track,
  onSeek,
}: {
  position: number;
  duration: number;
  color: string;
  track: string;
  onSeek?: (value: number) => void;
}) {
  const [width, setWidth] = useState(0);
  const progress = duration > 0 ? Math.min(1, Math.max(0, position / duration)) : 0;

  return (
    <Pressable
      onPress={(event) => {
        if (!onSeek || width <= 0 || duration <= 0) return;
        const x = Math.max(0, Math.min(width, event.nativeEvent.locationX));
        onSeek((x / width) * duration);
        haptic('light');
      }}
      onLayout={(event) => setWidth(event.nativeEvent.layout.width)}
      style={styles.seekArea}
      disabled={!onSeek}
    >
      <View style={[styles.seekTrack, { backgroundColor: track }]}>
        <View
          style={[
            styles.seekFill,
            { backgroundColor: color, width: `${progress * 100}%` },
          ]}
        />
      </View>
      {width > 0 ? (
        <View
          style={[
            styles.seekThumb,
            {
              backgroundColor: color,
              left: Math.max(0, Math.min(width - 10, progress * width - 5)),
            },
          ]}
        />
      ) : null}
    </Pressable>
  );
}

function MusicCard({ media }: { media: Extract<IslandItem, { kind: 'music' }>['media'] }) {
  const { scheme } = useTheme();
  const island = scheme.island;
  const toggleDemo = useActivity((state) => state.toggleDemo);
  const seekDemo = useActivity((state) => state.seekDemo);
  const stopDemo = useActivity((state) => state.stopDemo);
  const showToast = useUI((state) => state.showToast);
  const isDemo = media.source === 'demo';

  const control = () => {
    if (isDemo) toggleDemo();
    else MaterialYou?.mediaPlayPause();
  };
  const next = () => {
    if (isDemo) {
      seekDemo(0);
    } else {
      MaterialYou?.mediaNext();
    }
  };
  const previous = () => {
    if (isDemo) {
      seekDemo(0);
    } else {
      MaterialYou?.mediaPrevious();
    }
  };
  const openApp = () => {
    if (isDemo) {
      showToast('Demo track · start music in any app for live control', 'music_note');
    } else if (media.packageName) {
      MaterialYou?.openApp(media.packageName);
    }
  };
  const seek = (value: number) => {
    if (isDemo) seekDemo(value);
    else if (media.canSeek) MaterialYou?.mediaSeekTo(value);
  };

  return (
    <View style={[styles.card, { backgroundColor: withAlpha(island.text, 0.06) }]}>
      <View style={styles.musicTop}>
        <View style={styles.musicApp}>
          <Equalizer
            playing={media.isPlaying}
            color={island.accent}
            height={12}
            width={2.4}
            bars={3}
          />
          <Text
            numberOfLines={1}
            style={[type.labelSmall, { color: island.muted, letterSpacing: 0.7, fontSize: 10 }]}
          >
            {(media.appName || 'NOW PLAYING').toUpperCase()}
          </Text>
        </View>
        <View style={styles.musicTopActions}>
          {isDemo ? (
            <IconButton
              icon="stop_circle"
              size={28}
              iconSize={17}
              color={island.muted}
              onPress={stopDemo}
            />
          ) : null}
          <IconButton
            icon="open_in_new"
            size={28}
            iconSize={17}
            color={island.muted}
            onPress={openApp}
          />
        </View>
      </View>

      <View style={styles.musicMain}>
        <Artwork artwork={media.artwork} size={66} radius={19} />
        <View style={styles.musicText}>
          <MarqueeText
            style={[type.titleLarge, { color: island.text, fontSize: 18, lineHeight: 23 }]}
          >
            {media.title}
          </MarqueeText>
          <Text
            numberOfLines={1}
            style={[type.bodyMedium, { color: island.muted, marginTop: 2, fontSize: 13 }]}
          >
            {media.artist || 'Unknown artist'}
          </Text>
          {media.album ? (
            <Text
              numberOfLines={1}
              style={[type.bodySmall, { color: withAlpha(island.muted, 0.8), fontSize: 11 }]}
            >
              {media.album}
            </Text>
          ) : null}
        </View>
      </View>

      <View style={styles.progressBlock}>
        <SeekBar
          position={media.position}
          duration={media.duration}
          color={island.accent}
          track={island.track}
          onSeek={media.canSeek || isDemo ? seek : undefined}
        />
        <View style={styles.times}>
          <Text style={[type.labelSmall, { color: island.muted, fontSize: 10 }]}>
            {formatTrackTime(media.position)}
          </Text>
          <Text style={[type.labelSmall, { color: island.muted, fontSize: 10 }]}>
            {media.duration > 0 ? formatTrackTime(media.duration) : '--:--'}
          </Text>
        </View>
      </View>

      <View style={styles.controls}>
        <IconButton
          icon="skip_previous"
          size={38}
          iconSize={24}
          color={island.text}
          background={withAlpha(island.text, 0.07)}
          onPress={previous}
          disabled={!media.canSkipPrevious && !isDemo}
        />
        <PlayButtonInline playing={media.isPlaying} onPress={control} />
        <IconButton
          icon="skip_next"
          size={38}
          iconSize={24}
          color={island.text}
          background={withAlpha(island.text, 0.07)}
          onPress={next}
          disabled={!media.canSkipNext && !isDemo}
        />
      </View>
      <Text style={[type.labelSmall, { color: withAlpha(island.muted, 0.7), textAlign: 'center', fontSize: 9.5 }]}>
        {formatTrackTime(Math.max(0, (media.duration || 0) - media.position))} remaining
      </Text>
    </View>
  );
}

function PlayButtonInline({ playing, onPress }: { playing: boolean; onPress: () => void }) {
  const { scheme } = useTheme();
  const island = scheme.island;
  return (
    <Pressable
      onPress={() => {
        haptic('medium');
        onPress();
      }}
      android_ripple={{
        color: withAlpha(island.surface, 0.2),
        borderless: true,
        radius: 24,
      }}
      style={({ pressed }) => [
        {
          width: 48,
          height: 48,
          borderRadius: 24,
          backgroundColor: island.accent,
          alignItems: 'center',
          justifyContent: 'center',
          opacity: pressed ? 0.88 : 1,
        },
      ]}
    >
      <Icon
        name={playing ? 'pause' : 'play_arrow'}
        size={26}
        color={island.surface}
        filled
      />
    </Pressable>
  );
}

function TimerRow({ timer, now, compact }: { timer: IslandTimer; now: number; compact?: boolean }) {
  const { scheme } = useTheme();
  const island = scheme.island;
  const pauseTimer = useActivity((state) => state.pauseTimer);
  const resumeTimer = useActivity((state) => state.resumeTimer);
  const cancelTimer = useActivity((state) => state.cancelTimer);
  const addMinute = useActivity((state) => state.addMinute);
  const dismissFinished = useActivity((state) => state.dismissFinishedTimer);

  const remaining = timer.running ? Math.max(0, (timer.endAt ?? now) - now) : timer.remainingMs;
  const finished = !timer.running && timer.finishedAt !== null;
  const progress = timer.durationMs > 0 ? 1 - remaining / timer.durationMs : 0;
  const ringSize = compact ? 34 : 58;

  return (
    <View
      style={[
        styles.timerRow,
        {
          backgroundColor: withAlpha(island.text, 0.06),
          paddingVertical: compact ? 8 : 12,
        },
      ]}
    >
      <ProgressRing
        size={ringSize}
        strokeWidth={compact ? 3 : 4}
        progress={finished ? 1 : Math.max(0.015, progress)}
        color={finished ? scheme.success : island.accent}
        trackColor={island.track}
      >
        <Icon
          name={finished ? 'check' : timer.running ? 'timer' : 'pause'}
          size={compact ? 15 : 22}
          color={finished ? scheme.success : island.accent}
          filled={finished}
        />
      </ProgressRing>
      <View style={styles.timerInfo}>
        <Text
          style={[
            type.numeral,
            {
              color: island.text,
              fontSize: compact ? 18 : 28,
              lineHeight: compact ? 22 : 32,
            },
          ]}
        >
          {finished ? 'Done' : formatDuration(remaining)}
        </Text>
        <Text
          numberOfLines={1}
          style={[type.bodySmall, { color: island.muted, fontSize: compact ? 10 : 12 }]}
        >
          {timer.label}
          {timer.running ? '' : finished ? ' · finished' : ' · paused'}
        </Text>
      </View>
      <View style={styles.timerActions}>
        {finished ? (
          <IconButton
            icon="close"
            size={compact ? 28 : 32}
            iconSize={17}
            color={island.muted}
            onPress={() => dismissFinished(timer.id)}
          />
        ) : (
          <>
            {!compact ? (
              <IconButton
                icon="add"
                size={32}
                iconSize={18}
                color={island.text}
                background={withAlpha(island.text, 0.08)}
                onPress={() => addMinute(timer.id)}
              />
            ) : null}
            <IconButton
              icon={timer.running ? 'pause' : 'play_arrow'}
              size={compact ? 28 : 34}
              iconSize={compact ? 16 : 19}
              color={island.text}
              background={withAlpha(island.text, 0.08)}
              onPress={() => (timer.running ? pauseTimer(timer.id) : resumeTimer(timer.id))}
            />
            <IconButton
              icon="close"
              size={compact ? 28 : 34}
              iconSize={compact ? 16 : 18}
              color={island.danger}
              background={withAlpha(island.danger, 0.1)}
              onPress={() => cancelTimer(timer.id)}
            />
          </>
        )}
      </View>
    </View>
  );
}

function TimersCard({ timers, now }: { timers: Extract<IslandItem, { kind: 'timer' }>['timers']; now: number }) {
  const { scheme } = useTheme();
  const shown = timers.slice(0, 3);
  return (
    <View style={{ gap: 8 }}>
      {shown.map((timer, index) => (
        <TimerRow key={timer.id} timer={timer} now={now} compact={index > 0} />
      ))}
      {timers.length > 3 ? (
        <Text style={[type.labelSmall, { color: scheme.island.muted, textAlign: 'center' }]}>
          +{timers.length - 3} more timers
        </Text>
      ) : null}
    </View>
  );
}

function BatteryCard({ event }: { event: Extract<IslandItem, { kind: 'battery' }>['event'] }) {
  const { scheme } = useTheme();
  const island = scheme.island;
  const label =
    event.kind === 'charging'
      ? 'Charging'
      : event.kind === 'full'
        ? 'Fully charged'
        : event.kind === 'low'
          ? 'Battery low'
          : 'Unplugged';
  const icon =
    event.kind === 'charging'
      ? 'battery_charging_full'
      : event.kind === 'full'
        ? 'battery_full'
        : event.kind === 'low'
          ? 'battery_alert'
          : 'power_off';

  return (
    <View style={[styles.batteryCard, { backgroundColor: withAlpha(island.text, 0.06) }]}>
      <View style={styles.batteryTop}>
        <View
          style={[
            styles.batteryIcon,
            {
              backgroundColor:
                event.kind === 'low' ? withAlpha(island.danger, 0.16) : island.accentContainer,
            },
          ]}
        >
          <Icon
            name={icon}
            size={30}
            color={event.kind === 'low' ? island.danger : island.onAccentContainer}
            filled
          />
        </View>
        <View style={{ flex: 1 }}>
          <Text style={[type.titleMedium, { color: island.text, fontSize: 15 }]}>{label}</Text>
          <Text style={[type.bodySmall, { color: island.muted, fontSize: 11.5 }]}>
            {event.kind === 'unplugged'
              ? 'Power disconnected'
              : event.kind === 'low'
                ? 'Plug in soon'
                : 'Power connected'}
          </Text>
        </View>
        <Text style={[type.numeral, { color: island.text, fontSize: 30, lineHeight: 34 }]}>
          {formatBattery(event.level)}
        </Text>
      </View>
      <View style={[styles.batteryTrack, { backgroundColor: island.track }]}>
        <View
          style={[
            styles.batteryFill,
            {
              width: `${Math.max(2, Math.min(100, event.level * 100))}%`,
              backgroundColor: event.kind === 'low' ? island.danger : island.accent,
            },
          ]}
        />
      </View>
    </View>
  );
}

function IslandButton({
  label,
  icon,
  onPress,
  primary,
}: {
  label: string;
  icon: string;
  onPress: () => void;
  primary?: boolean;
}) {
  const { scheme } = useTheme();
  const island = scheme.island;
  return (
    <Pressable
      onPress={() => {
        haptic('light');
        onPress();
      }}
      android_ripple={{ color: withAlpha(island.text, 0.1) }}
      style={({ pressed }) => [
        {
          height: 36,
          paddingHorizontal: 14,
          borderRadius: 18,
          flexDirection: 'row',
          alignItems: 'center',
          gap: 6,
          backgroundColor: primary ? island.accent : 'transparent',
          borderWidth: primary ? 0 : 1,
          borderColor: withAlpha(island.text, 0.18),
          opacity: pressed ? 0.88 : 1,
        },
      ]}
    >
      <Icon name={icon} size={16} color={primary ? island.surface : island.accent} />
      <Text
        style={[
          type.labelLarge,
          { color: primary ? island.surface : island.accent, fontSize: 13 },
        ]}
      >
        {label}
      </Text>
    </Pressable>
  );
}

function NotificationCard({
  notification,
  count,
}: {
  notification: Extract<IslandItem, { kind: 'notification' }>['notification'];
  count: number;
}) {
  const { scheme } = useTheme();
  const island = scheme.island;
  const dismiss = useActivity((state) => state.dismissNotification);
  const showToast = useUI((state) => state.showToast);

  const open = () => {
    if (notification.demo) {
      showToast('Demo notification · real alerts open their app', 'notifications');
      return;
    }
    if (notification.packageName) {
      MaterialYou?.openApp(notification.packageName);
    }
  };

  return (
    <View style={[styles.card, { backgroundColor: withAlpha(island.text, 0.06) }]}>
      <View style={styles.notificationTop}>
        {notification.icon ? (
          <Artwork artwork={notification.icon} size={42} radius={12} />
        ) : (
          <View
            style={[
              styles.notificationIcon,
              { backgroundColor: island.accentContainer, width: 42, height: 42, borderRadius: 12 },
            ]}
          >
            <Icon name="notifications" size={22} color={island.onAccentContainer} filled />
          </View>
        )}
        <View style={{ flex: 1 }}>
          <Text
            numberOfLines={1}
            style={[type.labelMedium, { color: island.text, fontSize: 12, letterSpacing: 0.4 }]}
          >
            {notification.appName || 'Notification'}
          </Text>
          <Text style={[type.bodySmall, { color: island.muted, fontSize: 10.5 }]}>
            {formatRelative(notification.receivedAt)}
          </Text>
        </View>
        <IconButton
          icon="close"
          size={30}
          iconSize={17}
          color={island.muted}
          onPress={() => dismiss(notification.key)}
        />
      </View>

      <Text style={[type.titleMedium, { color: island.text, fontSize: 16, marginTop: 10 }]}>
        {notification.title || notification.appName}
      </Text>
      {notification.text ? (
        <Text
          numberOfLines={3}
          style={[type.bodyMedium, { color: island.muted, marginTop: 3, fontSize: 13 }]}
        >
          {notification.text}
        </Text>
      ) : null}

      <View style={styles.notificationActions}>
        <IslandButton
          label="Dismiss"
          icon="done"
          onPress={() => dismiss(notification.key)}
        />
        <IslandButton label="Open" icon="open_in_new" primary onPress={open} />
      </View>
      {count > 1 ? (
        <Text style={[type.labelSmall, { color: island.muted, marginTop: 2 }]}>
          {count - 1} more notification{count - 1 === 1 ? '' : 's'} waiting
        </Text>
      ) : null}
    </View>
  );
}

function IdleExpanded() {
  const { scheme } = useTheme();
  const island = scheme.island;
  const startTimer = useActivity((state) => state.startTimer);
  const startDemo = useActivity((state) => state.startDemo);
  const pushNotification = useActivity((state) => state.pushNotification);
  const setTab = useUI((state) => state.setTab);
  const setIslandExpanded = useUI((state) => state.setIslandExpanded);
  const showToast = useUI((state) => state.showToast);

  const action = (
    icon: string,
    title: string,
    subtitle: string,
    onPress: () => void
  ) => (
    <Pressable
      onPress={() => {
        haptic('light');
        onPress();
      }}
      android_ripple={{ color: withAlpha(island.text, 0.08) }}
      style={({ pressed }) => [
        styles.idleAction,
        {
          backgroundColor: withAlpha(island.text, 0.06),
          opacity: pressed ? 0.85 : 1,
        },
      ]}
    >
      <View style={[styles.idleIcon, { backgroundColor: island.accentContainer }]}>
        <Icon name={icon} size={19} color={island.onAccentContainer} filled />
      </View>
      <View style={{ flex: 1 }}>
        <Text style={[type.titleSmall, { color: island.text, fontSize: 13 }]}>{title}</Text>
        <Text style={[type.bodySmall, { color: island.muted, fontSize: 10.5 }]}>{subtitle}</Text>
      </View>
      <Icon name="chevron_right" size={17} color={island.muted} />
    </Pressable>
  );

  return (
    <View style={{ gap: 9 }}>
      <View style={{ paddingHorizontal: 4, paddingBottom: 2 }}>
        <Text style={[type.titleMedium, { color: island.text, fontSize: 16 }]}>
          Nothing live right now
        </Text>
        <Text style={[type.bodySmall, { color: island.muted, marginTop: 2, fontSize: 11.5 }]}>
          Start a timer or play music and it lands here.
        </Text>
      </View>
      {action('timer', 'Start a 5 min timer', 'Quick focus session', () => {
        startTimer('Focus', 5 * 60 * 1000);
        showToast('Timer started', 'timer');
      })}
      {action('play_arrow', 'Play demo track', 'Preview the music island', () => {
        startDemo();
        showToast('Demo track playing', 'music_note');
      })}
      {action('notifications', 'Preview a notification', 'See the alert layout', () => {
        pushNotification({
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
        }, true);
      })}
      {action('tune', 'Open island style', 'Shapes, sizes and colors', () => {
        setIslandExpanded(false);
        setTab('settings');
      })}
    </View>
  );
}

export function ExpandedIsland({ items, now, width, maxHeight, onClose }: Props) {
  const { scheme } = useTheme();
  const island = scheme.island;
  const first = items[0];

  return (
    <View style={{ width }}>
      <View style={styles.header}>
        <View style={styles.headerLeft}>
          <View style={[styles.headerDot, { backgroundColor: island.accent }]} />
          <Text
            style={[
              type.labelSmall,
              { color: island.muted, letterSpacing: 1.2, fontSize: 9.5 },
            ]}
          >
            {headerLabel(items).toUpperCase()}
          </Text>
        </View>
        <IconButton
          icon="close"
          size={26}
          iconSize={15}
          color={island.muted}
          onPress={onClose}
        />
      </View>

      <ScrollView
        style={{ maxHeight }}
        contentContainerStyle={{ gap: 9, paddingBottom: 2 }}
        showsVerticalScrollIndicator={false}
        bounces={false}
      >
        {first?.kind === 'notification' ? (
          <NotificationCard notification={first.notification} count={first.count} />
        ) : (
          <>
            {items.map((item, index) => {
              if (item.kind === 'music') return <MusicCard key={`music-${index}`} media={item.media} />;
              if (item.kind === 'timer')
                return <TimersCard key={`timers-${index}`} timers={item.timers} now={now} />;
              if (item.kind === 'battery')
                return <BatteryCard key={`battery-${index}`} event={item.event} />;
              return null;
            })}
            {first?.kind === 'idle' ? <IdleExpanded /> : null}
          </>
        )}
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 7,
    paddingLeft: 4,
    height: 26,
  },
  headerLeft: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
  },
  headerDot: {
    width: 5,
    height: 5,
    borderRadius: 2.5,
  },
  card: {
    borderRadius: 20,
    padding: 12,
    gap: 10,
  },
  musicTop: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: -2,
  },
  musicApp: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    flex: 1,
  },
  musicTopActions: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 2,
  },
  musicMain: {
    flexDirection: 'row',
    gap: 12,
    alignItems: 'center',
  },
  musicText: {
    flex: 1,
    minWidth: 0,
  },
  progressBlock: {
    gap: 2,
  },
  seekArea: {
    height: 20,
    justifyContent: 'center',
  },
  seekTrack: {
    height: 4,
    borderRadius: 2,
    overflow: 'hidden',
  },
  seekFill: {
    height: 4,
    borderRadius: 2,
  },
  seekThumb: {
    position: 'absolute',
    width: 10,
    height: 10,
    borderRadius: 5,
  },
  times: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    marginTop: -2,
  },
  controls: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 16,
    marginTop: 2,
  },
  timerRow: {
    borderRadius: 20,
    paddingHorizontal: 12,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  timerInfo: {
    flex: 1,
    minWidth: 0,
  },
  timerActions: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
  },
  batteryCard: {
    borderRadius: 20,
    padding: 13,
    gap: 10,
  },
  batteryTop: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  batteryIcon: {
    width: 44,
    height: 44,
    borderRadius: 14,
    alignItems: 'center',
    justifyContent: 'center',
  },
  batteryTrack: {
    height: 5,
    borderRadius: 3,
    overflow: 'hidden',
  },
  batteryFill: {
    height: 5,
    borderRadius: 3,
  },
  notificationTop: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  notificationIcon: {
    alignItems: 'center',
    justifyContent: 'center',
  },
  notificationActions: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'flex-end',
    gap: 8,
    marginTop: 2,
  },
  idleAction: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 11,
    padding: 10,
    borderRadius: 16,
  },
  idleIcon: {
    width: 36,
    height: 36,
    borderRadius: 12,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
