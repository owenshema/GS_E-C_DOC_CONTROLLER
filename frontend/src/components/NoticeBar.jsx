const ICONS = {
  success: <path d="m6 12.5 4 4 8-9" />,
  error: <path d="M12 6.5v7M12 17.2v.3" />,
  question: <path d="M9 9.2a3 3 0 1 1 4.3 2.7c-.9.5-1.3 1-1.3 2M12 17.2v.3" />,
  confirm: <path d="M5 7h14M10 7V5h4v2M7 7l1 12h8l1-12M10.5 10.5v5M13.5 10.5v5" />,
};

const TITLES = { success: 'toastSuccess', error: 'toastError', confirm: 'toastConfirm' };

export default function NoticeBar({ notice, onDismiss, t }) {
  if (!notice) return null;
  return (
    <div className={`toast ${notice.type}`} role={notice.type === 'success' ? 'status' : 'alert'}>
      <span className="toast-icon" aria-hidden="true">
        <svg fill="none" height="20" stroke="currentColor" strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" viewBox="0 0 24 24" width="20">
          {notice.confirmLabel ? ICONS.question : ICONS[notice.type]}
        </svg>
      </span>
      <div className="toast-content">
        <strong>{t(TITLES[notice.type])}</strong>
        <p>{notice.text}</p>
        {notice.type === 'confirm' && (
          <div className="toast-actions">
            <button autoFocus className="secondary-button" onClick={onDismiss} type="button">{t('cancel')}</button>
            <button
              className="primary-button"
              onClick={() => {
                onDismiss();
                notice.onConfirm();
              }}
              type="button"
            >
              {notice.confirmLabel ?? t('delete')}
            </button>
          </div>
        )}
      </div>
      <button aria-label={t('dismiss')} className="toast-close" onClick={onDismiss} type="button">×</button>
      {/* The countdown bar is the timer, so hovering the toast pauses both. */}
      {notice.type === 'success' && <span className="toast-timer" onAnimationEnd={onDismiss} />}
    </div>
  );
}
