import { useState } from 'react';
import { installApp, useInstallWay } from '../install';

/** Offers to add the portal to the home screen. Shows nothing when it is installed or cannot be. */
export default function InstallApp({ t }) {
  const way = useInstallWay();
  const [showSteps, setShowSteps] = useState(false);
  if (!way) return null;
  return (
    <div className="install-app">
      <button
        aria-expanded={way === 'button' ? undefined : showSteps}
        className="secondary-button"
        onClick={() => (way === 'button' ? installApp() : setShowSteps((value) => !value))}
        type="button"
      >
        {t('installApp')}
      </button>
      {showSteps && way !== 'button' && (
        <p role="status">{t(way === 'ios' ? 'installStepsIos' : 'installStepsAndroid')}</p>
      )}
    </div>
  );
}
