import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useTheme } from '../theme/ThemeProvider';
import { withAlpha } from '../theme/color';
import { type } from '../theme/typography';
import { haptic } from '../utils/haptics';
import { Icon } from './Icon';

export type SegmentOption<T extends string> = {
  value: T;
  label: string;
  icon?: string;
};

type Props<T extends string> = {
  options: SegmentOption<T>[];
  value: T;
  onChange: (value: T) => void;
  style?: object;
};

export function Segmented<T extends string>({ options, value, onChange, style }: Props<T>) {
  const { scheme } = useTheme();
  return (
    <View
      style={[
        styles.container,
        {
          borderColor: withAlpha(scheme.outline, 0.45),
          backgroundColor: scheme.surfaceContainerLowest,
        },
        style,
      ]}
    >
      {options.map((option, index) => {
        const selected = option.value === value;
        return (
          <Pressable
            key={option.value}
            onPress={() => {
              if (selected) return;
              haptic('selection');
              onChange(option.value);
            }}
            android_ripple={{ color: withAlpha(scheme.primary, 0.12) }}
            style={[
              styles.segment,
              index > 0 && {
                borderLeftWidth: StyleSheet.hairlineWidth,
                borderLeftColor: withAlpha(scheme.outline, 0.35),
              },
              selected && { backgroundColor: scheme.secondaryContainer },
            ]}
          >
            {selected ? (
              <Icon name="check" size={15} color={scheme.onSecondaryContainer} />
            ) : option.icon ? (
              <Icon name={option.icon} size={16} color={scheme.onSurfaceVariant} />
            ) : null}
            <Text
              numberOfLines={1}
              style={[
                type.labelSmall,
                {
                  color: selected ? scheme.onSecondaryContainer : scheme.onSurfaceVariant,
                  fontSize: 11.5,
                },
              ]}
            >
              {option.label}
            </Text>
          </Pressable>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flexDirection: 'row',
    borderWidth: 1,
    borderRadius: 22,
    overflow: 'hidden',
    minHeight: 42,
  },
  segment: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 4,
    paddingHorizontal: 6,
    paddingVertical: 8,
  },
});
