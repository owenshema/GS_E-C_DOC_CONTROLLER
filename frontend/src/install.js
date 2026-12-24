import { useSyncExternalStore } from 'react';

// Browsers offer installation once, often before React has started, so this listens as soon as it is imported.
let offer = null;
const listeners = new Set();

function changeOffer(nextOffer) {
  offer = nextOffer;
  listeners.forEach((listener) => listener());
}

window.addEventListener('beforeinstallprompt', (event) => {
  event.preventDefault();
  changeOffer(event);
});
window.addEventListener('appinstalled', () => changeOffer(null));

export function isInstalledApp() {
  return window.matchMedia('(display-mode: standalone)').matches || window.navigator.standalone === true;
}

/** "button" when the browser can install directly, otherwise which instructions to show, or null for none. */
function installWay() {
  if (isInstalledApp()) return null;
  if (offer) return 'button';
  const { userAgent, maxTouchPoints } = window.navigator;
  // iPads identify themselves as Macs.
  if (/iPhone|iPad|iPod/.test(userAgent) || (/Macintosh/.test(userAgent) && maxTouchPoints > 1)) return 'ios';
  return /Android/.test(userAgent) ? 'android' : null;
}

export function useInstallWay() {
  return useSyncExternalStore((listener) => {
    listeners.add(listener);
    return () => listeners.delete(listener);
  }, installWay);
}

export async function installApp() {
  const event = offer;
  if (!event) return;
  await event.prompt();
  // An offer can only be used once.
  changeOffer(null);
}
