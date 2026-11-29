import React, { useEffect } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import Animated, {
  useAnimatedStyle,
  useSharedValue,
  withTiming,
} from 'react-native-reanimated';
import { useTheme } from '../theme/ThemeProvider';
import { withAlpha } from '../theme/color';
import { type } from '../theme/typography';
import { useUI, type Tab } from '../state/ui';
import { haptic } from '../utils/haptics';
import { Icon } from './Icon';

const TABS: { id: Tab; label: string; icon: string }[] = [
  { id: 'island', label: 'Island', icon: 'widgets' },
  { id: 'settings', label: 'Style', icon: 'tune' },
  { id: 'setup', label: 'Setup', icon: 'verified_user' },
];

function TabItem({
  tab,
  active,
  onPress,
}: {
  tab: (typeof TABS)[number];
  active: boolean;
  onPress: () => void;
}) {
  const { scheme } = useTheme();
  const progress = useSharedValue(active ? 1 : 0);

  useEffect(() => {
    progress.value = withTiming(active ? 1 : 0, { duration: 220 });
  }, [active, progress]);

  const pillStyle = useAnimatedStyle(() => ({
    opacity: progress.value,
    transform: [{ scaleX: 0.7 + progress.value * 0.3 }],
  }));

  const color = active ? scheme.onSecondaryContainer : scheme.onSurfaceVariant;

  return (
    <Pressable
      onPress={() => {
        haptic('selection');
        onPress();
      }}
      android_ripple={{ color: withAlpha(scheme.primary, 0.08), borderless: true }}
      style={styles.tab}
    >
      <View style={styles.iconArea}>
        <Animated.View
          style={[
            styles.pill,
            { backgroundColor: scheme.secondaryContainer },
            pillStyle,
          ]}
        />
        <Icon name={tab.icon} size={23} color={color} filled={active} />
      </View>
      <Text
        style={[
          type.labelSmall,
          {
            color,
            marginTop: 3,
            fontWeight: active ? '700' : '500',
          },
        ]}
      >
        {tab.label}
      </Text>
    </Pressable>
  );
}

export function BottomNav({ bottomInset }: { bottomInset: number }) {
  const { scheme } = useTheme();
  const tab = useUI((state) => state.tab);
  const setTab = useUI((state) => state.setTab);

  return (
    <View
      style={[
        styles.bar,
        {
          backgroundColor: withAlpha(scheme.surfaceContainer, 0.97),
          borderTopColor: withAlpha(scheme.outlineVariant, 0.5),
          paddingBottom: Math.max(bottomInset, 8),
        },
      ]}
    >
      {TABS.map((item) => (
        <TabItem
          key={item.id}
          tab={item}
          active={tab === item.id}
          onPress={() => setTab(item.id)}
        />
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  bar: {
    position: 'absolute',
    left: 0,
    right: 0,
    bottom: 0,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-around',
    paddingTop: 8,
    borderTopWidth: StyleSheet.hairlineWidth,
    zIndex: 40,
  },
  tab: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    paddingVertical: 2,
  },
  iconArea: {
    width: 64,
    height: 30,
    alignItems: 'center',
    justifyContent: 'center',
  },
  pill: {
    position: 'absolute',
    width: 58,
    height: 30,
    borderRadius: 15,
  },
});
