import type { ReactNode } from 'react'

function Pine({ x, y }: { x: number; y: number }) {
  return (
    <path
      transform={`translate(${x} ${y})`}
      d="M0 0h2v5h2v4h2v3H4v2h3v4H5v2h3v4H2v4H0v-4h-6v-4h3v-2h-2v-4h3v-2h-2V9h2V5h2Z"
    />
  )
}

export function Meadow({ children }: { children: ReactNode }) {
  return (
    <div className="kg-meadow">
      <svg aria-hidden="true" viewBox="0 0 144 96" preserveAspectRatio="none" shapeRendering="crispEdges">
        <path fill="var(--sun)" d="M99 18h11v2h4v3h3v4h2v12h-2v4h-3v3h-4v2H99v-2h-4v-3h-3v-4h-2V27h2v-4h3v-3h4Z" />
        <path
          fill="var(--cloud)"
          d="M8 26h8v-3h5v-5h13v3h5v4h7v3H8ZM83 36h18v2H83ZM107 29h7v-4h8v-3h8v4h5v3h9v2h-37Z"
        />
        <path
          fill="#fff4ce"
          d="M17 8h1v2h2v1h-2v2h-1v-2h-2v-1h2ZM52 15h1v1h-1ZM85 8h1v3h3v1h-3v3h-1v-3h-3v-1h3ZM129 9h1v1h-1ZM37 36h2v2h-2Z"
        />
        <path fill="#a477ba" d="M0 36h11v4h6v4h8v4h10v5h41v-4h8v-4h7v-4h5v-3h8v4h6v5h18v-8h16v22H0Z" />
        <path fill="#675697" d="M0 45h21v6h14v4h13v3h55v-5h10v-5h7v-4h12v-8h12v27H0Z" />
        <path fill="#9282d0" d="M0 59h144v21H0Z" />
        <path
          fill="#ffbea9"
          d="M85 59h31v2H85ZM99 63h15v1H99ZM91 66h16v1H91ZM24 61h21v1H24ZM33 66h8v1h-8ZM114 69h8v1h-8Z"
        />
        <g fill="#453972">
          {[1, 10, 19, 126, 137, 144].map((x, i) => (
            <Pine key={x} x={x} y={35 + (i % 3) * 6} />
          ))}
        </g>
        <g fill="#282449">
          {[1, 13, 29, 116, 132, 142].map((x, i) => (
            <Pine key={x} x={x} y={45 + (i % 3) * 5} />
          ))}
          <path d="M0 64h19v5h16v4h74v-4h18v-5h17v32H0Z" />
        </g>
        <path fill="#78c590" d="M10 80h14v-5h17v-3h62v3h17v5h14v6H10Z" />
        <path fill="#3d807b" d="M10 84h18v2h20v-2h9v2h44v-2h33v5h-20v3H29v-3H10Z" />
        <path fill="#fff4aa" d="M16 78h2v2h-2ZM32 73h2v2h-2ZM121 78h2v2h-2ZM109 82h2v2h-2ZM39 82h2v2h-2Z" />
      </svg>
      {children}
    </div>
  )
}
