import { useI18n } from '../i18n/I18nContext'
import type { Lang } from '../i18n/translations'

const LANGS: Lang[] = ['fr', 'en']

export function LanguageSwitch({ light = false }: { light?: boolean }) {
  const { lang, setLang, t } = useI18n()
  return (
    <div className={`lang-switch${light ? ' lang-switch-light' : ''}`} role="group" aria-label={t('lang.label')}>
      {LANGS.map((code) => (
        <button
          key={code}
          type="button"
          className={code === lang ? 'active' : ''}
          onClick={() => setLang(code)}
          aria-pressed={code === lang}
        >
          {code.toUpperCase()}
        </button>
      ))}
    </div>
  )
}
