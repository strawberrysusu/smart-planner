import type { ReactElement } from 'react'

function Spark({ x, y }: { x: number; y: number }) {
  return (
    <path transform={`translate(${x} ${y})`} fill="#fffbd9" stroke="#e99932" strokeWidth="0.8"
      d="M0-3Q.5-.5 2.6 0Q.5.5 0 3Q-.5.5-2.6 0Q-.5-.5 0-3Z" />
  )
}

function Bowl({ color, soup }: { color: string; soup: string }) {
  return (
    <g>
      <rect x="13" y="31" width="14" height="6" rx="2.5" fill={color} />
      <path fill={color} d="M2.5 19C4 40 36 40 37.5 19Z" />
      <path fill="#392032" opacity=".22" stroke="none" d="M5 25Q22 36 34 22L36 24C30 37 12 37 5 25" />
      <ellipse cx="20" cy="19" rx="17.5" ry="8" fill="#fff5d9" />
      <ellipse cx="20" cy="19" rx="15" ry="6" strokeWidth="1" fill={soup} />
      <path d="M9 27l3 2" stroke="#fff" opacity=".8" />
    </g>
  )
}

function RiceCake({ x, y, angle }: { x: number; y: number; angle: number }) {
  return (
    <g transform={`translate(${x} ${y}) rotate(${angle})`} strokeWidth="1.4">
      <rect width="16" height="7" rx="3.5" fill="#ff652c" />
      <path d="M3 2.3H9" stroke="#ffca84" />
      <ellipse cx="13" cy="3.5" rx="2.6" ry="3.2" fill="#ffb458" stroke="#a0351c" />
    </g>
  )
}

function Roll({ x, y, angle }: { x: number; y: number; angle: number }) {
  return (
    <g transform={`translate(${x} ${y}) rotate(${angle})`}>
      <path fill="#273147" d="M-9.5 0V6a9.5 7.5 0 0 0 19 0V0Z" />
      <path stroke="#66788d" d="M-6 6v3m3-2v3" />
      <ellipse rx="9.5" ry="8" fill="#495565" />
      <ellipse rx="7.6" ry="6.3" fill="#fffdf0" stroke="none" />
      <g strokeWidth=".8">
        <rect x="-5" y="-3" width="5" height="5.5" rx="1" fill="#ffce25" />
        <rect x="0" y="-4" width="4" height="5" rx="1" fill="#ff8064" />
        <path fill="#4ab853" d="M-2 2Q0-1 2 1Q6-1 4 3Q2 6-2 4Z" />
      </g>
    </g>
  )
}

