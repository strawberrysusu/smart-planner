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
  HEART_GLASSES: '하트 안경', STAR_GLASSES: '별 안경', PINK_GLASSES: '분홍 동글이 안경', DAISY_GLASSES: '데이지 안경',
  BLUE_GLASSES: '파란 동글이 안경', OVAL_GLASSES: '타원 안경', BOW_GLASSES: '리본 안경', PIXEL_GLASSES: '픽셀 안경',
  CAT_GLASSES: '캣아이 안경', GOGGLES: '고글',
  ROCK: '이끼 바위', STUMP: '그루터기', SIGN: '새싹 표지판', FENCE: '울타리', BOW: '리본 꽂이', STAR: '별 꽂이', MOON: '달 꽂이',
  CLOUD: '구름 꽂이', LANTERN: '랜턴', STREET_LAMP: '가로등', WATERING_CAN: '물뿌리개', BEE: '꿀벌', LADYBUG: '무당벌레',
  BUTTERFLY: '나비', CHICK: '병아리', FROG: '개구리', FLOWER_HAT: '꽃 모자', PARTY_HAT: '고깔모자', PARASOL: '양산',
  CAT: '자는 고양이', RABBIT: '토끼', PANDA: '판다', PIG: '돼지', WINDMILL: '풍차', CROWN: '왕관', CRYSTAL: '보석 수정',
  SPROUT_PLATE: '새싹 접시', FLOWER_STAND: '꽃 받침', CLOVER_STAND: '클로버 받침', CAT_STAND: '고양이 받침',
  STUMP_POT: '그루터기 화분', TEA_BOWL: '찻그릇', BASKET: '바구니', ROCK_POT: '바위 화분', TEACUP: '찻잔',
  WOODEN_BOX: '나무 상자', WATERING_POT: '물뿌리개 화분', STONE_POT: '돌 화분', FISHBOWL: '어항', MUSHROOM_POT: '버섯 나무통',
  CAT_POT: '고양이 화분', GLASS_BALL: '유리 구슬', CAULDRON: '가마솥', RIBBON_POT: '리본 화분', STAR_ROCK: '별 이끼바위',
  STAR_BARREL: '별 나무통',
}
export const FLOWER_NAMES: Record<Flower, string> = {
  CHERRY: '벚꽃', MUGUET: '은방울꽃', HYDRANGEA: '수국', SUNFLOWER: '해바라기', LAVENDER: '라벤더',
  LILY: '백합', ROSE: '장미', DAISY: '데이지', COSMOS: '코스모스', MAPLE: '단풍',
  MUM: '국화', POINSETTIA: '포인세티아', SNOW: '눈꽃', STARPOPPY: '별빛 양귀비', COTTON: '솜사탕 나무',
  BALLOON: '도라지꽃', CAMPANULA: '초롱꽃', STARLILY: '하얀 별꽃', CRYSTAL: '얼음 수정', MOONLOTUS: '달빛 연꽃',
  ROUND: '둥근 잎', BLADE: '긴 잎', SPLIT: '갈라진 잎', PAD: '연잎', SERRATED: '톱니 잎',
}

// 상점의 책갈피와 이끼풀 화면의 액세서리 칸이 함께 쓰는 종류. 새 액세서리는 셋 중 하나에 넣어요.
export const GLASSES: AccessoryItem[] = [
  'HEART_GLASSES', 'STAR_GLASSES', 'PINK_GLASSES', 'DAISY_GLASSES', 'BLUE_GLASSES', 'OVAL_GLASSES',
  'BOW_GLASSES', 'PIXEL_GLASSES', 'CAT_GLASSES', 'GOGGLES',
]
// 이끼풀 옆 바닥에 놓는 장식. 두 개까지 함께 놓아요.
export const BESIDE: AccessoryItem[] = [
  'MUSHROOM', 'HOUSE',
  'ROCK', 'STUMP', 'SIGN', 'FENCE', 'BOW', 'STAR', 'MOON', 'CLOUD', 'LANTERN', 'STREET_LAMP',
  'WATERING_CAN', 'BEE', 'LADYBUG', 'BUTTERFLY', 'CHICK', 'FROG', 'FLOWER_HAT', 'PARTY_HAT', 'PARASOL',
  'CAT', 'RABBIT', 'PANDA', 'PIG', 'WINDMILL', 'CROWN', 'CRYSTAL',
]
export const DECOR: AccessoryItem[] = ['RIBBON', 'BELL', 'LIGHTS', ...BESIDE]
export const STANDS: AccessoryItem[] = ['WOOD_STAND', 'SPROUT_PLATE', 'FLOWER_STAND', 'CLOVER_STAND', 'CAT_STAND']
export const POTS: AccessoryItem[] = [
  'STUMP_POT', 'TEA_BOWL', 'BASKET', 'ROCK_POT', 'TEACUP', 'WOODEN_BOX', 'WATERING_POT', 'STONE_POT',
  'FISHBOWL', 'MUSHROOM_POT', 'CAT_POT', 'GLASS_BALL', 'CAULDRON', 'RIBBON_POT', 'STAR_ROCK', 'STAR_BARREL',
]
export const FURNITURE: AccessoryItem[] = [...STANDS, ...POTS]
// 상점의 장식 책갈피를 한 번 더 나눌 때 쓰는 묶음
export const ANIMALS: AccessoryItem[] = ['CAT', 'RABBIT', 'PANDA', 'PIG', 'CHICK', 'FROG', 'BEE', 'LADYBUG', 'BUTTERFLY']
export const BODY: AccessoryItem[] = ['RIBBON', 'BELL', 'LIGHTS']

// 그림을 볼 수 없는 사람에게 읽어 줄 설명
export function describe(stage: KokedamaStage, color: KokedamaColor, accessories: AccessoryItem[], flower?: Flower) {
  const worn = accessories.length > 0 ? tr(', {0} 장식', accessories.map((item) => tr(ACCESSORY_NAMES[item])).join(', ')) : ''
  return tr('{0} 단계, {1} 색 이끼풀', tr(STAGE_NAMES[stage]), tr(COLOR_NAMES[color])) + (flower ? `, ${tr(FLOWER_NAMES[flower])}` : '') + worn
}

// 색 고르기 버튼에 보여 줄 색. 캐릭터 그림(assets/kokedama)의 몸 색과 같아요.
export const MOSS: Record<KokedamaColor, string> = {
  GREEN: '#7cb05f', LIME: '#b7cd5c', TEAL: '#50aaa2', PINK: '#ec92b1', PURPLE: '#9e8acc', YELLOW: '#f4ba48',
}
