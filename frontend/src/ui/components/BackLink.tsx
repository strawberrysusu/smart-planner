// 중첩 화면(목표·팀·면접 연습 등)에서 이전 화면으로 돌아가는 버튼이에요.
// 화면 제목의 첫 글자 위(왼쪽)에 놓아서, 어디서든 같은 자리에서 뒤로 갈 수 있게 해요.
type Props = {
  onClick: () => void
  label?: string
  autoFocus?: boolean
  /** 바깥 레이아웃에 맞춰 여백만 더할 때 써요. */
  className?: string
}

function BackLink({ onClick, label = '뒤로', autoFocus = false, className = '' }: Props) {
  return (
    <button
      type="button"
      autoFocus={autoFocus}
      className={`back-link ${className}`.trim()}
      onClick={onClick}
    >
      <svg
        aria-hidden="true"
        width="18"
        height="18"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        strokeWidth="2"
        strokeLinecap="round"
        strokeLinejoin="round"
      >
        <path d="M19 12H5M11 18l-6-6 6-6"></path>
      </svg>
      {label}
    </button>
  )
}

export default BackLink
