import { useEffect, useRef, useState } from 'react';
import { preparePreview } from '../preview';

/** Shows a file inside the portal. `file` is null while it is still being downloaded. */
export default function FilePreview({ file, filename, formatBytes, onClose, t }) {
  const [view, setView] = useState(null);
  const [url, setUrl] = useState('');
  const [pageIndex, setPageIndex] = useState(0);

  useEffect(() => {
    if (!file) return undefined;
    const download = URL.createObjectURL(file);
    let media = '';
    let current = true;
    let release = () => {};
    const labels = {
      picture: t('previewPicture'), chart: t('previewChart'), truncated: t('previewTruncated'),
      emptySheet: t('previewEmptySheet'), sheetDrawings: t('previewSheetDrawings'),
    };
    setUrl(download);
    preparePreview(file, filename, { formatBytes, labels }).then((result) => {
      if (!current) {
        result.release();
        return;
      }
      release = result.release;
      if (result.kind === 'media') media = URL.createObjectURL(result.file);
      setView({ ...result, url: media });
    }).catch(() => {
      if (current) setView({ kind: 'none', failed: true });
    });
    return () => {
      current = false;
      release();
      URL.revokeObjectURL(download);
      if (media) URL.revokeObjectURL(media);
    };
    // The language cannot change while the preview is open.
  }, [file, filename]);

  const page = view?.pages?.[pageIndex];
  const title = t('previewOf', { name: filename });

  return (
    <div className="preview-overlay" onClick={onClose}>
      <section
        aria-label={title}
        aria-modal="true"
        className="preview-panel"
        onClick={(event) => event.stopPropagation()}
        role="dialog"
      >
        <div className="preview-heading">
          <div>
            <p className="eyebrow">{t('documentPreview')}</p>
            <h2>{filename}</h2>
          </div>
          <div className="preview-heading-actions">
            {url && <a className="secondary-button" download={filename} href={url}>{t('download')}</a>}
            <button className="secondary-button" onClick={onClose} type="button">{t('closePreview')}</button>
          </div>
        </div>
        {!view && <div className="preview-loading" role="status">{t('loadingPreview')}</div>}
        {view?.kind === 'media' && <Media type={view.type} url={view.url} title={title} />}
        {view?.kind === 'none' && (
          <div className="preview-loading">
            <div>
              <h3>{t(view.failed ? 'previewFailed' : 'previewUnavailable')}</h3>
              <p>{t('previewDownloadHelp')}</p>
              <a className="primary-button" download={filename} href={url}>{t('download')}</a>
            </div>
          </div>
        )}
        {page && (
          <>
            {view.simplified && <p className="preview-note">{t('previewSimplified')}</p>}
            {view.pages.length > 1 && (
              <div className="preview-tabs">
                {view.pages.map((item, index) => (
                  <button
                    aria-pressed={index === pageIndex}
                    key={item.title}
                    onClick={() => setPageIndex(index)}
                    type="button"
                  >
                    {item.title}
                  </button>
                ))}
              </div>
            )}
            <PageContent key={pageIndex} page={page} title={title} />
          </>
        )}
      </section>
    </div>
  );
}

function Media({ title, type, url }) {
  if (type.startsWith('image/')) return <img alt={title} className="image-preview" src={url} />;
  if (type.startsWith('video/')) return <video className="image-preview" controls src={url} title={title} />;
  if (type.startsWith('audio/')) return <audio className="audio-preview" controls src={url} title={title} />;
  return <iframe className="document-preview-frame" src={url} title={title} />;
}

function PageContent({ page, title }) {
  const frame = useRef(null);

  useEffect(() => {
    const node = frame.current;
    node.replaceChildren(page.content);
    if (!page.naturalWidth) return undefined;
    // Slides have a fixed size, so they are scaled to the window.
    const fit = new ResizeObserver(() => {
      page.content.style.zoom = String(Math.min(1.5, (node.clientWidth - 24) / page.naturalWidth));
    });
    fit.observe(node);
    return () => fit.disconnect();
  }, [page]);

  return <div aria-label={title} className="preview-pages" ref={frame} role="document" tabIndex={0} />;
}
