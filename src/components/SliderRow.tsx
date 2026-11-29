import Slider from '@react-native-community/slider';
import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { useTheme } from '../theme/ThemeProvider';
import { type } from '../theme/typography';
import { haptic } from '../utils/haptics';

type Props = {
  label: string;
  value: number;
  minimumValue: number;
  maximumValue: number;
  step?: number;
  onChange: (value: number) => void;
  format?: (value: number) => string;
};

export function SliderRow({
  label,
  value,
  minimumValue,
  maximumValue,
  step = 1,
  onChange,
  format,
}: Props) {
  const { scheme } = useTheme();
  return (
    <View style={styles.wrap}>
      <View style={styles.header}>
        <Text style={[type.bodyMedium, { color: scheme.onSurface }]}>{label}</Text>
        <Text style={[type.labelMedium, { color: scheme.primary }]}>
          {format ? format(value) : Math.round(value).toString()}
        </Text>
      </View>
      <Slider
        style={styles.slider}
        value={value}
        minimumValue={minimumValue}
        maximumValue={maximumValue}
        step={step}
        onValueChange={onChange}
        onSlidingComplete={() => haptic('light')}
        minimumTrackTintColor={scheme.primary}
        maximumTrackTintColor={scheme.surfaceContainerHighest}
        thumbTintColor={scheme.primary}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: {
    paddingVertical: 4,
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 4,
  },
  slider: {
    width: '100%',
    height: 36,
  },
});
