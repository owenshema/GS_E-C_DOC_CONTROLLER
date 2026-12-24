const LANGUAGES = [
  { code: 'en', label: 'EN', short: 'EN', name: 'English' },
  { code: 'ko', label: '한국어', short: '한', name: '한국어' },
];

export default function LanguageToggle({ language, onChange, t }) {
  return (
    <div aria-label={t('preferredLanguage')} className="language-toggle" role="group">
      {LANGUAGES.map(({ code, label, name, short }) => (
        <button
          aria-label={name}
          aria-pressed={language === code}
          key={code}
          lang={code}
          onClick={() => onChange(code)}
          title={name}
          type="button"
        >
          <span className="language-label">{label}</span>
          <span className="language-short">{short}</span>
        </button>
      ))}
    </div>
  );
}
