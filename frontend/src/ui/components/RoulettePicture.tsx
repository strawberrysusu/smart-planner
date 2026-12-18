import { PIC } from './picturePalette'

// 룰렛 아이콘: 알록달록한 판과 위쪽 바늘. 밝은 색과 진한 색을 번갈아 칸을 구분해요.
const COLORS = [
  PIC.redLight,
  PIC.teal,
  PIC.amberLight,
  PIC.lavender,
  PIC.greenLight,
  PIC.coral,
  PIC.blueLight,
  PIC.plum,
]

export const RoulettePicture = ({ className }: { className?: string }) => (
  <svg viewBox="0 0 32 32" className={className} aria-hidden="true">
    <g transform="translate(16 17)">
      {COLORS.map((color, i) => (
        <path
          key={i}
          d="M0 0 L0 -12.5 A12.5 12.5 0 0 1 8.84 -8.84 Z"
          transform={`rotate(${i * 45})`}
          fill={color}
          stroke={PIC.cream}
          strokeWidth="0.8"
        />
      ))}
      <circle r="12.5" fill="none" stroke={PIC.line} strokeWidth="1.6" />
      <circle r="3.4" fill={PIC.cream} stroke={PIC.line} strokeWidth="1.4" />
    </g>
    <path d="M16 1.5 L19.4 5.8 H12.6 Z" fill={PIC.line} stroke={PIC.cream} strokeWidth="0.8" strokeLinejoin="round" />
  </svg>
)
