export type IslandShape = 'pill' | 'squircle' | 'rounded' | 'soft' | 'leaf' | 'tab';
export type SizePreset = 'mini' | 'compact' | 'regular' | 'large' | 'xl';

export const SHAPES: { id: IslandShape; label: string; hint: string }[] = [
  { id: 'pill', label: 'Pill', hint: 'Classic island' },
  { id: 'squircle', label: 'Squircle', hint: 'Soft square' },
  { id: 'rounded', label: 'Rounded', hint: 'Crisp corners' },
  { id: 'soft', label: 'Soft', hint: 'Gentle curve' },
  { id: 'leaf', label: 'Leaf', hint: 'Organic' },
  { id: 'tab', label: 'Tab', hint: 'Hangs from top' },
];

export const SIZE_PRESETS: Record<
  SizePreset,
  { label: string; compactWidth: number; compactHeight: number; expandedWidth: number }
> = {
  mini: { label: 'Mini', compactWidth: 150, compactHeight: 34, expandedWidth: 310 },
  compact: { label: 'Compact', compactWidth: 186, compactHeight: 38, expandedWidth: 332 },
  regular: { label: 'Regular', compactWidth: 220, compactHeight: 42, expandedWidth: 360 },
  large: { label: 'Large', compactWidth: 256, compactHeight: 48, expandedWidth: 390 },
  xl: { label: 'XL', compactWidth: 300, compactHeight: 54, expandedWidth: 420 },
};

export type Radii = {
  borderTopLeftRadius: number;
  borderTopRightRadius: number;
  borderBottomLeftRadius: number;
  borderBottomRightRadius: number;
};

export function islandRadii(
  shape: IslandShape,
  compactHeight: number,
  expanded: boolean,
  cornerScale = 1
): Radii {
  const h = compactHeight;
  const s = Math.max(0.4, Math.min(1.8, cornerScale));
  let radii: Radii;

  if (expanded) {
    switch (shape) {
      case 'pill':
        radii = { borderTopLeftRadius: 42, borderTopRightRadius: 42, borderBottomLeftRadius: 42, borderBottomRightRadius: 42 };
        break;
      case 'squircle':
        radii = { borderTopLeftRadius: 38, borderTopRightRadius: 38, borderBottomLeftRadius: 38, borderBottomRightRadius: 38 };
        break;
      case 'rounded':
        radii = { borderTopLeftRadius: 30, borderTopRightRadius: 30, borderBottomLeftRadius: 30, borderBottomRightRadius: 30 };
        break;
      case 'soft':
        radii = { borderTopLeftRadius: 24, borderTopRightRadius: 24, borderBottomLeftRadius: 24, borderBottomRightRadius: 24 };
        break;
      case 'leaf':
        radii = { borderTopLeftRadius: 44, borderTopRightRadius: 26, borderBottomLeftRadius: 26, borderBottomRightRadius: 44 };
        break;
      case 'tab':
      default:
        radii = { borderTopLeftRadius: 10, borderTopRightRadius: 10, borderBottomLeftRadius: 40, borderBottomRightRadius: 40 };
        break;
    }
  } else {
    switch (shape) {
      case 'pill':
        radii = {
          borderTopLeftRadius: h / 2,
          borderTopRightRadius: h / 2,
          borderBottomLeftRadius: h / 2,
          borderBottomRightRadius: h / 2,
        };
        break;
      case 'squircle':
        radii = {
          borderTopLeftRadius: h * 0.44,
          borderTopRightRadius: h * 0.44,
          borderBottomLeftRadius: h * 0.44,
          borderBottomRightRadius: h * 0.44,
        };
        break;
      case 'rounded':
        radii = {
          borderTopLeftRadius: h * 0.28,
          borderTopRightRadius: h * 0.28,
          borderBottomLeftRadius: h * 0.28,
          borderBottomRightRadius: h * 0.28,
        };
        break;
      case 'soft':
        radii = {
          borderTopLeftRadius: h * 0.2,
          borderTopRightRadius: h * 0.2,
          borderBottomLeftRadius: h * 0.2,
          borderBottomRightRadius: h * 0.2,
        };
        break;
      case 'leaf':
        radii = {
          borderTopLeftRadius: h * 0.5,
          borderTopRightRadius: h * 0.16,
          borderBottomLeftRadius: h * 0.16,
          borderBottomRightRadius: h * 0.5,
        };
        break;
      case 'tab':
      default:
        radii = {
          borderTopLeftRadius: 6,
          borderTopRightRadius: 6,
          borderBottomLeftRadius: h * 0.46,
          borderBottomRightRadius: h * 0.46,
        };
        break;
    }
  }

  const limit = expanded ? 80 : h / 2;
  const clamp = (value: number) => Math.max(0, Math.min(limit, value * s));
  return {
    borderTopLeftRadius: clamp(radii.borderTopLeftRadius),
    borderTopRightRadius: clamp(radii.borderTopRightRadius),
    borderBottomLeftRadius: clamp(radii.borderBottomLeftRadius),
    borderBottomRightRadius: clamp(radii.borderBottomRightRadius),
  };
}
