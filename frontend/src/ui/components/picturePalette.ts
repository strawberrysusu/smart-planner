// 색 그림 아이콘 공통 팔레트예요. 값은 index.css의 --pic-* 변수이고,
// 그 변수는 디자인 시스템 색 토큰에서만 고른 색이에요. 그림 아이콘은 이 팔레트만 써서 서로 비슷한 채도로 보이게 해요.
export const PIC = {
  line: 'var(--pic-line)',
  paper: 'var(--pic-paper)',
  cream: 'var(--pic-cream)',
  shade: 'var(--pic-shade)',

  green: 'var(--pic-green)',
  greenLight: 'var(--pic-green-light)',
  greenPale: 'var(--pic-green-pale)',
  greenDeep: 'var(--pic-green-deep)',

  blue: 'var(--pic-blue)',
  blueLight: 'var(--pic-blue-light)',
  bluePale: 'var(--pic-blue-pale)',

  amber: 'var(--pic-amber)',
  amberLight: 'var(--pic-amber-light)',
  amberPale: 'var(--pic-amber-pale)',
  amberDeep: 'var(--pic-amber-deep)',

  red: 'var(--pic-red)',
  redLight: 'var(--pic-red-light)',
  redPale: 'var(--pic-red-pale)',
  redDeep: 'var(--pic-red-deep)',

  lavender: 'var(--pic-lavender)',
  lavenderPale: 'var(--pic-lavender-pale)',
  plum: 'var(--pic-plum)',
  plumPale: 'var(--pic-plum-pale)',
  teal: 'var(--pic-teal)',
  tealPale: 'var(--pic-teal-pale)',
  olive: 'var(--pic-olive)',
  olivePale: 'var(--pic-olive-pale)',
  coral: 'var(--pic-coral)',
  coralPale: 'var(--pic-coral-pale)',
} as const
