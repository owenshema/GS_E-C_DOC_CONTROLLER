export default function ThemeToggle({ theme, onToggle, t }) {
  const dark = theme === 'dark';
  return (
    <button
      aria-checked={dark}
      aria-label={t('darkMode')}
      className="theme-toggle"
      onClick={onToggle}
      role="switch"
      title={t('darkMode')}
      type="button"
    >
      <span className="theme-toggle-thumb" aria-hidden="true">{dark ? '☾' : '☀'}</span>
    </button>
  );
}
