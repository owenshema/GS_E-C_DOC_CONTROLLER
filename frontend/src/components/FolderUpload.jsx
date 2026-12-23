import { useEffect, useRef, useState } from 'react';
import { planFolderUpload, runFolderUpload } from '../folderUpload';

export default function FolderUpload({ credentials, folders, formatBytes, onFinished, t }) {
  const [plan, setPlan] = useState(null);
  const [chosenParentId, setParentId] = useState('');
  const [progress, setProgress] = useState(null);
  const [result, setResult] = useState(null);
  const cancelled = useRef(false);
  const input = useRef(null);
  const running = progress !== null;
  // The chosen folder may have been deleted in the meantime.
  const parentId = folders.some((folder) => folder.id === chosenParentId) ? chosenParentId : '';

  // Leaving the portal page or signing out ends the upload.
  useEffect(() => {
    cancelled.current = false;
    return () => {
      cancelled.current = true;
    };
  }, []);

  useEffect(() => {
    if (!running) return undefined;
    const warn = (event) => event.preventDefault();
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [running]);

  function choose(event) {
    setResult(null);
    setPlan(event.target.files.length ? planFolderUpload(event.target.files) : null);
  }

  async function submit(event) {
    event.preventDefault();
    cancelled.current = false;
    setResult(null);
    setProgress({ done: 0, current: '' });
    let outcome;
    try {
      outcome = await runFolderUpload({
        credentials,
        plan,
        parentId,
        isCancelled: () => cancelled.current,
        onProgress: (change) => setProgress((current) => ({ ...current, ...change })),
      });
    } catch (error) {
      outcome = { uploaded: 0, skipped: 0, failed: [], stoppedBy: error.message, remaining: plan.files.length };
    }
    setProgress(null);
    setResult({
      ...outcome,
      name: plan.name,
      problems: [
        ...outcome.failed,
        ...plan.rejected.map(({ path, reason }) => ({ path, message: t(reason) })),
      ],
    });
    setPlan(null);
    input.current.value = '';
    onFinished();
  }

  const complete = result && !result.problems.length && !result.remaining;

  return (
    <section className="upload-card" aria-labelledby="folder-upload-title">
      <div className="section-title">
        <div>
          <p className="eyebrow">{t('addToWorkspace')}</p>
          <h2 id="folder-upload-title">{t('uploadWholeFolder')}</h2>
        </div>
        <span className="size-hint">{t('maximumFileSize')}</span>
      </div>
      <form className="folder-upload-form" onSubmit={submit}>
        <label className="file-picker">
          <input disabled={running} multiple onChange={choose} ref={input} type="file" webkitdirectory="" />
          <span className="file-picker-icon" aria-hidden="true">▱</span>
          <span className="file-picker-copy">
            <strong>{plan ? plan.name : t('chooseWholeFolder')}</strong>
            <small>
              {plan
                ? t('folderUploadSummary', { count: plan.files.length, size: formatBytes(plan.totalSize) })
                : t('chooseWholeFolderHelp')}
            </small>
          </span>
        </label>
        <label className="select-field">
          <span>{t('putFolderIn')}</span>
          <select disabled={running} onChange={(event) => setParentId(event.target.value)} value={parentId}>
            <option value="">{t('topLevel')}</option>
            {folders.map((folder) => <option key={folder.id} value={folder.id}>{folder.path}</option>)}
          </select>
        </label>
        <button className="primary-button" disabled={running || !plan?.files.length} type="submit">
          {running ? t('working') : t('uploadFolder')}
        </button>
      </form>

      {plan && !running && plan.rejected.length > 0 && (
        <p className="folder-upload-note">{t('folderUploadRejected', { count: plan.rejected.length })}</p>
      )}

      {running && (
        <div className="folder-upload-progress">
          <progress aria-label={t('uploadWholeFolder')} max={plan.files.length} value={progress.done} />
          <div>
            <span role="status">{t('folderUploadProgress', { done: progress.done, total: plan.files.length })}</span>
            <button className="secondary-button" onClick={() => { cancelled.current = true; }} type="button">
              {t('stopUpload')}
            </button>
          </div>
          <small>{progress.current}</small>
          <small>{t('keepPageOpen')}</small>
        </div>
      )}

      {result && (
        <div className={`folder-upload-result ${complete ? 'complete' : ''}`} role="status">
          <strong>{t(complete ? 'folderUploadComplete' : 'folderUploadIncomplete', { name: result.name })}</strong>
          <p>
            {t('folderUploadCounts', {
              uploaded: result.uploaded,
              skipped: result.skipped,
              problems: result.problems.length,
            })}
          </p>
          {result.stoppedBy && <p>{result.stoppedBy}</p>}
          {result.remaining > 0 && <p>{t('folderUploadRemaining', { count: result.remaining })}</p>}
          {result.problems.length > 0 && (
            <ul>
              {result.problems.map(({ path, message }) => <li key={path}><b>{path}</b> — {message}</li>)}
            </ul>
          )}
        </div>
      )}
    </section>
  );
}
