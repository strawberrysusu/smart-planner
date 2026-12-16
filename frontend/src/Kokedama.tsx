// 코케다마 그림이에요. 성장 단계, 색, 단 액세서리를 받아 SVG로 그려요. 값만 다르고 같은 그림을 상점에서도 써요.
import type { ReactNode } from 'react'
import { MOSS } from './kokedamaNames'
import type { AccessoryItem, KokedamaColor, KokedamaStage } from './types'

const CENTER = { x: 100, y: 150 }
const RADIUS = 50

// 이끼 털과 결의 자리예요. 씨앗을 고정한 난수라 언제 그려도 같은 모양이고, 처음 한 번만 계산해요.
const { fluff, blades } = (() => {
  let seed = 77
  const random = () => (seed = (seed * 16807) % 2147483647) / 2147483647
  const round = (n: number) => Math.round(n * 10) / 10
  const at = (angle: number, r: number) => ({
    x: round(CENTER.x + Math.cos(angle) * r), y: round(CENTER.y + Math.sin(angle) * r),
  })
  const fluff = Array.from({ length: 46 }, (_, i) => {
    const angle = (i / 46) * 2 * Math.PI
    return { ...at(angle, RADIUS - 3 + random() * 4), r: round(4 + random() * 3), low: Math.sin(angle) > 0.2 }
  })
  const blades = Array.from({ length: 70 }, () => {
    const spot = at(random() * 2 * Math.PI, Math.sqrt(random()) * (RADIUS - 6))
    return { ...spot, lit: (spot.x - CENTER.x) * 0.5 + (spot.y - CENTER.y) < 0 }
  })
  return { fluff, blades }
})()

const STEM = '#3f7139'
// [x, y, 기울기, 길이, 반폭, 밝은 잎인지]
type LeafSpec = [number, number, number, number, number, boolean]
const MIDDLE_LEAVES: LeafSpec[] = [[100, 90, -58, 30, 9, false], [100, 86, 55, 32, 9, true], [100, 76, 4, 26, 7, true]]
const LATE_LEAVES: LeafSpec[] = [
  [97, 97, -78, 36, 10, false], [102, 97, 76, 38, 10, false], [80, 75, -40, 30, 9, true], [70, 67, -85, 26, 8, false],
  [120, 68, 28, 30, 9, true], [133, 60, 80, 26, 8, false], [100, 68, -38, 32, 9, true], [100, 62, 40, 32, 9, false],
  [101, 44, -25, 28, 8, true], [102, 42, 30, 28, 8, true],
]
const FLOWERS = [[102, 28, 1.15], [66, 58, 0.9], [137, 52, 0.9]]

function Leaf({ spec: [x, y, turn, length, width, bright] }: { spec: LeafSpec }) {
  return (
    <g transform={`translate(${x} ${y}) rotate(${turn})`}>
      <path
        d={`M0 0C${width} ${-length * 0.3} ${width} ${-length * 0.75} 0 ${-length}C${-width} ${-length * 0.75} ${-width} ${-length * 0.3} 0 0z`}
        fill={bright ? '#7db565' : '#5f9a52'}
      />
      <path d={`M0-2V${-length * 0.82}`} stroke={STEM} strokeWidth="1.2" opacity=".6" />
    </g>
  )
}

function Plant({ stage }: { stage: KokedamaStage }) {
  if (stage === 'EARLY') return null
  const late = stage === 'LATE'
  return (
    <>
      <g fill="none" stroke={STEM} strokeWidth="3" strokeLinecap="round">
        {late ? (
          <path d="M100 106C101 80 98 60 102 34M99 92C88 80 78 72 68 66M100 84C112 72 122 64 134 60" />
        ) : (
          <path d="M100 106C100 92 99 84 100 74" />
        )}
      </g>
      {(late ? LATE_LEAVES : MIDDLE_LEAVES).map((spec, i) => <Leaf key={i} spec={spec} />)}
      {late && FLOWERS.map(([x, y, scale]) => (
        <g key={x} transform={`translate(${x} ${y}) scale(${scale})`}>
          {[0, 72, 144, 216, 288].map((turn) => (
            <ellipse key={turn} cy="-7" rx="5" ry="7" fill="#fffaf2" stroke="#ecd9c6" strokeWidth=".8" transform={`rotate(${turn})`} />
          ))}
          <circle r="4" fill="#f0b93f" />
        </g>
      ))}
    </>
  )
}

