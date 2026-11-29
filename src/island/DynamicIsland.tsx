import { LinearGradient } from 'expo-linear-gradient';
import React, { useEffect, useRef, useState } from 'react';
import {
  BackHandler,
  Pressable,
  StyleSheet,
  useWindowDimensions,
  View,
} from 'react-native';
import Animated, {
  useAnimatedStyle,
  useSharedValue,
  withSpring,
  withTiming,
} from 'react-native-reanimated';
import { useNow } from '../hooks/useNow';
import { useActivity } from '../state/activity';
import { useSettings } from '../state/settings';
import { useUI } from '../state/ui';
import { useTheme } from '../theme/ThemeProvider';
import { withAlpha } from '../theme/color';
import { haptic } from '../utils/haptics';
import { CompactIsland } from './CompactIsland';
import { ExpandedIsland } from './ExpandedIsland';
import { islandRadii } from './config';
import { useIslandModel } from './useIslandModel';

export function DynamicIsland({ topInset }: { topInset: number }) {
  const { scheme, dark } = useTheme();
  const settings = useSettings();
  const now = useNow(1000);
  const model = useIslandModel(now);
  const expanded = useUI((state) => state.islandExpanded);
  const setIslandExpanded = useUI((state) => state.setIslandExpanded);
  const preview = useUI((state) => state.preview);
  const tab = useUI((state) => state.tab);
  const lastNotificationAt = useActivity((state) => state.lastNotificationAt);
  const { width: screenWidth, height: screenHeight } = useWindowDimensions();

  const expandedWidth = Math.min(settings.expandedWidth, screenWidth - 24);
  const twoUp = model.compactItems.length > 1;
  const compactWidth = Math.min(
    screenWidth - 24,
    twoUp
      ? settings.compactWidth + 82
      : model.primary.kind === 'notification'
        ? settings.compactWidth + 44
        : model.primary.kind === 'battery'
          ? Math.max(170, settings.compactWidth * 0.84)
          : model.primary.kind === 'idle'
            ? Math.max(112, settings.compactHeight * 3.1)
            : settings.compactWidth
  );

  const [expandedHeight, setExpandedHeight] = useState(200);
  const top = topInset + settings.topOffset;
  const targetHeight = expanded
    ? Math.min(screenHeight - top - 80, Math.max(150, expandedHeight + 24))
    : settings.compactHeight;
  const targetWidth = expanded ? expandedWidth : compactWidth;

  const width = useSharedValue(compactWidth);
  const height = useSharedValue(settings.compactHeight);
  const expandProgress = useSharedValue(expanded ? 1 : 0);
  const backdrop = useSharedValue(expanded ? 1 : 0);
  const radiusTL = useSharedValue(20);
  const radiusTR = useSharedValue(20);
  const radiusBL = useSharedValue(20);
  const radiusBR = useSharedValue(20);

  const userToggled = useRef(false);
  const autoCollapse = useRef<ReturnType<typeof setTimeout> | null>(null);

  const spring = {
    damping: settings.animationDamping,
    stiffness: settings.animationStiffness,
    mass: 0.85,
  };

  useEffect(() => {
    width.value = withSpring(targetWidth, spring);
    height.value = withSpring(targetHeight, spring);
    const radii = islandRadii(settings.shape, settings.compactHeight, expanded, settings.cornerScale);
    radiusTL.value = withSpring(radii.borderTopLeftRadius, spring);
    radiusTR.value = withSpring(radii.borderTopRightRadius, spring);
    radiusBL.value = withSpring(radii.borderBottomLeftRadius, spring);
    radiusBR.value = withSpring(radii.borderBottomRightRadius, spring);
    expandProgress.value = withTiming(expanded ? 1 : 0, { duration: 230 });
    backdrop.value = withTiming(expanded ? 1 : 0, { duration: 210 });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [
    compactWidth,
    targetWidth,
    targetHeight,
    expanded,
    settings.shape,
    settings.compactHeight,
    settings.cornerScale,
    settings.animationDamping,
    settings.animationStiffness,
  ]);

  useEffect(() => {
    if (preview) {
      setIslandExpanded(true);
    }
  }, [preview, setIslandExpanded]);

  useEffect(() => {
    if (tab !== 'island' && !preview) {
      setIslandExpanded(false);
    }
  }, [tab, preview, setIslandExpanded]);

  useEffect(() => {
    if (!lastNotificationAt) return;
    userToggled.current = false;
    if (autoCollapse.current) clearTimeout(autoCollapse.current);
    autoCollapse.current = setTimeout(() => {
      if (!userToggled.current) {
        setIslandExpanded(false);
      }
    }, 4600);
    return () => {
      if (autoCollapse.current) clearTimeout(autoCollapse.current);
    };
  }, [lastNotificationAt, setIslandExpanded]);

  useEffect(() => {
    if (!expanded) return;
    const sub = BackHandler.addEventListener('hardwareBackPress', () => {
      setIslandExpanded(false);
      return true;
    });
    return () => sub.remove();
  }, [expanded, setIslandExpanded]);

  const toggle = (next: boolean) => {
    userToggled.current = true;
    if (autoCollapse.current) clearTimeout(autoCollapse.current);
    haptic(next ? 'medium' : 'light');
    setIslandExpanded(next);
  };

  const sizeStyle = useAnimatedStyle(() => ({
    width: width.value,
    height: height.value,
  }));

  const radiusStyle = useAnimatedStyle(() => ({
    borderTopLeftRadius: radiusTL.value,
    borderTopRightRadius: radiusTR.value,
    borderBottomLeftRadius: radiusBL.value,
    borderBottomRightRadius: radiusBR.value,
  }));

  const compactFade = useAnimatedStyle(() => ({
    opacity: 1 - expandProgress.value,
    transform: [{ scale: 0.97 + expandProgress.value * 0.03 }],
  }));

  const expandedFade = useAnimatedStyle(() => ({
    opacity: expandProgress.value,
    transform: [{ scale: 0.985 + expandProgress.value * 0.015 }],
  }));

  const backdropStyle = useAnimatedStyle(() => ({
    opacity: backdrop.value,
  }));

  const island = scheme.island;

  return (
    <>
      <Animated.View
        style={[
          StyleSheet.absoluteFill,
          styles.backdrop,
          { backgroundColor: withAlpha(scheme.scrim, 0.36) },
          backdropStyle,
        ]}
        pointerEvents={expanded ? 'auto' : 'none'}
      >
        <Pressable style={StyleSheet.absoluteFill} onPress={() => toggle(false)} />
      </Animated.View>

      <Animated.View
        style={[
          styles.shadowWrap,
          sizeStyle,
          radiusStyle,
          {
            top,
            backgroundColor: island.surface,
            shadowColor: dark ? island.accent : '#000000',
            shadowOpacity: settings.glow ? (dark ? 0.46 : 0.24) : 0.12,
            shadowRadius: settings.glow ? 24 : 8,
            shadowOffset: { width: 0, height: settings.glow ? 10 : 4 },
            elevation: settings.glow ? 18 : 6,
          },
        ]}
      >
        <Animated.View
          style={[
            styles.inner,
            radiusStyle,
            {
              backgroundColor: island.surface,
              borderColor: island.border,
            },
          ]}
        >
          <LinearGradient
            pointerEvents="none"
            colors={[
              withAlpha(island.accent, 0.15),
              withAlpha(island.surface, 0),
              withAlpha(scheme.tertiary, 0.07),
            ]}
            start={{ x: 0, y: 0 }}
            end={{ x: 1, y: 1 }}
            style={StyleSheet.absoluteFill}
          />

          <Animated.View
            style={[styles.compactLayer, compactFade]}
            pointerEvents={expanded ? 'none' : 'auto'}
          >
            <Pressable
              onPress={() => toggle(true)}
              style={({ pressed }) => [styles.compactPress, { opacity: pressed ? 0.92 : 1 }]}
            >
              {model.compactItems.map((item, index) => (
                <React.Fragment key={`${item.kind}-${index}`}>
                  {index > 0 ? (
                    <View
                      style={[styles.divider, { backgroundColor: island.track, height: '54%' }]}
                    />
                  ) : null}
                  <CompactIsland
                    item={item}
                    now={now}
                    height={settings.compactHeight}
                    compactWidth={compactWidth}
                    twoUp={twoUp}
                  />
                </React.Fragment>
              ))}
            </Pressable>
          </Animated.View>

          <Animated.View
            style={[styles.expandedLayer, expandedFade]}
            pointerEvents={expanded ? 'auto' : 'none'}
          >
            <View
              style={{
                position: 'absolute',
                top: 12,
                left: 14,
                width: expandedWidth - 28,
              }}
              onLayout={(event) => {
                const next = event.nativeEvent.layout.height;
                if (next > 0 && Math.abs(next - expandedHeight) > 0.5) {
                  setExpandedHeight(next);
                }
              }}
            >
              <ExpandedIsland
                items={model.expandedItems}
                now={now}
                width={expandedWidth - 28}
                maxHeight={screenHeight * 0.55}
                onClose={() => toggle(false)}
              />
            </View>
          </Animated.View>
        </Animated.View>
      </Animated.View>
    </>
  );
}

const styles = StyleSheet.create({
  backdrop: {
    zIndex: 90,
  },
  shadowWrap: {
    position: 'absolute',
    alignSelf: 'center',
    zIndex: 100,
  },
  inner: {
    flex: 1,
    borderWidth: 1,
    overflow: 'hidden',
  },
  compactLayer: {
    position: 'absolute',
    top: 0,
    left: 0,
    right: 0,
    bottom: 0,
  },
  compactPress: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
  },
  divider: {
    width: StyleSheet.hairlineWidth,
    alignSelf: 'center',
  },
  expandedLayer: {
    position: 'absolute',
    top: 0,
    left: 0,
    right: 0,
  },
});
