import { useEffect, useRef, useState } from 'react';

export default function NotificationBell({
  notifications, unreadMessages, onOpenNotification, onOpenMessage, formatDate, t,
}) {
  const [open, setOpen] = useState(false);
  const container = useRef(null);
  const unread = notifications.filter((item) => !item.readAt).length + unreadMessages.length;

  useEffect(() => {
    if (!open) return undefined;
    function close(event) {
      if (event.type === 'keydown' ? event.key === 'Escape' : !container.current?.contains(event.target)) {
        setOpen(false);
      }
    }
    window.addEventListener('mousedown', close);
    window.addEventListener('keydown', close);
    return () => {
      window.removeEventListener('mousedown', close);
      window.removeEventListener('keydown', close);
    };
  }, [open]);

  return (
    <div className="bell" ref={container}>
      <button
        aria-expanded={open}
        aria-label={`${t('notifications')} · ${t('unreadCount', { count: unread })}`}
        className="bell-button"
        onClick={() => setOpen((value) => !value)}
        type="button"
      >
        <svg aria-hidden="true" fill="none" height="19" stroke="currentColor" strokeWidth="1.8" viewBox="0 0 24 24" width="19">
          <path d="M6 9a6 6 0 0 1 12 0c0 6 2.5 7 2.5 7h-17S6 15 6 9M10 20a2.2 2.2 0 0 0 4 0" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
        {unread > 0 && <span className="notification-badge">{unread > 99 ? '99+' : unread}</span>}
      </button>
      {open && (
        <section aria-label={t('notifications')} className="bell-panel">
          <div className="bell-heading">
            <h2>{t('notifications')}</h2>
            <span className="size-hint">{t('unreadCount', { count: unread })}</span>
          </div>
          {unreadMessages.length === 0 && notifications.length === 0 && (
            <p className="bell-empty">{t('noNotifications')}</p>
          )}
          {unreadMessages.map((message) => (
            <button
              className="bell-item unread"
              key={message.id}
              onClick={() => {
                setOpen(false);
                onOpenMessage(message);
              }}
              type="button"
            >
              <strong>{t('messageFrom', { name: message.senderName })}</strong>
              <span>{message.subject}</span>
              <small>{formatDate(message.sentAt)}</small>
            </button>
          ))}
          {notifications.slice(0, 50).map((notification) => (
            <button
              className={`bell-item ${notification.readAt ? '' : 'unread'}`}
              key={notification.id}
              onClick={() => {
                setOpen(false);
                onOpenNotification(notification);
              }}
              type="button"
            >
              <strong>{notification.originalFilename}</strong>
              <span>{t('uploadedTo', { name: notification.folderName })}</span>
              <small>
                {formatDate(notification.createdAt)}
                {notification.uploadedBy && ` · ${t('uploadedByName', { name: notification.uploadedBy })}`}
              </small>
            </button>
          ))}
        </section>
      )}
    </div>
  );
}