function Ball({ color }: { color: KokedamaColor }) {
  const { dark, main, light } = MOSS[color]
  return (
    <>
      <ellipse cx="100" cy="203" rx="44" ry="6" fill="#000" opacity=".1" />
      {fluff.map(({ x, y, r, low }, i) => <circle key={i} cx={x} cy={y} r={r} fill={low ? dark : main} />)}
      <circle cx={CENTER.x} cy={CENTER.y} r={RADIUS} fill={main} />
      <path d="M52 163a50 50 0 0 0 96 0c-14 18-32 25-48 25s-34-7-48-25z" fill={dark} opacity=".55" />
      <g fill="none" strokeWidth="1.6" strokeLinecap="round">
        {blades.map(({ x, y, lit }, i) => (
          <path key={i} d={`M${x - 3} ${y + 1.5}q1.5-5 3 0q1.5-5 3 0`} stroke={lit ? light : dark} opacity={lit ? 0.85 : 0.6} />
        ))}
      </g>
      <path
        d="M54 132c24 18 64 22 93 4M52 163c30 6 66-6 85-46M71 192c-8-34 8-72 40-91"
        fill="none" stroke="#efe3cb" strokeWidth="1.7" strokeLinecap="round" opacity=".9"
      />
    </>
  )
}

const ACCESSORIES: Record<AccessoryItem, ReactNode> = {
  RIBBON: (
    <g transform="translate(100 112) scale(.8)">
      <path d="M-3 4l-13 24 8-2 4 7 8-26z" fill="#c24b55" />
      <path d="M3 4l13 24-8-2-4 7-8-26z" fill="#c24b55" />
      <path d="M0 0C-10-15-27-16-28-8S-14 10 0 2z" fill="#dd6a72" />
      <path d="M0 0C10-15 27-16 28-8S14 10 0 2z" fill="#dd6a72" />
      <path d="M-6 0q-8-5-16-5M6 0q8-5 16-5" stroke="#b2414b" strokeWidth="1.5" fill="none" strokeLinecap="round" />
      <rect x="-6" y="-6" width="12" height="12" rx="4" fill="#c24b55" />
    </g>
  ),
  WOOD_STAND: (
    <g>
      <path d="M62 206l-6 10M138 206l6 10" stroke="#7a5433" strokeWidth="6" strokeLinecap="round" />
      <ellipse cx="100" cy="201" rx="56" ry="9" fill="#8a613c" />
      <ellipse cx="100" cy="197" rx="56" ry="9" fill="#b98a5a" />
      <path d="M60 197c20 6 60 6 80 0M74 193c16 3 36 3 52 0" stroke="#99703f" strokeWidth="1.2" fill="none" />
    </g>
  ),
  MUSHROOM: (
    <g transform="translate(12 42) scale(.85)">
      <path d="M128 184c-1-9 0-15 1-21h11c1 6 2 12 1 21z" fill="#f6ead6" />
      <path d="M114 165c0-15 9-24 21-24s21 9 21 24c-12 4-30 4-42 0z" fill="#d9574a" />
      <circle cx="127" cy="154" r="3.6" fill="#fff6ea" />
      <circle cx="140" cy="149" r="3" fill="#fff6ea" />
      <circle cx="146" cy="159" r="3.2" fill="#fff6ea" />
      <path d="M152 184c0-5 0-9 1-12h6c1 3 1 7 1 12z" fill="#f6ead6" />
      <path d="M145 173c0-9 5-14 11-14s11 5 11 14c-6 2-16 2-22 0z" fill="#e57a5f" />
      <circle cx="153" cy="166" r="2" fill="#fff6ea" />
      <circle cx="160" cy="168" r="1.8" fill="#fff6ea" />
    </g>
  ),
  BELL: (
    <g>
      <path d="M58 128c26 22 60 22 84 0" stroke="#b4473f" strokeWidth="5" fill="none" strokeLinecap="round" />
      <circle cx="100" cy="155" r="12" fill="#e7b43c" />
      <path d="M89 151c6 3 16 3 22 0" stroke="#b98420" strokeWidth="2" fill="none" />
      <circle cx="100" cy="158" r="2.6" fill="#7d5a17" />
      <path d="M100 160v6" stroke="#7d5a17" strokeWidth="2" />
      <circle cx="95" cy="148" r="2.4" fill="#fff" opacity=".7" />
    </g>
  ),
  LIGHTS: (
    <g>
      <path d="M53 124c22 24 70 26 95 4M50 160c24 26 74 28 99 2" stroke="#4a4436" strokeWidth="1.8" fill="none" />
      <circle cx="66" cy="140" r="10" fill="#ffd25e" opacity=".28" />
      <rect x="64" y="133" width="4" height="4" fill="#4a4436" />
      <ellipse cx="66" cy="141" rx="4" ry="5.5" fill="#ffd25e" />
      <circle cx="64.8" cy="139" r="1.2" fill="#fff" opacity=".9" />
      <circle cx="88" cy="148" r="10" fill="#ff9c8a" opacity=".28" />
      <rect x="86" y="141" width="4" height="4" fill="#4a4436" />
      <ellipse cx="88" cy="149" rx="4" ry="5.5" fill="#ff9c8a" />
      <circle cx="86.8" cy="147" r="1.2" fill="#fff" opacity=".9" />
      <circle cx="112" cy="148" r="10" fill="#9fd8ff" opacity=".28" />
      <rect x="110" y="141" width="4" height="4" fill="#4a4436" />
      <ellipse cx="112" cy="149" rx="4" ry="5.5" fill="#9fd8ff" />
      <circle cx="110.8" cy="147" r="1.2" fill="#fff" opacity=".9" />
      <circle cx="134" cy="141" r="10" fill="#ffd25e" opacity=".28" />
      <rect x="132" y="134" width="4" height="4" fill="#4a4436" />
      <ellipse cx="134" cy="142" rx="4" ry="5.5" fill="#ffd25e" />
      <circle cx="132.8" cy="140" r="1.2" fill="#fff" opacity=".9" />
      <circle cx="64" cy="177" r="10" fill="#9fd8ff" opacity=".28" />
      <rect x="62" y="170" width="4" height="4" fill="#4a4436" />
      <ellipse cx="64" cy="178" rx="4" ry="5.5" fill="#9fd8ff" />
      <circle cx="62.8" cy="176" r="1.2" fill="#fff" opacity=".9" />
      <circle cx="88" cy="186" r="10" fill="#ffd25e" opacity=".28" />
      <rect x="86" y="179" width="4" height="4" fill="#4a4436" />
      <ellipse cx="88" cy="187" rx="4" ry="5.5" fill="#ffd25e" />
      <circle cx="86.8" cy="185" r="1.2" fill="#fff" opacity=".9" />
      <circle cx="113" cy="186" r="10" fill="#ff9c8a" opacity=".28" />
      <rect x="111" y="179" width="4" height="4" fill="#4a4436" />
      <ellipse cx="113" cy="187" rx="4" ry="5.5" fill="#ff9c8a" />
      <circle cx="111.8" cy="185" r="1.2" fill="#fff" opacity=".9" />
      <circle cx="136" cy="177" r="10" fill="#ffd25e" opacity=".28" />
      <rect x="134" y="170" width="4" height="4" fill="#4a4436" />
      <ellipse cx="136" cy="178" rx="4" ry="5.5" fill="#ffd25e" />
      <circle cx="134.8" cy="176" r="1.2" fill="#fff" opacity=".9" />
    </g>
  ),
  HOUSE: (
    <g transform="translate(7 77.5) scale(.65)">
      <path d="M78 186v-28l22-18 22 18v28z" fill="#f3e3c8" />
      <path d="M70 157l30-25 30 25-5 5-25-20-25 20z" fill="#a9573f" />
      <path d="M112 143v-17h7v23z" fill="#8c4633" />
      <path d="M94 186v-15a6 6 0 0 1 12 0v15z" fill="#7a5433" />
      <circle cx="103.5" cy="178" r="1.2" fill="#f0c75a" />
      <rect x="82" y="162" width="9" height="9" rx="1.5" fill="#ffd978" />
      <rect x="109" y="162" width="9" height="9" rx="1.5" fill="#ffd978" />
      <path d="M86.5 162v9M82 166.5h9M113.5 162v9M109 166.5h9" stroke="#a9875a" strokeWidth="1" />
    </g>
  ),
}

