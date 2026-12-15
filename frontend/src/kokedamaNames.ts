// 코케다마의 색·성장 단계·액세서리를 화면에 적을 이름과, 색마다 쓰는 이끼 색이에요.
import type { AccessoryItem, KokedamaColor, KokedamaStage } from './types'

export const COLOR_NAMES: Record<KokedamaColor, string> = {
  GREEN: '초록', LIME: '연두', TEAL: '청록', PINK: '분홍', PURPLE: '보라', YELLOW: '노랑',
}
export const STAGE_NAMES: Record<KokedamaStage, string> = { EARLY: '초기', MIDDLE: '중기', LATE: '후기' }
export const ACCESSORY_NAMES: Record<AccessoryItem, string> = {
  RIBBON: '리본', WOOD_STAND: '나무 받침', MUSHROOM: '버섯', BELL: '방울', LIGHTS: '꼬마전구', HOUSE: '작은 집',
}

// 그림을 볼 수 없는 사람에게 읽어 줄 설명
export function describe(stage: KokedamaStage, color: KokedamaColor, accessories: AccessoryItem[]) {
  const worn = accessories.length > 0 ? `, ${accessories.map((item) => ACCESSORY_NAMES[item]).join(', ')} 장식` : ''
  return `${STAGE_NAMES[stage]} 단계, ${COLOR_NAMES[color]} 색 코케다마${worn}`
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
