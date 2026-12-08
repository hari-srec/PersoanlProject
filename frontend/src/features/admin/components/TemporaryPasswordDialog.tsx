import { useEffect, useRef, useState } from 'react';
import type { TemporaryPassword } from '../types';
import { formatInstant } from '../format';
import { buttonClass, secondaryButtonClass } from './ui';

/**
 * Shows a temporary password exactly once (ADR-051): copy button, expiry, warning. The value lives only in the
 * parent's state; closing calls `onClose`, which must drop it. It is never put in the URL, the query cache or a log.
 */
export function TemporaryPasswordDialog({
  issued,
  onClose,
}: {
  issued: TemporaryPassword;
  onClose: () => void;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    const element = dialog.current;
    if (element && !element.open) {
      if (typeof element.showModal === 'function') {
        element.showModal();
      } else {
        element.setAttribute('open', ''); // environments without showModal (tests, old browsers)
      }
    }
  }, []);

  return (
    <dialog
      ref={dialog}
      aria-labelledby="temporary-password-title"
      className="m-auto max-w-md rounded-lg p-6 shadow-xl backdrop:bg-black/40"
      onCancel={onClose}
    >
      <h2 id="temporary-password-title" className="text-cocoa-900 text-lg font-bold">
        Temporary password for {issued.staff.fullName}
      </h2>
      <p className="bg-cream-100 text-berry-600 mt-3 rounded-md p-2 text-sm font-medium">
        This password is shown only once. Pass it on in person; it must be changed at the first
        sign-in.
      </p>
      <p className="mt-4 font-mono text-lg break-all" data-testid="temporary-password">
        {issued.temporaryPassword}
      </p>
      <p className="text-cocoa-700 mt-2 text-sm">Expires {formatInstant(issued.expiresAt)}</p>
      <div className="mt-6 flex gap-2">
        <button
          type="button"
          className={secondaryButtonClass}
          onClick={() => {
            void navigator.clipboard
              ?.writeText(issued.temporaryPassword)
              .then(() => setCopied(true));
          }}
        >
          {copied ? 'Copied' : 'Copy'}
        </button>
        <button type="button" className={`${buttonClass} ml-auto`} onClick={onClose}>
          Done
        </button>
      </div>
    </dialog>
  );
}
