import React from 'react';
import {
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { MaterialYou } from '../../modules/material-you';
import { Card } from '../components/Card';
import { Chip } from '../components/Chip';
import { Icon } from '../components/Icon';
import { SectionHeader } from '../components/SectionHeader';
import { Segmented } from '../components/Segmented';
import { SliderRow } from '../components/SliderRow';
import { SwitchRow } from '../components/SwitchRow';
import { TextButton } from '../components/Buttons';
import { DEFAULT_SEED, SEED_SWATCHES, withAlpha } from '../theme/color';
import { useTheme } from '../theme/ThemeProvider';
import { type } from '../theme/typography';
import { useSettings } from '../state/settings';
import { useActivity } from '../state/activity';
import { useTopInset } from '../hooks/useTopInset';
import { useUI, type PreviewKind } from '../state/ui';
import { islandRadii, SHAPES, SIZE_PRESETS, type IslandShape, type SizePreset } from '../island/config';
import { haptic } from '../utils/haptics';

function Swatch({
  color,
  selected,
  onPress,
  label,
}: {
  color: string | null;
  selected: boolean;
  onPress: () => void;
  label: string;
}) {
  const { scheme } = useTheme();
  return (
    <Pressable
      onPress={() => {
        haptic('selection');
        onPress();
      }}
      style={styles.swatchWrap}
      accessibilityLabel={label}
    >
      <View
        style={[
          styles.swatchOuter,
          {
            borderColor: selected ? scheme.primary : withAlpha(scheme.outlineVariant, 0.6),
          },
        ]}
      >
        {color ? (
          <View style={[styles.swatchColor, { backgroundColor: color }]}>
            {selected ? <Icon name="check" size={16} color="#FFFFFF" /> : null}
          </View>
        ) : (
          <View
            style={[
              styles.swatchColor,
              { backgroundColor: scheme.surfaceContainerHighest, alignItems: 'center' },
            ]}
          >
            <Icon
              name={selected ? 'check' : 'wallpaper'}
              size={16}
              color={selected ? scheme.primary : scheme.onSurfaceVariant}
            />
          </View>
        )}
      </View>
      <Text
        numberOfLines={1}
        style={[
          type.labelSmall,
          {
            color: selected ? scheme.primary : scheme.onSurfaceVariant,
            fontSize: 9.5,
            marginTop: 4,
          },
        ]}
      >
        {label}
      </Text>
    </Pressable>
  );
}

function ShapeTile({
  shape,
  selected,
  onPress,
  width,
}: {
  shape: (typeof SHAPES)[number];
  selected: boolean;
  onPress: () => void;
  width: number;
}) {
  const { scheme } = useTheme();
  const radii = islandRadii(shape.id, 26, false, 1);
  return (
    <Pressable
      onPress={() => {
        haptic('selection');
        onPress();
      }}
      style={[
        styles.shapeTile,
        {
          width,
          backgroundColor: selected ? scheme.secondaryContainer : scheme.surfaceContainerLowest,
          borderColor: selected ? scheme.primary : withAlpha(scheme.outlineVariant, 0.6),
        },
      ]}
    >
      <View
        style={[
          styles.shapePreview,
          {
            backgroundColor: selected ? scheme.primary : scheme.surfaceContainerHighest,
          },
          radii,
        ]}
      >
        <View
          style={{
            width: 5,
            height: 5,
            borderRadius: 2.5,
            backgroundColor: selected ? scheme.onPrimary : scheme.onSurfaceVariant,
          }}
        />
      </View>
      <Text
        style={[
          type.labelSmall,
          {
            color: selected ? scheme.onSecondaryContainer : scheme.onSurface,
            fontSize: 10,
            marginTop: 7,
          },
        ]}
      >
        {shape.label}
      </Text>
    </Pressable>
  );
}

const PREVIEWS: { id: Exclude<PreviewKind, null>; label: string; icon: string }[] = [
  { id: 'idle', label: 'Idle', icon: 'radio_button_unchecked' },
  { id: 'music', label: 'Music', icon: 'music_note' },
  { id: 'timer', label: 'Timer', icon: 'timer' },
  { id: 'notification', label: 'Alert', icon: 'notifications' },
  { id: 'charging', label: 'Battery', icon: 'bolt' },
];

export function SettingsScreen() {
  const { scheme } = useTheme();
  const insets = useSafeAreaInsets();
  const topInset = useTopInset();
  const { width: screenWidth } = useWindowDimensions();
  const settings = useSettings();
  const update = useSettings((state) => state.update);
  const applySizePreset = useSettings((state) => state.applySizePreset);
  const setSamsungHideMedia = useSettings((state) => state.setSamsungHideMedia);
  const reset = useSettings((state) => state.reset);
  const preview = useUI((state) => state.preview);
  const setPreview = useUI((state) => state.setPreview);
  const setIslandExpanded = useUI((state) => state.setIslandExpanded);
  const showToast = useUI((state) => state.showToast);
  const resetAll = useActivity((state) => state.resetAll);

  const topPad = topInset + settings.topOffset + settings.compactHeight + 30;
  const shapeWidth = (screenWidth - 40 - 36 - 20) / 3;

  const choosePreview = (kind: Exclude<PreviewKind, null>) => {
    if (preview === kind) {
      setPreview(null);
      setIslandExpanded(false);
      return;
    }
    setPreview(kind);
    setIslandExpanded(true);
  };

  const chooseSeed = (color: string | null) => {
    if (color === null) {
      update({ seedColor: null, useDynamicColor: true });
    } else {
      update({ seedColor: color, useDynamicColor: false });
    }
  };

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
        MATERIAL ISLAND
      </Text>
      <Text style={[type.displaySmall, { color: scheme.onSurface, marginTop: 3 }]}>
        Make it yours
      </Text>
      <Text style={[type.bodyMedium, { color: scheme.onSurfaceVariant, marginTop: 3, marginBottom: 20 }]}>
        Shape, size and motion update live above.
      </Text>

      <View style={styles.section}>
        <SectionHeader title="Preview" subtitle="Tap a state to show it in the island" />
        <Card style={{ paddingVertical: 14 }}>
          <ScrollView
            horizontal
            showsHorizontalScrollIndicator={false}
            contentContainerStyle={{ gap: 8, paddingRight: 4 }}
          >
            {PREVIEWS.map((item) => (
              <Chip
                key={item.id}
                label={item.label}
                icon={item.icon}
                selected={preview === item.id}
                onPress={() => choosePreview(item.id)}
              />
            ))}
            <Chip
              label="Live"
              icon="sensors"
              selected={preview === null}
              onPress={() => {
                setPreview(null);
                setIslandExpanded(false);
              }}
            />
          </ScrollView>
          <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant, marginTop: 10, fontSize: 11 }]}>
            Preview stays open until you tap Live or tap outside the island.
          </Text>
        </Card>
      </View>

      <View style={styles.section}>
        <SectionHeader title="Appearance" subtitle="Material You color and contrast" />
        <Card>
          <Text style={[type.labelMedium, { color: scheme.onSurfaceVariant, marginBottom: 8 }]}>
            THEME
          </Text>
          <Segmented
            options={[
              { value: 'system', label: 'System', icon: 'brightness_auto' },
              { value: 'light', label: 'Light', icon: 'light_mode' },
              { value: 'dark', label: 'Dark', icon: 'dark_mode' },
            ]}
            value={settings.themeMode}
            onChange={(value) => update({ themeMode: value })}
          />

          <View style={{ height: 14 }} />
          <SwitchRow
            icon="palette"
            title="Wallpaper colors"
            subtitle={
              settings.seedColor
                ? 'Custom accent is overriding the wallpaper'
                : 'Use Android 12+ dynamic color'
            }
            value={settings.useDynamicColor && !settings.seedColor}
            onValueChange={(value) => {
              if (value) {
                update({ useDynamicColor: true, seedColor: null });
              } else {
                update({ useDynamicColor: false });
              }
            }}
            last
          />

          <Text
            style={[
              type.labelMedium,
              { color: scheme.onSurfaceVariant, marginTop: 14, marginBottom: 8 },
            ]}
          >
            ACCENT
          </Text>
          <View style={styles.swatchGrid}>
            <Swatch
              color={null}
              label="Wallpaper"
              selected={!settings.seedColor && settings.useDynamicColor}
              onPress={() => chooseSeed(null)}
            />
            {SEED_SWATCHES.map((color) => (
              <Swatch
                key={color}
                color={color}
                label=""
                selected={settings.seedColor === color}
                onPress={() => chooseSeed(color)}
              />
            ))}
          </View>
          {!settings.seedColor && !settings.useDynamicColor ? (
            <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant, marginTop: 8 }]}>
              Dynamic color is off, so the default tonal palette is used.
            </Text>
          ) : null}
        </Card>
      </View>

      <View style={styles.section}>
        <SectionHeader title="Shape & size" subtitle="Resize the compact and expanded island" />
        <Card>
          <Text style={[type.labelMedium, { color: scheme.onSurfaceVariant, marginBottom: 8 }]}>
            SIZE PRESET
          </Text>
          <Segmented
            options={(Object.keys(SIZE_PRESETS) as SizePreset[]).map((key) => ({
              value: key,
              label: SIZE_PRESETS[key].label,
            }))}
            value={settings.sizePreset}
            onChange={(value) => applySizePreset(value)}
          />

          <Text
            style={[
              type.labelMedium,
              { color: scheme.onSurfaceVariant, marginTop: 16, marginBottom: 8 },
            ]}
          >
            SHAPE
          </Text>
          <View style={styles.shapeGrid}>
            {SHAPES.map((shape) => (
              <ShapeTile
                key={shape.id}
                shape={shape}
                width={shapeWidth}
                selected={settings.shape === shape.id}
                onPress={() => update({ shape: shape.id as IslandShape })}
              />
            ))}
          </View>

          <View style={{ height: 8 }} />
          <SliderRow
            label="Compact width"
            value={settings.compactWidth}
            minimumValue={150}
            maximumValue={300}
            step={2}
            onChange={(value) => update({ compactWidth: Math.round(value) })}
            format={(value) => `${Math.round(value)} px`}
          />
          <SliderRow
            label="Compact height"
            value={settings.compactHeight}
            minimumValue={34}
            maximumValue={58}
            step={1}
            onChange={(value) => update({ compactHeight: Math.round(value) })}
            format={(value) => `${Math.round(value)} px`}
          />
          <SliderRow
            label="Expanded width"
            value={settings.expandedWidth}
            minimumValue={300}
            maximumValue={430}
            step={2}
            onChange={(value) => update({ expandedWidth: Math.round(value) })}
            format={(value) => `${Math.round(value)} px`}
          />
          <SliderRow
            label="Corner softness"
            value={settings.cornerScale}
            minimumValue={0.5}
            maximumValue={1.6}
            step={0.05}
            onChange={(value) => update({ cornerScale: value })}
            format={(value) => `${value.toFixed(2)}×`}
          />
          <SliderRow
            label="Top offset"
            value={settings.topOffset}
            minimumValue={0}
            maximumValue={20}
            step={1}
            onChange={(value) => update({ topOffset: Math.round(value) })}
            format={(value) => `${Math.round(value)} px`}
          />
          <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant, marginTop: 2, fontSize: 11 }]}>
            Expanded width is capped to fit your screen. Corner softness scales every shape.
          </Text>
        </Card>
      </View>

      <View style={styles.section}>
        <SectionHeader title="Motion & feel" subtitle="Springs, haptics and glow" />
        <Card>
          <SliderRow
            label="Spring damping"
            value={settings.animationDamping}
            minimumValue={8}
            maximumValue={32}
            step={1}
            onChange={(value) => update({ animationDamping: Math.round(value) })}
          />
          <SliderRow
            label="Spring stiffness"
            value={settings.animationStiffness}
            minimumValue={100}
            maximumValue={400}
            step={10}
            onChange={(value) => update({ animationStiffness: Math.round(value) })}
          />
          <SwitchRow
            icon="vibration"
            title="Haptics"
            subtitle="Taps and timers give a small buzz"
            value={settings.haptics}
            onValueChange={(value) => update({ haptics: value })}
          />
          <SwitchRow
            icon="blur_on"
            title="Tinted glow"
            subtitle="Soft color halo around the island"
            value={settings.glow}
            onValueChange={(value) => update({ glow: value })}
            last
          />
          <View style={styles.motionButtons}>
            <TextButton
              label="Bounce"
              icon="animation"
              onPress={() => {
                setIslandExpanded(false);
                setTimeout(() => setIslandExpanded(true), 180);
                haptic('medium');
              }}
            />
          </View>
        </Card>
      </View>

      <View style={styles.section}>
        <SectionHeader title="Live activities" subtitle="Choose what the island reacts to" />
        <Card>
          <SwitchRow
            icon="music_note"
            title="Music"
            subtitle="Now playing from any media app"
            value={settings.showMusic}
            onValueChange={(value) => update({ showMusic: value })}
          />
          <SwitchRow
            icon="notifications"
            title="Notifications"
            subtitle="Alerts appear as they arrive"
            value={settings.showNotifications}
            onValueChange={(value) => update({ showNotifications: value })}
          />
          <SwitchRow
            icon="timer"
            title="Timers"
            subtitle="In-app timers with progress ring"
            value={settings.showTimers}
            onValueChange={(value) => update({ showTimers: value })}
          />
          <SwitchRow
            icon="battery_full"
            title="Battery level"
            subtitle="Low battery alerts"
            value={settings.showBattery}
            onValueChange={(value) => update({ showBattery: value })}
          />
          <SwitchRow
            icon="bolt"
            title="Charging moments"
            subtitle="Plug in and unplug animations"
            value={settings.showCharging}
            onValueChange={(value) => update({ showCharging: value })}
            last
          />
          <View style={{ height: 10 }} />
          <SliderRow
            label="Notification linger"
            value={settings.notificationDuration}
            minimumValue={3000}
            maximumValue={12000}
            step={500}
            onChange={(value) => update({ notificationDuration: value })}
            format={(value) => `${(value / 1000).toFixed(1)} s`}
          />
          <SwitchRow
            icon="open_in_full"
            title="Auto expand alerts"
            subtitle="New notifications open the island"
            value={settings.autoExpandOnNotification}
            onValueChange={(value) => update({ autoExpandOnNotification: value })}
            last
          />
        </Card>
      </View>

      <View style={styles.section}>
        <SectionHeader title="Samsung & One UI" subtitle="Hide the built-in media chip when possible" />
        <Card>
          <SwitchRow
            icon="smartphone"
            title="Hide system media alert"
            subtitle="Best effort: Android may block ongoing media notifications"
            value={settings.samsungHideMedia}
            onValueChange={(value) => {
              setSamsungHideMedia(value);
              showToast(
                value
                  ? 'Will try to hide media notifications'
                  : 'System media alert restored',
                'smartphone'
              );
            }}
            last
          />
          <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant, marginTop: 10, lineHeight: 17 }]}>
            On Samsung phones the media icon in the status bar is owned by One UI. Android only lets
            an app dismiss clearable media notifications, so paused tracks hide reliably while
            playing tracks may stay. To hide every status-bar icon, open One UI Settings →
            Notifications → Advanced settings and turn off notification icons.
          </Text>
          <View style={styles.samsungButtons}>
            <TextButton
              label="Notification access"
              icon="settings"
              onPress={() => MaterialYou?.openNotificationAccessSettings()}
            />
            <TextButton
              label="App settings"
              icon="open_in_new"
              onPress={() => MaterialYou?.openAppSettings()}
            />
          </View>
        </Card>
      </View>

      <View style={styles.section}>
        <SectionHeader title="Reset" subtitle="Back to the stock Material Island look" />
        <Card>
          <View style={styles.resetRow}>
            <View style={{ flex: 1 }}>
              <Text style={[type.titleSmall, { color: scheme.onSurface }]}>Reset everything</Text>
              <Text style={[type.bodySmall, { color: scheme.onSurfaceVariant, marginTop: 2 }]}>
                Shape, color, motion and live activities.
              </Text>
            </View>
            <Pressable
              onPress={() => {
                reset();
                resetAll();
                setPreview(null);
                setIslandExpanded(false);
                haptic('success');
                showToast('Island reset to defaults', 'restart_alt');
              }}
              android_ripple={{ color: withAlpha(scheme.error, 0.1) }}
              style={[
                styles.resetButton,
                { borderColor: withAlpha(scheme.error, 0.5) },
              ]}
            >
              <Icon name="restart_alt" size={17} color={scheme.error} />
              <Text style={[type.labelMedium, { color: scheme.error }]}>Reset</Text>
            </Pressable>
          </View>
        </Card>
      </View>

      <Text style={[type.labelSmall, { color: withAlpha(scheme.onSurfaceVariant, 0.7), textAlign: 'center', fontSize: 10 }]}>
        MATERIAL ISLAND · BUILT WITH MATERIAL YOU · {DEFAULT_SEED}
      </Text>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  section: {
    marginBottom: 24,
  },
  swatchGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 10,
  },
  swatchWrap: {
    alignItems: 'center',
    width: 42,
  },
  swatchOuter: {
    width: 38,
    height: 38,
    borderRadius: 19,
    borderWidth: 2,
    padding: 2,
  },
  swatchColor: {
    flex: 1,
    borderRadius: 15,
    alignItems: 'center',
    justifyContent: 'center',
  },
  shapeGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 10,
  },
  shapeTile: {
    borderRadius: 16,
    borderWidth: 1,
    paddingVertical: 12,
    alignItems: 'center',
  },
  shapePreview: {
    width: 58,
    height: 26,
    alignItems: 'center',
    justifyContent: 'center',
  },
  motionButtons: {
    flexDirection: 'row',
    justifyContent: 'flex-start',
    marginTop: 8,
  },
  samsungButtons: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 4,
    marginTop: 6,
    marginLeft: -8,
  },
  resetRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 14,
  },
  resetButton: {
    height: 36,
    borderRadius: 18,
    borderWidth: 1,
    paddingHorizontal: 13,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
  },
});
