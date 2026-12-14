import './AuthPolicies.css'

export default function AuthPolicies() {
  return (
    <nav className="auth-policies" aria-label="약관 및 개인정보 안내">
      <a href="/terms.html" target="_blank" rel="noopener noreferrer" aria-label="이용약관 안내 (새 탭)">이용약관 안내</a>
      <a href="/privacy.html" target="_blank" rel="noopener noreferrer" aria-label="개인정보 처리 안내 (새 탭)">개인정보 처리 안내</a>
    </nav>
  )
}
