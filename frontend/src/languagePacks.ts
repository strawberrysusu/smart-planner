import type { SettingsLanguage } from './settingsPreferences.ts'
import type { project } from './translations/project.ts'

type Pack = ReturnType<typeof project>
const packs: Partial<Record<SettingsLanguage, Pack>> = {}
const loaders = {
  en: () => import('./translations/en.ts'),
  ja: () => import('./translations/ja.ts'),
}

export function languagePack(language: SettingsLanguage) {
  return packs[language]
}

export function loadLanguage(language: SettingsLanguage): Promise<void> | undefined {
  if (language === 'ko' || packs[language]) return
  return loaders[language]().then(module => { packs[language] = module.default })
}
