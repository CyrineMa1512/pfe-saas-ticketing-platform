import type { ReactElement } from 'react';

export function LoadingScreen(): ReactElement {
  return (
    <div className="loading-screen" role="status" aria-live="polite">
      <span className="loading-spinner" aria-hidden="true" />
      <p>Loading...</p>
    </div>
  );
}
