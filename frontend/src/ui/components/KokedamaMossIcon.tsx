import type { KokedamaHealth } from '../../kokedamaHealth'
import { useId } from 'react'
import { PIC } from './picturePalette'

const palette = {
  fern: PIC.greenLight,
  lime: PIC.olive,
  sea: PIC.teal,
  rose: PIC.redLight,
  iris: PIC.lavender,
  sun: PIC.amberLight,
}
const ring = (n: number) => Array.from({ length: n }, (_, i) => (i * 360) / n)
function Bloom({ x, y, r = 1 }: { x: number; y: number; r?: number }) {
  return (
    <g transform={`translate(${x} ${y}) scale(${r})`}>
      {ring(5).map((a) => (
        <ellipse key={a} transform={`rotate(${a})`} cy="-8" rx="6.7" ry="8.5" fill={PIC.redLight} />
      ))}
      <circle r="7" fill={PIC.amberPale} />
      <circle r="4" fill={PIC.amberLight} />
    </g>
  )
}

type MossLook = Partial<Record<'color' | 'glasses' | 'knot' | 'base' | 'decor' | 'friend', string>>

export function KokedamaMossIcon({
  className = 'size-9',
  look = { color: 'fern', base: 'dish', knot: 'twine' },
  level = 0,
  health,
}: {
  className?: string
  look?: MossLook
  level?: number
  health?: KokedamaHealth
}) {
  const shade = useId()
  const green = health?.tone === 'dry' ? '#b58456' : health?.tone === 'stressed' ? '#a289ce'
    : palette[look.color as keyof typeof palette] ?? palette.fern
  const scale = [0.74, 0.88, 1][level] ?? 1
  return (
    // 그림의 실제 잉크 영역(y 61~210)이 버튼 가운데에 오도록 viewBox를 아래로 옮겨요.
    <svg viewBox="0 24.68 240 222" className={className} aria-hidden="true">
      <ellipse cx="120" cy="203" rx="91" ry="7" fill={PIC.amberDeep} opacity=".13" />
      {look.base === 'wood' && (
        <g stroke={PIC.amber} strokeWidth="9" strokeLinecap="round">
          <path d="M69 194l-4 10m106-10 4 10" />
          <rect x="45" y="186" width="150" height="11" rx="5" stroke="none" fill={PIC.amberLight} />
        </g>
      )}
      {look.base === 'dish' && (
        <g>
          <path d="M39 191Q45 211 120 206Q195 211 201 191" fill={PIC.blueLight} />
          <ellipse cx="120" cy="191" rx="81" ry="10" fill={PIC.bluePale} stroke={PIC.line} strokeWidth="2" />
        </g>
      )}
      <g transform={`translate(120 193) scale(${scale}) translate(-120 -193)`}>
        <path
          d="M120 83V29M120 61L87 34M120 61L153 34"
          fill="none"
          stroke={PIC.coral}
          strokeWidth="6"
          strokeLinecap="round"
        />
        <path fill={PIC.greenLight} d="M119 57Q76 41 80 16Q111 13 119 57M121 57Q130 9 161 16Q161 42 121 57" />
        <path fill={PIC.green} d="M111 55Q91 39 75 53Q87 65 111 55M129 55Q149 39 165 53Q153 65 129 55" />
        {level > 0 && (
          <>
            <Bloom x={91} y={35} r={0.83} />
            <Bloom x={149} y={35} r={0.83} />
            <Bloom x={120} y={24} r={1.25} />
          </>
        )}
        {level === 2 && (
          <>
            {[-1, 1].map((side) => (
              <g key={side} transform={`translate(120 67) scale(${side} 1)`}>
                <path d="M14 0Q36-27 67-30" stroke={PIC.coral} strokeWidth="3" fill="none" />
                {[0, 1, 2, 3].map((i) => (
                  <g key={i} transform={`translate(${31 + 11 * i} ${-17 - i * 4})`} fill={PIC.greenLight}>
                    <ellipse cy="-6" rx="3" ry="7" transform="rotate(-12)" />
                    <ellipse cy="6" rx="3" ry="7" transform="rotate(-47)" />
                  </g>
                ))}
              </g>
            ))}
            <Bloom x={99} y={20} r={0.85} />
            <Bloom x={140} y={19} r={0.8} />
            <Bloom x={110} y={36} r={0.74} />
            <Bloom x={131} y={37} r={0.76} />
          </>
        )}
        <defs>
          <radialGradient id={shade} cx=".36" cy=".23" r=".92">
            <stop stopColor={green} />
            <stop offset=".55" stopColor={green} />
            <stop offset="1" stopColor={PIC.greenDeep} stopOpacity=".29" />
          </radialGradient>
        </defs>
        <g fill={green}>
          <ellipse cx="120" cy="131" rx="69" ry="60" />
          {ring(26).map((a, i) => (
            <circle
              key={a}
              cx={120 + 65 * Math.sin((a * Math.PI) / 180)}
              cy={130 + 56 * Math.cos((a * Math.PI) / 180)}
              r={10 + (i % 3)}
            />
          ))}
          <ellipse cx="120" cy="131" rx="72" ry="62" fill={`url(#${shade})`} />
          {ring(24).map((a, i) => {
            const x = 120 + (i % 2 ? 60 : 46) * Math.sin((a * Math.PI) / 180)
            const y = 130 + (i % 2 ? 51 : 38) * Math.cos((a * Math.PI) / 180)
            return (
              <g
                key={i}
                transform={`translate(${x} ${y}) rotate(${a * 2})`}
                fill={i % 3 ? PIC.greenPale : PIC.olive}
                opacity=".22"
              >
                <circle r="3.6" />
                <circle cx="4" cy="-2" r="2.7" />
                <circle cx="-4" cy="-1" r="2.4" />
              </g>
            )
          })}
          <path
            d="M55 150Q61 182 99 178Q140 193 176 166Q167 196 119 195Q69 194 55 150"
            fill={PIC.greenDeep}
            opacity=".13"
          />
          {[76, 164].map((x) => (
            <g key={x}>
              <ellipse cx={x} cy="188" rx="17" ry="9" />
              <ellipse cx={x} cy="191" rx="16" ry="7" fill={PIC.greenDeep} opacity=".13" />
            </g>
          ))}
        </g>
        <g fill={PIC.redLight}>
          <ellipse cx="84" cy="141" rx="12" ry="6" />
          <ellipse cx="156" cy="141" rx="12" ry="6" />
        </g>
        <path d="M109 136Q120 141 131 136Q128 150 120 150T109 136" fill={PIC.plum} />
        <ellipse cx="120" cy="146" rx="6" ry="3" fill={PIC.redLight} />
        {[96, 144].map((x) => (
          <g key={x}>
            <ellipse cx={x} cy="125" rx="8" ry="10" fill={PIC.greenDeep} />
            <circle cx={x - 2} cy="121" r="3" fill={PIC.paper} />
            <circle cx={x + 3} cy="128" r="1.5" fill={PIC.paper} />
          </g>
        ))}
        {health?.wilted && <g fill="#66656b">
          <circle cx="86" cy="95" r="17" />
          <circle cx="110" cy="85" r="9" />
          <circle cx="164" cy="157" r="14" />
        </g>}
        {look.glasses === 'shades' && (
          <g fill={PIC.lavender}>
            <path d="M61 115H179V122L168 123Q162 155 132 135L125 122H115L108 135Q78 155 72 123L61 122Z" />
            <path d="M83 120l-4 7m11-7-7 12m58-12-6 10" stroke={PIC.lavenderPale} strokeWidth="4" />
          </g>
        )}
        {look.glasses === 'round' && (
          <g fill="none" stroke={PIC.plum} strokeWidth="4">
            <circle cx="96" cy="125" r="17" />
            <circle cx="144" cy="125" r="17" />
            <path d="M113 124q7-5 14 0M79 120l-20-4m102 4 20-4" />
          </g>
        )}
        {look.knot && (
          <path
            d="M56 151Q120 180 184 151M59 157Q120 174 181 157"
            fill="none"
            stroke={look.knot === 'twine' ? PIC.amberPale : PIC.red}
            strokeWidth="4"
          />
        )}
        {look.knot === 'twine' && (
          <path
            d="M120 164q-22-15-17-2q5 6 17 2q22-15 17-2q-5 6-17 2l-9 14m9-14 9 14"
            fill="none"
            stroke={PIC.paper}
            strokeWidth="3"
          />
        )}
        {look.knot === 'bow' && (
          <g fill={PIC.redLight}>
            <path d="M120 164Q87 137 95 169Q96 178 120 164Q144 178 145 169Q153 137 120 164L136 182L125 181L120 168L115 181L104 182Z" />
            <circle cx="120" cy="164" r="7" fill={PIC.red} />
          </g>
        )}
        {look.knot === 'bell' && (
          <g>
            <circle cx="120" cy="170" r="12" fill={PIC.amberLight} />
            <path d="M109 167h22m-11 6v9" stroke={PIC.amberDeep} strokeWidth="3" />
            <circle cx="120" cy="174" r="3" fill={PIC.amberDeep} />
          </g>
        )}
        {[-1, 1].map((side) => (
          <g key={side} transform={`translate(120 154) scale(${side} 1)`}>
            <ellipse cx="57" cy="4" rx="14" ry="22" transform="rotate(47 57 4)" fill={PIC.greenDeep} opacity=".22" />
            <ellipse cx="57" cy="-1" rx="14" ry="22" transform="rotate(47 57 -1)" fill={green} />
          </g>
        ))}
      </g>
      {look.base === 'pot' && (
        <g>
          <path d="M57 170H183L174 199Q120 211 66 199Z" fill={PIC.coral} />
          <rect x="51" y="163" width="138" height="14" rx="6" fill={PIC.redLight} />
          <path
            d="M70 187l10 7 10-7 10 7 10-7 10 7 10-7 10 7 10-7 10 7 10-7"
            fill="none"
            stroke={PIC.amberPale}
            strokeWidth="3"
          />
        </g>
      )}
      {[look.decor ? 42 : 0, look.friend === 'cat' ? 200 : 0].filter(Boolean).map((x) => (
        <g key={x}>
          <ellipse cx={x} cy="201" rx="33" ry="6" fill={PIC.green} />
          <Bloom x={x - 24} y={200} r={0.28} />
          <Bloom x={x + 22} y={201} r={0.3} />
        </g>
      ))}
      {look.decor === 'mushroom' && (
        <g>
          <rect x="35" y="176" width="21" height="25" rx="8" fill={PIC.amberPale} />
          <path d="M20 182Q22 143 46 150Q68 151 71 182Q46 188 20 182" fill={PIC.red} />
          <g fill={PIC.paper}>
            <circle cx="35" cy="169" r="5" />
            <circle cx="48" cy="158" r="4" />
            <circle cx="57" cy="175" r="5" />
          </g>
        </g>
      )}
      {look.decor === 'house' && (
        <g>
          <path d="M22 173l24-24 24 24v27H22Z" fill={PIC.amberLight} />
          <path d="M17 174l29-27 29 27" stroke={PIC.red} strokeWidth="8" strokeLinecap="round" fill="none" />
          <rect x="37" y="179" width="16" height="22" rx="6" fill={PIC.amber} />
        </g>
      )}
      {look.friend === 'bee' && (
        <g transform="translate(197 57) rotate(19)">
          <path
            d="M0 0Q-30-32-6-29Q0-28 0 0Q14-38 21-21Q21-12 0 0"
            fill={PIC.bluePale}
            stroke={PIC.blueLight}
            strokeWidth="2"
          />
          <ellipse rx="21" ry="14" fill={PIC.amberLight} />
          <path d="M0-14v28m11-25v22" stroke={PIC.amberDeep} strokeWidth="6" />
          <circle cx="-12" cy="-2" r="3" fill={PIC.amberDeep} />
        </g>
      )}
      {look.friend === 'cat' && (
        <g fill={PIC.amberLight}>
          <path d="M179 171L177 148L193 159H205L222 148L220 174Q228 202 200 202Q169 202 179 171" />
          <ellipse cx="200" cy="184" rx="17" ry="13" fill={PIC.amberPale} />
          <path d="M187 175q4 5 8 0m10 0q4 5 8 0m-16 7h6" stroke={PIC.coral} fill="none" strokeWidth="3" />
        </g>
      )}
    </svg>
  )
}
