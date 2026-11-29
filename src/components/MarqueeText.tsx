import React, { useEffect, useState } from 'react';
import { StyleProp, StyleSheet, Text, TextStyle, View } from 'react-native';
import Animated, {
  useAnimatedStyle,
  useSharedValue,
  withDelay,
  withRepeat,
  withSequence,
  withTiming,
} from 'react-native-reanimated';

type Props = {
  children: string;
  style?: StyleProp<TextStyle>;
  pauseMs?: number;
};

/**
 * Single-line text that gently scrolls only when it actually overflows.
 */
export function MarqueeText({ children, style, pauseMs = 1100 }: Props) {
  const [containerWidth, setContainerWidth] = useState(0);
  const [textWidth, setTextWidth] = useState(0);
  const offset = useSharedValue(0);

  useEffect(() => {
    const overflow = textWidth - containerWidth;
    if (containerWidth > 0 && overflow > 6) {
      offset.value = 0;
      const duration = Math.max(2600, overflow * 32);
      offset.value = withRepeat(
        withSequence(
          withDelay(pauseMs, withTiming(-overflow, { duration })),
          withDelay(pauseMs, withTiming(0, { duration: 520 }))
        ),
        -1,
        false
      );
    } else {
      offset.value = withTiming(0, { duration: 200 });
    }
  }, [textWidth, containerWidth, children, pauseMs, offset]);

  const animatedStyle = useAnimatedStyle(() => ({
    transform: [{ translateX: offset.value }],
  }));

  return (
    <View
      style={styles.container}
      onLayout={(event) => setContainerWidth(event.nativeEvent.layout.width)}
    >
      <Animated.View style={[styles.textWrap, animatedStyle]}>
        <Text
          numberOfLines={1}
          onLayout={(event) => setTextWidth(event.nativeEvent.layout.width)}
          style={[style, styles.text]}
        >
          {children}
        </Text>
      </Animated.View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    overflow: 'hidden',
    flexShrink: 1,
  },
  textWrap: {
    alignSelf: 'flex-start',
  },
  text: {
    includeFontPadding: false,
  },
});
