/** Used before the page knows who is signed in. */
const ANY_ACCOUNT = { accountId: 'any' };

let reportSignInExpired = () => {};

/** `listener` receives the credentials that the server no longer accepts. */
export function onSignInExpired(listener) {
  reportSignInExpired = listener;
}

function basicAuthorization(credentials) {
  const value = `${credentials.username}:${credentials.password}`;
  const bytes = new TextEncoder().encode(value);
  const binary = Array.from(bytes, (byte) => String.fromCharCode(byte)).join('');
  return `Basic ${btoa(binary)}`;
}

/** The browser adds the sign-in cookie. The server only accepts it with the account it belongs to. */
function identify(credentials) {
  if (!credentials) return {};
  return credentials.password
    ? { Authorization: basicAuthorization(credentials) }
    : { 'X-Portal-Account': credentials.accountId };
}

function signInExpired(credentials) {
  if (credentials !== ANY_ACCOUNT) reportSignInExpired(credentials);
  return Object.assign(new Error('Your sign-in has expired. Sign in again.'), { status: 401 });
}

/** `credentials` is null for the few requests made before sign-in. */
async function request(path, credentials, options = {}) {
  const response = await fetch(path, {
    method: options.method ?? 'GET',
    body: options.body,
    credentials: 'same-origin',
    headers: {
      ...identify(credentials),
      ...(options.body instanceof FormData ? {} : { 'Content-Type': 'application/json' }),
    },
  });

  if (!response.ok) {
    if (response.status === 401) {
      if (credentials && !credentials.password) throw signInExpired(credentials);
      throw Object.assign(
        new Error('Sign-in failed. Check the email and password. If they are correct, contact your administrator.'),
        { status: 401 },
      );
    }

    let message = `Request failed (${response.status}).`;
    try {
      const error = await response.json();
      message = error.message ?? error.detail ?? message;
    } catch {
      // Keep the HTTP status message when the server does not return JSON.
    }
    throw Object.assign(new Error(message), { status: response.status });
  }

  if (response.status === 204) {
    return null;
  }
  return response.json();
}

export function getChangesVersion(credentials) {
  return request('/api/changes', credentials).then(({ version }) => version);
}

export function listFolders(credentials) {
  return request('/api/folders', credentials);
}

export function createFolder(credentials, name) {
  return request('/api/folders', credentials, {
    method: 'POST',
    body: JSON.stringify({ name }),
  });
}

export function createFolderPaths(credentials, parentId, paths) {
  return request('/api/folders/paths', credentials, {
    method: 'POST',
    body: JSON.stringify({ parentId, paths }),
  });
}

export function updateFolder(credentials, id, name) {
  return request(`/api/folders/${encodeURIComponent(id)}`, credentials, {
    method: 'PUT',
    body: JSON.stringify({ name }),
  });
}

export function deleteFolder(credentials, id, documentCount) {
  return request(`/api/folders/${encodeURIComponent(id)}?documents=${documentCount}`, credentials, { method: 'DELETE' });
}

export function listNotifications(credentials) {
  return request('/api/notifications', credentials);
}

export function markNotificationRead(credentials, id) {
  return request(`/api/notifications/${encodeURIComponent(id)}/read`, credentials, { method: 'PUT' });
}

/** Finds out who is still signed in when the page opens. Fails with status 401 if nobody is. */
export function restoreSignIn() {
  return request('/api/auth/me', ANY_ACCOUNT);
}

/** The password is only sent here; the server answers with a cookie that page scripts cannot read. */
export function signIn(username, password, remember) {
  return request(`/api/auth/session?remember=${remember}`, { username, password }, { method: 'POST' });
}

export function signOut() {
  return request('/api/auth/session', null, { method: 'DELETE' });
}

export function updateProfile(credentials, profile) {
  return request('/api/auth/profile', credentials, {
    method: 'PUT',
    body: JSON.stringify(profile),
  });
}