const dishes: Record<string, ReactElement> = {
  김치찌개: (
    <g>
      <path stroke="#af8170" fill="none" d="M14 8c-3-3 2-3 0-6m6 5c-2-2 2-3 1-5m5 6q-1-2 1-4" />
      <path fill="#535364" d="M5 17H3q-3 3 0 6h3l2 8c2 6 22 6 24 0l2-8h3q3-3 0-6h-2Z" />
      <path fill="#313044" stroke="none" d="M8 27Q28 32 34 20l-3 11q-11 7-22 0Z" />
      <ellipse cx="20" cy="17" rx="17" ry="9" fill="#636577" />
      <ellipse cx="20" cy="17" rx="14.5" ry="7" fill="#eb3e21" strokeWidth="1.3" />
      <path fill="#ff8a37" stroke="#a92d1c" strokeWidth="1.3" d="M16 20l10-9 5 5-3 1-1 3-6 2Z" />
      <path stroke="#ffe28a" d="M21 19l5-4M8 19l4 2" />
      <path fill="#ffc76c" strokeWidth="1.3" d="M8 12l7-3 5 3v5l-7 2-5-3Z" />
      <path fill="#fff7cf" strokeWidth="1.2" d="M8 12l7-3 5 3-7 3Z" />
      <path stroke="#533828" strokeWidth="1.2" d="M13 15v4" />
      <path fill="#86cd49" strokeWidth="1.3" d="M18 14l4-7 3 2-4 6 7-3 1 3-9 2Z" />
      <path stroke="#a7aec4" d="M10 27l1 3 3 1" fill="none" />
      <Spark x={34} y={8} />
    </g>
  ),
  돈가스: (
    <g>
      <ellipse cx="20" cy="22" rx="18.5" ry="13" fill="#badfe8" />
      <ellipse cx="20" cy="20" rx="18.5" ry="12" fill="#fffbee" />
      <path fill="#fffef4" d="M5 17Q3 11 7 10Q8 6 12 7Q17 5 18 10Q22 11 19 17Z" />
      <path fill="#8dcc46" d="M19 16Q16 9 22 10Q24 4 28 8Q34 6 33 12Q37 14 33 19Z" />
      <path stroke="#edff99" d="M22 12l5 4-1-6m2 5 3-4" fill="none" />
      <circle cx="32" cy="17" r="3.6" fill="#f0353e" />
      <g transform="rotate(-14 19 22)">
        <rect x="5" y="15" width="28" height="14" rx="6" fill="#c56221" />
        <rect x="5" y="13" width="28" height="13" rx="6" fill="#ffb632" />
        <path d="M10 16c3 0 0 6 3 6s1-6 4-6 1 6 4 6 1-6 4-6 1 5 4 5" fill="none" stroke="#8f361e" strokeWidth="2.8" />
        <path d="M12 13v15m7-15v16m7-16v15" strokeWidth="1.4" />
        <path d="M7.5 19l1-2m6 7h1m6-9h1m5 9h1" stroke="#fff5a0" />
      </g>
      <Spark x={19} y={5} />
    </g>
  ),
  비빔밥: (
    <g transform="rotate(-10 20 20)">
      <circle cx="20" cy="21" r="17.5" fill="#286971" />
      <circle cx="20" cy="19" r="17.5" fill="#59c3b5" />
      <circle cx="20" cy="19" r="14.7" fill="#fff9db" strokeWidth="1.2" />
      <g fill="none" strokeWidth="2.8">
        <path d="M8 15l8 3m-6-6 6 4m-3-7 5 5" stroke="#ff7629" />
        <path d="M18 7l1 7m3-7-1 6m5-5-3 6" stroke="#65b82e" />
        <path d="M29 11l-5 5m7-2-5 4m6 0-6 2" stroke="#844120" />
        <path d="M32 22l-7-1m5 5-7-3m4 6-5-5" stroke="#248657" />
        <path d="M23 31l-3-7m-1 7-1-6m-3 5 1-6" stroke="#ffb319" />
        <path d="M12 28l4-6m-7 3 6-5m-8 1 7-2" stroke="#d93928" />
      </g>
      <path fill="#fffef2" strokeWidth="1.4" d="M12 17Q12 12 18 12Q23 8 26 14Q31 18 27 22Q26 28 19 26Q11 28 12 22Q9 19 12 17Z" />
      <circle cx="20" cy="19" r="4.6" fill="#ffad0a" stroke="#e6770c" strokeWidth="1.2" />
      <path d="M17.5 18l1-1" stroke="#fffbc0" />
      <Spark x={34} y={6} />
    </g>
  ),
  짜장면: (
    <g>
      <Bowl color="#80c9ff" soup="#492323" />
      <path fill="none" stroke="#ffc446" d="M8 18q2-4 6-2m11 0q5-2 7 3m-3 2 2-1M9 20l2 1" />
      <g fill="none" strokeWidth="2.6">
        <path d="M12 6L37 2m-25 7 25-3" />
        <path d="M12 6L37 2m-25 7 25-3" stroke="#e88332" strokeWidth="1" />
        <path d="M14 17c-3-4 4-6 2-10q-1-3-3 0m5 11c-4-5 4-7 1-13m3 12c-3-4 3-6 0-12" stroke="#592c20" strokeWidth="4.2" />
        <path d="M14 17c-3-4 4-6 2-10q-1-3-3 0m5 11c-4-5 4-7 1-13m3 12c-3-4 3-6 0-12" stroke="#e69539" strokeWidth="1.6" />
      </g>
      <path stroke="#945127" strokeWidth="3" d="M11 19l2 1m5 1 2-1m3-4 2 1" />
      <path stroke="#91dd54" d="M20 19l7-6m-4 7 6-5m-3 6 4-3" />
      <path stroke="#ffe9bc" d="M13 19h.5m4-12v1" />
      <Spark x={7} y={8} />
    </g>
  ),
  떡볶이: (
    <g>
      <path fill="#ef6352" d="M2 20l5 11q1 4 13 4t13-4l5-11Z" />
      <ellipse cx="20" cy="20" rx="18" ry="9" fill="#fff7d6" />
      <ellipse cx="20" cy="20" rx="15.5" ry="7" fill="#c72816" stroke="none" />
      <path d="M25 16L35 3" strokeWidth="3.5" />
      <path d="M25 16L35 3" stroke="#ffce76" strokeWidth="1.5" />
      <RiceCake x={14} y={5} angle={15} />
      <RiceCake x={4} y={16} angle={-22} />
      <RiceCake x={18} y={17} angle={-12} />
      <RiceCake x={8} y={17} angle={12} />
      <RiceCake x={19} y={23} angle={-25} />
      <path stroke="#fff6b7" d="M10 30l5 1" />
      <path stroke="#468838" strokeWidth="3" d="M13 14l2 2m8-4-2 3m4 8 2 1" />
      <Spark x={8} y={7} />
    </g>
  ),
  제육볶음: (
    <g>
      <path fill="#66b93a" d="M18 35Q10 38 8 32Q1 32 4 25Q0 21 4 17Q0 10 8 10Q7 3 15 6Q19 0 24 6Q32 2 32 10Q39 10 36 17Q41 23 35 26Q37 32 29 32Q27 38 18 35Z" />
      <path d="M20 35V9m0 22L7 21m13 5 12-11M20 20l-9-9m9 21 11-7" stroke="#c9f26b" fill="none" />
      <g strokeWidth="1.6">
        <path fill="#ff8137" d="M9 21Q5 15 13 14Q17 7 23 12Q30 8 31 16L28 23Z" />
        <path fill="#e44224" d="M11 20Q14 14 19 19L26 15Q32 12 34 19Q34 23 29 24Q28 31 21 28Q13 33 11 27Q3 27 6 22Q7 19 11 20Z" />
        <path fill="#ff6433" d="M9 23Q16 18 20 22Q24 26 29 20L28 25Q23 30 18 26Q16 23 12 27Z" />
      </g>
      <path d="M9 17q6-3 9 0m4 5 5-4m-16 6 3-1" stroke="#ffb75c" fill="none" />
      <path fill="#dbf58a" strokeWidth="1.3" d="M15 13l2-3 4 3 6-6 2 3-7 7Z" />
      <path stroke="#fff8c7" d="M12 21l1-1m5 3 1 1m9-6h1" />
      <Spark x={34} y={6} />
    </g>
  ),
  햄버거: (
    <g>
      <rect x="4" y="24" width="32" height="12" rx="6" fill="#e3892d" />
      <path fill="#ffbe4e" stroke="none" d="M6 28h27q-2 6-11 6H11q-5 0-5-6" />
      <rect x="2.5" y="20" width="35" height="10" rx="5" fill="#723222" />
      <path d="M7 26l2 1m4 0h2m14 0 3-1" stroke="#b86838" />
      <path fill="#ffdc30" d="M4 22l11-4 21 4-12 6-7-4-7 1Z" />
      <rect x="4" y="15" width="32" height="7" rx="3.5" fill="#f44332" />
      <path fill="#91cf30" d="M4 13h32q5 5-1 6-4-3-8 0-4 3-8 0-3-3-7 0-4 2-6 0-6 0-2-6Z" />
      <path fill="#f69a22" d="M3 13C6 0 34 0 37 13Q38 17 33 17H7Q2 17 3 13Z" />
      <path fill="#ffbf45" stroke="none" d="M5 13C9 1 31 3 33 12Q22 15 5 13" />
      <path stroke="#fff4bd" d="M8 12l2-2m6-2 1 1m6-1 1-1m4 5 1-1m-10 2 1-1" />
      <Spark x={34} y={5} />
    </g>
  ),
  짬뽕: (
    <g>
      <Bowl color="#f45042" soup="#ef441c" />
      <path stroke="#ffcd43" fill="none" d="M7 19q2-3 6 0t7 0 7 0 6 0M11 22q2-2 5 0t6 0 6 0" />
      <path stroke="#fff1ca" fill="none" d="M7 27Q20 35 33 27" />
      <path fill="#344761" d="M9 19Q3 7 9 6Q16 5 17 18Z" />
      <path fill="#fba838" strokeWidth="1.2" d="M12 18Q7 11 10 10Q13 9 16 17Z" />
      <path stroke="#529739" strokeWidth="3" d="M13 18l4-10m-3 11 6-4" />
      <path fill="#ff7752" d="M27 17Q30 15 28 12Q31 10 28 8Q27 4 23 5Q19 4 18 9Q15 13 20 17L16 21Q21 23 23 19L26 22Q29 21 27 17Z" />
      <path fill="#fff1cf" strokeWidth="1.4" d="M25 16Q21 14 23 11Q26 9 27 14Z" />
      <path stroke="#ffdfb1" d="M19 10l2 1m1-4 1 1m3-1-1 2" />
      <path fill="#faf0da" strokeWidth="1.4" d="M29 19l2-8 5 3-4 7Z" />
      <Spark x={34} y={6} />
    </g>
  ),
  김밥: (
    <g>
      <Roll x={20} y={10} angle={8} />
      <Roll x={11} y={22} angle={-13} />
      <Roll x={29} y={23} angle={14} />
      <Spark x={6} y={8} />
      <Spark x={34} y={11} />
    </g>
  ),
  불고기: (
    <g>
      <path fill="#71433a" d="M5 24h30v5q-15 13-30 0Z" />
      <ellipse cx="20" cy="22" rx="18.5" ry="11" fill="#505065" />
      <ellipse cx="20" cy="22" rx="15.5" ry="8.5" fill="#77341d" />
      <g strokeWidth="1.5">
        <path fill="#c07336" d="M6 18Q5 13 11 13Q12 8 18 11Q23 7 26 12Q34 10 34 19L26 23 9 22Z" />
        <path fill="#a45429" d="M6 24Q3 19 9 18Q13 14 17 18Q21 14 25 17Q32 14 34 20Q37 26 29 26Q24 32 19 28Q15 31 10 26Z" />
        <path fill="#d58849" d="M9 22Q13 18 17 21T28 19L30 23Q24 28 17 25Q14 22 11 26Z" />
        <path fill="#ffe9b4" d="M25 11l4-2 3 8-5 1Z" />
        <path fill="#b8764f" d="M20 12Q19 5 26 4Q32 3 34 9Q30 13 20 12Z" />
      </g>
      <path stroke="#fff2c5" d="M24 9l3-2m2 2-4-2M8 20h1m5 3 1-1m6 2 1 1m5-4h1" />
      <path fill="none" stroke="#8eca45" strokeWidth="2.8" d="M11 10q5 9 12 9m-7-12 2 8 5-1" />
      <Spark x={6} y={9} />
    </g>
  ),
}

export default function FoodArt({ title }: { title: string }) {
  if (!Object.hasOwn(dishes, title)) return null

  return (
    <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 40 40" width="100%" height="100%" aria-hidden="true"
      fill="none" stroke="#41252a" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round">
      {dishes[title]}
    </svg>
  )
}
