// 상점에서만 쓰는 그림이에요. 물병과 영양제, 보상 스푼, 책갈피의 아이콘을 SVG로 그려요.
import type { ReactNode } from 'react'
import { AccessoryPicture } from './Kokedama'
import type { ShopItem } from './types'

// 물이 담긴 유리 물병과 물방울
const Water = () => (
  <svg viewBox="-34 -34 68 68" aria-hidden="true">
    <path d="M13-9C27-12 28 12 14 13" fill="none" stroke="#f0b64c" strokeWidth="4.5" strokeLinecap="round" />
    <path d="M-15-19L-18-23Q-19-25-16-25H12Q15-25 14-22L13-18C13-8 18 0 18 12Q18 26 8 26H-11Q-21 26-21 12C-21 0-15-8-15-19z" fill="#e2f3fb" />
    <path d="M-18.5 1Q-10-3-1 1T15.8 1Q18 6 18 12Q18 26 8 26H-11Q-21 26-21 12Q-21 6-18.5 1z" fill="#58aee0" />
    <path d="M-20.5 15Q-19 26-11 26H8Q17 26 17.8 15Q12 21-1 21T-20.5 15z" fill="#3f93cc" />
    <path d="M-12-14C-12-8-15-4-16 1" fill="none" stroke="#fff" strokeWidth="2.6" strokeLinecap="round" />
    <path d="M-2 5C2 10 4 12 4 15A6 6 0 0 1-8 15C-8 12-6 10-2 5z" fill="#eaf8ff" />
    <path d="M-5 15.5Q-4.5 18-2 18.2" fill="none" stroke="#58aee0" strokeWidth="1.5" strokeLinecap="round" />
  </svg>
)

// 잎이 그려진 영양제 병
const Nutrient = () => (
  <svg viewBox="-34 -34 68 68" aria-hidden="true">
    <path d="M-5-30Q0-34 5-30V-21H-5z" fill="#e8745f" />
    <rect x="-9" y="-23" width="18" height="8" rx="2.5" fill="#c9553f" />
    <path d="M-7-15H7V-11Q17-8 17 1V21Q17 28 10 28H-10Q-17 28-17 21V1Q-17-8-7-11z" fill="#8fbf5e" />
    <path d="M17 12V21Q17 28 10 28H-10Q-17 28-17 21V12Q-12 23 0 23T17 12z" fill="#6f9f45" />
    <rect x="-12.5" y="-2" width="25" height="20" rx="4" fill="#fff6df" />
    <path d="M0 15V6" stroke="#4f7f3f" strokeWidth="2" strokeLinecap="round" />
    <path d="M0 9C-5 9.5-8.5 7-9 1.5C-3.5 1-.5 4 0 9z" fill="#5f9a52" />
    <path d="M0 8C0 3 3 .5 9 .8C8.7 6 5 8.5 0 8z" fill="#8cc474" />
    <path d="M-12.5-3Q-12-6-8-7.5" fill="none" stroke="#d3ecb0" strokeWidth="2.4" strokeLinecap="round" />
  </svg>
)

