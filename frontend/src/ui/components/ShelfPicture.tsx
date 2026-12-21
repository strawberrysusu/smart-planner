import { PIC } from './picturePalette'

// 진열장으로 가는 버튼의 아이콘: 이끼풀이 놓인 두 칸 선반
export const ShelfPicture = ({ className }: { className?: string }) => (
  <svg viewBox="0 0 32 32" className={className} aria-hidden="true">
    <g stroke={PIC.line} strokeWidth="1.4" strokeLinejoin="round">
      <circle cx="11" cy="9.5" r="4.2" fill={PIC.green} />
      <circle cx="21" cy="10" r="3.7" fill={PIC.redLight} />
      <circle cx="20" cy="22" r="4.2" fill={PIC.lavenderPale} />
      <path d="M3.5 13.7H28.5V16.7H3.5zM3.5 26.2H28.5V29.2H3.5z" fill={PIC.amberLight} />
    </g>
    <path d="M11 5.3Q11 2.5 14 2.3Q13.8 5 11 5.3z" fill={PIC.greenDeep} />
  </svg>
)
