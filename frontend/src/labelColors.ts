// 이 파일 한눈에 보기: labelColors.ts
// 설문과 설정에서 고르는 라벨 색, 현재 일정 편집 창에서 고르는 색의 이름을 모은 파일이에요.
// 예를 들어 "파랑"을 고르면 내부 이름은 blue 예요. colorOf('blue') 로 바탕과 글자에 쓸 두 값을 찾아요.
// 같은 이름이라도 실제 화면에서 어떤 부분에 색을 칠할지는 이 값을 받아 쓰는 화면이 정해요.

// 라벨 색 이름(서버에 저장된 값)을 실제 색으로 바꾸는 표.
// bg = 바탕색, fg = 글자색. 글자가 잘 읽히도록 짝지어 두었다
// Record 는 이름으로 값을 찾는 표예요. # 뒤 여섯 자리는 빨강·초록·파랑의 세기를 두 자리씩 적은 색 코드예요.
const COLORS: Record<string, { bg: string; fg: string }> = {
  blue: { bg: '#E9EFFC', fg: '#173E9E' },
  purple: { bg: '#F0E9FB', fg: '#5B2A9E' },
  green: { bg: '#E1F3EA', fg: '#1B5E3A' },
  orange: { bg: '#FDF0E6', fg: '#8A3409' },
  teal: { bg: '#DDF1F5', fg: '#0F5766' },
  yellow: { bg: '#FAF1CC', fg: '#6B5200' },
  gray: { bg: '#EEF0F3', fg: '#555C69' },
}

// COLORS[name] 으로 그 이름의 칸을 읽어요. ?? 는 찾은 값이 없을 때 오른쪽 회색 한 쌍을 써요.
// 모르는 색 이름이면 회색을 쓴다
export function colorOf(name: string) {
  return COLORS[name] ?? COLORS.gray
}

// [] 는 여러 개가 순서대로 든 배열이에요. 각 항목에서 name 은 서버와 통하는 이름이고 text 는 화면에 보이는 말이에요.
// 새 선택지를 넣을 때는 위 표와 서버에서 허용한 색도 함께 확인해요.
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

export const swatches: Record<string, string> = {
  blue: '#2563eb', purple: '#8145cd', green: '#16834e', orange: '#e96c23',
  teal: '#008184', yellow: '#f4c235', gray: '#697386',
}
