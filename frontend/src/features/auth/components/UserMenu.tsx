import { useState } from 'react';
import { useAuthState } from '../hooks/useAuthState';
import { useSignOut } from '../hooks/useSignOut';

/** Header area: who is signed in (name and role) and a visible "Sign out" for shared counter terminals. */
export function UserMenu() {
  const { session } = useAuthState();
  const signOut = useSignOut();
  const [busy, setBusy] = useState(false);

  if (!session) {
    return null;
  }
  return (
    <div className="ml-auto flex items-center gap-3">
      <div className="text-right text-sm leading-tight">
        <div className="text-cocoa-900 font-medium">{session.user.fullName}</div>
        <div className="text-cocoa-700">{session.user.role.name}</div>
      </div>
      <button
        type="button"
        disabled={busy}
        onClick={() => {
          setBusy(true);
          void signOut().finally(() => setBusy(false));
        }}
        className="border-crust-600 text-crust-600 hover:bg-cream-200 rounded-md border px-3 py-1.5 text-sm font-medium disabled:opacity-60"
      >
        Sign out
      </button>
    </div>
  );
}
