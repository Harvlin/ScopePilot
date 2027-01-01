/** WCAG 2.x contrast between two opaque hex colours. */
export function contrastRatio(foreground: string, background: string): number {
  const luminance = (hex: string) => {
    let value = hex.trim().replace("#", "");
    if (value.length === 3) value = [...value].map((char) => char + char).join("");
    const [r, g, b] = [0, 2, 4].map((start) => {
      const channel = parseInt(value.slice(start, start + 2), 16) / 255;
      return channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4;
    }) as [number, number, number];
    return 0.2126 * r + 0.7152 * g + 0.0722 * b;
  };
  const [light, dark] = [luminance(foreground), luminance(background)].sort((a, b) => b - a) as [
    number,
    number,
  ];
  return (light + 0.05) / (dark + 0.05);
}
