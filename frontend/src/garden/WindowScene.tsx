import { useId, type ReactNode } from 'react'

export function Blossom() {
  return (
    <g fill="currentColor">
      {[0, 72, 144, 216, 288].map((angle) => (
        <path key={angle} transform={`rotate(${angle})`} d="M0 0Q-9-9-2-12L0-10L2-12Q9-9 0 0Z" />
      ))}
      <circle r="2.5" fill="#eeb561" />
    </g>
  )
}

function CherryBranch() {
  return (
    <g strokeLinecap="round">
      <path
        d="M-8 128Q31 65 99 58T170 19M55 71Q84 42 81 19M97 59Q121 64 149 89"
        stroke="#704739"
        fill="none"
        strokeWidth="5"
      />
      <path d="M12 97L27 44M52 76L87 100M125 52L158 54M73 50L52 36" stroke="#704739" fill="none" strokeWidth="3" />
      {[
        [26, 47],
        [88, 98],
        [150, 88],
        [74, 37],
        [136, 50],
        [162, 24],
        [44, 70],
        [58, 34],
        [100, 61],
        [65, 84],
        [118, 75],
        [158, 53],
        [27, 87],
        [84, 19],
        [147, 34],
      ].map(([x, y], i) => (
        <g
          key={x}
          transform={`translate(${x} ${y}) rotate(${x}) scale(${0.63 + (i % 4) * 0.16})`}
          color={['#eda1a2', '#ffddd4', '#ffbcbb'][i % 3]}
        >
          <Blossom />
        </g>
      ))}
    </g>
  )
}

export function WindowScene({ children }: { children: ReactNode }) {
  const id = useId()
  return (
    <div className="kg-window">
      <svg aria-hidden="true" viewBox="0 0 540 420" preserveAspectRatio="xMidYMax slice">
        <defs>
          <linearGradient id={id} x2="0" y2="1">
            <stop stopColor="var(--sky)" />
            <stop offset=".76" stopColor="var(--horizon)" />
          </linearGradient>
          <pattern id={id + 'screen'} width="36" height="59" patternUnits="userSpaceOnUse">
            <rect width="36" height="59" fill="var(--wall)" stroke="var(--wood)" strokeWidth="5" />
          </pattern>
          <clipPath id={id + 'view'}>
            <circle cx="270" cy="197" r="177" />
          </clipPath>
        </defs>
        <rect width="540" height="420" fill={`url(#${id}screen)`} />
        <path d="M73 0V360M467 0V360" stroke="var(--frame)" strokeWidth="10" />
        <circle cx="270" cy="197" r="185" fill="var(--frame)" stroke="var(--wood)" strokeWidth="4" />
        <g clipPath={`url(#${id}view)`}>
          <rect width="540" height="400" fill={`url(#${id})`} />
          <circle cx="354" cy="81" r="23" fill="var(--sun)" />
          <path
            d="M270 93H324M298 101H381M136 123H195M160 115H242"
            stroke="#fff8e5"
            opacity=".7"
            strokeWidth="5"
            strokeLinecap="round"
          />
          <g transform="translate(-54 3)">
            <path fill="var(--far)" d="M74 228Q140 207 202 138L225 138Q300 212 430 230V360H74Z" />
            <path fill="#fdf9ec" d="M175 165L202 138H225L261 169L229 155L236 170L211 154L197 170L201 154Z" />
          </g>
          <path fill="var(--near)" opacity=".6" d="M70 188Q182 251 293 203T480 171V360H70Z" />
          <path fill="var(--near)" d="M70 214Q152 192 256 255T470 203V360H70Z" />
          <path fill="var(--sky)" opacity=".6" d="M70 262H480V365H70Z" />
          <path stroke="#fff" opacity=".55" strokeWidth="3" d="M110 271H190M368 280H430M141 297H172M381 304H421" />
        </g>
        <CherryBranch />
        <g transform="translate(540 -2) scale(-.74 .74)">
          <CherryBranch />
        </g>
        <path fill="var(--wood)" d="M0 345H540V420H0Z" />
        <path stroke="var(--frame)" strokeWidth="6" d="M0 345H540M0 401H540" />
        <path fill="var(--frame)" opacity=".6" d="M0 404H540V420H0Z" />
        <path stroke="#fff2d6" opacity=".45" strokeWidth="2" d="M0 354H540M0 380H111M400 365H540M0 397H540" />
        <ellipse cx="270" cy="377" rx="153" ry="14" fill="#553321" opacity=".19" />
        {[
          [63, 139],
          [107, 201],
          [438, 148],
          [66, 371],
          [83, 378],
          [455, 385],
          [417, 367],
          [482, 230],
        ].map(([x, y]) => (
          <ellipse key={x} cx={x} cy={y} rx="7" ry="3.5" transform={`rotate(${x} ${x} ${y})`} fill="#ffbdbc" />
        ))}
      </svg>
      {children}
    </div>
  )
}
