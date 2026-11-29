import React from 'react';
import { StyleSheet, View } from 'react-native';

type Props = {
  progress: number;
  color: string;
  track: string;
  height?: number;
};

export function LinearProgress({ progress, color, track, height = 5 }: Props) {
  const clamped = Math.max(0, Math.min(1, progress));
  return (
    <View style={[styles.track, { backgroundColor: track, height, borderRadius: height / 2 }]}>
      <View
        style={{
          width: `${clamped * 100}%`,
          height,
          borderRadius: height / 2,
          backgroundColor: color,
        }}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  track: {
    overflow: 'hidden',
    width: '100%',
  },
});
