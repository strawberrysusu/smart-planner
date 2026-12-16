// 이끼풀(코케다마) 그림이에요. 캐릭터는 단계와 색마다 준비한 그림 파일이고, 액세서리는 그 위에 SVG로 그려요.
import type { ReactNode } from 'react'
import type { AccessoryItem, KokedamaColor, KokedamaStage } from './types'

// 그림 파일 이름은 '단계-색.webp'예요. 화면에 보이는 그림만 내려받아요.
const PICTURES = import.meta.glob<string>('./assets/kokedama/*.webp', { eager: true, query: '?url', import: 'default' })

// 좌표는 캐릭터의 가운데가 x=0, 바닥이 y=0이에요. 위로 갈수록 y가 작아져요.
// 집과 버섯처럼 바닥에 놓는 장식은 모두 빨간 버섯의 밑인 y=0에 바닥을 맞춰요.
const FLOOR_DECOR_Y = 0

type Spot = [x: number, y: number, scale: number]
// 매다는 줄: 양 끝의 x(좌우 대칭)와 y, 가운데로 처지는 깊이
type Rope = { x: number; y: number; sag: number }
type Layout = {
  width: number; height: number; center: number // 그림의 크기와, 그림 안에서 캐릭터 가운데의 x
  top: number // 위쪽에 남길 높이. 단계가 달라도 같은 비율로 그려서 자랄수록 커 보여요
  shadow: number; stand: number // 그림자와 받침의 반지름. 받침은 집과 버섯까지 올라갈 만큼 넓어요
  house: Spot; mushroom: Spot; ribbon: Spot
  collar: Rope; bell: number; lights: Rope; bulb: number; bulbs: number[]
}

const LAYOUTS: Record<KokedamaStage, Layout> = {
  EARLY: {
    width: 160, height: 165, center: 79, top: 180, shadow: 63, stand: 108,
    house: [-72, FLOOR_DECOR_Y, 1.1], mushroom: [67, FLOOR_DECOR_Y, 1.1], ribbon: [0, -107, 0.75],
    collar: { x: 50, y: -28, sag: 10 }, bell: 0.6, lights: { x: 48, y: -88, sag: 14 }, bulb: 0.55, bulbs: [-34, -12, 12, 34],
  },
  MIDDLE: {
    width: 255, height: 296, center: 128, top: 312, shadow: 106, stand: 136,
    house: [-97, FLOOR_DECOR_Y, 1.3], mushroom: [92, FLOOR_DECOR_Y, 1.3], ribbon: [0, -180, 1.2],
    collar: { x: 88, y: -62, sag: 14 }, bell: 0.9, lights: { x: 86, y: -146, sag: 16 }, bulb: 0.9, bulbs: [-66, -40, -14, 14, 40, 66],
  },
  LATE: {
    width: 345, height: 402, center: 173, top: 416, shadow: 160, stand: 172,
    house: [-134, FLOOR_DECOR_Y, 1.45], mushroom: [130, FLOOR_DECOR_Y, 1.45], ribbon: [0, -236, 1.6],
    collar: { x: 138, y: -96, sag: 16 }, bell: 1.1, lights: { x: 134, y: -182, sag: 14 }, bulb: 1.05, bulbs: [-91, -65, -39, -13, 13, 39, 65, 91],
  },
}

const ropePath = ({ x, y, sag }: Rope) => `M${-x} ${y}Q0 ${y + sag * 2} ${x} ${y}`
const ropeY = ({ x, y, sag }: Rope, at: number) => y + sag * (1 - (at / x) ** 2)

const Ribbon = () => (
  <g>
    <path d="M-4 4L-18 27Q-10 24-6 31L3 6z" fill="#dc5a70" />
    <path d="M4 4L18 27Q10 24 6 31L-3 6z" fill="#dc5a70" />
    {[-1, 1].map((side) => (
      <g key={side} transform={`scale(${side} 1)`}>
        <path d="M0 0C8-16 27-19 30-8S17 13 0 3z" fill="#f3808f" />
        <path d="M7-1Q15-8 23-8" fill="none" stroke="#d9566d" strokeWidth="1.8" strokeLinecap="round" />
      </g>
    ))}
    <rect x="-6.5" y="-6.5" width="13" height="14" rx="5.5" fill="#e8647a" />
  </g>
)

