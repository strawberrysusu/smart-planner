// 이끼풀(코케다마) 그림이에요. 캐릭터는 단계와 색마다 준비한 그림 파일이고, 머리 리본·방울·전구는 그 위에 SVG로 그려요.
// 안경과 옆에 놓는 장식, 받침, 화분은 assets/goods의 그림 파일이에요.
import { useId, type ReactNode } from 'react'
import { BESIDE, FURNITURE, GLASSES } from './kokedamaNames'
import type { AccessoryItem, Flower, KokedamaColor, KokedamaStage } from './types'

// 그림 파일 이름은 '단계-색.webp'이고, 잠든 이끼풀만 'resting.webp'예요. 화면에 보이는 그림만 내려받아요.
const PICTURES = import.meta.glob<string>('./assets/kokedama/*.webp', { eager: true, query: '?url', import: 'default' })
// 머리에 올리는 꽃은 몸 뒤에 놓는 그림과 앞에 놓는 그림이 한 쌍이에요.
const FLOWERS = import.meta.glob<string>('./assets/flowers/*.webp', { eager: true, query: '?url', import: 'default' })

// 화분은 이끼풀 뒤에 놓는 -back과 앞에 놓는 -front가 따로 있어요. 작은 그림도 코드 안에 넣지 않고 파일로 받아요.
const GOODS = import.meta.glob<string>('./assets/goods/*.webp', { eager: true, query: '?url&no-inline', import: 'default' })

// 좌표는 캐릭터의 가운데가 x=0, 바닥이 y=0이에요. 위로 갈수록 y가 작아져요.
// assets/goods 그림의 크기와 그 안의 기준점. 안경은 두 눈 사이, 나머지는 바닥의 가운데가 기준이에요.
const GLASSES_FRAME = { x: -310, y: -300, width: 620, height: 420 }
const GOODS_FRAME = { x: -120, y: -205, width: 240, height: 225 }
// 이끼풀이 앉는 높이(assets/goods 그림의 단위). 적지 않은 것은 받침의 높이예요.
const SEATS: Partial<Record<AccessoryItem, number>> = {
  STUMP_POT: 72, TEA_BOWL: 84, BASKET: 80, ROCK_POT: 88, TEACUP: 86, WOODEN_BOX: 92, WATERING_POT: 92,
  STONE_POT: 100, FISHBOWL: 122, MUSHROOM_POT: 96, CAT_POT: 104, GLASS_BALL: 130, CAULDRON: 88,
  RIBBON_POT: 86, STAR_ROCK: 104, STAR_BARREL: 104,
}
const STAND_SEAT = 64
// 받침과 접시는 화분보다 작게 그려요
const STAND_SIZE = 0.8
// 받침이나 화분에 앉으면 전체가 커져서 모두 이만큼 줄여 그려요
const SEATED = 0.8