export function listUsers(credentials) {
  return request('/api/admin/users', credentials);
}

export function createUser(credentials, email, displayName) {
  return request('/api/admin/users', credentials, {
    method: 'POST',
    body: JSON.stringify({ email, displayName }),
  });
}

export function resetUserPassword(credentials, id) {
  return request(`/api/admin/users/${encodeURIComponent(id)}/reset-password`, credentials, { method: 'POST' });
}

export function resendInvitation(credentials, id) {
  return request(`/api/admin/users/${encodeURIComponent(id)}/invitation`, credentials, { method: 'POST' });
}

export function setUserEnabled(credentials, id, enabled) {
  return request(`/api/admin/users/${encodeURIComponent(id)}/enabled`, credentials, {
    method: 'PUT',
    body: JSON.stringify({ enabled }),
  });
}

export function lookupInvitation(token) {
  return request('/api/invitations/lookup', null, { method: 'POST', body: JSON.stringify({ token }) });
}

export function acceptInvitation(token, password) {
  return request('/api/invitations/accept', null, { method: 'POST', body: JSON.stringify({ token, password }) });
}

export function changePassword(credentials, currentPassword, newPassword) {
  return request('/api/auth/password', credentials, {
    method: 'PUT',
    body: JSON.stringify({ currentPassword, newPassword }),
  });
}

export function listDocuments(credentials, { search = '', folderId = '' } = {}) {
  const params = new URLSearchParams();
  if (search.trim()) params.set('search', search.trim());
  if (folderId) params.set('folderId', folderId);
  const query = params.size ? `?${params.toString()}` : '';
  return request(`/api/documents${query}`, credentials);
}

export function uploadDocument(credentials, file, folderId, description, { notify = true } = {}) {
  const body = new FormData();
  body.append('file', file);
  body.append('folderId', folderId);
  body.append('description', description);
  body.append('notify', notify);
  return request('/api/documents', credentials, { method: 'POST', body });
}

export function moveDocument(credentials, id, folderId) {
  return request(`/api/documents/${encodeURIComponent(id)}/folder`, credentials, {
    method: 'PUT',
    body: JSON.stringify({ folderId }),
  });
}

export function listInbox(credentials) {
  return request('/api/messages/inbox', credentials);
}

export function listSentMessages(credentials) {
  return request('/api/messages/sent', credentials);
}

export function listContacts(credentials) {
  return request('/api/messages/contacts', credentials);
}

export function markMessageRead(credentials, id) {
  return request(`/api/messages/${encodeURIComponent(id)}/read`, credentials, { method: 'PUT' });
}

export function sendMessage(credentials, { to, subject, body, file, documentId }) {
  const form = new FormData();
  to.forEach((address) => form.append('to', address));
  form.append('subject', subject);
  form.append('body', body);
  if (file) form.append('file', file);
  if (documentId) form.append('documentId', documentId);
  return request('/api/messages', credentials, { method: 'POST', body: form });
}

export function forwardDocument(credentials, id, recipients) {
  return request(`/api/documents/${encodeURIComponent(id)}/forward`, credentials, {
    method: 'POST',
    body: JSON.stringify({ recipients }),
  });
}

export function deleteDocument(credentials, id) {
  return request(`/api/documents/${encodeURIComponent(id)}`, credentials, { method: 'DELETE' });
}

export function downloadDocument(credentials, id) {
  return download(`/api/documents/${encodeURIComponent(id)}/download`, credentials);
}

export function downloadAttachment(credentials, messageId) {
  return download(`/api/messages/${encodeURIComponent(messageId)}/attachment`, credentials);
}

async function download(path, credentials) {
  const response = await fetch(path, {
    credentials: 'same-origin',
    headers: identify(credentials),
  });

  if (!response.ok) {
    if (response.status === 401) {
      throw signInExpired(credentials);
    }
    throw new Error(`Could not download the document (${response.status}).`);
  }
  return response.blob();
}
