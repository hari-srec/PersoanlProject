import type { ReactNode } from 'react';
import { Link, Outlet } from 'react-router';

/** Page frame shared by all routes. `headerEnd` is filled by the app (for example the signed-in user's menu). */
export function AppLayout({ headerEnd }: { headerEnd?: ReactNode }) {
  return (
    <div className="min-h-dvh">
      <header className="border-cream-200 bg-cream-100 border-b">
        <div className="mx-auto flex max-w-5xl items-center gap-3 px-4 py-3">
          <Link to="/" className="text-crust-600 text-lg font-bold tracking-tight">
            BakeFlow
          </Link>
          <span className="text-cocoa-700 text-sm">Bakery management platform</span>
          {headerEnd}
        </div>
      </header>
      <main className="mx-auto max-w-5xl px-4 py-8">
        <Outlet />
      </main>
    </div>
  );
}
