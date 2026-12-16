export const LANGUAGES = [
  { code: 'ko', name: '한국어', koreanName: '한국어' },
  { code: 'ja', name: '日本語', koreanName: '일본어' },
  { code: 'en', name: 'English', koreanName: '영어' },
] as const

export type LanguageCode = (typeof LANGUAGES)[number]['code']

const STORAGE_KEY = 'pentask_language'

export function readLanguage(): LanguageCode {
  try {
    const saved = window.localStorage.getItem(STORAGE_KEY)
    return LANGUAGES.find((language) => language.code === saved)?.code ?? 'ko'
  } catch {
    return 'ko'
  }
}

export function saveLanguage(code: LanguageCode): boolean {
  try {
    window.localStorage.setItem(STORAGE_KEY, code)
    return true
  } catch {
    return false
  }
}