// 꽃이 그려진 꽃씨 봉투와 물음표. 어떤 꽃이 나올지 모른다는 뜻이에요
const FlowerSeed = () => (
  <svg viewBox="-34 -34 68 68" aria-hidden="true">
    <path d="M-19-24H19L21 26Q21 29 18 29H-18Q-21 29-21 26z" fill="#f3e2c0" />
    <path d="M-19-24H19L19.6-16H-19.6z" fill="#e0b57c" />
    <path d="M-19-24L-15-28H15L19-24z" fill="#c99a62" />
    <path d="M-2 18V2" stroke="#5f9a52" strokeWidth="2.4" strokeLinecap="round" />
    <path d="M-2 13C-8 13-11 10-11 5C-5 5-2 8-2 13z" fill="#8cc474" />
    <g transform="translate(-2 -3)">
      <circle cx="0" cy="-6" r="4.6" fill="#f28fb0" />
      <circle cx="5.7" cy="-1.9" r="4.6" fill="#f6c35a" />
      <circle cx="3.5" cy="4.9" r="4.6" fill="#9a8fe0" />
      <circle cx="-3.5" cy="4.9" r="4.6" fill="#71b7e6" />
      <circle cx="-5.7" cy="-1.9" r="4.6" fill="#f08a6a" />
      <circle r="3.4" fill="#fff3c9" />
    </g>
    <circle cx="13" cy="17" r="7.5" fill="#7a4130" />
    <path d="M10.4 14.6Q10.6 11.8 13.2 11.8Q16 11.8 16 14.3Q16 16 13.4 17.2V18.4" fill="none" stroke="#fff3c9" strokeWidth="2" strokeLinecap="round" />
    <circle cx="13.4" cy="21.4" r="1.2" fill="#fff3c9" />
  </svg>
)

export function ItemPicture({ item }: { item: ShopItem }) {
  if (item === 'WATER') return <Water />
  if (item === 'FLOWER_SEED') return <FlowerSeed />
  if (item === 'NUTRIENT') return <Nutrient />
  return <AccessoryPicture item={item} />
}

// 보상 스푼
export const SpoonPicture = () => (
  <svg viewBox="0 0 32 32" aria-hidden="true">
    <g transform="rotate(45 16 16)">
      <path d="M14.3 14.5h3.4l.8 14a2.5 2.5 0 0 1-5 0z" fill="#f0ac34" stroke="#7a4130" strokeWidth="1.4" strokeLinejoin="round" />
      <ellipse cx="16" cy="8.5" rx="6.3" ry="8" fill="#ffc94d" stroke="#7a4130" strokeWidth="1.4" />
      <ellipse cx="16" cy="8.9" rx="3.9" ry="5.5" fill="#f0ac34" />
      <path d="M13.6 8.5q.2-3 2-4" fill="none" stroke="#fff3c9" strokeWidth="1.5" strokeLinecap="round" />
    </g>
  </svg>
)

// 보관함: 뚜껑이 둥근 나무 상자
export const ChestPicture = () => (
  <svg viewBox="0 0 32 32" aria-hidden="true">
    <g stroke="#49352d" strokeWidth="1.6" strokeLinejoin="round">
      <path d="M4 14.5Q4 6 11 6H21Q28 6 28 14.5z" fill="#b98a5f" />
      <path d="M4 14.5H28V25Q28 27 26 27H6Q4 27 4 25z" fill="#9a6d48" />
      <rect x="13" y="12" width="6" height="7" rx="1.5" fill="#dcc595" />
    </g>
    <path d="M9 6.5V14M23 6.5V14M9 15.5V26.5M23 15.5V26.5" stroke="#49352d" strokeWidth="1.2" opacity=".45" />
    <circle cx="16" cy="15.5" r="1.1" fill="#49352d" />
  </svg>
)

// 상점으로 가는 버튼의 아이콘: 줄무늬 차양이 있는 가게
export const StorePicture = () => (
  <svg viewBox="0 0 32 32" aria-hidden="true">
    <g stroke="#49352d" strokeWidth="1.6" strokeLinejoin="round">
      <path d="M6 14H26V27H6z" fill="#f4e6cb" />
      <path d="M9 18H15V27H9z" fill="#9a6d48" />
      <path d="M18 18H23.5V23H18z" fill="#a9c4cf" />
      <path d="M6.5 5H25.5L29 13Q29 16 26 16T22.5 13.5Q22 16 19.2 16T16 13.5Q15.5 16 12.8 16T9.5 13.5Q9 16 6 16T3 13z" fill="#fbf8f2" />
    </g>
    <path d="M11.2 5.8H14.3L12.8 15.2Q10.5 15.2 9.6 13zM20.8 5.8H25L28.2 13Q27.8 15.2 26 15.2T22.6 13z" fill="#b05c4c" />
  </svg>
)

