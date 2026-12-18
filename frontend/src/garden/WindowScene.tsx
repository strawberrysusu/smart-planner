import { useId, type ReactNode } from 'react'

function Curtain() {
  return (
    <g>
      <path d="M24 14H155Q145 149 82 221L97 361H24Z" fill="var(--drape)" />
      <path d="M54 14H82Q79 172 64 220L73 361H46L53 220Z" fill="#ab573b" opacity=".2" />
      <path d="M104 14H130Q108 156 76 220L89 361H80L70 220Z" fill="#fff5dd" opacity=".24" />
      <rect x="24" y="210" width="68" height="13" rx="6" fill="var(--tie)" />
    </g>
  )
}

export function WindowScene({ children }: { children: ReactNode }) {
  const sky = useId()
  return (
    <div className="kg-window">
      <svg aria-hidden="true" viewBox="0 0 480 420" preserveAspectRatio="none">
        <defs>
          <linearGradient id={sky} x2="0" y2="1">
            <stop stopColor="var(--sky)" />
            <stop offset="1" stopColor="var(--horizon)" />
          </linearGradient>
        </defs>
        <rect width="480" height="420" fill="var(--wall)" />
        <rect x="33" y="17" width="414" height="350" fill={`url(#${sky})`} />
        <circle cx="327" cy="94" r="31" fill="var(--sun)" />
        <circle cx="327" cy="94" r="39" fill="var(--sun)" opacity=".14" />
        <g fill="#fff" opacity=".75">
          <ellipse cx="157" cy="112" rx="39" ry="10" />
          <ellipse cx="161" cy="103" rx="21" ry="15" />
          <ellipse cx="354" cy="148" rx="23" ry="6" />
          <ellipse cx="349" cy="143" rx="12" ry="8" />
        </g>
        <path d="M30 276Q133 185 295 257T450 254V360H30Z" fill="var(--far)" />
        <path d="M28 312Q93 265 198 287Q341 213 450 264V361H28Z" fill="var(--near)" />
        <path d="M240 15V357M33 178H447" stroke="var(--frame)" strokeWidth="10" />
        <rect x="34" y="20" width="412" height="339" fill="none" stroke="var(--frame)" strokeWidth="17" />
        <Curtain />
        <g transform="translate(480 0) scale(-1 1)">
          <Curtain />
        </g>
        <rect x="12" y="9" width="456" height="10" rx="5" fill="#996042" />
        {[15, 465].map((x) => (
          <circle key={x} cx={x} cy="14" r="9" fill="#855035" />
        ))}
        <path fill="var(--wood)" d="M0 350H480V420H0Z" />
        <path fill="#784629" opacity=".32" d="M0 394H480V420H0Z" />
        <path stroke="#ffedd4" opacity=".5" strokeWidth="6" d="M0 351H480" />
        <ellipse cx="240" cy="375" rx="142" ry="12" fill="#7f5135" opacity=".15" />
      </svg>
      {children}
    </div>
  )
}
