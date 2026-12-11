// 라벨 색 이름(서버에 저장된 값)을 실제 색으로 바꾸는 표.
// bg = 바탕색, fg = 글자색. 글자가 잘 읽히도록 짝지어 두었다
const COLORS: Record<string, { bg: string; fg: string }> = {
  blue: { bg: '#E8F0F3', fg: '#315770' },
  purple: { bg: '#EEEDF3', fg: '#504965' },
  green: { bg: '#E8F1EB', fg: '#396650' },
  orange: { bg: '#F5EBE3', fg: '#80523C' },
  teal: { bg: '#E3EFEF', fg: '#305C60' },
  yellow: { bg: '#F4EDDC', fg: '#6C5633' },
  gray: { bg: '#ECEDEA', fg: '#535B54' },
}

// 모르는 색 이름이면 회색을 쓴다
export function colorOf(name: string) {
  return COLORS[name] ?? COLORS.gray
}

// 설정에서 고를 수 있는 색과 한국어 이름. 서버의 Label.COLORS 와 같은 순서·같은 이름이어야 한다
export const COLOR_CHOICES: { name: string; text: string }[] = [
  { name: 'blue', text: '파랑' },
  { name: 'purple', text: '보라' },
  { name: 'green', text: '초록' },
  { name: 'orange', text: '주황' },
  { name: 'teal', text: '청록' },
  { name: 'yellow', text: '노랑' },
  { name: 'gray', text: '회색' },
]