// 선반을 여는 버튼의 아이콘: 이끼풀이 놓인 두 칸 선반
export const ShelfPicture = () => (
  <svg viewBox="0 0 32 32" aria-hidden="true">
    <g stroke="#49352d" strokeWidth="1.4" strokeLinejoin="round">
      <circle cx="11" cy="9.5" r="4.2" fill="#7fa868" />
      <circle cx="21" cy="10" r="3.7" fill="#c98a9a" />
      <circle cx="20" cy="22" r="4.2" fill="#8f83b0" />
      <path d="M3.5 13.7H28.5V16.7H3.5zM3.5 26.2H28.5V29.2H3.5z" fill="#b98a5f" />
    </g>
    <path d="M11 5.3Q11 2.5 14 2.3Q13.8 5 11 5.3z" fill="#4e6651" />
  </svg>
)

// 캘린더로 가는 버튼의 아이콘
export const CalendarPicture = () => (
  <svg viewBox="0 0 32 32" aria-hidden="true">
    <rect x="4" y="6" width="24" height="22" rx="3.5" fill="#fbf8f2" stroke="#49352d" strokeWidth="1.6" />
    <path d="M4 13V9.5Q4 6 7.5 6H24.5Q28 6 28 9.5V13z" fill="#784436" stroke="#49352d" strokeWidth="1.6" strokeLinejoin="round" />
    <path d="M10.5 3.5V8.5M21.5 3.5V8.5" stroke="#49352d" strokeWidth="2.2" strokeLinecap="round" />
    {[9, 14.2, 19.4].flatMap((x) => [16, 21.2].map((y) => (
      <rect key={`${x} ${y}`} x={x} y={y} width="3.6" height="3.6" rx="1" fill={x === 19.4 && y === 16 ? '#2b5b78' : '#cdbfae'} />
    )))}
  </svg>
)

const icon = (children: ReactNode) => <svg viewBox="0 0 24 24" aria-hidden="true" fill="currentColor">{children}</svg>

export const TAB_ICONS = {
  ALL: icon([3, 13].flatMap((x) => [3, 13].map((y) => <rect key={`${x} ${y}`} x={x} y={y} width="8" height="8" rx="2" />))),
  CARE: icon(<path d="M12 2C16 8 19 11 19 15.2A7 7 0 0 1 5 15.2C5 11 8 8 12 2z" />),
  GLASSES: icon(<path fillRule="evenodd" d="M1 8.5H4.2A4.6 4.6 0 0 1 11 10.6Q12 10 13 10.6A4.6 4.6 0 0 1 19.8 8.5H23V10.7H21.4A4.6 4.6 0 1 1 13 13Q12 12.2 11 13A4.6 4.6 0 1 1 2.6 10.7H1zM7 9.6A2.5 2.5 0 1 0 7 14.6A2.500 2.5 0 1 0 7 9.6zM17 9.6A2.5 2.5 0 1 0 17 14.600A2.5 2.5 0 1 0 17 9.600z" />),
  STAND: icon(<path d="M2 8Q2 5 12 5T22 8V10Q22 13 14.5 13.3Q15 17 18 19V21H6V19Q9 17 9.5 13.3Q2 13 2 10Z" />),
  POT: icon(<path d="M12 11V8C7 8.5 5 6 5 2.5C9 2.5 11.5 4 12 7C12.5 4 15 2.5 19 2.5C19 6 17 8.5 13 8V11H20V14H18.5L17 22H7L5.5 14H4V11Z" />),
  DECOR: icon(<path d="M10 9C5 3.5 1.5 5 2 10S5 16 10 12.5L6.5 21L10.5 19.5L12 14L13.5 19.5L17.5 21L14 12.5C19 16 21.5 15 22 10S19 3.5 14 9Q12 7.5 10 9z" />),
}
