import { useState } from 'react';

const EMPTY_DRAFT = { to: '', subject: '', body: '', documentId: '' };

function splitAddresses(value) {
  return value.split(/[;,\s]+/).map((address) => address.trim()).filter(Boolean);
}

export default function Inbox({
  inbox, sent, contacts, documents, openMessage, onOpenMessage, onSend, onViewAttachment,
  onDownloadAttachment, busy, formatDate, formatBytes, t,
}) {
  const [tab, setTab] = useState('inbox');
  const [composing, setComposing] = useState(false);
  const [draft, setDraft] = useState(EMPTY_DRAFT);
  const [file, setFile] = useState(null);
  const messages = tab === 'inbox' ? inbox : sent;
  const unread = inbox.filter((message) => !message.readAt).length;
  const update = (field) => (event) => {
    const { value } = event.target;
    setDraft((current) => ({ ...current, [field]: value }));
  };

  function startDraft(nextDraft) {
    setDraft(nextDraft);
    setFile(null);
    setComposing(true);
  }

  function reply(message) {
    startDraft({
      ...EMPTY_DRAFT,
      to: message.senderAddress,
      subject: (/^re:/i.test(message.subject) ? message.subject : `Re: ${message.subject}`).slice(0, 200),
    });
  }

  async function submit(event) {
    event.preventDefault();
    const delivered = await onSend({ ...draft, to: splitAddresses(draft.to), file });
    if (delivered) {
      setComposing(false);
      setDraft(EMPTY_DRAFT);
      setFile(null);
      setTab('sent');
      onOpenMessage(null);
    }
  }

  return (
    <section className="inbox">
      <div className="workspace-card inbox-list-card">
        <button className="primary-button inbox-compose" onClick={() => startDraft(EMPTY_DRAFT)} type="button">
          {t('newMessage')}
        </button>
        <div className="inbox-tabs">
          {['inbox', 'sent'].map((name) => (
            <button
              aria-pressed={tab === name}
              className={tab === name ? 'active' : ''}
              key={name}
              onClick={() => {
                setTab(name);
                onOpenMessage(null);
              }}
              type="button"
            >
              {t(name)}{name === 'inbox' && unread > 0 ? ` (${unread})` : ''}
            </button>
          ))}
        </div>
        {messages.length === 0 && <p className="bell-empty">{t('noMessages')}</p>}
        <div className="inbox-list">
          {messages.map((message) => (
            <button
              className={`inbox-row ${openMessage?.id === message.id ? 'active' : ''} ${tab === 'inbox' && !message.readAt ? 'unread' : ''}`}
              key={message.id}
              onClick={() => {
                setComposing(false);
                onOpenMessage(message, tab === 'inbox');
              }}
              type="button"
            >
              <strong>{tab === 'inbox' ? message.senderName : message.recipients.join(', ')}</strong>
              <span>{message.attachmentFilename ? '📎 ' : ''}{message.subject}</span>
              <small>{formatDate(message.sentAt)}</small>
            </button>
          ))}
        </div>
      </div>

      <div className="workspace-card inbox-detail">
        {composing ? (
          <form className="settings-form" onSubmit={submit}>
            <h2>{t('newMessage')}</h2>
            <label>
              <span>{t('to')}</span>
              <input
                onChange={update('to')}
                placeholder="email@example.com, another@example.com"
                required
                value={draft.to}
              />
            </label>
            <label>
              <span>{t('addPortalUser')}</span>
              <select
                onChange={(event) => {
                  const address = event.target.value;
                  setDraft((current) => {
                    const addresses = splitAddresses(current.to);
                    return addresses.includes(address)
                      ? current
                      : { ...current, to: [...addresses, address].join(', ') };
                  });
                }}
                value=""
              >
                <option disabled value="">{t('chooseUser')}</option>
                {contacts.map((contact) => (
                  <option key={contact.address} value={contact.address}>
                    {contact.displayName} ({contact.address})
                  </option>
                ))}
              </select>
            </label>
            <label>
              <span>{t('subject')}</span>
              <input maxLength={200} onChange={update('subject')} required value={draft.subject} />
            </label>
            <label>
              <span>{t('message')}</span>
              <textarea maxLength={10000} onChange={update('body')} required rows={8} value={draft.body} />
            </label>
            <div className="inbox-attach">
              <label>
                <span>{t('attachFile')}</span>
                <input
                  disabled={Boolean(draft.documentId)}
                  onChange={(event) => setFile(event.target.files?.[0] ?? null)}
                  type="file"
                />
              </label>
              <label>
                <span>{t('attachPortalDocument')}</span>
                <select disabled={Boolean(file)} onChange={update('documentId')} value={draft.documentId}>
                  <option value="">{t('noAttachment')}</option>
                  {documents.map((document) => (
                    <option key={document.id} value={document.id}>
                      {document.folderName} / {document.originalFilename}
                    </option>
                  ))}
                </select>
              </label>
            </div>
            <div className="inbox-actions">
              <button className="primary-button" disabled={busy} type="submit">
                {busy ? t('working') : t('send')}
              </button>
              <button className="secondary-button" onClick={() => setComposing(false)} type="button">
                {t('cancel')}
              </button>
            </div>
          </form>
        ) : openMessage ? (
          <article>
            <h2>{openMessage.subject}</h2>
            <p className="inbox-meta">
              {t('from')}: {openMessage.senderName} ({openMessage.senderAddress})<br />
              {t('to')}: {openMessage.recipients.join(', ')}<br />
              {formatDate(openMessage.sentAt)}
              {tab === 'sent' && <><br />{t(`emailStatus_${openMessage.emailStatus}`)}</>}
            </p>
            <p className="inbox-body">{openMessage.body}</p>
            {openMessage.attachmentFilename && (
              <div className="inbox-attachment">
                <span>📎 {openMessage.attachmentFilename} · {formatBytes(openMessage.attachmentSizeBytes)}</span>
                <button className="secondary-button" onClick={() => onViewAttachment(openMessage)} type="button">
                  {t('viewDocument')}
                </button>
                <button className="secondary-button" onClick={() => onDownloadAttachment(openMessage)} type="button">
                  {t('download')}
                </button>
              </div>
            )}
            {tab === 'inbox' && (
              <button className="primary-button" onClick={() => reply(openMessage)} type="button">{t('reply')}</button>
            )}
          </article>
        ) : (
          <div className="empty-documents"><p>{t('selectMessage')}</p></div>
        )}
      </div>
    </section>
  );
}
