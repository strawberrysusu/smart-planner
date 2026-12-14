// 이 파일 한눈에 보기: language.ts
// 설정의 '언어'에서 고를 수 있는 목록과, 고른 값을 이 브라우저에 기억하는 함수예요.
// 로그인 전 화면에서도 읽을 수 있게 회원 정보가 아니라 localStorage에 적어요. 그래서 기기마다 따로 골라요.
// 지금은 고른 값만 기억해요. 화면 글자를 번역할 때 readLanguage()로 이 값을 읽으면 돼요.

export const LANGUAGES = [
  { code: 'ko', name: '한국어', koreanName: '한국어' },
  { code: 'ja', name: '日本語', koreanName: '일본어' },
  { code: 'en', name: 'English', koreanName: '영어' },
] as const

export type LanguageCode = (typeof LANGUAGES)[number]['code']

const STORAGE_KEY = 'pentask_language'

// 저장된 값이 없거나, 모르는 값이거나, 브라우저가 저장소를 막았으면 한국어로 시작해요.
export function readLanguage(): LanguageCode {
  try {
    const saved = window.localStorage.getItem(STORAGE_KEY)
    return LANGUAGES.find((language) => language.code === saved)?.code ?? 'ko'
  } catch {
    return 'ko'
  }
}

// 저장했으면 true. 저장소가 막혀 있거나 가득 찼으면 false를 돌려줘서 화면이 실패를 알릴 수 있어요.
export function saveLanguage(code: LanguageCode): boolean {
  try {
    window.localStorage.setItem(STORAGE_KEY, code)
    return true
  } catch {
    return false
  }
}
