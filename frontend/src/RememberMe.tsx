import { tr } from './i18n'
import { useState } from 'react'

type Props = {
  checked: boolean
  onChange: (checked: boolean) => void
  disabled?: boolean
}

export default function RememberMe({ checked, onChange, disabled = false }: Props) {
  const [details, setDetails] = useState(false)
  return (
    <div className="auth-remember">
      <label className="remember-login">
        <input type="checkbox" checked={checked} onChange={event => onChange(event.target.checked)}
          disabled={disabled} aria-describedby="remember-login-help" />
        {tr('이 기기에서 로그인 유지')}
      </label>
      <button className="auth-details" type="button" aria-expanded={details} aria-controls="remember-login-details"
        onClick={() => setDetails(!details)}>{details ? tr('접기') : tr('자세히')}</button>
      <p id="remember-login-help" className="auth-hint">{tr('개인 기기에서만 선택하세요.')}</p>
      <p id="remember-login-details" className="auth-hint" hidden={!details}>
        {tr('선택하면 브라우저를 닫아도 로그인이 유지돼요. 공용 PC에서는 선택하지 말고 사용 후 꼭 로그아웃하세요.')}
      </p>
    </div>
  )
}
