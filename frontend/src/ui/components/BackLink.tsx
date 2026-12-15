type Props = {
  onClick: () => void
  label?: string
  autoFocus?: boolean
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
