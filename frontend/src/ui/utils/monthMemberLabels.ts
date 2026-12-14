import type { MemberConfig } from '../types/calendar';

export function monthMemberLabels(members: MemberConfig[]) {
  const segmenter = new Intl.Segmenter('ko', { granularity: 'grapheme' });
  const labels = new Map<string, string>();
  const used = new Set<string>();
  for (const { id, shortLabel } of members) {
    const chars = Array.from(segmenter.segment(shortLabel.trim().normalize()), part => part.segment);
    const prefix = chars.slice(0, 2).join('');
    let label = prefix;
    if (used.has(label)) label = chars.slice(-2).join('');
    for (let n = 1; !label || used.has(label); n++) label = `#${n}`;
    labels.set(id, label);
    used.add(label);
  }
  return labels;
}
