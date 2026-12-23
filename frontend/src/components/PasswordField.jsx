import { useState } from 'react';

export default function PasswordField({ id, label, ...inputProps }) {
  const [visible, setVisible] = useState(false);
  const action = visible ? 'Hide password' : 'Show password';

  return (
    <>
      <label className="field-label" htmlFor={id}>{label}</label>
      <div className="password-field">
        <input id={id} required type={visible ? 'text' : 'password'} {...inputProps} />
        <button
          aria-label={action}
          className="password-eye"
          onClick={() => setVisible((value) => !value)}
          title={action}
          type="button"
        >
          <svg aria-hidden="true" fill="none" height="19" stroke="currentColor" strokeLinecap="round" strokeWidth="1.8" viewBox="0 0 24 24" width="19">
            <path d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12Z" strokeLinejoin="round" />
            <circle cx="12" cy="12" r="3" />
            {visible && <path d="M4 4l16 16" />}
          </svg>
        </button>
      </div>
    </>
  );
}
