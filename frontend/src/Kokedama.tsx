import type { KokedamaHealth } from './kokedamaHealth'
import { useEffect, useId, useRef, type CSSProperties, type ReactNode } from 'react'
import { BESIDE, FURNITURE, GLASSES } from './kokedamaNames'
import type { AccessoryItem, Flower, KokedamaColor, KokedamaStage } from './types'

const PICTURES = import.meta.glob<string>('./assets/kokedama/*.webp', { eager: true, query: '?url', import: 'default' })
const FLOWERS = import.meta.glob<string>('./assets/flowers/*.webp', { eager: true, query: '?url', import: 'default' })

const GOODS = import.meta.glob<string>('./assets/goods/*.webp', { eager: true, query: '?url&no-inline', import: 'default' })

// 캐릭터 바닥 중앙이 원점이다. 안경은 두 눈 사이, 나머지 장식은 바닥 중앙에 맞춘다.
const GLASSES_FRAME = { x: -310, y: -300, width: 620, height: 420 }
const GOODS_FRAME = { x: -120, y: -205, width: 240, height: 225 }
// 원본 장식 그림에서 잰 높이로, 값이 없으면 받침 높이를 쓴다.
const SEATS: Partial<Record<AccessoryItem, number>> = {
  STUMP_POT: 72, TEA_BOWL: 84, BASKET: 80, ROCK_POT: 88, TEACUP: 86, WOODEN_BOX: 92, WATERING_POT: 92,
  STONE_POT: 100, FISHBOWL: 122, MUSHROOM_POT: 96, CAT_POT: 104, GLASS_BALL: 130, CAULDRON: 88,
  RIBBON_POT: 86, STAR_ROCK: 104, STAR_BARREL: 104,
}
const STAND_SEAT = 64
const STAND_SIZE = 0.8
const SEATED = 0.8

type Spot = [x: number, y: number, scale: number]
type Collar = { x: number; y: number; sag: number }
// 전구 위치는 줄의 양 끝을 0과 1로 삼는다. 줄이 튀어나오지 않도록 양 끝을 몸 안에 둔다.
type Point = [x: number, y: number]
type Rope = { from: Point; bend: Point; to: Point; bulbs: number[]; behindHand?: boolean }
type Layout = {
  width: number; height: number; center: number
  top: number // 단계별 성장 차이가 보이도록 위쪽 여백을 포함해 배율을 맞춘다.
  shadow: number
  base: number
  beside: [x: number, scale: number]
  face: Spot; ribbon: Spot
  head: number; flower: number
  body: string // 꽃을 교체할 때 원본의 나무와 새싹을 제외하는 윤곽
  collar: Collar; bell: number; lights: Rope[]; bulb: number
  hand?: string // 전구 줄 앞에 손을 다시 그릴 때 쓰는 윤곽
}

