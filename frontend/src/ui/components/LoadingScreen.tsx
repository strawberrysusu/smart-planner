import { tr } from '../../i18n'

export function LoadingScreen() {
  return <p data-loading-screen role="status">{tr('확인 중...')}</p>
}
