// 라벨 색 이름(서버에 저장된 값)을 실제 색으로 바꾸는 표.
// bg = 바탕색, fg = 글자색. 글자가 잘 읽히도록 짝지어 두었다
const COLORS: Record<string, { bg: string; fg: string }> = {
  blue: { bg: '#E9EFFC', fg: '#173E9E' },
  purple: { bg: '#F0E9FB', fg: '#5B2A9E' },
  green: { bg: '#E1F3EA', fg: '#1B5E3A' },
  orange: { bg: '#FDF0E6', fg: '#8A3409' },
  teal: { bg: '#DDF1F5', fg: '#0F5766' },
  yellow: { bg: '#FAF1CC', fg: '#6B5200' },
  gray: { bg: '#EEF0F3', fg: '#555C69' },
}

// 모르는 색 이름이면 회색을 쓴다
export function colorOf(name: string) {
  return COLORS[name] ?? COLORS.gray
}