const LAYOUTS: Record<KokedamaStage, Layout> = {
  EARLY: {
    width: 160, height: 165, center: 79, top: 180, shadow: 63, base: 1.05,
    beside: [78, 0.42], face: [0, -55, 0.196], ribbon: [0, -107, 0.75],
    head: -111, flower: 0.66,
    body: 'M-67 12L-67 -58.5L-61 -58.5L-60 -72.8L-56.5 -78.5L-52.5 -80.8L-52 -79.5L-51.5 -87.3L-48 -92.5L-44.5 -94.5L-39.5 -95.8L-37 -100.5L-32.5 -103.5L-30.5 -104L-25.5 -103.5L-22.5 -107L-18 -109.3L-14.5 -109.3L-10.5 -108.3L-7.5 -111L-4.5 -112.5L-4 -110.5L-2.5 -110L-0.5 -110L0.5 -110.8L1 -110L2.5 -111L3 -112.5L5.5 -111.3L8 -108.8L13 -110.3L18.5 -110L21.5 -108.5L25.5 -104L31 -104.3L35.5 -102L38.5 -98.3L40 -94.3L45.5 -93.3L49.5 -89.8L50.5 -87.8L51 -81L54.5 -79L58 -74L58.5 -63.5L60 -60.8L66 -60.8V12Z',
    collar: { x: 20, y: -31, sag: 5 }, bell: 0.6, bulb: 0.55,
    lights: [
      { from: [-47, -88], bend: [0, -62], to: [46, -88], bulbs: [0.14, 0.38, 0.62, 0.86] },
      { from: [-48, -34], bend: [0, -20], to: [48, -34], bulbs: [0.12, 0.27, 0.5, 0.73, 0.88] },
    ],
  },
  MIDDLE: {
    width: 255, height: 296, center: 128, top: 312, shadow: 106, base: 1.67,
    beside: [122, 0.55], face: [-0.8, -94, 0.318], ribbon: [0, -180, 1.2],
    head: -180.5, flower: 1,
    body: 'M-119 12L-119 -76L-113 -76L-110.5 -81.8L-108 -85L-98 -93.3L-97.5 -109.5L-96.5 -112.8L-93.5 -117.5L-89 -121.5L-88.5 -131L-86 -135.5L-82.5 -138.5L-76 -141L-75.5 -148.5L-74 -151.3L-71.5 -153.8L-66.5 -156.3L-59 -156.5L-57.5 -161.5L-53.5 -165.8L-48.5 -167.5L-44 -166.8L-41 -173.3L-37.5 -176.3L-31.5 -178.3L-28 -178.3L-21.5 -176.3L-17.5 -180.8L-12.5 -183L-7 -182L-6 -180.3L0.5 -180.3L4 -178.8L5 -179.3L5.5 -181.3L10.5 -181.8L14.5 -180L18.5 -175.3L26 -178.5L31.5 -178.3L34.5 -176.8L37 -174.3L39.5 -168.5L44.5 -170.3L48.5 -170.3L54 -167.8L57.5 -163.3L58.5 -156.8L65.5 -156L69.5 -153.8L73 -149L73.5 -142L78 -141.3L81.5 -139.5L86.5 -134.5L87.5 -132.3L88 -119.5L93 -117L95.5 -112.5L96 -96L105 -90L109.5 -85.8L111.5 -83L113.5 -78L119.5 -78V12Z',
    collar: { x: 34, y: -62, sag: 6 }, bell: 0.9, bulb: 0.85,
    lights: [
      { from: [-72, -147], bend: [0, -123], to: [71, -147], bulbs: [0.12, 0.27, 0.42, 0.58, 0.73, 0.88] },
      { from: [-87, -59], bend: [3, -48], to: [92, -82], bulbs: [0.1, 0.21, 0.32, 0.5, 0.75, 0.84, 0.93] },
      { from: [-73, -38], bend: [0, -17], to: [73, -38], bulbs: [0.15, 0.29, 0.43, 0.57, 0.71, 0.85] },
    ],
  },
  LATE: {
    width: 345, height: 402, center: 173, top: 416, shadow: 160, base: 2.25,
    beside: [160, 0.68], face: [-0.9, -133.5, 0.39], ribbon: [0, -236, 1.6],
    head: -240, flower: 1.28,
    body: 'M-155 12L-155 -114.8L-149 -114.8L-147.5 -117.8L-147 -130.5L-146 -133.3L-143.5 -136.8L-143 -149.5L-140.5 -153.8L-135 -158L-134.5 -165.3L-131.5 -170.8L-126.5 -174.3L-124 -175L-123.5 -173.8L-123 -181.3L-121.5 -184.5L-118.5 -188L-114 -190.8L-107.5 -192L-105 -197.3L-102 -200L-99.5 -201.3L-93 -202.5L-92.5 -207.5L-90.5 -212.5L-88 -215.5L-84 -218.5L-77.5 -221L-66.5 -220.8L-63.5 -226.8L-60 -230.3L-56 -232.3L-54.5 -232.5L-54 -231.3L-53 -231.3L-47.5 -233.3L-46.5 -236L-45.5 -235.3L-43.5 -236L-38 -235.3L-33 -233L-28 -238L-24 -240.3L-18.5 -242.3L-10 -242L-9 -242.8L-8 -240L-3.5 -238.8L3.5 -234.3L7 -236L8 -238.8L13 -241.3L16.5 -242.3L24 -242.3L31 -239.5L37.5 -232.5L42 -235.3L45 -235.5L46 -233L47 -232.8L50 -232.8L54 -231.5L54.5 -233.3L59 -232.3L65 -228.8L68 -225.3L70 -221.5L71.5 -216.3L79.5 -217L85 -215.3L90 -212L93.5 -207.3L95 -200.8L100.5 -198.5L102.5 -196.5L104.5 -190.8L111 -189.8L115.5 -187.3L118.5 -184.5L120.5 -181L121 -172.8L123.5 -172.3L128.5 -169L130.5 -165.5L131 -159.3L136 -156.3L138.5 -153.3L140.5 -149L141 -138.8L142.5 -137.5L145.5 -132.3L146 -118.5L147.5 -114L153.5 -114V12Z',
    collar: { x: 46, y: -90, sag: 7 }, bell: 1.1, bulb: 1.05,
    lights: [
      { from: [-121, -181], bend: [0, -156], to: [118, -181], bulbs: [0.13, 0.24, 0.35, 0.45, 0.55, 0.65, 0.76, 0.87] },
      { from: [-137, -93], bend: [0, -64], to: [137, -126], bulbs: [0.11, 0.21, 0.31, 0.5, 0.74, 0.82, 0.9] },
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

// 노란 몸에서도 방울이 구분되도록 갈색 테두리를 둔다.
const BELL_OUTLINE = '#7d4a2c'

const Bell = ({ collar: { x, y, sag }, scale }: { collar: Collar; scale: number }) => (
  <g>
    <path
      d={`M${-x} ${y}Q0 ${y + sag * 2} ${x} ${y}`}
      fill="none" stroke="#d9605a" strokeWidth={13 * scale} strokeLinecap="round"
    />
    <g transform={`translate(0 ${y + sag + 12 * scale}) scale(${scale})`}>
      <ellipse rx="15" ry="14.5" fill="#f4bd4a" stroke={BELL_OUTLINE} strokeWidth="1.2" />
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
      const color = BULB_COLORS[i % BULB_COLORS.length]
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

const Goods = ({ item, side = '' }: { item: AccessoryItem; side?: '' | '-back' | '-front' }) => {
  const href = GOODS[`./assets/goods/${item.toLowerCase().replaceAll('_', '-')}${side}.webp`]
  return href ? <image href={href} {...(GLASSES.includes(item) ? GLASSES_FRAME : GOODS_FRAME)} /> : null
}

const place = ([x, y, scale]: Spot) => `translate(${x} ${y}) scale(${scale})`

// 장식을 함께 달아도 얼굴을 가리지 않도록 위치를 나눈다.
const IN_FRONT: [AccessoryItem, (layout: Layout) => ReactNode][] = [
  ['LIGHTS', ({ lights, bulb }) => lights.filter((rope) => !rope.behindHand).map((rope, i) => <Lights key={i} rope={rope} scale={bulb} />)],
  ['BELL', ({ collar, bell }) => <Bell collar={collar} scale={bell} />],
  ['RIBBON', ({ ribbon }) => <g transform={place(ribbon)}><Ribbon /></g>],
]

// 숫자는 연속으로 누른 횟수다. 홀짝에 따라 흔들기 시작하는 방향을 바꾼다.
type Rocking = 'idle' | 'wake' | number

export type Care = 'flex' | 'dip' | 'squeeze'

type Props = {
  stage: KokedamaStage
  color: KokedamaColor
  accessories: AccessoryItem[]
  flower?: Flower
  label: string
  fit?: string
  health?: KokedamaHealth
  sleeping?: boolean
  care?: Care
  rocking?: Rocking
}

// 꽃 원본에서 중기 몸 너비는 900, 머리 꼭대기는 (570, 643)이다.
const flowerScale = (layout: Layout) => (LAYOUTS.MIDDLE.width / 900) * layout.flower
const flowerPicture = (flower: Flower, side: 'back' | 'front', layout: Layout) => {
  const { head } = layout
  const k = flowerScale(layout)
  return <image href={FLOWERS[`./assets/flowers/${flower.toLowerCase()}-${side}.webp`]} x={-570 * k} y={head - 643 * k} width={1140 * k} height={960 * k} />
}

function RockingGroup({ layout, seated, motion, children }: {
  layout: Layout; seated: boolean; motion: Rocking; children: ReactNode
}) {
  const pose = useRef({ angle: 0, hop: 0 })
  const ref = useRef<SVGGElement>(null)
  useEffect(() => {
    const group = ref.current!
    const reduced = window.matchMedia('(prefers-reduced-motion: reduce)')
    // 후기에는 가지가 화면 양쪽에 가까워 기울기를 줄인다.
    const amplitude = (layout === LAYOUTS.LATE ? 6 : 10) * (seated ? 0.52 : 1)
    const radius = -layout.face[1]
    const initial = pose.current
    const direction = typeof motion === 'number' ? (motion % 2 ? 1 : -1) : 0
    const height = motion === 'wake' ? 24 : motion === 'idle' ? 0 : 12
    let frame: number
    let start: number | undefined
    function tick(now: number) {
      start ??= now
      const t = (now - start) / 1000
      // 속도 2.65 + 0.22 sin(0.23t)를 적분해 프레임 간격과 무관하게 흔든다.
      const phase = 2.65 * t + (0.22 / 0.23) * (1 - Math.cos(0.23 * t))
      const sway = Math.sin(phase) * (0.91 + Math.sin(t * 0.41) * 0.09)
        + Math.sin(phase * 0.53 + 1.4) * 0.09 + Math.sin(phase * 1.71 + 0.6) * 0.025
      const blend = Math.exp(-4.5 * t)
      const idle = amplitude * sway * (direction ? 1 - Math.exp(-1.8 * t) : 1)
      const nudge = amplitude * direction * Math.sin(11 * t) * Math.exp(-1.7 * t)
      const angle = motion === 'wake' ? 0
        : initial.angle * blend + idle * (1 - blend) + nudge
      const radians = angle * Math.PI / 180
      // 기울어진 쪽 발이 선반에 닿도록 몸을 들어 올린다.
      const roll = radius * 0.5 * Math.sin(radians)
      const lift = seated ? 0 : Math.abs(roll) - radius * (1 - Math.cos(radians))
      const progress = Math.min(t / 0.42, 1)
      const hop = (1 - progress) * (initial.hop + 4 * progress * height * (seated ? 0.35 : 1))
      pose.current = { angle, hop }
      group.setAttribute('transform', `translate(${roll} ${-lift - hop}) rotate(${angle} 0 ${-radius})`)
      if (motion !== 'wake' || progress < 1) frame = window.requestAnimationFrame(tick)
    }
    function syncMotion() {
      if (reduced.matches) {
        window.cancelAnimationFrame(frame)
        group.removeAttribute('transform')
      } else {
        start = undefined
        frame = window.requestAnimationFrame(tick)
      }
    }
    syncMotion()
    reduced.addEventListener('change', syncMotion)
    return () => {
      reduced.removeEventListener('change', syncMotion)
      window.cancelAnimationFrame(frame)
    }
  }, [layout, seated, motion])
  return <g ref={ref}>{children}</g>
}

function FlexArms({ radius, texture }: { radius: number; texture: string }) {
  return [-1, 1].map(side => (
    <g key={side} transform={`translate(${side * radius * 1.04} ${-radius}) scale(${side * radius / 80} ${radius / 80})`}>
      <g className="moss-arm" fill={texture} stroke="#38251d" strokeOpacity=".24" strokeWidth="2">
        <path d="M-12 -9 H8 C14 -9 14 -22 24 -22 S34 -9 36 -9 Q44 -12 34 -22 C25 -34 45 -43 52 -28 Q63 9 43 11 H-12Z" />
        <path d="M17 -14 Q23 -21 29 -14" fill="none" stroke="white" strokeOpacity=".45" strokeLinecap="round" />
      </g>
    </g>
  ))
}

function SqueezeWater() {
  return (
    <g className="moss-runoff">
      <ellipse cy="2" rx="83" ry="12" fill="#78cfe2" fillOpacity=".48" stroke="#428ea7" />
      {[[-48, 520], [12, 590], [44, 710], [-20, 800], [29, 1390], [-31, 1470], [4, 1620]].map(([x, delay]) => (
        <g key={x} transform={`translate(${x} 0)`}>
          <g className="moss-drip" style={{ animationDelay: `${delay}ms` }}>
            <path fill="#60c4e2" stroke="#367d99" strokeWidth="1.5" d="M0 -17 C-2 -10 -8 -6 -8 0 A8 8 0 1 0 8 0 C8 -6 2 -10 0 -17Z" />
            <ellipse cx="-3" cy="-2" rx="2" ry="3" fill="white" />
          </g>
          <ellipse className="moss-ripple" style={{ animationDelay: `${delay + 370}ms` }} rx="21" ry="5" fill="none" stroke="white" strokeWidth="2" />
        </g>
      ))}
    </g>
  )
}

function Basin() {
  const water = useId()
  const glass = useId()
  const bounds = useId()
  return (
    <g className="moss-basin" aria-hidden="true">
      <defs>
        <linearGradient id={water} x2="0" y2="1">
          <stop stopColor="#89f0ff" stopOpacity=".19" />
          <stop offset=".32" stopColor="#31b8e2" stopOpacity=".40" />
          <stop offset="1" stopColor="#247da9" stopOpacity=".64" />
        </linearGradient>
        <linearGradient id={glass}>
          <stop stopColor="#fff" stopOpacity=".65" />
          <stop offset=".09" stopColor="#e3ffff" stopOpacity=".08" />
          <stop offset=".88" stopColor="#fff" stopOpacity=".04" />
          <stop offset="1" stopColor="#f3ffff" stopOpacity=".56" />
        </linearGradient>
        <clipPath id={bounds}><rect x="-166" y="-180" width="332" height="650" /></clipPath>
      </defs>
      <g clipPath={`url(#${bounds})`}>
        <g className="moss-tide">
          <path d="M-360 -157 q45 -9 90 0 t90 0 t90 0 t90 0 t90 0 t90 0 t90 0 t90 0 v620 h-720Z" fill={`url(#${water})`} />
          <path d="M-360 -157 q45 -9 90 0 t90 0 t90 0 t90 0 t90 0 t90 0 t90 0 t90 0" fill="none" stroke="#eaffff" strokeWidth="3" />
        </g>
        <path d="M-166 -160 Q-98 -170 -20 -159 T166 -162 V-154 Q76 -145 -20 -155 T-166 -152Z" fill="#bffffc" opacity=".38" />
        {[-137, -96, 114, 140, -112, 86, -63, 127, 57].map((x, i) => (
          <g key={x} transform={`translate(${x} -25)`}>
            <g className="moss-bubble" style={{ animationDelay: `${740 + i * 180}ms` }}>
              <circle r={4 + i % 4} fill="#bcf5ff" fillOpacity=".22" stroke="white" strokeWidth="1.3" />
              <circle cx="-1.5" cy="-2" r="1.2" fill="white" />
            </g>
          </g>
        ))}
      </g>
      <path d="M-168 460 V-178 H168 V460" fill={`url(#${glass})`} stroke="#568e9d" strokeWidth="2" />
      <rect x="-172" y="-184" width="344" height="9" rx="4.5" fill="#dcfcff" fillOpacity=".55" stroke="#6497a2" strokeWidth="1.5" />
      <path d="M-162 -181 H159 M-157 -163 V-105 M-157 -94 V-83 M156 -139 V-43" stroke="white" opacity=".82" strokeWidth="3" strokeLinecap="round" />
    </g>
  )
}

function Kokedama({ stage, color, accessories, flower, label, fit, sleeping, rocking, care, health }: Props) {
  const layout = LAYOUTS[stage]
  const handId = useId()
  const bodyId = useId()
  const picture = {
    href: PICTURES[sleeping ? './assets/kokedama/resting.webp' : `./assets/kokedama/${stage}-${color}.webp`.toLowerCase()],
    x: -layout.center, y: 7 - layout.height, width: layout.width, height: layout.height,
  }
  const glasses = accessories.find((item) => GLASSES.includes(item))
  const base = care === 'squeeze' ? undefined : accessories.find((item) => FURNITURE.includes(item))
  const beside = accessories.filter((item) => BESIDE.includes(item))
  const pot = base !== undefined && base in SEATS
  const baseSize = layout.base * (pot ? 1 : STAND_SIZE)
  const lift = base === undefined ? 0 : ((SEATS[base] ?? STAND_SEAT) - (pot ? 15 : 3)) * baseSize
  const size = base === undefined ? 1 : SEATED
  const besideX = base === undefined ? layout.beside[0] : 100 * baseSize * SEATED + 12
  // 키 큰 꽃이 잘리지 않도록 위쪽 여백을 늘린다.
  const bodyTop = flower ? Math.max(layout.top, Math.ceil(600 * flowerScale(layout) - layout.head)) : layout.top
  const top = Math.ceil((bodyTop + lift) * size)
  const half = Math.max(190, beside.length > 0 ? Math.ceil(besideX + 105 * layout.beside[1]) : 0)
  const baseClass = care === 'dip' ? 'moss-dip-base' : undefined
  const shadow = base === undefined ? layout.shadow : 95 * baseSize
  // 창가에서는 그림 하단이 선반에 닿아야 한다.
  const below = fit ? 20 : 46
  const tint = useId()
  const patches = useId()
  const weeklyColor = health?.tone === 'stressed' ? 'purple' : 'green'
  const weeklyPicture = sleeping ? picture.href : PICTURES[`./assets/kokedama/${stage.toLowerCase()}-${weeklyColor}.webp`]
  const filter = sleeping
    ? { dry: undefined, balanced: 'hue-rotate(65deg)', stressed: 'hue-rotate(235deg)' }[health?.tone ?? 'dry']
    : health?.tone === 'dry' ? 'sepia(1) saturate(1.8) brightness(.78)' : undefined
  // 윗부분에는 직접 고른 색을 남기고, 장식에는 주간 색을 입히지 않는다.
  const moss = health ? (
    <g data-health={health.tone}>
      <image {...picture} />
      <image {...picture} href={weeklyPicture} mask={`url(#${tint})`} style={{ filter }} />
      {health.wilted && <image {...picture} clipPath={`url(#${patches})`} style={{ filter: 'grayscale(1) brightness(.73)' }} />}
    </g>
  ) : <image {...picture} />
  const textureId = useId()
  const texture = `url(#${textureId})`
  const [faceX, faceY, faceScale] = layout.face
  const eyeOffset = { EARLY: 20, MIDDLE: 32.5, LATE: 37.5 }[stage]
  const character = (
    <>
      {health && <defs>
        <linearGradient id={`${tint}-fade`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="white" stopOpacity="0" />
          <stop offset=".32" stopColor="white" />
        </linearGradient>
        <mask id={tint} maskUnits="userSpaceOnUse" x={picture.x} y={layout.head} width={layout.width} height={-layout.head + 10}>
          <rect x={picture.x} y={layout.head} width={layout.width} height={-layout.head + 10} fill={`url(#${tint}-fade)`} />
        </mask>
        <clipPath id={patches} transform={`scale(${-layout.head / 100})`}>
          <circle cx="-27" cy="-78" r="12" />
          <circle cx="-9" cy="-88" r="5" />
          <circle cx="30" cy="-24" r="10" />
          <circle cx="44" cy="-34" r="5" />
        </clipPath>
      </defs>}
      {flower ? (
        <>
          {flowerPicture(flower, 'back', layout)}
          <clipPath id={bodyId}><path d={layout.body} /></clipPath>
          <g clipPath={`url(#${bodyId})`}>{moss}</g>
          {flowerPicture(flower, 'front', layout)}
        </>
      ) : moss}
      {layout.hand && accessories.includes('LIGHTS') && (
        <>
          {layout.lights.filter((rope) => rope.behindHand).map((rope, i) => <Lights key={i} rope={rope} scale={layout.bulb} />)}
          <clipPath id={handId}><path d={layout.hand} /></clipPath>
          <g clipPath={`url(#${handId})`}>{moss}</g>
        </>
      )}
      {(care === 'flex' || care === 'dip') && (
        <>
          {/* 눈 사이의 이끼를 가져와 건강 상태에 따라 달라지는 몸 색을 그대로 쓴다. */}
          <defs>
            <pattern id={textureId} width="1" height="1" viewBox={`${-eyeOffset * .45} ${faceY - 6} ${eyeOffset * .9} 12`} preserveAspectRatio="none">
              <image {...picture} href={health ? weeklyPicture : picture.href} style={{ filter }} />
            </pattern>
          </defs>
          {[-1, 1].map(side => (
            <g className={care === 'dip' ? 'moss-relaxed-eyes' : 'moss-squint'} key={side} transform={`translate(${faceX + side * eyeOffset} ${faceY}) scale(${side * faceScale} ${faceScale})`}>
              <ellipse rx="44" ry="43" fill={texture} />
              <path d={care === 'dip' ? 'M-30 9 Q0 -31 30 9' : 'M32 -26 L-30 3 L30 19'} fill="none" stroke="#30251f" strokeWidth="17" strokeLinecap="round" strokeLinejoin="round" />
            </g>
          ))}
        </>
      )}
      {IN_FRONT.filter(([item]) => accessories.includes(item)).map(([item, draw]) => <g key={item}>{draw(layout)}</g>)}
      {glasses && <g transform={place(layout.face)}><Goods item={glasses} /></g>}
    </>
  )
  return (
    <svg viewBox={`${-half} ${-top} ${half * 2} ${top + below}`} preserveAspectRatio={fit} role="img" aria-label={label}>
      <g transform={`scale(${size})`}>
        <ellipse className={baseClass} cy="-2" rx={shadow} ry={shadow * 0.12} fill="#4c5a3c" opacity=".18" />
        {base && <g className={baseClass} transform={`scale(${baseSize})`}><Goods item={base} side={pot ? '-back' : ''} /></g>}
        <g transform={`translate(0 ${-lift})`}>
          {care ? (
            <g className={`moss-${care}`} style={{ '--squeeze-lift': `${layout.head * .28}px`, '--dip-depth': `${-layout.head * .18}px` } as CSSProperties}>
              {care === 'flex' && <FlexArms texture={texture} radius={-layout.head / 2} />}
              {care === 'dip' ? (
                <g className="moss-absorb">
                  {character}
                  <g transform={`scale(${-layout.head / 200})`} aria-hidden="true">
                    {[-1, 1].map(side => (
                      <g key={side} transform={`scale(${side} 1)`}>
                        <g className="moss-sip">
                          <path d="M80 -48 Q104 -63 107 -92" fill="none" stroke="#c5ffff" strokeWidth="4" strokeLinecap="round" />
                          <circle cx="99" cy="-103" r="4" fill="white" />
                        </g>
                      </g>
                    ))}
                  </g>
                </g>
              ) : character}
            </g>
          ) : rocking !== undefined ? <RockingGroup layout={layout} seated={pot} motion={rocking}>{character}</RockingGroup> : character}
        </g>
        {pot && <g className={baseClass} transform={`scale(${baseSize})`}><Goods item={base} side="-front" /></g>}
        {care === 'squeeze' && <g transform={`scale(${-layout.head / 200})`}><SqueezeWater /></g>}
      </g>
      {/* 상점에서 교체하는 마지막 옆 장식이 항상 오른쪽에 오도록 한다. */}
      {beside.slice(0, 2).map((item, i) => (
        <g key={item} transform={place([beside.length === 2 && i === 0 ? -besideX : besideX, 4, layout.beside[1]])}>
          <Goods item={item} />
        </g>
      ))}
      {care === 'dip' && (
        <g transform={`scale(${size}) translate(0 ${-lift}) scale(${-layout.head / 200})`}>
          <Basin />
        </g>
      )}
    </svg>
  )
}

export function RestingKokedama({ label }: { label: string }) {
  const { width, height, center, top, shadow } = LAYOUTS.EARLY
  return (
    <svg viewBox={`-190 ${-top} 380 ${top + 46}`} role="img" aria-label={label}>
      <g transform="scale(.78)">
        <ellipse cy="-2" rx={shadow} ry={shadow * 0.12} fill="#4c5a3c" opacity=".18" />
        <image href={PICTURES['./assets/kokedama/resting.webp']} x={-center} y={7 - height} width={width} height={height} />
      </g>
    </svg>
  )
}

const SAMPLES: Partial<Record<AccessoryItem, ReactNode>> = {
  RIBBON: <g transform="translate(0 -6)"><Ribbon /></g>,
  BELL: <Bell collar={{ x: 24, y: -15, sag: 8 }} scale={1} />,
  LIGHTS: <Lights rope={{ from: [-27, -14], bend: [0, 4], to: [27, -14], bulbs: [0.17, 0.5, 0.83] }} scale={0.85} />,
}

export function AccessoryPicture({ item }: { item: AccessoryItem }) {
  // 머리에 쓰는 고글은 다른 안경보다 아래로 내려야 중앙에 맞는다.
  const spot: Spot = item === 'GOGGLES' ? [0, 32, 0.13] : GLASSES.includes(item) ? [0, 2, 0.13] : [0, 26, 0.3]
  return <svg viewBox="-34 -34 68 68" aria-hidden="true">{SAMPLES[item] ?? <g transform={place(spot)}><Goods item={item} /></g>}</svg>
}

export default Kokedama
