export default function ShowMore({ limit, onMore, t, total }) {
  if (total <= limit) return null;
  return (
    <div className="show-more">
      <span>{t('showingDocuments', { shown: limit, total })}</span>
      <button className="secondary-button" onClick={onMore} type="button">{t('showMore')}</button>
    </div>
  );
}
