import { useId } from 'react'
import type { Look } from './garden'

const palette = {
  fern: '#86bc56',
  lime: '#b4c951',
  sea: '#4eafa4',
  rose: '#eb8fac',
  iris: '#a28bc9',
  sun: '#f2ba45',
}
const ring = (n: number) => Array.from({ length: n }, (_, i) => (i * 360) / n)
function Bloom({ x, y, r = 1 }: { x: number; y: number; r?: number }) {
  return (
    <g transform={`translate(${x} ${y}) scale(${r})`}>
      {ring(5).map((a) => (
        <ellipse key={a} transform={`rotate(${a})`} cy="-8" rx="6.7" ry="8.5" fill="#ff8593" />
      ))}
      <circle r="7" fill="#fff5e0" />
      <circle r="4" fill="#edaa48" />
    </g>
  )
}

export function Moss({ look, level, thumbnail }: { look: Look; level: number; thumbnail?: keyof Look }) {
  const shade = useId()
  const body = !thumbnail || thumbnail === 'color'
  const box =
    thumbnail &&
    {
      color: '28 22 184 184',
      glasses: '45 51 150 150',
      knot: '77 121 86 86',
      base: '25 87 190 190',
      decor: '4 130 84 84',
      friend: look.friend === 'cat' ? '162 135 76 76' : '157 10 80 80',
    }[thumbnail]
  const green = palette[look.color as keyof typeof palette] ?? palette.fern
  const scale = thumbnail ? 1 : [0.72, 0.87, 1][level]
  return (
    <svg viewBox={box ?? '0 0 240 222'} aria-hidden="true">
      {body && <ellipse cx="120" cy="203" rx="91" ry="7" fill="#49381c" opacity=".13" />}
      {look.base === 'wood' && (
        <g stroke="#805333" strokeWidth="9" strokeLinecap="round">
          <path d="M69 194l-4 10m106-10 4 10" />
          <rect x="45" y="186" width="150" height="11" rx="5" stroke="none" fill="#b78255" />
        </g>
      )}
      {look.base === 'dish' && (
        <g>
          <path d="M39 191Q45 211 120 206Q195 211 201 191" fill="#99b6b6" />
          <ellipse cx="120" cy="191" rx="81" ry="10" fill="#deefee" stroke="#a0bebd" strokeWidth="2" />
        </g>
      )}
      <g transform={`translate(120 193) scale(${scale}) translate(-120 -193)`}>
        {body && (
          <>
            <path
              d="M120 87Q124 53 119 31M121 61L88 40M121 61L152 40"
              fill="none"
              stroke="#886443"
              strokeWidth="6"
              strokeLinecap="round"
            />
            <path d="M120 51Q76 27 84 8Q119 10 120 51M121 51Q122 14 158 12Q156 38 121 51" fill="#70ae49" />
            <path d="M120 66Q81 76 70 54Q93 45 120 66M120 66Q151 44 171 54Q163 74 120 66" fill="#579548" />
            {level > 0 && <Bloom x={120} y={27} r={1.3} />}
            {level === 2 && (
              <>
                <Bloom x={85} y={39} />
                <Bloom x={155} y={39} />
                <Bloom x={101} y={28} r={0.66} />
                <Bloom x={139} y={28} r={0.66} />
              </>
            )}
            <defs>
              <radialGradient id={shade} cx=".36" cy=".23" r=".8">
                <stop stopColor={green} />
                <stop offset=".68" stopColor={green} />
                <stop offset="1" stopColor="#123f33" stopOpacity=".46" />
              </radialGradient>
            </defs>
            <g fill={green}>
              <ellipse cx="120" cy="129" rx="66" ry="62" />
              {ring(34).map((a) => (
                <circle
                  key={a}
                  cx={120 + 65 * Math.sin((a * Math.PI) / 180)}
                  cy={129 + 59 * Math.cos((a * Math.PI) / 180)}
                  r={9 + 2 * Math.cos(a)}
                />
              ))}
              <ellipse cx="120" cy="130" rx="71" ry="66" fill={`url(#${shade})`} />
              {ring(46).map((a, i) => {
                const x = 120 + (40 + (i % 4) * 7) * Math.sin(a)
                const y = 130 + (37 + (i % 4) * 6) * Math.cos(a)
                return (
                  <path
                    key={i}
                    transform={`translate(${x} ${y}) rotate(${a})`}
                    d="M0 0Q-8-3-6-9Q0-8 0 0Q0-6 5-7Q7-2 0 0"
                    fill={i % 3 ? '#fffcdc' : '#163c20'}
                    opacity={i % 3 ? '.29' : '.15'}
                  />
                )
              })}
              <ellipse cx="76" cy="187" rx="17" ry="9" />
              <ellipse cx="164" cy="187" rx="17" ry="9" />
            </g>
            <g fill="#ff9e89">
              <ellipse cx="84" cy="141" rx="12" ry="6" />
              <ellipse cx="156" cy="141" rx="12" ry="6" />
            </g>
            <path d="M109 136Q120 141 131 136Q128 150 120 150T109 136" fill="#663935" />
            <ellipse cx="120" cy="146" rx="6" ry="3" fill="#ff8790" />
            {[96, 144].map((x) => (
              <g key={x}>
                <ellipse cx={x} cy="125" rx="8" ry="10" fill="#25352e" />
                <circle cx={x - 2} cy="121" r="3" fill="white" />
                <circle cx={x + 3} cy="128" r="1.5" fill="white" />
              </g>
            ))}
          </>
        )}
        {look.glasses === 'shades' && (
          <g fill="#342c41">
            <path d="M61 115H179V122L168 123Q162 155 132 135L125 122H115L108 135Q78 155 72 123L61 122Z" />
            <path d="M83 120l-4 7m11-7-7 12m58-12-6 10" stroke="#9091b0" strokeWidth="4" />
          </g>
        )}
        {look.glasses === 'round' && (
          <g fill="none" stroke="#554057" strokeWidth="4">
            <circle cx="96" cy="125" r="17" />
            <circle cx="144" cy="125" r="17" />
            <path d="M113 124q7-5 14 0M79 120l-20-4m102 4 20-4" />
          </g>
        )}
        {!thumbnail && look.knot && (
          <path
            d="M56 151Q120 180 184 151M59 157Q120 174 181 157"
            fill="none"
            stroke={look.knot === 'twine' ? '#efddab' : '#b24c4e'}
            strokeWidth="4"
          />
        )}
        {look.knot === 'twine' && (
          <path
            d="M120 164q-22-15-17-2q5 6 17 2q22-15 17-2q-5 6-17 2l-9 14m9-14 9 14"
            fill="none"
            stroke={thumbnail ? '#966b3c' : '#fff1c8'}
            strokeWidth="3"
          />
        )}
        {look.knot === 'bow' && (
          <g fill="#ee7886">
            <path d="M120 164Q87 137 95 169Q96 178 120 164Q144 178 145 169Q153 137 120 164L136 182L125 181L120 168L115 181L104 182Z" />
            <circle cx="120" cy="164" r="7" fill="#be495d" />
          </g>
        )}
        {look.knot === 'bell' && (
          <g>
            <circle cx="120" cy="170" r="12" fill="#ffd261" />
            <path d="M109 167h22m-11 6v9" stroke="#966133" strokeWidth="3" />
            <circle cx="120" cy="174" r="3" fill="#966133" />
          </g>
        )}
      </g>
      {look.base === 'pot' && (
        <g>
          <path d="M57 170H183L174 199Q120 211 66 199Z" fill="#bc6c4a" />
          <rect x="51" y="163" width="138" height="14" rx="6" fill="#e8996d" />
          <path
            d="M70 187l10 7 10-7 10 7 10-7 10 7 10-7 10 7 10-7 10 7 10-7"
            fill="none"
            stroke="#ffe2b5"
            strokeWidth="3"
          />
        </g>
      )}
      {look.decor === 'mushroom' && (
        <g>
          <rect x="35" y="176" width="21" height="25" rx="8" fill="#ffe5bc" />
          <path d="M20 182Q22 143 46 150Q68 151 71 182Q46 188 20 182" fill="#e56453" />
          <g fill="white">
            <circle cx="35" cy="169" r="5" />
            <circle cx="48" cy="158" r="4" />
            <circle cx="57" cy="175" r="5" />
          </g>
        </g>
      )}
      {look.decor === 'house' && (
        <g>
          <path d="M22 173l24-24 24 24v27H22Z" fill="#f3cd92" />
          <path d="M17 174l29-27 29 27" stroke="#ba5142" strokeWidth="8" strokeLinecap="round" fill="none" />
          <rect x="37" y="179" width="16" height="22" rx="6" fill="#875535" />
        </g>
      )}
      {look.friend === 'bee' && (
        <g transform="translate(197 57) rotate(19)">
          <path
            d="M0 0Q-30-32-6-29Q0-28 0 0Q14-38 21-21Q21-12 0 0"
            fill="#cbe9fa"
            stroke="#88bcce"
            strokeWidth="2"
          />
          <ellipse rx="21" ry="14" fill="#ffcf4d" />
          <path d="M0-14v28m11-25v22" stroke="#624639" strokeWidth="6" />
          <circle cx="-12" cy="-2" r="3" fill="#482f20" />
        </g>
      )}
      {look.friend === 'cat' && (
        <g fill="#eeac63">
          <path d="M179 171L177 148L193 159H205L222 148L220 174Q228 202 200 202Q169 202 179 171" />
          <ellipse cx="200" cy="184" rx="17" ry="13" fill="#fff1d5" />
          <path d="M187 175q4 5 8 0m10 0q4 5 8 0m-16 7h6" stroke="#573936" fill="none" strokeWidth="3" />
        </g>
      )}
    </svg>
  )
}
