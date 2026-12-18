// 룰렛 아이콘: 알록달록한 판과 위쪽 바늘
const COLORS = ['#ef6f6c', '#f4ba48', '#6fbf8f', '#69b9dd', '#a28bc9', '#f08a6a', '#f28fb0', '#7fb8a0']

export const RoulettePicture = ({ className }: { className?: string }) => (
  <svg viewBox="0 0 32 32" className={className} aria-hidden="true">
    <g transform="translate(16 17)">
      {COLORS.map((color, i) => (
        <path
          key={color}
          d="M0 0 L0 -12.5 A12.5 12.5 0 0 1 8.84 -8.84 Z"
          transform={`rotate(${i * 45})`}
          fill={color}
          stroke="#fff7e6"
          strokeWidth="0.8"
        />
      ))}
      <circle r="12.5" fill="none" stroke="#49352d" strokeWidth="1.6" />
      <circle r="3.4" fill="#fff9ec" stroke="#49352d" strokeWidth="1.4" />
    </g>
    <path d="M16 1.5 L19.4 5.8 H12.6 Z" fill="#49352d" stroke="#fff7e6" strokeWidth="0.8" strokeLinejoin="round" />
  </svg>
)
