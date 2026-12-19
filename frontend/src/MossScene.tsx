// 화면 비율이 달라도 선반이 하단에 남도록 위쪽을 자른다.
import { useId, type ReactNode } from 'react'

const W = 500
const H = 420
const SILL = 362

const Curtain = ({ flip }: { flip?: boolean }) => (
  <g transform={`translate(250 0) scale(${flip ? -1 : 1} 1)`}>
    <path d="M-206 15H-114C-120 138-150 201-174 222C-176 279-164 325-160 362H-212Z" fill="#f3c9b4" />
    <path d="M-206 15H-176C-180 154-188 216-186 362H-212Z" fill="#e8b39c" />
    <rect x="-212" y="210" width="44" height="13" rx="6" fill="#c98a70" />
  </g>
)

export default function MossScene({ children, row }: { children?: ReactNode; row?: ReactNode[] }) {
  const id = useId()
  return (
    <svg className="moss-scene" viewBox={`0 0 ${W} ${H}`} preserveAspectRatio="xMidYMax slice">
      <g aria-hidden="true">
        <defs>
          <linearGradient id={`${id}sky`} x2="0" y2="1"><stop stopColor="#bfe0ee" /><stop offset="1" stopColor="#f3f1dc" /></linearGradient>
          <linearGradient id={`${id}wall`} x2="0" y2="1"><stop stopColor="#f3e6d2" /><stop offset="1" stopColor="#ecdac2" /></linearGradient>
          <clipPath id={`${id}win`}><rect x="78" y="29" width="344" height="312" rx="41" /></clipPath>
        </defs>
        <rect width={W} height={H} fill={`url(#${id}wall)`} />
        {Array.from({ length: 12 }, (_, i) => <rect key={i} x={i * 44} width="20" height={SILL} fill="#fff8ea" opacity=".35" />)}
        <rect x="66" y="17" width="368" height="336" rx="48" fill="#fffaf0" />
        <g clipPath={`url(#${id}win)`}>
          <rect x="78" y="29" width="344" height="312" fill={`url(#${id}sky)`} />
          <circle cx="339" cy="98" r="24" fill="#fff3c4" />
          <ellipse cx="171" cy="104" rx="34" ry="11" fill="#fff" opacity=".85" />
          <ellipse cx="185" cy="91" rx="19" ry="12" fill="#fff" opacity=".85" />
          <ellipse cx="147" cy="366" rx="189" ry="131" fill="#b9d6a0" />
          <ellipse cx="388" cy="372" rx="206" ry="112" fill="#9fc588" />
        </g>
        <rect x="246" y="29" width="8" height="312" fill="#fffaf0" />
        <rect x="78" y="160" width="344" height="8" fill="#fffaf0" />
        <Curtain />
        <Curtain flip />
        <rect x="18" y="7" width="464" height="9" rx="4" fill="#a9754c" />
        <circle cx="18" cy="11.5" r="9" fill="#8d5d3b" />
        <circle cx="482" cy="11.5" r="9" fill="#8d5d3b" />
        <rect y={SILL} width={W} height={H - SILL} fill="#d9a877" />
        <rect y={SILL} width={W} height="6" fill="#e9c193" />
        <rect y={H - 26} width={W} height="26" fill="#b9804f" />
      </g>
      {/* 이끼풀의 바닥을 선반 윗면에 맞춘다. */}
      {row ? row.map((each, i) => (
        <svg key={i} x={20 + (i * 460) / row.length} y="110" width={460 / row.length} height={SILL + 24 - 110}>{each}</svg>
      )) : <svg x="50" y="30" width="400" height={SILL + 24 - 30}>{children}</svg>}
    </svg>
  )
}
