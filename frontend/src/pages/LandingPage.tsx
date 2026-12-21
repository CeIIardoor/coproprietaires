import { useState, type FormEvent } from 'react'
import { ApiError, api } from '../api/client'
import { LanguageSwitch } from '../components/LanguageSwitch'
import { useI18n } from '../i18n/I18nContext'
import type { PublicImmeuble } from '../types'

function baseDomain(): string {
  const { hostname } = window.location
  const parts = hostname.split('.')
  return parts.length > 1 ? parts.slice(1).join('.') : hostname
}

const FEATURES = [
  { key: 'finances', icon: '💳' },
  { key: 'reminders', icon: '🔔' },
  { key: 'tickets', icon: '🛠' },
  { key: 'documents', icon: '📄' },
  { key: 'owners', icon: '👥' },
  { key: 'buildings', icon: '🏢' },
]

export function LandingPage({ immeubles }: { immeubles: PublicImmeuble[] }) {
  const { t } = useI18n()
  const { protocol, host } = window.location
  const base = baseDomain()
  const [formError, setFormError] = useState<string | null>(null)
  const [success, setSuccess] = useState(false)
  const [submitting, setSubmitting] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const data = new FormData(form)
    setFormError(null)
    setSuccess(false)
    setSubmitting(true)
    try {
      await api('/api/public/demandes', {
        method: 'POST',
        body: {
          agence: data.get('agence'),
          contactNom: data.get('contactNom'),
          email: data.get('email'),
          telephone: data.get('telephone') || null,
          message: data.get('message') || null,
        },
      })
      form.reset()
      setSuccess(true)
    } catch (err) {
      setFormError(err instanceof ApiError && err.status !== 0 ? err.message : t('landing.contact.error'))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="landing">
      <header className="landing-nav">
        <div className="brand landing-brand">
          <span className="brand-mark">C</span>
          <span className="brand-name">{t('app.brand')}</span>
        </div>
        <nav className="landing-nav-links">
          <a href="#fonctionnalites" className="landing-link">
            {t('landing.nav.features')}
          </a>
          <a href="#etapes" className="landing-link">
            {t('landing.nav.how')}
          </a>
          <a href="#acces" className="landing-link">
            {t('landing.nav.access')}
          </a>
        </nav>
        <div className="landing-nav-actions">
          <LanguageSwitch />
          <a href="#contact" className="btn btn-primary btn-small-mobile">
            {t('landing.nav.demo')}
          </a>
        </div>
      </header>

      <section className="landing-hero">
        <div className="hero-inner">
          <span className="hero-badge">{t('landing.hero.badge')}</span>
          <h1>{t('landing.hero.title')}</h1>
          <p className="hero-text">{t('landing.hero.text')}</p>
          <div className="hero-actions">
            <a className="btn btn-light" href="#contact">
              {t('landing.hero.ctaPrimary')}
            </a>
            <a className="btn btn-outline-light" href="#fonctionnalites">
              {t('landing.hero.ctaSecondary')}
            </a>
          </div>
          <ul className="hero-points">
            <li>{t('landing.hero.point1')}</li>
            <li>{t('landing.hero.point2')}</li>
            <li>{t('landing.hero.point3')}</li>
          </ul>
        </div>
      </section>

      <section className="landing-section" id="fonctionnalites">
        <div className="section-head">
          <h2>{t('landing.features.title')}</h2>
          <p className="muted">{t('landing.features.subtitle')}</p>
        </div>
        <div className="feature-grid">
          {FEATURES.map((feature) => (
            <article className="feature-card" key={feature.key}>
              <span className="feature-icon" aria-hidden="true">
                {feature.icon}
              </span>
              <h3>{t(`landing.feature.${feature.key}.title`)}</h3>
              <p className="muted">{t(`landing.feature.${feature.key}.text`)}</p>
            </article>
          ))}
        </div>
      </section>

      <section className="landing-section landing-steps-section" id="etapes">
        <div className="section-head">
          <h2>{t('landing.how.title')}</h2>
        </div>
        <ol className="steps">
          {[1, 2, 3].map((step) => (
            <li className="step-card" key={step}>
              <span className="step-number">{step}</span>
              <h3>{t(`landing.how.step${step}.title`)}</h3>
              <p className="muted">{t(`landing.how.step${step}.text`)}</p>
            </li>
          ))}
        </ol>
      </section>

      <section className="landing-section" id="contact">
        <div className="contact-card">
          <div className="contact-text">
            <h2>{t('landing.contact.title')}</h2>
            <p>{t('landing.contact.text')}</p>
            <ul className="contact-points">
              <li>{t('landing.hero.point1')}</li>
              <li>{t('landing.hero.point2')}</li>
              <li>{t('landing.hero.point3')}</li>
            </ul>
          </div>
          <form className="form contact-form" onSubmit={handleSubmit}>
            <label className="field">
              <span>{t('landing.contact.agence')}</span>
              <input name="agence" required maxLength={150} placeholder="Agence Atlas Syndic" />
            </label>
            <div className="field-row">
              <label className="field">
                <span>{t('landing.contact.contactNom')}</span>
                <input name="contactNom" required maxLength={150} placeholder="M. Ahmed Alaoui" />
              </label>
              <label className="field">
                <span>{t('landing.contact.telephone')}</span>
                <input name="telephone" maxLength={30} placeholder="06 00 00 00 00" />
              </label>
            </div>
            <label className="field">
              <span>{t('landing.contact.email')}</span>
              <input name="email" type="email" required maxLength={255} placeholder="contact@agence.ma" />
            </label>
            <label className="field">
              <span>{t('landing.contact.message')}</span>
              <textarea
                name="message"
                rows={3}
                maxLength={2000}
                placeholder={t('landing.contact.messagePlaceholder')}
              />
            </label>
            {formError ? <p className="error">{formError}</p> : null}
            {success ? <p className="success">{t('landing.contact.success')}</p> : null}
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? t('landing.contact.submitting') : t('landing.contact.submit')}
            </button>
          </form>
        </div>
      </section>

      <section className="landing-section landing-access" id="acces">
        <div className="section-head">
          <h2>{t('landing.access.title')}</h2>
          <p className="muted">{t('landing.access.subtitle')}</p>
        </div>
        {immeubles.length === 0 ? (
          <p className="muted">{t('landing.access.none')}</p>
        ) : (
          <ul className="building-list">
            {immeubles.map((item) => (
              <li key={item.slug}>
                <div>
                  <strong>{item.nom}</strong>
                  <div className="muted small">{item.ville}</div>
                </div>
                <a className="btn btn-ghost" href={`${protocol}//${item.slug}.${host}`}>
                  {t('landing.access.open')}
                </a>
              </li>
            ))}
          </ul>
        )}
      </section>

      <footer className="landing-footer">
        <div>
          <strong>{t('app.brand')}</strong>
          <p className="muted small">{t('landing.footer.rights')}</p>
        </div>
        <div className="landing-footer-links">
          <a href="#contact">{t('landing.footer.contact')}</a>
          <a href={`${protocol}//admin.${base}${window.location.port ? `:${window.location.port}` : ''}`}>
            {t('landing.footer.admin')}
          </a>
        </div>
      </footer>
    </div>
  )
}
