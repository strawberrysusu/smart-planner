// 이끼풀(코케다마) 그림이에요. 캐릭터는 단계와 색마다 준비한 그림 파일이고, 액세서리는 그 위에 SVG로 그려요.
import { useId, type ReactNode } from 'react'
import type { AccessoryItem, KokedamaColor, KokedamaStage } from './types'

// 그림 파일 이름은 '단계-색.webp'예요. 화면에 보이는 그림만 내려받아요.
const PICTURES = import.meta.glob<string>('./assets/kokedama/*.webp', { eager: true, query: '?url', import: 'default' })

// 좌표는 캐릭터의 가운데가 x=0, 바닥이 y=0이에요. 위로 갈수록 y가 작아져요.
// 집과 버섯처럼 바닥에 놓는 장식은 모두 빨간 버섯의 밑인 y=0에 바닥을 맞춰요.
const FLOOR_DECOR_Y = 0

type Spot = [x: number, y: number, scale: number]
// 목줄: 양 끝의 x(좌우 대칭)와 y, 가운데로 처지는 깊이
type Collar = { x: number; y: number; sag: number }
// 전구 줄 한 바퀴: 두 끝과 그 사이를 휘게 하는 점, 전구를 달 자리(0은 왼쪽 끝, 1은 오른쪽 끝).
// 두 끝은 그 높이의 몸 가장자리보다 안쪽에 두어야 줄이 밖으로 튀어나오지 않아요.
type Point = [x: number, y: number]
// withBell은 방울과 함께 달 때의 모양이에요. 방울 줄 뒤로 선이 비치지 않게 양쪽 끝에서 멈춰요.
type Rope = { from: Point; bend: Point; to: Point; bulbs: number[]; behindHand?: boolean; firstColor?: number; withBell?: Rope[] }
type Layout = {
  width: number; height: number; center: number // 그림의 크기와, 그림 안에서 캐릭터 가운데의 x
  top: number // 위쪽에 남길 높이. 단계가 달라도 같은 비율로 그려서 자랄수록 커 보여요
  shadow: number; stand: number // 그림자와 받침의 반지름. 받침은 집과 버섯까지 올라갈 만큼 넓어요
  house: Spot; mushroom: Spot; ribbon: Spot
  collar: Collar; bell: number; lights: Rope[]; bulb: number
  hand?: string // 전구 줄을 쥔 손의 모양. 손 뒤로 지나가는 줄 위에 손을 한 번 더 그려요
}

const LAYOUTS: Record<KokedamaStage, Layout> = {
  EARLY: {
    width: 160, height: 165, center: 79, top: 180, shadow: 63, stand: 108,
    house: [-72, FLOOR_DECOR_Y, 1.1], mushroom: [67, FLOOR_DECOR_Y, 1.1], ribbon: [0, -107, 0.75],
    collar: { x: 20, y: -31, sag: 6 }, bell: 0.6, bulb: 0.55,
    lights: [
      { from: [-47, -88], bend: [0, -62], to: [46, -88], bulbs: [0.14, 0.38, 0.62, 0.86] },
      { from: [-48, -30], bend: [0, -8], to: [48, -30], bulbs: [0.17, 0.34, 0.5, 0.66, 0.83],
        withBell: [
          { from: [-48, -30], bend: [-34, -19], to: [-20, -30], bulbs: [0.42, 0.78] },
          { from: [20, -30], bend: [34, -19], to: [48, -30], bulbs: [0.22, 0.58], firstColor: 2 },
        ] },
    ],
  },
  MIDDLE: {
    width: 255, height: 296, center: 128, top: 312, shadow: 106, stand: 136,
    house: [-97, FLOOR_DECOR_Y, 1.3], mushroom: [92, FLOOR_DECOR_Y, 1.3], ribbon: [0, -180, 1.2],
    collar: { x: 34, y: -63, sag: 9 }, bell: 0.9, bulb: 0.85,
    lights: [
      { from: [-72, -147], bend: [0, -123], to: [71, -147], bulbs: [0.12, 0.27, 0.42, 0.58, 0.73, 0.88] },
      { from: [-87, -54], bend: [6, -44], to: [92, -77], bulbs: [0.1, 0.22, 0.34, 0.5, 0.66, 0.78, 0.9],
        withBell: [
          { from: [-87, -54], bend: [-58, -46], to: [-34, -62], bulbs: [0.26, 0.54, 0.82] },
          { from: [34, -62], bend: [64, -56], to: [92, -77], bulbs: [0.22, 0.52, 0.82], firstColor: 3 },
        ] },
      { from: [-73, -38], bend: [0, -17], to: [73, -38], bulbs: [0.15, 0.29, 0.43, 0.57, 0.71, 0.85] },
    ],
  },
  LATE: {
    width: 345, height: 402, center: 173, top: 416, shadow: 160, stand: 172,
    house: [-134, FLOOR_DECOR_Y, 1.45], mushroom: [130, FLOOR_DECOR_Y, 1.45], ribbon: [0, -236, 1.6],
    collar: { x: 46, y: -92, sag: 11 }, bell: 1.1, bulb: 1.05,
    lights: [
      { from: [-121, -181], bend: [0, -156], to: [118, -181], bulbs: [0.13, 0.24, 0.35, 0.45, 0.55, 0.65, 0.76, 0.87] },
      { from: [-137, -79], bend: [10, -71], to: [137, -124], bulbs: [0.11, 0.23, 0.35, 0.5, 0.65, 0.77, 0.89],
        withBell: [
          { from: [-137, -79], bend: [-85, -68], to: [-46, -91], bulbs: [0.18, 0.48, 0.78] },
          { from: [46, -91], bend: [95, -86], to: [137, -124], bulbs: [0.22, 0.52, 0.82], firstColor: 3 },
        ] },
      { from: [-75, -66], bend: [0, -42], to: [107, -37], bulbs: [0.27, 0.42, 0.57, 0.72, 0.87], behindHand: true },
    ],
    hand: 'M-117-90C-119-72-108-60-90-51S-50-41-48-57C-48-70-72-96-105-94z',
  },
}

