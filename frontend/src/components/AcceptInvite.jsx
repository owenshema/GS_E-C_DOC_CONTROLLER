import { useEffect, useState } from 'react';
import { acceptInvitation, getCurrentUser, lookupInvitation } from '../services/api';
import PasswordField from './PasswordField';

/** Where the link in an invitation email leads: the new user creates a password and is signed in. */
export default function AcceptInvite({ token, onClose, onLogin }) {
  const [invitation, setInvitation] = useState(null);
  const [password, setPassword] = useState('');
  const [confirmation, setConfirmation] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    lookupInvitation(token)
      .then((found) => {
        if (active) setInvitation(found);
      })
      .catch((lookupError) => {
        if (active) setError(lookupError.message);
      });
    return () => {
      active = false;
    };
  }, [token]);

  async function submit(event) {
    event.preventDefault();
    if (password !== confirmation) {
      setError('The two passwords do not match.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      await acceptInvitation(token, password);
    } catch (acceptError) {
      setError(acceptError.message);
      setBusy(false);
      return;
    }
    try {
      const credentials = { username: invitation.username, password };
      onLogin({ credentials, account: await getCurrentUser(credentials) });
    } catch {
      // The password was saved, so the normal sign-in page is the way forward.
    }
    onClose();
  }

  if (!invitation) {
    return (
      <div className="login-card">
        <h1>{error ? 'Invitation unavailable' : 'Opening your invitation…'}</h1>
        {error && <div className="notice error" role="alert">{error}</div>}
        {error && <button className="primary-button login-button" onClick={onClose} type="button">Go to sign in</button>}
      </div>
    );
  }

  return (
    <form className="login-card" onSubmit={submit}>
      <h1>Create your password</h1>
      <p className="login-copy">Welcome, {invitation.displayName}. Choose a password to finish setting up your account.</p>
      {error && <div className="notice error" role="alert">{error}</div>}
      <label className="field-label" htmlFor="invite-email">Email (your username)</label>
      <input autoComplete="username" id="invite-email" readOnly value={invitation.username} />
      <PasswordField
        aria-describedby="invite-password-help"
        autoComplete="new-password"
        id="invite-password"
        label="New password"
        minLength={12}
        onChange={(event) => setPassword(event.target.value)}
        value={password}
      />
      <p className="invite-help" id="invite-password-help">At least 12 characters. Use one you do not use elsewhere.</p>
      <PasswordField
        autoComplete="new-password"
        id="invite-confirm"
        label="Confirm password"
        onChange={(event) => setConfirmation(event.target.value)}
        value={confirmation}
      />
      <button className="primary-button login-button" disabled={busy} type="submit">
        {busy ? 'Saving…' : 'Create password and sign in'}
      </button>
    </form>
  );
}
