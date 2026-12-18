import type { ReactNode } from 'react'

function Sprig({ x, y, size, turn }: { x: number; y: number; size: number; turn: number }) {
  return (
    <g transform={`translate(${x} ${y}) rotate(${turn}) scale(${size})`}>
      <path d="M0 0Q-14-76 4-135" fill="none" stroke="currentColor" strokeWidth="4" />
      {[0, 1, 2, 3, 4].map((i) => (
        <g key={i} transform={`translate(${i === 4 ? 0 : -5} ${-15 - i * 24}) scale(${1 - i * 0.12})`}>
          <path d="M0 0Q-45 0-47-38Q-10-38 0 0" fill="currentColor" />
          <path d="M0-8Q36-6 44-45Q8-44 0-8" fill="currentColor" />
        </g>
      ))}
    </g>
  )
}

export function Meadow({ children }: { children: ReactNode }) {
  return (
    <div className="kg-meadow">
      <svg aria-hidden="true" viewBox="0 0 560 340" preserveAspectRatio="none">
        <circle cx="419" cy="87" r="60" fill="var(--sun)" opacity=".24" />
        <circle cx="419" cy="87" r="42" fill="var(--sun)" />
        <path
          fill="#fff"
          opacity=".65"
          d="M49 105q6-19 30-16q24-48 55-4q23-10 38 20ZM372 142q13-17 33-12q29-44 55-3q40-4 47 15Z"
        />
        <path fill="var(--far)" d="M0 135Q92 77 219 183T560 115V340H0Z" />
        <path fill="var(--hill)" d="M0 185Q117 264 326 164T560 151V340H0Z" />
        <path fill="var(--grass)" d="M0 162Q107 142 243 222T560 184V340H0Z" />
        <path fill="var(--field)" d="M0 267Q155 209 341 239T560 222V340H0Z" />
        <g color="var(--hill)">
          <Sprig x={20} y={301} size={1.15} turn={17} />
          <Sprig x={526} y={293} size={1.3} turn={-22} />
        </g>
        <path d="M0 282Q205 255 560 282V340H0Z" fill="var(--wood)" />
        <path
          d="M0 305Q187 285 560 304M0 329Q223 305 560 329"
          stroke="#633e20"
          opacity=".13"
          strokeWidth="2"
          fill="none"
        />
        <g color="var(--deep)">
          <Sprig x={15} y={373} size={1.26} turn={-7} />
          <Sprig x={50} y={376} size={0.89} turn={40} />
          <Sprig x={562} y={357} size={1.08} turn={-17} />
          <Sprig x={478} y={376} size={0.72} turn={-35} />
        </g>
        {[
          [58, 297],
          [85, 314],
          [481, 284],
          [506, 266],
          [446, 320],
        ].map(([x, y]) => (
          <g key={x} transform={`translate(${x} ${y})`}>
            {[0, 72, 144, 216, 288].map((a) => (
              <ellipse key={a} transform={`rotate(${a})`} cy="-7" rx="5" ry="7" fill="#fffae7" />
            ))}
            <circle r="5" fill="#f7ad43" />
          </g>
        ))}
        <path
          fill="#fffadd"
          d="M152 46l3 10 10 3-10 3-3 10-3-10-10-3 10-3ZM376 186l3 8 8 3-8 3-3 8-3-8-8-3 8-3ZM109 198l2 6 6 2-6 2-2 6-2-6-6-2 6-2Z"
        />
      </svg>
      {children}
    </div>
  )
}
