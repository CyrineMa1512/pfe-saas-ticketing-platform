import type { ReactElement } from 'react';

export function PlaceholderPage({ title }: { title: string }): ReactElement {
  return (
    <section className="placeholder-page" aria-labelledby="placeholder-title">
      <h2 id="placeholder-title">{title}</h2>
      <p>This section is on the roadmap.</p>
    </section>
  );
}
