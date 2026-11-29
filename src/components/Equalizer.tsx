import React, { useEffect } from 'react';
import { StyleSheet, View } from 'react-native';
import Animated, {
  useAnimatedStyle,
  useSharedValue,
  withRepeat,
  withTiming,
} from 'react-native-reanimated';

type BarProps = {
  playing: boolean;
  index: number;
  color: string;
  height: number;
  width: number;
};

function Bar({ playing, index, color, height, width }: BarProps) {
  const level = useSharedValue(0.24);
  const durations = [360, 470, 310, 520, 400];

  useEffect(() => {
    if (playing) {
      level.value = 0.24;
      level.value = withRepeat(
        withTiming(1, { duration: durations[index % durations.length] }),
        -1,
        true
      );
    } else {
      level.value = withTiming(0.24, { duration: 220 });
    }
  }, [playing, index, level]);

  const style = useAnimatedStyle(() => ({
    height: Math.max(2, height * level.value),
  }));

  return (
    <Animated.View
      style={[
        {
          width,
          borderRadius: width,
          backgroundColor: color,
        },
        style,
      ]}
    />
  );
}

type Props = {
  playing: boolean;
  color: string;
  height?: number;
  width?: number;
  bars?: number;
};

export function Equalizer({ playing, color, height = 16, width = 3, bars = 4 }: Props) {
  return (
    <View style={[styles.row, { height }]}>
      {Array.from({ length: bars }).map((_, index) => (
        <Bar
          key={index}
          playing={playing}
          index={index}
          color={color}
          height={height}
          width={width}
        />
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  row: {
    flexDirection: 'row',
    alignItems: 'flex-end',
    gap: 2.5,
  },
});
