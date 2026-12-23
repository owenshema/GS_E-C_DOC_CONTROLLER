import { useEffect, useMemo, useRef, useState } from 'react';
import {
  changePassword,
  createFolder,
  createUser,
  deleteDocument,
  downloadAttachment,
  downloadDocument,
  deleteFolder,
  forwardDocument,
  getChangesVersion,
  getCurrentUser,
  listContacts,
  listDocuments,
  listFolders,
  listInbox,
  listNotifications,
  listSentMessages,
  listUsers,
  markMessageRead,
  markNotificationRead,
  moveDocument,
  resendInvitation,
  resetUserPassword,
  sendMessage,
  setUserEnabled,
  uploadDocument,
  updateProfile,
  updateFolder,
} from './services/api';
import { countDocuments, folderAndSubfolders, folderDepth, folderPath, matchesName } from './folders';
import { translate } from './i18n';
import AcceptInvite from './components/AcceptInvite';
import FolderUpload from './components/FolderUpload';
import Inbox from './components/Inbox';
import NoticeBar from './components/NoticeBar';
import NotificationBell from './components/NotificationBell';
import PasswordField from './components/PasswordField';
import ThemeToggle from './components/ThemeToggle';
import useRaisedCard from './hooks/useRaisedCard';
import useTheme from './hooks/useTheme';

const PREVIEWABLE_TYPES = new Set([
  'application/pdf',
  'image/gif',
  'image/jpeg',
  'image/png',
  'image/webp',
  'text/plain',
]);

const DOCUMENTS_PER_PAGE = 50;
const MENU_STORAGE_KEY = 'portal-menu-expanded';

function readMenuExpanded() {
  try {
    return window.localStorage.getItem(MENU_STORAGE_KEY) === 'true';
  } catch {
    return false;
  }
}

function userStatus(user) {
  if (!user.enabled) return 'disabled';
  return user.invitePending ? 'invited' : 'active';
}

function formatBytes(bytes) {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

function formatDate(value, language = 'en') {
  return new Intl.DateTimeFormat(language === 'ko' ? 'ko-KR' : 'en-US', {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
  }).format(new Date(value));
}

function readInviteToken() {
  return new URLSearchParams(window.location.hash.slice(1)).get('invite') ?? '';
}

function Login({ onLogin, theme, onToggleTheme }) {
  const [inviteToken, setInviteToken] = useState(readInviteToken);
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [showForgotHelp, setShowForgotHelp] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    const readAgain = () => setInviteToken(readInviteToken());
    window.addEventListener('hashchange', readAgain);
    return () => window.removeEventListener('hashchange', readAgain);
  }, []);

  function closeInvite() {
    window.history.replaceState(null, '', window.location.pathname);
    setInviteToken('');
  }

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError('');
    try {
      const credentials = { username: username.trim(), password };
      const account = await getCurrentUser(credentials);
      onLogin({ credentials, account });
    } catch (loginError) {
      setError(loginError.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="login-page">
      <div className="login-theme">
        <ThemeToggle onToggle={onToggleTheme} t={(key) => translate('en', key)} theme={theme} />
      </div>
      <div className="login-layout">
        <aside className="login-brand-panel">
          <img alt="GS E&C" className="login-logo" src="/gs-ec-logo.png" />
          <p>Document Portal</p>
          <span>Secure workspace for shared project documents</span>
        </aside>
        {inviteToken ? (
          <AcceptInvite key={inviteToken} onClose={closeInvite} onLogin={onLogin} token={inviteToken} />
        ) : (
        <form className="login-card" onSubmit={submit}>
          <h1>Sign in</h1>
          <p className="login-copy">Access the GS E&amp;C document portal.</p>
          {error && <div className="notice error" role="alert">{error}</div>}
          <label className="field-label" htmlFor="username">Email</label>
          <input
            autoComplete="username"
            id="username"
            onChange={(event) => setUsername(event.target.value)}
            required
            value={username}
          />
          <PasswordField
            autoComplete="current-password"
            id="password"
            label="Password"
            onChange={(event) => setPassword(event.target.value)}
            value={password}
          />
          <button
            aria-expanded={showForgotHelp}
            className="forgot-password"
            onClick={() => setShowForgotHelp((value) => !value)}
            type="button"
          >
            Forgot password?
          </button>
          {showForgotHelp && (
            <p className="forgot-help" role="status">
              Please contact your administrator for help with your password.
            </p>
          )}
          <button className="primary-button login-button" disabled={busy} type="submit">
            {busy ? 'Signing in…' : 'Sign in'}
            {!busy && <span aria-hidden="true">→</span>}
          </button>
          <p className="login-help">Need an account? Contact your administrator.</p>
        </form>
        )}
      </div>
      <footer className="login-footer">© {new Date().getFullYear()} GS E&amp;C · All rights reserved</footer>
    </main>
  );
}

