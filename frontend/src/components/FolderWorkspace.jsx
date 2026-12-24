import { useMemo, useRef, useState } from 'react';
import { countDocuments, folderAndSubfolders, folderPath, folderTrail, matchesName } from '../folders';
import ShowMore from './ShowMore';

const ITEMS_PER_PAGE = 50;

export default function FolderWorkspace({
  activeFolderId,
  admin,
  busy,
  documents,
  editName,
  editingFolderId,
  folders,
  formatBytes,
  formatDate,
  onBeginEdit,
  onCancelEdit,
  onCreateFolder,
  onDeleteFolder,
  onDownloadDocument,
  onEditName,
  onSaveEdit,
  onSelectFolder,
  onUploadFiles,
  onViewDocument,
  t,
}) {
  const [limit, setLimit] = useState(ITEMS_PER_PAGE);
  const [query, setQuery] = useState('');
  const [onlyActive, setOnlyActive] = useState(false);
  const [creating, setCreating] = useState(false);
  const [newName, setNewName] = useState('');
  const fileInput = useRef(null);

  const counts = useMemo(() => countDocuments(folders, documents), [folders, documents]);
  const trail = folderTrail(folders, activeFolderId);
  const activeFolder = trail[trail.length - 1];
  const searching = query.trim() !== '';
  const scope = onlyActive && activeFolder ? folderAndSubfolders(folders, activeFolder.id) : null;

  const shownFolders = searching
    ? folders.filter((folder) => matchesName(folder.name, query)
      && (!scope || (scope.has(folder.id) && folder.id !== activeFolder.id)))
    : folders.filter((folder) => (folder.parentId ?? '') === (activeFolder?.id ?? ''));
  const shownDocuments = searching
    ? documents.filter((document) => matchesName(document.originalFilename, query)
      && (!scope || scope.has(document.folderId)))
    : documents.filter((document) => activeFolder && document.folderId === activeFolder.id);
  const empty = shownFolders.length + shownDocuments.length === 0;

  function openFolder(id) {
    setQuery('');
    setLimit(ITEMS_PER_PAGE);
    setCreating(false);
    onCancelEdit();
    onSelectFolder(id);
  }

  function changeQuery(value) {
    setQuery(value);
    setLimit(ITEMS_PER_PAGE);
  }

  async function submitFolder(event) {
    event.preventDefault();
    if (await onCreateFolder(newName.trim(), activeFolder?.id ?? null)) {
      setNewName('');
      setCreating(false);
    }
  }

  function chooseFiles(event) {
    const files = Array.from(event.target.files);
    // Lets the same file be chosen again after a problem.
    event.target.value = '';
    if (files.length) onUploadFiles(files, activeFolder);
  }

  const countText = (count) => t(count === 1 ? 'documentCountOne' : 'documentCountMany', { count });

  return (
    <section aria-label={t('folders')} className="folder-explorer workspace-card">
      <div className="explorer-top">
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
          <p className="explorer-count" role="status">
            {t('searchCounts', { folders: shownFolders.length, documents: shownDocuments.length })}
          </p>
        ) : (
          <div className="explorer-bar">
            {activeFolder && (
              <button className="secondary-button" onClick={() => openFolder(activeFolder.parentId ?? '')} type="button">
                <span aria-hidden="true">←</span> {t('back')}
              </button>
            )}
            <nav aria-label={t('folderLocation')} className="explorer-path">
              <ol>
                <li>
                  <button aria-current={activeFolder ? undefined : 'page'} onClick={() => openFolder('')} type="button">
                    {t('allFolders')}
                  </button>
                </li>
                {trail.map((folder) => (
                  <li key={folder.id}>
                    <button
                      aria-current={folder === activeFolder ? 'page' : undefined}
                      onClick={() => openFolder(folder.id)}
                      type="button"
                    >
                      {folder.name}
                    </button>
                  </li>
                ))}
              </ol>
            </nav>
            <div className="explorer-tools">
              <button
                aria-expanded={creating}
                className="secondary-button"
                onClick={() => setCreating((value) => !value)}
                type="button"
              >
                <span aria-hidden="true">+</span> {t('newFolder')}
              </button>
              {activeFolder && (
                <>
                  <input hidden multiple onChange={chooseFiles} ref={fileInput} type="file" />
                  <button className="primary-button" disabled={busy} onClick={() => fileInput.current.click()} type="button">
                    <span aria-hidden="true">↑</span> {busy ? t('working') : t('uploadFilesHere')}
                  </button>
                </>
              )}
            </div>
          </div>
        )}

        {creating && !searching && (
          <form className="explorer-create" onSubmit={submitFolder}>
            <label htmlFor="new-folder">
              {activeFolder ? t('newFolderInside', { name: activeFolder.name }) : t('createFolder')}
            </label>
            <input
              autoFocus
              id="new-folder"
              maxLength={120}
              onChange={(event) => setNewName(event.target.value)}
              placeholder={t('newFolderPlaceholder')}
              required
              value={newName}
            />
            <button className="primary-button" disabled={busy || !newName.trim()} type="submit">{t('addFolder')}</button>
            <button className="secondary-button" onClick={() => setCreating(false)} type="button">{t('cancel')}</button>
          </form>
        )}
      </div>

      {empty && (
        <div className="empty-documents">
          <h3>{t(searching ? 'nothingFound' : activeFolder ? 'emptyFolder' : 'noFoldersTitle')}</h3>
          <p>{t(searching ? 'tryAnotherName' : activeFolder ? 'emptyFolderHelp' : 'noFoldersYet')}</p>
        </div>
      )}

      {shownFolders.length > 0 && (
        <section aria-labelledby="explorer-folders">
          <h2 className="explorer-heading" id="explorer-folders">
            {t('folders')} <span>{shownFolders.length}</span>
          </h2>
          <ul className="folder-tiles">
            {shownFolders.slice(0, searching ? limit : undefined).map((folder) => (
              <li className="folder-tile" key={folder.id}>
                {editingFolderId === folder.id ? (
                  <form className="folder-rename" onSubmit={onSaveEdit}>
                    <input
                      aria-label={t('folderName')}
                      autoFocus
                      maxLength={120}
                      onChange={(event) => onEditName(event.target.value)}
                      required
                      value={editName}
                    />
                    <button className="primary-button" disabled={busy} type="submit">{t('save')}</button>
                    <button className="secondary-button" onClick={onCancelEdit} type="button">{t('cancel')}</button>
                  </form>
                ) : (
                  <>
                    <button className="folder-open" onClick={() => openFolder(folder.id)} type="button">
                      <FolderIcon />
                      <span>
                        <strong>{folder.name}</strong>
                        <small>{searching ? folder.path : countText(counts.get(folder.id))}</small>
                      </span>
                    </button>
                    {!searching && (admin || folder.deletable) && (
                      <div className="folder-tile-actions">
                        {admin && (
                          <button aria-label={`${t('rename')} ${folder.name}`} className="text-button" onClick={() => onBeginEdit(folder)} type="button">{t('rename')}</button>
                        )}
                        {folder.deletable && (
                          <button aria-label={`${t('delete')} ${folder.name}`} className="text-button" onClick={() => onDeleteFolder(folder)} type="button">{t('delete')}</button>
                        )}
                      </div>
                    )}
                  </>
                )}
              </li>
            ))}
          </ul>
        </section>
      )}

      {shownDocuments.length > 0 && (
        <section aria-labelledby="explorer-files">
          <h2 className="explorer-heading" id="explorer-files">
            {t('files')} <span>{shownDocuments.length}</span>
          </h2>
          <div aria-hidden="true" className="file-row file-row-head">
            <span>{t('name')}</span>
            <span>{t('size')}</span>
            <span>{t('uploaded')}</span>
            <span>{t('uploadedBy')}</span>
          </div>
          <ul className="file-rows">
            {shownDocuments.slice(0, limit).map((document) => (
              <li className="file-row" key={document.id}>
                <div className="file-name">
                  <FileBadge name={document.originalFilename} />
                  <div>
                    <strong>{document.originalFilename}</strong>
                    {searching && (
                      <button className="text-button" onClick={() => openFolder(document.folderId)} title={t('openFolder')} type="button">
                        {folderPath(folders, document)}
                      </button>
                    )}
                    {document.description && <small>{document.description}</small>}
                  </div>
                </div>
                <span>{formatBytes(document.sizeBytes)}</span>
                <span>{formatDate(document.uploadedAt)}</span>
                <span className="file-uploader">{document.uploadedBy ?? t('notRecorded')}</span>
                <div className="file-actions">
                  <button
                    aria-label={`${t('view')} ${document.originalFilename}`}
                    className="secondary-button"
                    onClick={() => onViewDocument(document)}
                    type="button"
                  >
                    {t('view')}
                  </button>
                  <button
                    aria-label={`${t('download')} ${document.originalFilename}`}
                    className="secondary-button"
                    onClick={() => onDownloadDocument(document)}
                    type="button"
                  >
                    {t('download')}
                  </button>
                </div>
              </li>
            ))}
          </ul>
        </section>
      )}
      <ShowMore
        limit={limit}
        onMore={() => setLimit((value) => value + ITEMS_PER_PAGE)}
        t={t}
        total={Math.max(searching ? shownFolders.length : 0, shownDocuments.length)}
      />
    </section>
  );
}

function FolderIcon() {
  return (
    <svg aria-hidden="true" className="folder-icon" viewBox="0 0 24 24">
      <path d="M2 6.5A2.5 2.5 0 0 1 4.5 4h4.2c.6 0 1.2.2 1.6.7L11.9 6.5h7.6A2.5 2.5 0 0 1 22 9v8.5a2.5 2.5 0 0 1-2.5 2.5h-15A2.5 2.5 0 0 1 2 17.5z" />
    </svg>
  );
}

function FileBadge({ name }) {
  const extension = name.includes('.') ? name.split('.').pop() : '';
  return <span aria-hidden="true" className="file-badge">{extension.slice(0, 4) || '—'}</span>;
}