const Mushroom = () => (
  <g>
    <path d="M13-15c1 8-1 15 0 15h8c1 0-1-7 0-15z" fill="#fae5c3" />
    <path d="M7-11C7-22 12-24 17-24S27-22 27-11C23-8 11-8 7-11z" fill="#f2924a" />
    <circle cx="20" cy="-18.8" r="1.8" fill="#fff7ee" />
    <circle cx="22.3" cy="-13.8" r="1.2" fill="#fff7ee" />
    <path d="M-10-23C-9-11-13 0-10 0H4C7 0 3-11 4-23z" fill="#fae5c3" />
    <path d="M-23-17C-23-36-13-40-3-40S17-36 17-17C9-12-15-12-23-17z" fill="#ec6152" />
    {[[-13, -25.5, 3.3], [-2, -33, 3], [7.4, -27, 2.9], [-0.6, -22.4, 1.9]].map(([x, y, r]) => (
      <circle key={x} cx={x} cy={y} r={r} fill="#fff7ee" />
    ))}
  </g>
)

const House = () => (
  <g>
    <path d="M-18-27L0-42L18-27V-2Q18 0 16 0H-16Q-18 0-18-2z" fill="#fde0b2" />
    <path d="M8-52h8v18l-8-7z" fill="#a4573f" />
    <ellipse cx="12" cy="-52" rx="5" ry="2" fill="#c0705a" />
    <path d="M-24-24.500Q-26.5-26.5-24-29L-3-47Q0-49.5 3-47L24-29Q26.5-26.5 24-24.500Q22-22.5 19.5-24.500L0-41L-19.5-24.500Q-22-22.5-24-24.500z" fill="#c9674d" />
    <path d="M-6 0V-11a6 6 0 0 1 12 0V0z" fill="#8d5b3f" />
    <path d="M-4 0V-11a4 4 0 0 1 8 0V0z" fill="#a87050" />
    <circle cx="2.3" cy="-6" r="1" fill="#ffd56a" />
    {[-15.5, 8.5].map((x) => <rect key={x} x={x} y="-20" width="7" height="7.5" rx="2.5" fill="#ffc95e" stroke="#d69a5c" strokeWidth="1.2" />)}
  </g>
)

// 방울의 가운데가 (0, 0)이고, 목줄은 줄의 자리(rope)에 따로 그려요
const Bell = ({ rope, scale }: { rope: Rope; scale: number }) => (
  <g>
    <path d={ropePath(rope)} fill="none" stroke="#d9605a" strokeWidth={5.5 * scale} strokeLinecap="round" />
    <g transform={`translate(0 ${rope.y + rope.sag + 10 * scale}) scale(${scale})`}>
      <ellipse rx="15" ry="14.5" fill="#f4bd4a" />
      <ellipse cx="-6.5" cy="-7.5" rx="3.6" ry="2.4" fill="#fff3cc" transform="rotate(-35 -6.5 -7.5)" />
      <path d="M-13.5-2Q0 4 13.5-2M0 7V13" fill="none" stroke="#b97a22" strokeWidth="2.1" strokeLinecap="round" />
      <circle cy="5" r="2.8" fill="#8a5a1c" />
    </g>
  </g>
)

const BULB_COLORS = ['#ffd25e', '#ff9aa8', '#8fd0f5', '#b7e07a']

const Lights = ({ rope, scale, bulbs }: { rope: Rope; scale: number; bulbs: number[] }) => (
  <g>
    <path d={ropePath(rope)} fill="none" stroke="#6d6248" strokeWidth={2.2 * scale} strokeLinecap="round" />
    {bulbs.map((x, i) => {
      const color = BULB_COLORS[i % BULB_COLORS.length]
      return (
        <g key={x} transform={`translate(${x} ${ropeY(rope, x)}) scale(${scale})`}>
          {[15, 13.5, 12, 10.5, 9, 7.5].map((r) => <circle key={r} cy="9.5" r={r} fill={color} opacity=".1" />)}
          <rect x="-2.5" y="0" width="5" height="4.5" rx="1.5" fill="#6d6248" />
          <ellipse cy="9.5" rx="5" ry="6.5" fill={color} />
          <ellipse cx="-1.6" cy="7.3" rx="1.1" ry="1.6" fill="#fffbe6" opacity=".9" />
        </g>
      )
    })}
  </g>
)

