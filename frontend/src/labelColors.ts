const COLORS: Record<string, { bg: string; fg: string }> = {
  blue: { bg: '#E9EFFC', fg: '#173E9E' },
  purple: { bg: '#F0E9FB', fg: '#5B2A9E' },
  green: { bg: '#E1F3EA', fg: '#1B5E3A' },
  orange: { bg: '#FDF0E6', fg: '#8A3409' },
  teal: { bg: '#DDF1F5', fg: '#0F5766' },
  yellow: { bg: '#FAF1CC', fg: '#6B5200' },
  gray: { bg: '#EEF0F3', fg: '#555C69' },
}

export function colorOf(name: string) {
  return COLORS[name] ?? COLORS.gray
}

export const COLOR_CHOICES: { name: string; text: string }[] = [
  { name: 'blue', text: '파랑' },
  { name: 'purple', text: '보라' },
  { name: 'green', text: '초록' },
  { name: 'orange', text: '주황' },
  { name: 'teal', text: '청록' },
  { name: 'yellow', text: '노랑' },
  { name: 'gray', text: '회색' },
]

export const swatches: Record<string, string> = {
  blue: '#2563eb', purple: '#8145cd', green: '#16834e', orange: '#e96c23',
  teal: '#008184', yellow: '#f4c235', gray: '#697386',
}