const ropePath = ({ from, bend, to }: Rope) => `M${from}Q${bend} ${to}`
const onRope = ({ from, bend, to }: Rope, t: number) =>
  [0, 1].map((i) => (1 - t) ** 2 * from[i] + 2 * t * (1 - t) * bend[i] + t ** 2 * to[i])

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
    <path d="M-10-23C-9-11-13 0-10 0H4C7 0 3-11 4-23z" fill="#fae5c3" />
    <path d="M-23-17C-23-36-13-40-3-40S17-36 17-17C9-12-15-12-23-17z" fill="#ec6152" />
    <path d="M-23-17C-23-19-23-21-22-23C-13-17 7-17 16-23C17-21 17-19 17-17C9-12-15-12-23-17z" fill="#d84f43" />
    {[[-13, -25.5, 3.3], [-2, -33, 3], [7.4, -27, 2.9], [-0.6, -22.4, 1.9]].map(([x, y, r]) => (
      <circle key={x} cx={x} cy={y} r={r} fill="#fff7ee" />
    ))}
    {/* 작은 버섯은 큰 버섯 앞에 서 있어요 */}
    <path d="M13-15c1 8-1 15 0 15h8c1 0-1-7 0-15z" fill="#fae5c3" />
    <path d="M7-11C7-22 12-24 17-24S27-22 27-11C23-8 11-8 7-11z" fill="#f2924a" />
    <path d="M7-11C7-12 7-13.5 7.5-14.5C12-11.5 22-11.5 26.5-14.5C27-13.5 27-12 27-11C23-8 11-8 7-11z" fill="#dd7b36" />
    <circle cx="20" cy="-18.8" r="1.8" fill="#fff7ee" />
    <circle cx="22.3" cy="-13.8" r="1.2" fill="#fff7ee" />
  </g>
)

const House = () => (
  <g>
    <path d="M-18-27L0-42L18-27V-2Q18 0 16 0H-16Q-18 0-18-2z" fill="#fde0b2" />
    <path d="M-18-6H18V-2Q18 0 16 0H-16Q-18 0-18-2z" fill="#f3cd97" />
    <path d="M8-52h8v18l-8-7z" fill="#a4573f" />
    <ellipse cx="12" cy="-52" rx="5" ry="2" fill="#c0705a" />
    <path d="M-24-24.500Q-26.5-26.5-24-29L-3-47Q0-49.5 3-47L24-29Q26.5-26.5 24-24.500Q22-22.5 19.5-24.500L0-41L-19.5-24.500Q-22-22.5-24-24.500z" fill="#c9674d" />
    <path d="M-6 0V-11a6 6 0 0 1 12 0V0z" fill="#8d5b3f" />
    <path d="M-4 0V-11a4 4 0 0 1 8 0V0z" fill="#a87050" />
    <circle cx="2.3" cy="-6" r="1" fill="#ffd56a" />
    {[-15.5, 8.5].map((x) => <rect key={x} x={x} y="-20" width="7" height="7.5" rx="2.5" fill="#ffc95e" stroke="#d69a5c" strokeWidth="1.2" />)}
  </g>
)

