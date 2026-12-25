const ko = {
  title: '본인 확인',
  intro: '이 탭에서만 10분 동안 인증이 유지돼요.',
  expired: '인증 시간이 지났어요. 계속하려면 다시 본인 확인을 해 주세요.',
  googleHint: '연결한 Google 계정으로 확인하세요.',
  plannerPassword: '또는 펜타스크 비밀번호',
  googleLoading: 'Google 버튼을 불러오고 있어요.',
  googleRetry: 'Google 버튼 다시 불러오기',
  googleUnavailable: 'Google 버튼을 불러오지 못했어요. 네트워크와 브라우저 설정을 확인해 주세요.',
  REAUTH_GOOGLE: 'Google 인증을 완료하지 못했어요. 연결한 Google 계정으로 다시 시도해 주세요.',
  password: '현재 비밀번호',
  emailInstead: '이메일 인증번호로 확인하기',
  socialHint: '펜타스크 비밀번호를 만든 적이 없다면 가입할 때 인증한 이메일로 확인해 주세요.',
  passwordHint: '비밀번호를 모르거나 만든 적이 없다면 로그아웃 후 비밀번호 찾기에서 설정해 주세요.',
  passwordInstead: '비밀번호로 확인하기',
  code: '인증번호 6자리',
  emailHint: '가입한 이메일로 인증번호를 보내 드려요.',
  send: '인증번호 받기',
  resend: '인증번호 다시 받기',
  sending: '보내는 중…',
  sent: '인증번호를 보냈어요. 5분 안에 입력해 주세요.',
  wait: (seconds: number) => `${seconds}초 후 다시 받기`,
  cancel: '취소',
  verify: '확인',
  verifying: '확인 중…',
  missing: '현재 비밀번호를 입력해 주세요.',
  invalid: '인증번호는 숫자 6자리로 입력해 주세요.',
  retry: '인증 방법 다시 불러오기',
  failed: '요청을 처리하지 못했어요. 잠시 후 다시 시도해 주세요.',
  REAUTH_PASSWORD: '비밀번호가 맞지 않아요. 다시 입력해 주세요.',
  REAUTH_CODE: '인증번호가 맞지 않거나 만료됐어요. 번호를 확인하거나 다시 받아 주세요.',
  REAUTH_LIMIT: '본인 확인에 5회 실패했어요. 10분 후 다시 시도해 주세요.',
  REAUTH_SEND_LIMIT: '인증번호는 1분 후 다시 받을 수 있어요.',
  REAUTH_MAIL: '지금은 이메일을 보낼 수 없어요. 비밀번호로 확인하거나 잠시 후 다시 시도해 주세요.',
  REAUTH_REQUIRED: '본인 확인이 필요해요. 다시 시도해 주세요.',
}

const en: typeof ko = {
  title: 'Verify your identity',
  intro: 'Verification lets you open account settings in this tab for 10 minutes.',
  expired: 'Your verification has expired. Verify your identity again to continue.',
  googleHint: 'Verify with your linked Google Account.',
  plannerPassword: 'Or enter your pentask password',
  googleLoading: 'Loading the Google button…',
  googleRetry: 'Reload the Google button',
  googleUnavailable: 'The Google button could not load. Check your network and browser settings.',
  REAUTH_GOOGLE: 'Google verification failed. Try again with your linked Google Account.',
  password: 'Current password',
  emailInstead: 'Use an email code instead',
  socialHint: 'If you haven’t set a pentask password, use the email you verified at sign-up.',
  passwordHint: 'If you forgot your password or never set one, sign out and use “Forgot password?” to set one.',
  passwordInstead: 'Use your password instead',
  code: '6-digit verification code',
  emailHint: 'We’ll send a code to the email address on your account.',
  send: 'Send code',
  resend: 'Resend code',
  sending: 'Sending…',
  sent: 'Code sent. Enter it within 5 minutes.',
  wait: seconds => `Resend in ${seconds}s`,
  cancel: 'Cancel',
  verify: 'Verify',
  verifying: 'Verifying…',
  missing: 'Enter your current password.',
  invalid: 'Enter the 6-digit code.',
  retry: 'Reload verification methods',
  failed: 'We couldn’t process your request. Please try again shortly.',
  REAUTH_PASSWORD: 'Incorrect password. Please try again.',
  REAUTH_CODE: 'The code is incorrect or expired. Check the code or request a new one.',
  REAUTH_LIMIT: 'Verification failed 5 times. Try again in 10 minutes.',
  REAUTH_SEND_LIMIT: 'Wait 1 minute before requesting another code.',
  REAUTH_MAIL: 'We can’t send email right now. Use your password or try again later.',
  REAUTH_REQUIRED: 'Please verify your identity again.',
}

const ja: typeof ko = {
  title: '本人確認',
  intro: '確認後10分間は、このタブでのみアカウント設定を開けます。',
  expired: '認証の有効期限が切れました。続けるには、もう一度本人確認をしてください。',
  googleHint: '連携した Google アカウントで本人確認できます。',
  plannerPassword: 'または pentask のパスワード',
  googleLoading: 'Google ボタンを読み込んでいます。',
  googleRetry: 'Google ボタンを再読み込み',
  googleUnavailable: 'Google ボタンを読み込めませんでした。ネットワークとブラウザの設定を確認してください。',
  REAUTH_GOOGLE: 'Google での本人確認ができませんでした。連携した Google アカウントで再度お試しください。',
  password: '現在のパスワード',
  emailInstead: 'メールの認証コードで確認する',
  socialHint: 'pentaskのパスワードを設定していない場合は、登録時に確認したメールアドレスで本人確認してください。',
  passwordHint: 'パスワードを忘れた場合や未設定の場合は、ログアウト後に「パスワードを忘れた方」から設定してください。',
  passwordInstead: 'パスワードで確認する',
  code: '認証コード（6桁）',
  emailHint: '登録したメールアドレスに認証コードを送信します。',
  send: '認証コードを送信',
  resend: '認証コードを再送信',
  sending: '送信中…',
  sent: '認証コードを送信しました。5分以内に入力してください。',
  wait: seconds => `${seconds}秒後に再送信できます`,
  cancel: 'キャンセル',
  verify: '確認',
  verifying: '確認中…',
  missing: '現在のパスワードを入力してください。',
  invalid: '認証コードを6桁の数字で入力してください。',
  retry: '認証方法を再読み込み',
  failed: '処理できませんでした。しばらくしてからもう一度お試しください。',
  REAUTH_PASSWORD: 'パスワードが違います。もう一度入力してください。',
  REAUTH_CODE: '認証コードが正しくないか、有効期限が切れています。コードを確認するか、再送信してください。',
  REAUTH_LIMIT: '本人確認に5回失敗しました。10分後にもう一度お試しください。',
  REAUTH_SEND_LIMIT: '認証コードは1分後に再送信できます。',
  REAUTH_MAIL: '現在メールを送信できません。パスワードを使うか、しばらくしてからもう一度お試しください。',
  REAUTH_REQUIRED: 'もう一度本人確認をしてください。',
}

export const reauthText = { ko, en, ja }

export function reauthError(text: typeof ko, code: string) {
  switch (code) {
    case 'REAUTH_PASSWORD':
    case 'REAUTH_CODE':
    case 'REAUTH_GOOGLE':
    case 'REAUTH_LIMIT':
    case 'REAUTH_SEND_LIMIT':
    case 'REAUTH_MAIL':
    case 'REAUTH_REQUIRED':
      return text[code]
    default:
      return text.failed
  }
}