const Stand = ({ radius: r }: { radius: number }) => {
  const depth = r * 0.13
  return (
    <g>
      <path d={`M${-r * 0.68} 8l-5 ${depth + 9}M${r * 0.68} 8l5 ${depth + 9}`} stroke="#99694a" strokeWidth={5 + r * 0.04} strokeLinecap="round" />
      <ellipse cy="6" rx={r} ry={depth} fill="#a87450" />
      <ellipse cy="0" rx={r} ry={depth} fill="#d39d6d" />
      <path
        d={`M${-r * 0.85} 2Q0 ${depth + 4} ${r * 0.85} 2M${-r * 0.5} ${depth * 0.75}Q0 ${depth + 1} ${r * 0.5} ${depth * 0.75}`}
        fill="none" stroke="#b27c50" strokeWidth="1.5" opacity=".7"
      />
    </g>
  )
}

const place = ([x, y, scale]: Spot) => `translate(${x} ${y}) scale(${scale})`

// 여러 개를 함께 달아도 얼굴을 가리지 않게 자리를 나눠요. 받침은 캐릭터보다 뒤에 그려요.
const IN_FRONT: [AccessoryItem, (layout: Layout) => ReactNode][] = [
  ['LIGHTS', ({ lights, bulb, bulbs }) => <Lights rope={lights} scale={bulb} bulbs={bulbs} />],
  ['BELL', ({ collar, bell }) => <Bell rope={collar} scale={bell} />],
  ['RIBBON', ({ ribbon }) => <g transform={place(ribbon)}><Ribbon /></g>],
  ['HOUSE', ({ house }) => <g transform={place(house)}><House /></g>],
  ['MUSHROOM', ({ mushroom }) => <g transform={place(mushroom)}><Mushroom /></g>],
]

type Props = {
  stage: KokedamaStage
  color: KokedamaColor
  accessories: AccessoryItem[]
  label: string // 화면 읽기 도구가 읽을 설명
}

function Kokedama({ stage, color, accessories, label }: Props) {
  const layout = LAYOUTS[stage]
  const onStand = accessories.includes('WOOD_STAND')
  return (
    <svg viewBox={`-190 ${-layout.top} 380 ${layout.top + 46}`} role="img" aria-label={label}>
      {onStand ? <Stand radius={layout.stand} /> : <ellipse cy="-2" rx={layout.shadow} ry={layout.shadow * 0.12} fill="#4c5a3c" opacity=".18" />}
      <image
        href={PICTURES[`./assets/kokedama/${stage}-${color}.webp`.toLowerCase()]}
        x={-layout.center} y={7 - layout.height} width={layout.width} height={layout.height}
      />
      {IN_FRONT.filter(([item]) => accessories.includes(item)).map(([item, draw]) => <g key={item}>{draw(layout)}</g>)}
    </svg>
  )
}

// 상점과 보관함 목록에 넣는 액세서리 하나의 그림. 옆에 이름이 있으니 장식으로만 둬요.
const SAMPLE_ROPE: Rope = { x: 27, y: -14, sag: 9 }
const SAMPLES: Record<AccessoryItem, ReactNode> = {
  RIBBON: <g transform="translate(0 -6)"><Ribbon /></g>,
  WOOD_STAND: <g transform="translate(0 -6) scale(.66)"><Stand radius={48} /></g>,
  MUSHROOM: <g transform="translate(-2 22) scale(1.1)"><Mushroom /></g>,
  BELL: <Bell rope={SAMPLE_ROPE} scale={1} />,
  LIGHTS: <Lights rope={SAMPLE_ROPE} scale={0.85} bulbs={[-18, 0, 18]} />,
  HOUSE: <g transform="translate(0 26)"><House /></g>,
}

export function AccessoryPicture({ item }: { item: AccessoryItem }) {
  return <svg viewBox="-34 -34 68 68" aria-hidden="true">{SAMPLES[item]}</svg>
}

export default Kokedama
