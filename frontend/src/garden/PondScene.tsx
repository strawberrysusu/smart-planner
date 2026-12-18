import { useId, type ReactNode } from 'react'

function Pine() {
  return (
    <g>
      <path fill="#655c49" d="M14 207Q83 122 26 46L52 43Q75 96 137 106L195 89L147 118L83 112Q88 172 45 207Z" />
      <path stroke="#655c49" strokeWidth="9" fill="none" d="M84 149L135 127M108 106L139 53M44 63L102 23" />
      {[
        [20, 126, 1],
        [148, 127, 0.72],
        [191, 84, 0.8],
        [60, 65, 1.22],
        [135, 34, 1],
        [21, 8, 1.38],
      ].map(([x, y, s]) => (
        <g key={x} transform={`translate(${x} ${y}) scale(${s})`}>
          <path fill="#427961" d="M-65 5Q-69-9-41-13Q-18-39 20-20Q55-21 59 1Q48 14-1 7Q-33 15-65 5" />
          <path fill="#81ac69" d="M-62-4Q-56-16-36-17Q-11-41 20-22Q44-25 54-9Q24-4 8-9Q-15 0-28-6Z" />
        </g>
      ))}
    </g>
  )
}

function Lantern() {
  return (
    <g transform="translate(572 140)">
      <path fill="#747f77" d="M-26 67L-12 18H12L26 67H12Q0 34-12 67Z" />
      <path fill="#a7afa1" d="M-22-21H22V18H-22Z" />
      <path stroke="#737f73" strokeWidth="4" fill="#ffdf8d" d="M-15-15H15V12H-15ZM0-15V12M-15-2H15" />
      <path fill="#65746b" d="M-46-22Q-13-32 0-49Q13-32 46-22L39-17H-39ZM-32 15H32L27 24H-27Z" />
      <path fill="#9ca99a" d="M-46-22Q-13-36 0-49Q13-36 46-22Z" />
      <circle cy="-49" r="8" fill="#819181" />
    </g>
  )
}

function Koi({ transform }: { transform: string }) {
  return (
    <g transform={transform}>
      <path fill="#fff4d9" d="M-18 0Q-4-14 16-2L27-8L24 0L27 8L16 2Q-4 14-18 0" />
      <path fill="#f38754" d="M-15-2Q-9-8-5-4L-6 4Q-11 6-15-2M0-6Q7-7 12-3L7 4L2 2Z" />
      <circle cx="-13" cy="2" r="1" fill="#644331" />
    </g>
  )
}

function Bank() {
  return (
    <g>
      <path fill="#889389" d="M-15 231L10 184L61 162L94 197L124 191L160 221Q91 243-15 231" />
      <path fill="#b8c3ad" d="M10 184L61 162L94 197L46 187L21 212Z" />
      <path fill="#558453" d="M-10 211V120Q34 118 44 148Q74 141 89 172Q132 161 148 200Q69 192-10 211" />
      <path fill="#90b963" d="M-10 179Q7 129 42 150Q79 138 89 172Q38 161-10 179" />
      {[
        [14, 151],
        [23, 162],
        [36, 144],
        [61, 156],
        [101, 179],
        [114, 185],
        [127, 179],
      ].map(([x, y]) => (
        <g key={x} transform={`translate(${x} ${y})`} fill="#ffa6ad">
          <circle cx="-4" r="5" />
          <circle cx="4" r="5" />
          <circle cy="-5" r="5" />
          <circle cy="4" r="5" />
          <circle r="2.8" fill="#fff4bc" />
        </g>
      ))}
    </g>
  )
}

export function PondScene({ children }: { children: ReactNode }) {
  const id = useId()
  return (
    <div className="kg-pond">
      <svg viewBox="0 0 680 410" preserveAspectRatio="none" aria-hidden="true">
        <defs>
          <linearGradient id={id} x2="0" y2="1">
            <stop stopColor="var(--sky)" />
            <stop offset=".49" stopColor="var(--mist)" />
            <stop offset=".5" stopColor="var(--water)" />
            <stop offset="1" stopColor="var(--deep)" />
          </linearGradient>
        </defs>
        <rect width="680" height="410" fill={`url(#${id})`} />
        <circle cx="478" cy="56" r="27" fill="#fff8d7" />
        <path fill="var(--far)" d="M0 105Q90 42 216 101T458 94T680 51V213H0Z" />
        <path fill="var(--near)" d="M0 134Q120 85 292 153T563 119T680 108V210H0Z" />
        <path fill="#61996c" d="M0 187Q141 123 263 188Q326 155 389 185Q503 125 680 160V209H0Z" />
        <g className="kg-shade">
          <Pine />
          <g transform="translate(690 20) scale(-.67 .67)">
            <Pine />
          </g>
          <g transform="translate(680 0) scale(-1 1)">
            <Bank />
          </g>
          <Bank />
        </g>
        <Lantern />
        <g stroke="#f5fff4" opacity=".58" fill="none" strokeWidth="3" strokeLinecap="round">
          <path d="M0 239H80M96 231H172M182 221H248M414 217H536M508 240H584M593 236H670M91 307H162M550 330H620M6 368H95M573 381H668" />
          <ellipse cx="70" cy="279" rx="41" ry="9" />
          <ellipse cx="606" cy="312" rx="52" ry="9" />
        </g>
        <Koi transform="translate(135 266) rotate(154) scale(1.25)" />
        <Koi transform="translate(546 275) rotate(-28) scale(1.4)" />
        <Koi transform="translate(575 290) rotate(-12)" />
        <g fill="#579665">
          {[
            [65, 273],
            [22, 294],
            [616, 311],
            [660, 325],
            [89, 380],
            [530, 391],
          ].map(([x, y]) => (
            <path key={x} transform={`translate(${x} ${y})`} d="M0 0L-25-5A30 10 0 1 1-24 6Z" />
          ))}
        </g>
        {[
          [65, 270],
          [619, 309],
        ].map(([x, y]) => (
          <g key={x} transform={`translate(${x} ${y})`}>
            <path fill="#ffd6db" d="M0 0Q-16-2-20-16L-8-12L0-25L9-11L21-15Q14 1 0 0" />
            <path fill="#f99ab1" d="M0 0Q-10-2-10-13L0-7L10-13Q10-2 0 0" />
          </g>
        ))}
        <g className="kg-shade">
          <ellipse cx="340" cy="382" rx="212" ry="23" fill="#315f59" opacity=".35" />
          <path fill="#828f83" d="M134 354L165 333H501L542 351L531 379Q344 414 150 377Z" />
          <ellipse cx="338" cy="350" rx="204" ry="32" fill="#c5c9b0" />
          <ellipse cx="338" cy="355" rx="157" ry="17" fill="#929d7c" />
          <path
            fill="#709551"
            d="M0 410V322Q41 314 55 356Q126 337 140 410ZM680 410V358Q628 341 604 375Q570 365 555 410Z"
          />
          <path fill="#aac965" d="M0 360Q69 333 94 394Q30 372 0 410ZM680 367Q617 361 608 402Q639 382 680 389Z" />
        </g>
      </svg>
      {children}
    </div>
  )
}
