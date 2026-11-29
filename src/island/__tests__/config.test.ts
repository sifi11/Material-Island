import { islandRadii, SHAPES, SIZE_PRESETS, type IslandShape } from '../config';

describe('island geometry', () => {
  it('uses a fully round pill when compact', () => {
    const radii = islandRadii('pill', 42, false);
    expect(radii).toEqual({
      borderTopLeftRadius: 21,
      borderTopRightRadius: 21,
      borderBottomLeftRadius: 21,
      borderBottomRightRadius: 21,
    });
  });

  it('clamps every radius so it can never exceed half the compact height', () => {
    SHAPES.forEach((shape) => {
      const radii = islandRadii(shape.id, 40, false, 1.8);
      Object.values(radii).forEach((value) => {
        expect(value).toBeGreaterThanOrEqual(0);
        expect(value).toBeLessThanOrEqual(20);
      });
    });
  });

  it('gives the tab shape a flat top and round bottom', () => {
    const radii = islandRadii('tab', 44, false);
    expect(radii.borderTopLeftRadius).toBeLessThan(radii.borderBottomLeftRadius);
    expect(radii.borderTopRightRadius).toBeLessThan(radii.borderBottomRightRadius);
  });

  it('gives the leaf shape mirrored diagonal corners', () => {
    const radii = islandRadii('leaf', 44, false);
    expect(radii.borderTopLeftRadius).toBeGreaterThan(radii.borderTopRightRadius);
    expect(radii.borderBottomRightRadius).toBeGreaterThan(radii.borderBottomLeftRadius);
  });

  it('scales radii with corner softness', () => {
    const soft = islandRadii('rounded', 44, false, 0.5);
    const hard = islandRadii('rounded', 44, false, 1.5);
    expect(hard.borderTopLeftRadius).toBeGreaterThan(soft.borderTopLeftRadius);
  });

  it('returns expanded radii independent of compact height', () => {
    const small = islandRadii('pill', 34, true);
    const large = islandRadii('pill', 58, true);
    expect(small).toEqual(large);
    expect(small.borderTopLeftRadius).toBe(42);
  });

  it('ships presets in ascending size order', () => {
    const order = ['mini', 'compact', 'regular', 'large', 'xl'] as const;
    order.forEach((key, index) => {
      expect(SIZE_PRESETS[key].compactWidth).toBeGreaterThan(0);
      if (index > 0) {
        expect(SIZE_PRESETS[key].compactWidth).toBeGreaterThan(
          SIZE_PRESETS[order[index - 1]].compactWidth
        );
        expect(SIZE_PRESETS[key].expandedWidth).toBeGreaterThan(
          SIZE_PRESETS[order[index - 1]].expandedWidth
        );
      }
    });
    expect(new Set(SHAPES.map((shape) => shape.id)).size).toBe(SHAPES.length);
    expect(SHAPES.map((shape) => shape.id)).toContain('pill' as IslandShape);
  });
});
