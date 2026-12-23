import { useEffect } from 'react';

const CARDS = '.dashboard-cards .stat-card, .dashboard-cards .workspace-card, .dashboard-cards .admin-users';

/** Brings the clicked dashboard card to the front until something else is clicked. */
export default function useRaisedCard() {
  useEffect(() => {
    function raise(event) {
      const card = event.target.closest?.(CARDS);
      document.querySelectorAll('[data-raised]').forEach((item) => {
        if (item !== card) item.removeAttribute('data-raised');
      });
      card?.setAttribute('data-raised', '');
    }
    document.addEventListener('click', raise);
    return () => document.removeEventListener('click', raise);
  }, []);
}
