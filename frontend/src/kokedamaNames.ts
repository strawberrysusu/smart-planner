// 코케다마의 색·성장 단계·액세서리를 화면에 적을 이름과, 색마다 쓰는 이끼 색이에요.
import { tr } from './i18n.ts'
import type { AccessoryItem, KokedamaColor, KokedamaStage } from './types.ts'

// 한국어 화면에서는 코케다마를 '이끼풀', 일본어 화면에서는 'こけだま'라고 적어요. (translations/texts.ts)
// 아래 이름은 쓰는 자리에서 tr(COLOR_NAMES[color])처럼 감싸야 고른 언어로 바뀌어요.
export const COLOR_NAMES: Record<KokedamaColor, string> = {
  GREEN: '초록', LIME: '연두', TEAL: '청록', PINK: '분홍', PURPLE: '보라', YELLOW: '노랑',
}
export const STAGE_NAMES: Record<KokedamaStage, string> = { EARLY: '초기', MIDDLE: '중기', LATE: '후기' }
export const ACCESSORY_NAMES: Record<AccessoryItem, string> = {
  RIBBON: '리본', WOOD_STAND: '나무 받침', MUSHROOM: '버섯', BELL: '방울', LIGHTS: '꼬마전구', HOUSE: '작은 집',
}

// 그림을 볼 수 없는 사람에게 읽어 줄 설명
export function describe(stage: KokedamaStage, color: KokedamaColor, accessories: AccessoryItem[]) {
  const worn = accessories.length > 0 ? tr(', {0} 장식', accessories.map((item) => tr(ACCESSORY_NAMES[item])).join(', ')) : ''
  return tr('{0} 단계, {1} 색 이끼풀', tr(STAGE_NAMES[stage]), tr(COLOR_NAMES[color])) + worn
}

// 이끼의 어두운 색, 중간 색, 밝은 색
export const MOSS: Record<KokedamaColor, { dark: string; main: string; light: string }> = {
  GREEN: { dark: '#4f7245', main: '#6f9a5c', light: '#a3c585' },
  LIME: { dark: '#7d9440', main: '#a6bf57', light: '#d3e08d' },
  TEAL: { dark: '#2f7270', main: '#4b9c95', light: '#8fcdc2' },
  PINK: { dark: '#b0627a', main: '#d88a9f', light: '#f3bfca' },
  PURPLE: { dark: '#6d5a96', main: '#9480bd', light: '#c8b8e2' },
  YELLOW: { dark: '#b58526', main: '#dcae48', light: '#f4d98c' },
}