type Spot = [x: number, y: number, scale: number]
// 목줄: 양 끝의 x(좌우 대칭)와 y, 가운데로 처지는 깊이
type Collar = { x: number; y: number; sag: number }
// 전구 줄 한 바퀴: 두 끝과 그 사이를 휘게 하는 점, 전구를 달 자리(0은 왼쪽 끝, 1은 오른쪽 끝).
// 두 끝은 그 높이의 몸 가장자리보다 안쪽에 두어야 줄이 밖으로 튀어나오지 않아요.
type Point = [x: number, y: number]
type Rope = { from: Point; bend: Point; to: Point; bulbs: number[]; behindHand?: boolean }
type Layout = {
  width: number; height: number; center: number // 그림의 크기와, 그림 안에서 캐릭터 가운데의 x
  top: number // 위쪽에 남길 높이. 단계가 달라도 같은 비율로 그려서 자랄수록 커 보여요
  shadow: number // 그림자의 반지름
  base: number // 받침과 화분의 크기
  beside: [x: number, scale: number] // 옆에 놓는 장식의 자리(오른쪽 기준)와 크기
  face: Spot; ribbon: Spot // 안경을 씌울 두 눈 사이와 머리 리본
  head: number; flower: number // 꽃을 올릴 머리 꼭대기의 y와 꽃의 크기
  body: string // 원래 그림에서 나무와 새싹을 뺀 몸만의 모양. 꽃을 올릴 때만 써요
  collar: Collar; bell: number; lights: Rope[]; bulb: number
  hand?: string // 전구 줄을 쥔 손의 모양. 손 뒤로 지나가는 줄 위에 손을 한 번 더 그려요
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

// 노란 이끼풀에서도 방울이 또렷하게 보이게 두르는 얇은 갈색 테두리
const BELL_OUTLINE = '#7d4a2c'

// 목에 건 짧은 줄과 그 가운데에 매달린 방울. 줄이 굵어서 그 뒤로 지나가는 전구 줄이 가려져요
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

// 여러 개를 함께 달아도 얼굴을 가리지 않게 자리를 나눠요.
const IN_FRONT: [AccessoryItem, (layout: Layout) => ReactNode][] = [
  ['LIGHTS', ({ lights, bulb }) => lights.filter((rope) => !rope.behindHand).map((rope, i) => <Lights key={i} rope={rope} scale={bulb} />)],
  ['BELL', ({ collar, bell }) => <Bell collar={collar} scale={bell} />],
  ['RIBBON', ({ ribbon }) => <g transform={place(ribbon)}><Ribbon /></g>],
]

type Props = {
  stage: KokedamaStage
  color: KokedamaColor
  accessories: AccessoryItem[]
  flower?: Flower
  label: string // 화면 읽기 도구가 읽을 설명
  fit?: string // 창가 그림처럼 칸에 넣을 때 그림을 칸의 어디에 맞출지 (svg의 preserveAspectRatio)
  sleeping?: boolean // 이번 달에 아직 물을 주지 않아 잠든 모습. 초기 자리에 잠든 갈색 이끼풀 그림을 그려요
}

// 꽃 그림 한 장의 크기(1140×960)와 그 안에서 머리 꼭대기가 놓이는 자리(570, 643). 꽃 그림에서 중기 몸의 너비가 900이에요.
const flowerScale = (layout: Layout) => (LAYOUTS.MIDDLE.width / 900) * layout.flower
const flowerPicture = (flower: Flower, side: 'back' | 'front', layout: Layout) => {
  const { head } = layout
  const k = flowerScale(layout)
  return <image href={FLOWERS[`./assets/flowers/${flower.toLowerCase()}-${side}.webp`]} x={-570 * k} y={head - 643 * k} width={1140 * k} height={960 * k} />
}

function Kokedama({ stage, color, accessories, flower, label, fit, sleeping }: Props) {
  const layout = LAYOUTS[stage]
  const handId = useId()
  const bodyId = useId()
  const picture = {
    href: PICTURES[sleeping ? './assets/kokedama/resting.webp' : `./assets/kokedama/${stage}-${color}.webp`.toLowerCase()],
    x: -layout.center, y: 7 - layout.height, width: layout.width, height: layout.height,
  }
  const glasses = accessories.find((item) => GLASSES.includes(item))
  const base = accessories.find((item) => FURNITURE.includes(item))
  const beside = accessories.filter((item) => BESIDE.includes(item))
  const pot = base !== undefined && base in SEATS
  // 화분에는 이끼풀의 발이 잠길 만큼 안으로 넣고, 받침에는 윗면에 올려요
  const baseSize = layout.base * (pot ? 1 : STAND_SIZE)
  const lift = base === undefined ? 0 : ((SEATS[base] ?? STAND_SEAT) - (pot ? 15 : 3)) * baseSize
  const size = base === undefined ? 1 : SEATED
  const besideX = base === undefined ? layout.beside[0] : 100 * baseSize * SEATED + 12
  // 키가 큰 꽃은 원래 그림보다 높이 올라가서, 잘리지 않게 위쪽을 더 남겨요
  const bodyTop = flower ? Math.max(layout.top, Math.ceil(600 * flowerScale(layout) - layout.head)) : layout.top
  const top = Math.ceil((bodyTop + lift) * size)
  const half = Math.max(190, beside.length > 0 ? Math.ceil(besideX + 105 * layout.beside[1]) : 0)
  const shadow = base === undefined ? layout.shadow : 95 * baseSize
  // 창가에 놓을 때는 바닥 아래 여백을 줄여서, 칸의 아래쪽이 곧 바닥이 되게 해요
  const below = fit ? 20 : 46
  const character = (
    <>
      {flower ? (
        <>
          {flowerPicture(flower, 'back', layout)}
          <clipPath id={bodyId}><path d={layout.body} /></clipPath>
          <image {...picture} clipPath={`url(#${bodyId})`} />
          {flowerPicture(flower, 'front', layout)}
        </>
      ) : <image {...picture} />}
      {layout.hand && accessories.includes('LIGHTS') && (
        <>
          {layout.lights.filter((rope) => rope.behindHand).map((rope, i) => <Lights key={i} rope={rope} scale={layout.bulb} />)}
          <clipPath id={handId}><path d={layout.hand} /></clipPath>
          <image {...picture} clipPath={`url(#${handId})`} />
        </>
      )}
      {IN_FRONT.filter(([item]) => accessories.includes(item)).map(([item, draw]) => <g key={item}>{draw(layout)}</g>)}
      {glasses && <g transform={place(layout.face)}><Goods item={glasses} /></g>}
    </>
  )
  return (
    <svg viewBox={`${-half} ${-top} ${half * 2} ${top + below}`} preserveAspectRatio={fit} role="img" aria-label={label}>
      <g transform={`scale(${size})`}>
        <ellipse cy="-2" rx={shadow} ry={shadow * 0.12} fill="#4c5a3c" opacity=".18" />
        {base && <g transform={`scale(${baseSize})`}><Goods item={base} side={pot ? '-back' : ''} /></g>}
        <g transform={`translate(0 ${-lift})`}>{character}</g>
        {pot && <g transform={`scale(${baseSize})`}><Goods item={base} side="-front" /></g>}
      </g>
      {/* 하나면 오른쪽에, 둘이면 왼쪽과 오른쪽에 놓아요 */}
      {beside.slice(0, 2).map((item, i) => (
        <g key={item} transform={place([beside.length === 2 && i === 0 ? -besideX : besideX, 4, layout.beside[1]])}>
          <Goods item={item} />
        </g>
      ))}
    </svg>
  )
}

// 아무것도 하지 않고 지나간 달의 이끼풀. 초기보다 작은 갈색 이끼풀이 잠들어 있고, 액세서리는 없어요.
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

// 상점과 보관함 목록에 넣는 액세서리 하나의 그림. 옆에 이름이 있으니 장식으로만 둬요.
const SAMPLES: Partial<Record<AccessoryItem, ReactNode>> = {
  RIBBON: <g transform="translate(0 -6)"><Ribbon /></g>,
  BELL: <Bell collar={{ x: 24, y: -15, sag: 8 }} scale={1} />,
  LIGHTS: <Lights rope={{ from: [-27, -14], bend: [0, 4], to: [27, -14], bulbs: [0.17, 0.5, 0.83] }} scale={0.85} />,
}

export function AccessoryPicture({ item }: { item: AccessoryItem }) {
  // 그림을 칸의 가운데에 맞춰요. 고글은 머리 위에 쓰는 그림이라 다른 안경보다 많이 내려요.
  const spot: Spot = item === 'GOGGLES' ? [0, 32, 0.13] : GLASSES.includes(item) ? [0, 2, 0.13] : [0, 26, 0.3]
  return <svg viewBox="-34 -34 68 68" aria-hidden="true">{SAMPLES[item] ?? <g transform={place(spot)}><Goods item={item} /></g>}</svg>
}

export default Kokedama