// 바닥에 놓는 장식(집, 버섯)은 빨간 버섯의 밑(y=198.4)에 바닥을 맞춰요.
// 여러 개를 함께 달아도 가리지 않도록 자리를 나누고 그리는 순서를 정해요. 받침은 이끼 공보다 뒤에 있어요.
const IN_FRONT: AccessoryItem[] = ['LIGHTS', 'HOUSE', 'MUSHROOM', 'BELL', 'RIBBON']

type Props = {
  stage?: KokedamaStage
  color?: KokedamaColor
  accessories?: AccessoryItem[]
  label?: string // 화면 읽기 도구가 읽을 설명. 옆에 같은 글이 있으면 비워서 장식으로만 둬요
  small?: boolean // 목록에 넣는 작은 그림. 식물이 자랄 위쪽 빈자리를 잘라 장식이 잘 보이게 해요
}

function Kokedama({ stage = 'EARLY', color = 'GREEN', accessories = [], label, small = false }: Props) {
  return (
    <svg viewBox={small ? '38 92 124 128' : '0 0 200 225'} {...(label ? { role: 'img', 'aria-label': label } : { 'aria-hidden': true })}>
      {accessories.includes('WOOD_STAND') && ACCESSORIES.WOOD_STAND}
      <Plant stage={stage} />
      <Ball color={color} />
      {IN_FRONT.filter((item) => accessories.includes(item)).map((item) => <g key={item}>{ACCESSORIES[item]}</g>)}
    </svg>
  )
}

export default Kokedama