export default function App() {
  useRaisedCard();
  const [theme, toggleTheme] = useTheme();
  const [menuExpanded, setMenuExpanded] = useState(readMenuExpanded);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [credentials, setCredentials] = useState(null);
  const [account, setAccount] = useState(null);
  const [page, setPage] = useState('dashboard');
  const [documents, setDocuments] = useState([]);
  const [folders, setFolders] = useState([]);
  const [notifications, setNotifications] = useState([]);
  const [users, setUsers] = useState([]);
  const [inbox, setInbox] = useState([]);
  const [sentMessages, setSentMessages] = useState([]);
  const [contacts, setContacts] = useState([]);
  const [openMessage, setOpenMessage] = useState(null);
  const [search, setSearch] = useState('');
  const [selectedFolder, setSelectedFolder] = useState('');
  const [selectedFile, setSelectedFile] = useState(null);
  const [uploadFolder, setUploadFolder] = useState('');
  const [documentLimit, setDocumentLimit] = useState(DOCUMENTS_PER_PAGE);
  const [description, setDescription] = useState('');
  const [newFolderName, setNewFolderName] = useState('');
  const [activeFolderId, setActiveFolderId] = useState('');
  const [editingFolderId, setEditingFolderId] = useState('');
  const [editName, setEditName] = useState('');
  const [forwardRecipients, setForwardRecipients] = useState({});
  const [preview, setPreview] = useState(null);
  const [previewLoading, setPreviewLoading] = useState(false);
  const [previewLoadingName, setPreviewLoadingName] = useState('');
  const previewRequestId = useRef(0);
  const [newUserEmail, setNewUserEmail] = useState('');
  const [newUserName, setNewUserName] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [email, setEmail] = useState('');
  const [language, setLanguage] = useState('en');
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [refreshKey, setRefreshKey] = useState(0);
  const [notice, setNotice] = useState(null);

  const isAdmin = account?.role === 'ADMIN';
  const t = (key, values) => translate(language, key, values);
  const unreadMessages = inbox.filter((message) => !message.readAt);
  const searchingDocuments = search.trim() !== '';
  const selectedFolderIds = folderAndSubfolders(folders, selectedFolder);
  const visibleDocuments = documents.filter((document) => {
    const matchesSearch = !search.trim()
      || matchesName(document.originalFilename, search);
    const matchesFolder = !selectedFolder || selectedFolderIds.has(document.folderId);
    return matchesSearch && matchesFolder;
  });

  useEffect(() => {
    if (!credentials) return undefined;
    let active = true;
    Promise.all([
      listFolders(credentials),
      listDocuments(credentials),
      listNotifications(credentials),
      listInbox(credentials),
      listSentMessages(credentials),
      listContacts(credentials),
    ])
      .then(([nextFolders, nextDocuments, nextNotifications, nextInbox, nextSent, nextContacts]) => {
        if (active) {
          setFolders(nextFolders);
          setDocuments(nextDocuments);
          setNotifications(nextNotifications);
          setInbox(nextInbox);
          setSentMessages(nextSent);
          setContacts(nextContacts);
        }
      })
      .catch((error) => {
        if (active) setNotice({ type: 'error', text: error.message });
      });
    return () => {
      active = false;
    };
  }, [credentials, refreshKey]);

  useEffect(() => {
    if (!credentials || !isAdmin) {
      setUsers([]);
      return undefined;
    }
    let active = true;
    listUsers(credentials)
      .then((nextUsers) => {
        if (active) setUsers(nextUsers);
      })
      .catch((error) => {
        if (active) setNotice({ type: 'error', text: error.message });
      });
    return () => {
      active = false;
    };
  }, [credentials, isAdmin, refreshKey]);

  useEffect(() => {
    if (!credentials) return undefined;
    let active = true;
    let checking = false;
    let lastVersion = null;

    // Reloads the lists only when something changed, and not while the tab is in the background.
    async function reloadIfChanged() {
      const version = await getChangesVersion(credentials);
      if (version === lastVersion) return null;
      const lists = await Promise.all([
        listDocuments(credentials),
        listNotifications(credentials),
        listFolders(credentials),
        listInbox(credentials),
      ]);
      lastVersion = version;
      return lists;
    }

    function check() {
      if (document.hidden || checking) return;
      checking = true;
      reloadIfChanged()
        .then((lists) => {
          if (!active || !lists) return;
          const [nextDocuments, nextNotifications, nextFolders, nextInbox] = lists;
          setDocuments(nextDocuments);
          setNotifications(nextNotifications);
          setFolders(nextFolders);
          setInbox(nextInbox);
        })
        .catch((error) => {
          // Do not replace a question the user is still answering.
          if (active) {
            setNotice((current) => (
              current?.type === 'confirm' ? current : { type: 'error', text: error.message }
            ));
          }
        })
        .finally(() => {
          checking = false;
        });
    }

    const timer = window.setInterval(check, 15000);
    document.addEventListener('visibilitychange', check);
    return () => {
      active = false;
      window.clearInterval(timer);
      document.removeEventListener('visibilitychange', check);
    };
  }, [credentials]);

  useEffect(() => () => {
    if (preview?.url) URL.revokeObjectURL(preview.url);
  }, [preview]);

  useEffect(() => {
    if (!preview && !previewLoading) return undefined;
    function closeOnEscape(event) {
      if (event.key === 'Escape') {
        previewRequestId.current += 1;
        setPreview(null);
        setPreviewLoading(false);
        setPreviewLoadingName('');
      }
    }
    window.addEventListener('keydown', closeOnEscape);
    return () => window.removeEventListener('keydown', closeOnEscape);
  }, [preview, previewLoading]);

  useEffect(() => {
    try {
      window.localStorage.setItem(MENU_STORAGE_KEY, String(menuExpanded));
    } catch {
      // The toggle still works for this visit.
    }
  }, [menuExpanded]);

  useEffect(() => {
    if (!drawerOpen) return undefined;
    function closeOnEscape(event) {
      if (event.key === 'Escape') setDrawerOpen(false);
    }
    window.addEventListener('keydown', closeOnEscape);
    return () => window.removeEventListener('keydown', closeOnEscape);
  }, [drawerOpen]);

  function openPage(nextPage) {
    setPage(nextPage);
    setDrawerOpen(false);
  }

  function handleLogin({ credentials: nextCredentials, account: nextAccount }) {
    setCredentials(nextCredentials);
    setAccount(nextAccount);
    setDisplayName(nextAccount.displayName ?? nextAccount.username);
    setEmail(nextAccount.email ?? '');
    setLanguage(nextAccount.preferredLanguage === 'ko' ? 'ko' : 'en');
    setPage('dashboard');
    setNotice(null);
  }

  function handleLogout() {
    setCredentials(null);
    setAccount(null);
    setDocuments([]);
    setFolders([]);
    setNotifications([]);
    setUsers([]);
    setInbox([]);
    setSentMessages([]);
    setContacts([]);
    setOpenMessage(null);
    setPreview(null);
    previewRequestId.current += 1;
    setPreviewLoading(false);
    setPreviewLoadingName('');
    setDisplayName('');
    setEmail('');
    setLanguage('en');
    setNotice(null);
  }

  async function submitUpload(event) {
    event.preventDefault();
    if (!selectedFile || !uploadFolder) {
      setNotice({ type: 'error', text: t('chooseFileAndFolder') });
      return;
    }
    const form = event.currentTarget;
    setBusy(true);
    setNotice(null);
    try {
      await uploadDocument(credentials, selectedFile, uploadFolder, description.trim());
      setSelectedFile(null);
      setUploadFolder('');
      setDescription('');
      form.reset();
      setNotice({ type: 'success', text: t('uploadSuccess') });
      setRefreshKey((value) => value + 1);
    } catch (error) {
      setNotice({ type: 'error', text: error.message });
    } finally {
      setBusy(false);
    }
  }

  async function submitFolder(event) {
    event.preventDefault();
    await runAction(async () => {
      const folder = await createFolder(credentials, newFolderName);
      setNewFolderName('');
      setUploadFolder(folder.id);
      setActiveFolderId(folder.id);
      return t('folderCreated', { name: folder.name });
    });
  }

  async function submitUser(event) {
    event.preventDefault();
    await runAction(async () => {
      const user = await createUser(credentials, newUserEmail.trim(), newUserName.trim());
      setNewUserEmail('');
      setNewUserName('');
      return t('accountCreated', { name: user.username });
    });
  }

  function handleResetPassword(user) {
    setNotice({
      type: 'confirm',
      text: t('resetPasswordConfirm', { name: user.username }),
      confirmLabel: t('resetPassword'),
      onConfirm: () => runAction(async () => {
        await resetUserPassword(credentials, user.id);
        return t('passwordReset', { name: user.username });
      }),
    });
  }

  function handleResendInvitation(user) {
    return runAction(async () => {
      await resendInvitation(credentials, user.id);
      return t('invitationSent', { name: user.username });
    });
  }

  function handleSetEnabled(user, enabled) {
    const change = () => runAction(async () => {
      await setUserEnabled(credentials, user.id, enabled);
      return t(enabled ? 'accountEnabled' : 'accountDisabled', { name: user.username });
    });
    if (enabled) {
      change();
      return;
    }
    setNotice({
      type: 'confirm',
      text: t('disableConfirm', { name: user.username }),
      confirmLabel: t('disableAccount'),
      onConfirm: change,
    });
  }

  async function submitProfile(event) {
    event.preventDefault();
    await runAction(async () => {
      const updatedAccount = await updateProfile(credentials, {
        displayName: displayName.trim(),
        email: email.trim() || null,
        preferredLanguage: language,
      });
      setAccount(updatedAccount);
      // Adding an email to an older account also changes its username.
      setCredentials({ ...credentials, username: updatedAccount.username });
      setDisplayName(updatedAccount.displayName);
      setEmail(updatedAccount.email ?? '');
      setLanguage(updatedAccount.preferredLanguage);
      return t('profileSaved');
    });
  }

  async function submitPasswordChange(event) {
    event.preventDefault();
    await runAction(async () => {
      await changePassword(credentials, currentPassword, newPassword);
      setCredentials({ ...credentials, password: newPassword });
      setCurrentPassword('');
      setNewPassword('');
      return t('passwordChanged');
    });
  }

  async function runAction(action) {
    setBusy(true);
    setNotice(null);
    try {
      const result = await action();
      setNotice(typeof result === 'string' ? { type: 'success', text: result } : result);
      setRefreshKey((value) => value + 1);
      return true;
    } catch (error) {
      setNotice({ type: 'error', text: error.message });
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function handleDownload(document, fetchFile = () => downloadDocument(credentials, document.id)) {
    setNotice(null);
    try {
      const blob = await fetchFile();
      const url = URL.createObjectURL(blob);
      const link = window.document.createElement('a');
      link.href = url;
      link.download = document.originalFilename;
      link.click();
      window.setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch (error) {
      setNotice({ type: 'error', text: error.message });
    }
  }

  async function handlePreview(document, fetchFile = () => downloadDocument(credentials, document.id)) {
    if (!PREVIEWABLE_TYPES.has(document.contentType)) {
      setNotice({ type: 'error', text: t('previewUnavailable') });
      return;
    }
    const requestId = previewRequestId.current + 1;
    previewRequestId.current = requestId;
    setNotice(null);
    setPreview(null);
    setPreviewLoadingName(document.originalFilename);
    setPreviewLoading(true);
    try {
      const file = await fetchFile();
      const url = URL.createObjectURL(new Blob([file], { type: document.contentType }));
      if (requestId !== previewRequestId.current) {
        URL.revokeObjectURL(url);
        return;
      }
      setPreview({
        url,
        filename: document.originalFilename,
        contentType: document.contentType,
      });
    } catch (error) {
      if (requestId === previewRequestId.current) {
        setNotice({ type: 'error', text: error.message });
      }
    } finally {
      if (requestId === previewRequestId.current) {
        setPreviewLoading(false);
        setPreviewLoadingName('');
      }
    }
  }

  function handleDeleteDocument(document) {
    setNotice({
      type: 'confirm',
      text: t('deleteDocumentConfirm', { name: document.originalFilename }),
      onConfirm: () => runAction(async () => {
        await deleteDocument(credentials, document.id);
        return t('documentDeleted');
      }),
    });
  }

  async function handleMoveDocument(document, folderId) {
    await runAction(async () => {
      const moved = await moveDocument(credentials, document.id, folderId);
      return t('documentMoved', { name: moved.folderName });
    });
  }

  async function handleSendMessage(draft) {
    return runAction(async () => {
      const message = await sendMessage(credentials, draft);
      const emailed = message.emailStatus === 'SENT' || message.emailStatus === 'NOT_NEEDED';
      return { type: emailed ? 'success' : 'error', text: t(`emailStatus_${message.emailStatus}`) };
    });
  }

  async function handleOpenMessage(message, received = false) {
    setOpenMessage(message);
    if (!message || !received || message.readAt) return;
    try {
      await markMessageRead(credentials, message.id);
      setInbox((current) => current.map((item) => (
        item.id === message.id ? { ...item, readAt: new Date().toISOString() } : item
      )));
    } catch (error) {
      setNotice({ type: 'error', text: error.message });
    }
  }

  function attachmentOf(message) {
    return [
      { originalFilename: message.attachmentFilename, contentType: message.attachmentContentType },
      () => downloadAttachment(credentials, message.id),
    ];
  }

  async function submitForward(event, document) {
    event.preventDefault();
    const recipients = (forwardRecipients[document.id] ?? '')
      .split(/[;,]/)
      .map((email) => email.trim())
      .filter(Boolean);
    await runAction(async () => {
      await forwardDocument(credentials, document.id, recipients);
      setForwardRecipients((current) => ({ ...current, [document.id]: '' }));
      return t(recipients.length === 1 ? 'forwardSentOne' : 'forwardSentMany', { count: recipients.length });
    });
  }

  async function openNotification(notification) {
    if (!notification.readAt) {
      try {
        await markNotificationRead(credentials, notification.id);
      } catch (error) {
        setNotice({ type: 'error', text: error.message });
        return;
      }
    }
    let document = documents.find((item) => item.id === notification.documentId);
    if (!document) {
      try {
        const latestDocuments = await listDocuments(credentials);
        setDocuments(latestDocuments);
        document = latestDocuments.find((item) => item.id === notification.documentId);
      } catch (error) {
        setNotice({ type: 'error', text: error.message });
        return;
      }
    }
    setNotifications((current) => current.map((item) => (
      item.id === notification.id ? { ...item, readAt: item.readAt ?? new Date().toISOString() } : item
    )));
    setRefreshKey((value) => value + 1);
    if (!document) {
      setNotice({ type: 'error', text: t('documentUnavailable') });
      return;
    }
    await handlePreview(document);
  }

  function closePreview() {
    previewRequestId.current += 1;
    setPreview(null);
    setPreviewLoading(false);
    setPreviewLoadingName('');
  }

  function beginFolderEdit(folder) {
    setEditingFolderId(folder.id);
    setEditName(folder.name);
  }

  async function saveFolderEdit(event) {
    event.preventDefault();
    if (!editingFolderId) return;
    await runAction(async () => {
      await updateFolder(credentials, editingFolderId, editName);
      setEditingFolderId('');
      return t('changesSaved');
    });
  }

  function removeFolder(folder) {
    const ids = folderAndSubfolders(folders, folder.id);
    const documentCount = documents.filter((document) => ids.has(document.folderId)).length;
    const empty = ids.size === 1 && documentCount === 0;
    setNotice({
      type: 'confirm',
      text: t(empty ? 'deleteFolderConfirm' : 'deleteFullFolderConfirm', {
        name: folder.name, folders: ids.size - 1, documents: documentCount,
      }),
      onConfirm: () => runAction(async () => {
        await deleteFolder(credentials, folder.id, documentCount);
        if (ids.has(activeFolderId)) setActiveFolderId('');
        if (ids.has(uploadFolder)) setUploadFolder('');
        if (ids.has(selectedFolder)) setSelectedFolder('');
        return t('folderDeleted', { name: folder.name });
      }),
    });
  }

  if (!credentials) {
    return <Login onLogin={handleLogin} onToggleTheme={toggleTheme} theme={theme} />;
  }

  const pages = [
    { id: 'dashboard', title: t('dashboard'), icon: '⌂' },
    { id: 'documents', title: t('documents'), icon: '▤' },
    { id: 'folders', title: t('folders'), icon: '▱' },
    { id: 'inbox', title: t('inbox'), icon: '✉' },
    { id: 'settings', title: t('settings'), icon: '⚙' },
  ];
  const pageTitle = pages.find((item) => item.id === page)?.title ?? t('dashboard');

  return (
    <div className={`app-shell ${menuExpanded ? 'menu-expanded' : ''} ${drawerOpen ? 'drawer-open' : ''}`}>
      {drawerOpen && <div className="drawer-backdrop" onClick={() => setDrawerOpen(false)} />}
      <aside className="sidebar" id="sidebar">
        <button
          aria-controls="sidebar"
          aria-expanded={menuExpanded}
          aria-label={t(menuExpanded ? 'collapseMenu' : 'expandMenu')}
          className="menu-toggle sidebar-toggle"
          onClick={() => setMenuExpanded((value) => !value)}
          title={t(menuExpanded ? 'collapseMenu' : 'expandMenu')}
          type="button"
        >
          <span aria-hidden="true">☰</span>
        </button>
        <a
          className="brand"
          href="#dashboard"
          aria-label={`GS E&C ${t('docPortal')} ${t('home')}`}
          onClick={() => openPage('dashboard')}
        >
          <img alt="" className="brand-logo" src="/gs-ec-logo.png" />
          <span className="brand-name">{t('docPortal')}</span>
        </a>
        <p className="nav-label">{t('workspace')}</p>
        <nav aria-label={t('workspace')}>
          {pages.map((item) => (
            <button
              aria-current={page === item.id ? 'page' : undefined}
              className={`nav-item ${page === item.id ? 'active' : ''}`}
              key={item.id}
              onClick={() => openPage(item.id)}
              title={item.title}
              type="button"
            >
              <span className="nav-dot" aria-hidden="true">{item.icon}</span>
              <span className="nav-text">{item.title}</span>
              {item.id === 'inbox' && unreadMessages.length > 0 && (
                <span className="notification-badge">{unreadMessages.length}</span>
              )}
            </button>
          ))}
        </nav>
      </aside>

      <main className={`main-content document-main ${page === 'folders' ? 'fit-screen' : ''}`}>
        <header className="topbar">
          <button
            aria-controls="sidebar"
            aria-expanded={drawerOpen}
            aria-label={t(drawerOpen ? 'collapseMenu' : 'expandMenu')}
            className="menu-toggle topbar-toggle"
            onClick={() => setDrawerOpen((value) => !value)}
            type="button"
          >
            <span aria-hidden="true">☰</span>
          </button>
          <span className="topbar-path">{t('workspacePath', { workspace: t('workspace'), page: pageTitle })}</span>
          <div className="topbar-actions">
            <NotificationBell
              formatDate={(value) => formatDate(value, language)}
              notifications={notifications}
              onOpenMessage={(message) => {
                setPage('inbox');
                handleOpenMessage(message, true);
              }}
              onOpenNotification={openNotification}
              t={t}
              unreadMessages={unreadMessages}
            />
            <ThemeToggle onToggle={toggleTheme} t={t} theme={theme} />
            <button className="text-button" onClick={handleLogout} type="button">
              {t('signOut')} · {account.displayName || account.username}
            </button>
          </div>
        </header>
        <NoticeBar notice={notice} onDismiss={() => setNotice(null)} t={t} />

        <section className="documents-header">
          <div>
            <p className="eyebrow">{t('documentManagement')}</p>
            <h1>{pageTitle}</h1>
            <p className="welcome-copy">
              {page === 'dashboard' && t('dashboardWelcome')}
              {page === 'documents' && t('documentsWelcome')}
              {page === 'folders' && t('foldersWelcome')}
              {page === 'inbox' && t('inboxWelcome')}
              {page === 'settings' && t('settingsWelcome')}
            </p>
          </div>
        </section>

        {page === 'dashboard' && (
          <div className="dashboard-cards">
            <section className="dashboard-stats" aria-label={t('workspaceSummary')}>
              <article className="stat-card"><span>{t('documentsMetric')}</span><strong>{documents.length}</strong></article>
              <article className="stat-card"><span>{t('foldersMetric')}</span><strong>{folders.length}</strong></article>
              <article className="stat-card"><span>{t('unreadMessages')}</span><strong>{unreadMessages.length}</strong></article>
            </section>

            <DashboardCharts documents={documents} folders={folders} language={language} t={t} />

            <section className="workspace-card live-documents-panel" aria-labelledby="live-documents-title">
              <div className="section-title">
                <div>
                  <p className="eyebrow">{t('sharedLibrary')}</p>
                  <h2 id="live-documents-title">{t('liveDocuments')}</h2>
                </div>
                <div className="live-documents-meta">
                  <span><i className="live-dot" />{t('autoRefresh')}</span>
                  <button
                    className="text-button"
                    onClick={() => {
                      setSearch('');
                      setSelectedFolder('');
                      setPage('documents');
                    }}
                    type="button"
                  >
                    {t('viewAllDocuments')}
                  </button>
                </div>
              </div>
              <div aria-live="polite" className="live-document-list">
                {documents.slice(0, 5).length === 0 ? (
                  <div className="empty-documents compact-empty"><p>{t('noRecentDocuments')}</p></div>
                ) : documents.slice(0, 5).map((document) => (
                  <article className="live-document-row" key={document.id}>
                    <span className="file-icon" aria-hidden="true">DOC</span>
                    <div className="live-document-copy">
                      <strong>{document.originalFilename}</strong>
                      <span>
                        {folderPath(folders, document)} · {formatDate(document.uploadedAt, language)}
                        {' · '}{t('uploadedByName', { name: document.uploadedBy ?? t('notRecorded') })}
                      </span>
                      <small>{document.description || t('noDescription')}</small>
                    </div>
                    <div className="live-document-actions">
                      <button className="secondary-button" onClick={() => handlePreview(document)} type="button">
                        {t('viewDocument')}
                      </button>
                      <button className="secondary-button" onClick={() => handleDownload(document)} type="button">
                        {t('download')}
                      </button>
                    </div>
                  </article>
                ))}
              </div>
            </section>

            {isAdmin && (
              <section className="admin-users" aria-labelledby="admin-users-title">
                <div className="section-title">
                  <div>
                    <p className="eyebrow">{t('administration')}</p>
                    <h2 id="admin-users-title">{t('userAccounts')}</h2>
                  </div>
                  <span className="size-hint">{t('accountCount', { count: users.length })}</span>
                </div>
                <form className="account-form admin-user-form" onSubmit={submitUser}>
                  <label>
                    <span>{t('emailUsername')}</span>
                    <input
                      autoComplete="off"
                      maxLength={254}
                      onChange={(event) => setNewUserEmail(event.target.value)}
                      placeholder="name@example.com"
                      required
                      type="email"
                      value={newUserEmail}
                    />
                  </label>
                  <label>
                    <span>{t('displayNameOptional')}</span>
                    <input
                      autoComplete="off"
                      maxLength={80}
                      onChange={(event) => setNewUserName(event.target.value)}
                      value={newUserName}
                    />
                  </label>
                  <button className="primary-button" disabled={busy} type="submit">{t('createUser')}</button>
                </form>
                <p className="account-note">{t('passwordsHidden')}</p>
                <div className="user-table-wrap">
                  <table className="user-table">
                    <thead>
                      <tr>
                        <th>{t('emailUsername')}</th><th>{t('displayName')}</th>
                        <th>{t('role')}</th><th>{t('status')}</th><th>{t('created')}</th>
                        <th>{t('passwordLastChanged')}</th><th>{t('actions')}</th>
                      </tr>
                    </thead>
                    <tbody>
                      {users.map((user) => (
                        <tr key={user.id}>
                          <td>{user.username}</td>
                          <td>{user.displayName || user.username}</td>
                          <td>{user.role === 'ADMIN' ? t('adminRole') : t('userRole')}</td>
                          <td><span className={`user-status ${userStatus(user)}`}>{t(userStatus(user))}</span></td>
                          <td>{formatDate(user.createdAt, language)}</td>
                          <td>{user.invitePending ? '—' : formatDate(user.passwordChangedAt, language)}</td>
                          <td>
                            {user.id !== account.id && (
                              <div className="user-actions">
                                {user.enabled && user.invitePending && (
                                  <button className="secondary-button" disabled={busy} onClick={() => handleResendInvitation(user)} type="button">
                                    {t('resendInvitation')}
                                  </button>
                                )}
                                {user.enabled && !user.invitePending && user.username.includes('@') && (
                                  <button className="secondary-button" disabled={busy} onClick={() => handleResetPassword(user)} type="button">
                                    {t('resetPassword')}
                                  </button>
                                )}
                                {!user.username.includes('@') && <span>{t('noEmailYet')}</span>}
                                <button
                                  className={`secondary-button ${user.enabled ? 'danger-button' : ''}`}
                                  disabled={busy}
                                  onClick={() => handleSetEnabled(user, !user.enabled)}
                                  type="button"
                                >
                                  {t(user.enabled ? 'disableAccount' : 'enableAccount')}
                                </button>
                              </div>
                            )}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </section>
            )}
          </div>
        )}

        {page === 'documents' && (
          <section className="document-search">
            <label className="search-field">
              <span className="visually-hidden">{t('searchDocuments')}</span>
              <input
                onChange={(event) => {
                  setSearch(event.target.value);
                  setDocumentLimit(DOCUMENTS_PER_PAGE);
                }}
                placeholder={t('searchDocuments')}
                type="search"
                value={search}
              />
            </label>
            {searchingDocuments && (
              <span className="size-hint" role="status">
                {t(visibleDocuments.length === 1 ? 'documentCountOne' : 'documentCountMany', { count: visibleDocuments.length })}
              </span>
            )}
          </section>
        )}

        {/* Stays mounted on every page, so that moving around the portal does not stop an upload. */}
        <div hidden={page !== 'documents' || searchingDocuments}>
          <FolderUpload
            credentials={credentials}
            folders={folders}
            formatBytes={formatBytes}
            onFinished={() => setRefreshKey((value) => value + 1)}
            t={t}
          />
        </div>

        {page === 'documents' && (
          <>
            {/* The upload cards make way for the results while searching. */}
            <section className="upload-card" aria-labelledby="upload-title" hidden={searchingDocuments}>
              <div className="section-title">
                <div>
                  <p className="eyebrow">{t('addToWorkspace')}</p>
                  <h2 id="upload-title">{t('uploadADocument')}</h2>
                </div>
                <span className="size-hint">{t('maximumFileSize')}</span>
              </div>
              <form className="upload-form upload-form-grid" onSubmit={submitUpload}>
                <label className="file-picker">
                  <input
                    onChange={(event) => setSelectedFile(event.target.files?.[0] ?? null)}
                    type="file"
                  />
                  <span className="file-picker-icon" aria-hidden="true">↑</span>
                  <span className="file-picker-copy">
                    <strong>{selectedFile ? selectedFile.name : t('chooseAFile')}</strong>
                    <small>{selectedFile ? formatBytes(selectedFile.size) : t('selectFileDevice')}</small>
                  </span>
                </label>
                <label className="select-field">
                  <span>{t('folder')}</span>
                  <select
                    onChange={(event) => setUploadFolder(event.target.value)}
                    required
                    value={uploadFolder}
                  >
                    <option value="">{t('selectFolder')}</option>
                    {folders.map((folder) => <option key={folder.id} value={folder.id}>{folder.path}</option>)}
                  </select>
                </label>
                <label className="description-field">
                  <span>{t('descriptionOptional')}</span>
                  <textarea
                    maxLength={2000}
                    onChange={(event) => setDescription(event.target.value)}
                    placeholder={t('describeDocument')}
                    value={description}
                  />
                </label>
                <button className="primary-button" disabled={busy || !selectedFile || !folders.length} type="submit">
                  {busy ? t('working') : t('upload')}
                </button>
              </form>
            </section>

            <section className="documents-section" aria-labelledby="documents-title">
              <div className="documents-toolbar">
                <div>
                  <p className="eyebrow">{t('sharedLibrary')}</p>
                  <h2 id="documents-title">{t('allDocuments')}</h2>
                </div>
                <div className="filter-tools">
                  <label className="filter-select">
                    <span className="visually-hidden">{t('filterFolder')}</span>
                    <select onChange={(event) => setSelectedFolder(event.target.value)} value={selectedFolder}>
                      <option value="">{t('allFolders')}</option>
                      {folders.map((folder) => <option key={folder.id} value={folder.id}>{folder.path}</option>)}
                    </select>
                  </label>
                </div>
              </div>
              <div className="document-list">
                {visibleDocuments.length === 0 ? (
                  <div className="empty-documents">
                    <span className="empty-icon" aria-hidden="true">▤</span>
                    <h3>{search || selectedFolder ? t('noMatchingDocuments') : t('libraryReady')}</h3>
                    <p>{search || selectedFolder
                      ? t('tryAnotherSearch')
                      : t('uploadToAdd')}</p>
                  </div>
                ) : (
                  <div className="document-table">
                    <div className="document-row table-head document-row-wide">
                      <span>{t('nameAndDescription')}</span><span>{t('folder')}</span>
                      <span>{t('uploadedBy')}</span><span>{t('uploaded')}</span><span>{t('size')}</span>
                    </div>
                    {visibleDocuments.slice(0, documentLimit).map((document) => (
                      <article className="document-entry" key={document.id}>
                        <div className="document-row document-row-wide">
                          <div className="document-name">
                            <span className="file-icon" aria-hidden="true">DOC</span>
                            <span title={document.originalFilename}>
                              <strong>{document.originalFilename}</strong>
                              <small>{document.contentType}</small>
                            </span>
                          </div>
                          <span className="document-folder">{folderPath(folders, document)}</span>
                          <span className="document-uploader">
                            <span className="narrow-label">{t('uploadedBy')}: </span>
                            {document.uploadedBy ?? t('notRecorded')}
                          </span>
                          <span className="document-date">{formatDate(document.uploadedAt, language)}</span>
                          <span className="document-size">{formatBytes(document.sizeBytes)}</span>
                        </div>
                        {document.description && <p className="document-description">{document.description}</p>}
                        <div className="document-actions document-entry-actions">
                          <button onClick={() => handlePreview(document)} type="button">{t('viewDocument')}</button>
                          <button onClick={() => handleDownload(document)} type="button">{t('download')}</button>
                          <label className="move-field">
                            <span>{t('moveTo')}</span>
                            <MoveSelect
                              disabled={busy}
                              document={document}
                              folders={folders}
                              onMove={(folderId) => handleMoveDocument(document, folderId)}
                            />
                          </label>
                          <form className="forward-form" onSubmit={(event) => submitForward(event, document)}>
                            <label>
                              <span className="visually-hidden">{t('emailAddresses')}</span>
                              <input
                                onChange={(event) => setForwardRecipients((current) => ({
                                  ...current,
                                  [document.id]: event.target.value,
                                }))}
                                placeholder="email@example.com; another@example.com"
                                required
                                type="text"
                                value={forwardRecipients[document.id] ?? ''}
                              />
                            </label>
                            <button disabled={busy} type="submit">{t('forwardAttachment')}</button>
                          </form>
                          {(isAdmin || document.uploadedById === account.id) && (
                            <button className="delete-action" onClick={() => handleDeleteDocument(document)} type="button">
                              {t('delete')}
                            </button>
                          )}
                        </div>
                      </article>
                    ))}
                    <ShowMore
                      limit={documentLimit}
                      onMore={() => setDocumentLimit((value) => value + DOCUMENTS_PER_PAGE)}
                      t={t}
                      total={visibleDocuments.length}
                    />
                  </div>
                )}
              </div>
            </section>
          </>
        )}

        {page === 'folders' && (
          <FolderWorkspace
            admin={isAdmin}
            activeFolderId={activeFolderId}
            documents={documents}
            editName={editName}
            editingFolderId={editingFolderId}
            folders={folders}
            newFolderName={newFolderName}
            onBeginEdit={beginFolderEdit}
            onCreateFolder={submitFolder}
            onDeleteFolder={removeFolder}
            onDownloadDocument={handleDownload}
            onEditName={setEditName}
            onNewFolderName={setNewFolderName}
            onSaveEdit={saveFolderEdit}
            onSelectFolder={(folderId) => {
              setActiveFolderId(folderId);
              setUploadFolder(folderId);
            }}
            onViewDocument={handlePreview}
            busy={busy}
            language={language}
            t={t}
          />
        )}

        {page === 'inbox' && (
          <Inbox
            busy={busy}
            contacts={contacts}
            documents={documents}
            formatBytes={formatBytes}
            formatDate={(value) => formatDate(value, language)}
            inbox={inbox}
            onDownloadAttachment={(message) => handleDownload(...attachmentOf(message))}
            onOpenMessage={handleOpenMessage}
            onSend={handleSendMessage}
            onViewAttachment={(message) => handlePreview(...attachmentOf(message))}
            openMessage={openMessage}
            sent={sentMessages}
            t={t}
          />
        )}

        {page === 'settings' && (
          <section className="settings-grid">
            <article className="workspace-card settings-card">
              <div className="section-title">
                <div>
                  <p className="eyebrow">{t('profileSettings')}</p>
                  <h2>{t('accountInformation')}</h2>
                </div>
              </div>
              <p className="settings-intro">{t(account.username.includes('@') ? 'profileHelp' : 'addEmailHelp')}</p>
              <form className="settings-form" onSubmit={submitProfile}>
                {!account.username.includes('@') && (
                  <label>
                    <span>{t('username')}</span>
                    <input readOnly value={account.username} />
                  </label>
                )}
                <label>
                  <span>{t('displayName')}</span>
                  <input
                    autoComplete="name"
                    maxLength={80}
                    onChange={(event) => setDisplayName(event.target.value)}
                    required
                    value={displayName}
                  />
                </label>
                <label>
                  <span>{t('emailUsername')}</span>
                  <input
                    autoComplete="email"
                    maxLength={254}
                    onChange={(event) => setEmail(event.target.value)}
                    placeholder="name@example.com"
                    readOnly={account.username.includes('@')}
                    type="email"
                    value={email}
                  />
                </label>
                <label>
                  <span>{t('preferredLanguage')}</span>
                  <select onChange={(event) => setLanguage(event.target.value)} value={language}>
                    <option value="en">{t('english')}</option>
                    <option value="ko">{t('korean')}</option>
                  </select>
                </label>
                <button className="primary-button" disabled={busy} type="submit">
                  {busy ? t('working') : t('saveProfile')}
                </button>
              </form>
            </article>

            <article className="workspace-card settings-card">
              <div className="section-title">
                <div>
                  <p className="eyebrow">{t('passwordSettings')}</p>
                  <h2>{t('changePassword')}</h2>
                </div>
              </div>
              <p className="settings-intro">{t('passwordHelp')}</p>
              <form className="settings-form" onSubmit={submitPasswordChange}>
                <label>
                  <span>{t('currentPassword')}</span>
                  <input
                    autoComplete="current-password"
                    maxLength={72}
                    onChange={(event) => setCurrentPassword(event.target.value)}
                    required
                    type="password"
                    value={currentPassword}
                  />
                </label>
                <label>
                  <span>{t('newPassword')}</span>
                  <input
                    autoComplete="new-password"
                    minLength={12}
                    maxLength={72}
                    onChange={(event) => setNewPassword(event.target.value)}
                    required
                    type="password"
                    value={newPassword}
                  />
                </label>
                <button className="primary-button" disabled={busy} type="submit">{t('updatePassword')}</button>
              </form>
            </article>
          </section>
        )}

        {(preview || previewLoading) && (
          <div className="preview-overlay" onClick={closePreview}>
            <section
              aria-label={t('previewOf', { name: preview?.filename ?? previewLoadingName })}
              aria-modal="true"
              className="preview-panel"
              onClick={(event) => event.stopPropagation()}
              role="dialog"
            >
              <div className="preview-heading">
                <div>
                  <p className="eyebrow">{t('documentPreview')}</p>
                  <h2>{preview?.filename ?? previewLoadingName}</h2>
                </div>
                <button className="secondary-button" onClick={closePreview} type="button">{t('closePreview')}</button>
              </div>
              {previewLoading ? (
                <div className="preview-loading" role="status">{t('loadingPreview')}</div>
              ) : preview?.contentType.startsWith('image/') ? (
                <img alt={preview.filename} className="image-preview" src={preview.url} />
              ) : preview && (
                <iframe
                  className="document-preview-frame"
                  sandbox={preview.contentType === 'text/plain' ? '' : undefined}
                  src={preview.url}
                  title={t('previewOf', { name: preview.filename })}
                />
              )}
            </section>
          </div>
        )}

        <footer className="page-footer">GS E&amp;C {t('docPortal')}</footer>
      </main>
    </div>
  );
}

function DashboardCharts({ documents, folders, language, t }) {
  const locale = language === 'ko' ? 'ko-KR' : 'en-US';
  const today = new Date();
  const uploadDays = Array.from({ length: 7 }, (_, index) => {
    const date = new Date(today.getFullYear(), today.getMonth(), today.getDate() - 6 + index);
    const count = documents.filter((document) => {
      const uploadedAt = new Date(document.uploadedAt);
      return uploadedAt.getFullYear() === date.getFullYear()
        && uploadedAt.getMonth() === date.getMonth()
        && uploadedAt.getDate() === date.getDate();
    }).length;
    return {
      date: date.toISOString().slice(0, 10),
      label: date.toLocaleDateString(locale, { weekday: 'short' }),
      count,
    };
  });
  const maxDailyUploads = Math.max(1, ...uploadDays.map((day) => day.count));
  const counts = countDocuments(folders, documents);
  const folderCounts = folders
    .filter((folder) => !folder.parentId)
    .map((folder) => ({ name: folder.name, count: counts.get(folder.id) }))
    .filter((folder) => folder.count > 0)
    .sort((left, right) => right.count - left.count)
    .slice(0, 6);
  const maxFolderDocuments = Math.max(1, ...folderCounts.map((folder) => folder.count));

  return (
    <section aria-label={t('workspaceSummary')} className="dashboard-charts">
      <article className="workspace-card chart-card">
        <div className="section-title">
          <div>
            <p className="eyebrow">{t('lastSevenDays')}</p>
            <h2>{t('uploadActivity')}</h2>
          </div>
        </div>
        <svg
          aria-label={`${t('uploadActivity')} · ${t('lastSevenDays')}`}
          className="upload-chart"
          role="img"
          viewBox="0 0 490 190"
        >
          <title>{`${t('uploadActivity')} · ${t('lastSevenDays')}`}</title>
          <line className="chart-axis" x1="20" x2="470" y1="145" y2="145" />
          {uploadDays.map((day, index) => {
            const x = 43 + index * 67;
            const height = day.count === 0 ? 3 : Math.max(8, (day.count / maxDailyUploads) * 100);
            const y = 145 - height;
            return (
              <g key={day.date}>
                <title>{`${day.label}: ${day.count}`}</title>
                <rect className="chart-bar" height={height} rx="6" width="32" x={x - 16} y={y} />
                <text className="chart-value" textAnchor="middle" x={x} y={Math.max(30, y - 8)}>{day.count}</text>
                <text className="chart-day" textAnchor="middle" x={x} y="170">{day.label}</text>
              </g>
            );
          })}
        </svg>
      </article>

      <article className="workspace-card chart-card">
        <div className="section-title">
          <div>
            <p className="eyebrow">{t('sharedLibrary')}</p>
            <h2>{t('documentsByFolder')}</h2>
          </div>
        </div>
        {folderCounts.length === 0 ? (
          <p className="chart-empty">{t('noChartData')}</p>
        ) : (
          <div className="folder-chart-list">
            {folderCounts.map((folder) => (
              <div className="folder-chart-row" key={folder.name}>
                <span className="folder-chart-name" title={folder.name}>{folder.name}</span>
                <div className="folder-chart-track">
                  <span style={{ width: `${(folder.count / maxFolderDocuments) * 100}%` }} />
                </div>
                <strong>{folder.count}</strong>
              </div>
            ))}
          </div>
        )}
      </article>
    </section>
  );
}

function FolderWorkspace({
  admin,
  activeFolderId,
  documents,
  editName,
  editingFolderId,
  folders,
  newFolderName,
  onBeginEdit,
  onCreateFolder,
  onDeleteFolder,
  onDownloadDocument,
  onEditName,
  onNewFolderName,
  onSaveEdit,
  onSelectFolder,
  onViewDocument,
  busy,
  language,
  t,
}) {
  const [limit, setLimit] = useState(DOCUMENTS_PER_PAGE);
  const counts = useMemo(() => countDocuments(folders, documents), [folders, documents]);
  const activeFolder = folders.find((folder) => folder.id === activeFolderId);
  const subfolders = folders.filter((folder) => activeFolderId && folder.parentId === activeFolderId);
  const [query, setQuery] = useState('');
  const [onlyActive, setOnlyActive] = useState(false);
  const searching = query.trim() !== '';
  const scope = onlyActive && activeFolder ? folderAndSubfolders(folders, activeFolderId) : null;
  const foundFolders = searching
    ? folders.filter((folder) => matchesName(folder.name, query)
      && (!scope || (scope.has(folder.id) && folder.id !== activeFolderId)))
    : [];
  const foundDocuments = searching
    ? documents.filter((document) => matchesName(document.originalFilename, query)
      && (!scope || scope.has(document.folderId)))
    : [];

  function openFolder(id) {
    setQuery('');
    setLimit(DOCUMENTS_PER_PAGE);
    onSelectFolder(id);
  }

  function changeQuery(value) {
    setQuery(value);
    setLimit(DOCUMENTS_PER_PAGE);
  }
  const folderDocuments = documents.filter((document) => document.folderId === activeFolderId);

  return (
    <section className="folder-workspace">
      <aside className="folder-browser workspace-card" aria-label={t('folders')}>
        <div className="section-title">
          <div>
            <p className="eyebrow">{t('documentLibrary')}</p>
            <h2>{t('folders')}</h2>
          </div>
        </div>
        <form className="directory-create" onSubmit={onCreateFolder}>
            <label htmlFor="new-folder">{t('createFolder')}</label>
            <input
              id="new-folder"
              maxLength={120}
              onChange={(event) => onNewFolderName(event.target.value)}
              placeholder={t('newFolderPlaceholder')}
              required
              value={newFolderName}
            />
            <button className="primary-button" disabled={busy} type="submit">{t('addFolder')}</button>
        </form>
        <div className="folder-list">
          {folders.map((folder) => {
            const count = counts.get(folder.id);
            return (
              <div
                className={`folder-list-item ${activeFolderId === folder.id ? 'active' : ''}`}
                key={folder.id}
                style={{ marginLeft: `${Math.min(folderDepth(folder), 5) * 16}px` }}
              >
                {editingFolderId === folder.id ? (
                  <form className="directory-edit" onSubmit={onSaveEdit}>
                    <input
                      aria-label={t('folderName')}
                      maxLength={120}
                      onChange={(event) => onEditName(event.target.value)}
                      required
                      value={editName}
                    />
                    <button className="primary-button" disabled={busy} type="submit">{t('save')}</button>
                  </form>
                ) : (
                  <>
                    <button className="folder-select" onClick={() => openFolder(folder.id)} type="button">
                      <span className="folder-glyph" aria-hidden="true">▱</span>
                      <span className="folder-label">
                        <strong>{folder.name}</strong>
                        <small>{t(count === 1 ? 'documentCountOne' : 'documentCountMany', { count })}</small>
                      </span>
                    </button>
                    {(admin || folder.deletable) && (
                      <div className="folder-actions">
                        {admin && (
                          <button aria-label={`${t('edit')} ${folder.name}`} className="text-button" onClick={() => onBeginEdit(folder)} type="button">{t('edit')}</button>
                        )}
                        {folder.deletable && (
                          <button aria-label={`${t('delete')} ${folder.name}`} className="text-button delete-action" onClick={() => onDeleteFolder(folder)} type="button">{t('delete')}</button>
                        )}
                      </div>
                    )}
                  </>
                )}
              </div>
            );
          })}
          {folders.length === 0 && (
            <div className="empty-documents compact-empty"><p>{t('noFoldersYet')}</p></div>
          )}
        </div>
      </aside>

      <div className="folder-content workspace-card">
        <div className="folder-search">
          <label className="search-field">
            <span className="visually-hidden">{t('searchFoldersAndDocuments')}</span>
            <input
              onChange={(event) => changeQuery(event.target.value)}
              placeholder={t('searchFoldersAndDocuments')}
              type="search"
              value={query}
            />
          </label>
          {activeFolder && (
            <label className="folder-search-scope">
              <input checked={onlyActive} onChange={(event) => setOnlyActive(event.target.checked)} type="checkbox" />
              <span>{t('searchOnlyIn', { name: activeFolder.name })}</span>
            </label>
          )}
        </div>
        {searching ? (
          <div className="folder-search-results">
            <p className="size-hint" role="status">
              {t('searchCounts', { folders: foundFolders.length, documents: foundDocuments.length })}
            </p>
            {foundFolders.length + foundDocuments.length === 0 && (
              <div className="empty-documents compact-empty">
                <h3>{t('nothingFound')}</h3>
                <p>{t('tryAnotherName')}</p>
              </div>
            )}
            {foundFolders.slice(0, limit).map((folder) => (
              <button className="folder-result" key={folder.id} onClick={() => openFolder(folder.id)} type="button">
                <span className="folder-glyph" aria-hidden="true">▱</span>
                <span className="folder-label"><strong>{folder.name}</strong><small>{folder.path}</small></span>
              </button>
            ))}
            {foundDocuments.slice(0, limit).map((document) => (
              <FolderDocumentRow
                document={document}
                key={document.id}
                language={language}
                onDownload={onDownloadDocument}
                onOpenFolder={() => openFolder(document.folderId)}
                onView={onViewDocument}
                path={folderPath(folders, document)}
                t={t}
              />
            ))}
            <ShowMore
              limit={limit}
              onMore={() => setLimit((value) => value + DOCUMENTS_PER_PAGE)}
              t={t}
              total={Math.max(foundFolders.length, foundDocuments.length)}
            />
          </div>
        ) : (
          <>
            <div className="section-title">
              <div>
                <p className="eyebrow">{t('folderContents')}</p>
                <h2>{activeFolder?.path ?? t('selectFolderPrompt')}</h2>
              </div>
              {activeFolderId && (
                <span className="size-hint">
                  {t(folderDocuments.length === 1 ? 'documentCountOne' : 'documentCountMany', { count: folderDocuments.length })}
                </span>
              )}
            </div>
            {subfolders.length > 0 && (
              <div className="subfolder-list">
                {subfolders.map((folder) => (
                  <button className="secondary-button" key={folder.id} onClick={() => openFolder(folder.id)} type="button">
                    <span aria-hidden="true">▱</span> {folder.name}
                  </button>
                ))}
              </div>
            )}
            {!activeFolderId ? (
              <div className="empty-documents compact-empty">
                <h3>{t('chooseFolder')}</h3>
                <p>{t('selectFolderToView')}</p>
              </div>
            ) : folderDocuments.length === 0 ? subfolders.length === 0 && (
              <div className="empty-documents compact-empty">
                <h3>{t('emptyFolder')}</h3>
                <p>{t('uploadToFolder')}</p>
              </div>
            ) : (
              <div className="folder-document-list">
                {folderDocuments.slice(0, limit).map((document) => (
                  <FolderDocumentRow
                    document={document}
                    key={document.id}
                    language={language}
                    onDownload={onDownloadDocument}
                    onView={onViewDocument}
                    t={t}
                  />
                ))}
                <ShowMore
                  limit={limit}
                  onMore={() => setLimit((value) => value + DOCUMENTS_PER_PAGE)}
                  t={t}
                  total={folderDocuments.length}
                />
              </div>
            )}
          </>
        )}
      </div>
    </section>
  );
}

function FolderDocumentRow({ document, language, onDownload, onOpenFolder, onView, path, t }) {
  return (
    <article className="folder-document-row">
      <span className="file-icon" aria-hidden="true">DOC</span>
      <div className="folder-document-details">
        <strong>{document.originalFilename}</strong>
        {onOpenFolder && (
          <button className="text-button document-location" onClick={onOpenFolder} title={t('openFolder')} type="button">
            ▱ {path}
          </button>
        )}
        <span>{document.description || t('noDescription')}</span>
        <small>
          {formatBytes(document.sizeBytes)} · {formatDate(document.uploadedAt, language)}
          {' · '}{t('uploadedByName', { name: document.uploadedBy ?? t('notRecorded') })}
        </small>
      </div>
      <div className="folder-document-actions">
        <button className="secondary-button" onClick={() => onView(document)} type="button">{t('viewDocument')}</button>
        <button className="secondary-button" onClick={() => onDownload(document)} type="button">{t('download')}</button>
      </div>
    </article>
  );
}

/** Fills in the other folders only once someone reaches for the list; with many folders this is costly. */
function MoveSelect({ disabled, document, folders, onMove }) {
  const [opened, setOpened] = useState(false);
  const open = () => setOpened(true);
  return (
    <select
      disabled={disabled}
      onChange={(event) => onMove(event.target.value)}
      onFocus={open}
      onPointerEnter={open}
      value={document.folderId}
    >
      {opened
        ? folders.map((folder) => <option key={folder.id} value={folder.id}>{folder.path}</option>)
        : <option value={document.folderId}>{folderPath(folders, document)}</option>}
    </select>
  );
}

function ShowMore({ limit, onMore, t, total }) {
  if (total <= limit) return null;
  return (
    <div className="show-more">
      <span>{t('showingDocuments', { shown: limit, total })}</span>
      <button className="secondary-button" onClick={onMore} type="button">{t('showMore')}</button>
    </div>
  );
}