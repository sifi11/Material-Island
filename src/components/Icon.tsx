import React from 'react';
import { StyleProp, Text, TextStyle } from 'react-native';
import { ICON_MAP } from './iconMap';

type Props = {
  name: string;
  size?: number;
  color?: string;
  filled?: boolean;
  style?: StyleProp<TextStyle>;
};

const FALLBACK = 'circle';

export function Icon({ name, size = 24, color = '#000', filled = false, style }: Props) {
  const code = ICON_MAP[name] ?? ICON_MAP[FALLBACK];
  const glyph = String.fromCodePoint(parseInt(code, 16));
  return (
    <Text
      allowFontScaling={false}
      style={[
        {
          fontFamily: filled ? 'MaterialSymbolsFilled' : 'MaterialSymbols',
          fontSize: size,
          lineHeight: Math.ceil(size * 1.16),
          color,
          textAlign: 'center',
          includeFontPadding: false,
        },
        style,
      ]}
    >
      {glyph}
    </Text>
  );
}