// 목에 건 짧은 줄과 그 가운데에 매달린 방울. 줄은 끝까지 같은 굵기예요
const Bell = ({ collar: { x, y, sag }, scale }: { collar: Collar; scale: number }) => (
  <g>
    <path
      d={`M${-x} ${y}Q0 ${y + sag * 2} ${x} ${y}`}
      fill="none" stroke="#d9605a" strokeWidth={10 * scale} strokeLinecap="round"
    />
    <g transform={`translate(0 ${y + sag + 12 * scale}) scale(${scale})`}>
      <ellipse rx="15" ry="14.5" fill="#f4bd4a" />
      <ellipse cx="-6.5" cy="-7.5" rx="3.6" ry="2.4" fill="#fff3cc" transform="rotate(-35 -6.5 -7.5)" />
      <path d="M-13.5-2Q0 4 13.5-2M0 7V13" fill="none" stroke="#b97a22" strokeWidth="2.1" strokeLinecap="round" />
      <circle cy="5" r="2.8" fill="#8a5a1c" />
    </g>
  </g>
)

const BULB_COLORS = ['#ffd25e', '#ff9aa8', '#8fd0f5', '#b7e07a']

const Lights = ({ rope, scale }: { rope: Rope; scale: number }) => (
  <g>
    <path d={ropePath(rope)} fill="none" stroke="#6d6248" strokeWidth={2.2 * scale} strokeLinecap="round" />
    {rope.bulbs.map((t, i) => {
      const color = BULB_COLORS[((rope.firstColor ?? 0) + i) % BULB_COLORS.length]
      return (
        <g key={t} transform={`translate(${onRope(rope, t)}) scale(${scale})`}>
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
const IN_FRONT: [AccessoryItem, (layout: Layout, accessories: AccessoryItem[]) => ReactNode][] = [
  ['LIGHTS', ({ lights, bulb }, accessories) => lights.filter((rope) => !rope.behindHand)
    .flatMap((rope) => (accessories.includes('BELL') && rope.withBell) || [rope])
    .map((rope, i) => <Lights key={i} rope={rope} scale={bulb} />)],
  ['BELL', ({ collar, bell }) => <Bell collar={collar} scale={bell} />],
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
  const handId = useId()
  const picture = {
    href: PICTURES[`./assets/kokedama/${stage}-${color}.webp`.toLowerCase()],
    x: -layout.center, y: 7 - layout.height, width: layout.width, height: layout.height,
  }
  const onStand = accessories.includes('WOOD_STAND')
  return (
    <svg viewBox={`-190 ${-layout.top} 380 ${layout.top + 46}`} role="img" aria-label={label}>
      {onStand ? <Stand radius={layout.stand} /> : <ellipse cy="-2" rx={layout.shadow} ry={layout.shadow * 0.12} fill="#4c5a3c" opacity=".18" />}
      <image {...picture} />
      {layout.hand && accessories.includes('LIGHTS') && (
        <>
          {layout.lights.filter((rope) => rope.behindHand).map((rope, i) => <Lights key={i} rope={rope} scale={layout.bulb} />)}
          <clipPath id={handId}><path d={layout.hand} /></clipPath>
          <image {...picture} clipPath={`url(#${handId})`} />
        </>
      )}
      {IN_FRONT.filter(([item]) => accessories.includes(item)).map(([item, draw]) => <g key={item}>{draw(layout, accessories)}</g>)}
    </svg>
  )
}

// 상점과 보관함 목록에 넣는 액세서리 하나의 그림. 옆에 이름이 있으니 장식으로만 둬요.
const SAMPLES: Record<AccessoryItem, ReactNode> = {
  RIBBON: <g transform="translate(0 -6)"><Ribbon /></g>,
  WOOD_STAND: <g transform="translate(0 -6) scale(.66)"><Stand radius={48} /></g>,
  MUSHROOM: <g transform="translate(-2 22) scale(1.1)"><Mushroom /></g>,
  BELL: <Bell collar={{ x: 24, y: -15, sag: 8 }} scale={1} />,
  LIGHTS: <Lights rope={{ from: [-27, -14], bend: [0, 4], to: [27, -14], bulbs: [0.17, 0.5, 0.83] }} scale={0.85} />,
  HOUSE: <g transform="translate(0 26)"><House /></g>,
}

export function AccessoryPicture({ item }: { item: AccessoryItem }) {
  return <svg viewBox="-34 -34 68 68" aria-hidden="true">{SAMPLES[item]}</svg>
}

export default Kokedama
