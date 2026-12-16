// 코케다마의 색·성장 단계·액세서리를 화면에 적을 이름과, 색마다 쓰는 이끼 색이에요.
import { tr } from './i18n.ts'
import type { AccessoryItem, Flower, KokedamaColor, KokedamaStage } from './types.ts'

// 한국어 화면에서는 코케다마를 '이끼풀', 일본어 화면에서는 'こけだま'라고 적어요. (translations/texts.ts)
// 아래 이름은 쓰는 자리에서 tr(COLOR_NAMES[color])처럼 감싸야 고른 언어로 바뀌어요.
export const COLOR_NAMES: Record<KokedamaColor, string> = {
  GREEN: '초록', LIME: '연두', TEAL: '청록', PINK: '분홍', PURPLE: '보라', YELLOW: '노랑',
}
export const STAGE_NAMES: Record<KokedamaStage, string> = { EARLY: '초기', MIDDLE: '중기', LATE: '후기' }
export const ACCESSORY_NAMES: Record<AccessoryItem, string> = {
  RIBBON: '리본', WOOD_STAND: '나무 받침', MUSHROOM: '버섯', BELL: '방울', LIGHTS: '꼬마전구', HOUSE: '작은 집',
}
export const FLOWER_NAMES: Record<Flower, string> = {
  CHERRY: '벚꽃', MUGUET: '은방울꽃', HYDRANGEA: '수국', SUNFLOWER: '해바라기', LAVENDER: '라벤더',
  LILY: '백합', ROSE: '장미', DAISY: '데이지', COSMOS: '코스모스', MAPLE: '단풍',
  MUM: '국화', POINSETTIA: '포인세티아', SNOW: '눈꽃', STARPOPPY: '별빛 양귀비', COTTON: '솜사탕 나무',
  BALLOON: '도라지꽃', CAMPANULA: '초롱꽃', STARLILY: '하얀 별꽃', CRYSTAL: '얼음 수정', MOONLOTUS: '달빛 연꽃',
  ROUND: '둥근 잎', BLADE: '긴 잎', SPLIT: '갈라진 잎', PAD: '연잎', SERRATED: '톱니 잎',
}

// 상점의 책갈피와 이끼풀 화면의 액세서리 칸이 함께 쓰는 종류. 새 액세서리는 둘 중 하나에 넣어요.
export const DECOR: AccessoryItem[] = ['RIBBON', 'MUSHROOM', 'BELL', 'LIGHTS']
export const FURNITURE: AccessoryItem[] = ['WOOD_STAND', 'HOUSE']

// 그림을 볼 수 없는 사람에게 읽어 줄 설명
export function describe(stage: KokedamaStage, color: KokedamaColor, accessories: AccessoryItem[], flower?: Flower) {
  const worn = accessories.length > 0 ? tr(', {0} 장식', accessories.map((item) => tr(ACCESSORY_NAMES[item])).join(', ')) : ''
  return tr('{0} 단계, {1} 색 이끼풀', tr(STAGE_NAMES[stage]), tr(COLOR_NAMES[color])) + (flower ? `, ${tr(FLOWER_NAMES[flower])}` : '') + worn
}

// 색 고르기 버튼에 보여 줄 색. 캐릭터 그림(assets/kokedama)의 몸 색과 같아요.
export const MOSS: Record<KokedamaColor, string> = {
  GREEN: '#7cb05f', LIME: '#b7cd5c', TEAL: '#50aaa2', PINK: '#ec92b1', PURPLE: '#9e8acc', YELLOW: '#f4ba48',
}
