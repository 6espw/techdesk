import { useEffect, useId, useRef, useState } from 'react';
import Button from './Button.jsx';
import Icon from './Icon.jsx';
import { Alert } from './States.jsx';

const FOCUSABLE = 'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

/**
 * Accessible dialog: closes with Escape, the close button or a click on the backdrop; keeps
 * keyboard focus inside while open and returns it to the element that opened it.
 */
export function Modal({ title, onClose, children, footer, width = 'max-w-lg' }) {
  const dialogRef = useRef(null);
  const onCloseRef = useRef(onClose);
  const titleId = useId();

  useEffect(() => {
    onCloseRef.current = onClose;
  });

  useEffect(() => {
    const previouslyFocused = document.activeElement;
    const dialog = dialogRef.current;
    // Focus the first form field (or autoFocus element), otherwise the dialog itself.
    if (!dialog.contains(document.activeElement)) {
      const field = dialog.querySelector('input:not([disabled]), select:not([disabled]), textarea:not([disabled])');
      (field ?? dialog).focus();
    }

    const onKeyDown = (event) => {
      if (event.key === 'Escape') {
        event.stopPropagation();
        onCloseRef.current();
        return;
      }
      if (event.key !== 'Tab') {
        return;
      }
      const focusable = [...dialog.querySelectorAll(FOCUSABLE)];
      if (focusable.length === 0) {
        event.preventDefault();
        return;
      }
      const first = focusable[0];
      const last = focusable[focusable.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    };
    dialog.addEventListener('keydown', onKeyDown);
    return () => {
      dialog.removeEventListener('keydown', onKeyDown);
      if (previouslyFocused instanceof HTMLElement && document.contains(previouslyFocused)) {
        previouslyFocused.focus();
      }
    };
  }, []);

  return (
    <div className="fixed inset-0 z-50 flex items-start justify-center overflow-y-auto bg-navy/60 p-4 sm:items-center">
      <div className="absolute inset-0" onClick={onClose} aria-hidden="true" />
      <div
        ref={dialogRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        tabIndex={-1}
        className={`relative w-full ${width} rounded-2xl border border-line bg-surface shadow-2xl outline-none`}
      >
        <div className="flex items-center justify-between border-b border-line px-5 py-3.5">
          <h2 id={titleId} className="text-xl font-semibold text-ink">{title}</h2>
          <button type="button" onClick={onClose} className="rounded p-1 text-muted transition-colors hover:bg-canvas hover:text-ink" aria-label="Close" title="Close (Esc)">
            <Icon name="close" />
          </button>
        </div>
        <div className="px-5 py-4">{children}</div>
        {footer && <div className="flex flex-wrap justify-end gap-2 rounded-b-lg border-t border-line bg-canvas/50 px-5 py-3">{footer}</div>}
      </div>
    </div>
  );
}

/**
 * Asks for confirmation and shows the error of the action, if any. The confirm button is
 * disabled while the action runs, so it cannot be submitted twice.
 *
 * @param tone "danger" (default) for destructive actions, "primary" for ordinary changes
 */
export function ConfirmDialog({ title, message, confirmLabel, onConfirm, onClose, tone = 'danger' }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  async function handleConfirm() {
    if (busy) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await onConfirm();
    } catch (caught) {
      setError(caught);
      setBusy(false);
    }
  }

  return (
    <Modal
      title={title}
      onClose={busy ? () => {} : onClose}
      width="max-w-md"
      footer={(
        <>
          <Button variant="secondary" onClick={onClose} disabled={busy}>Cancel</Button>
          <Button variant={tone} onClick={handleConfirm} disabled={busy}>{busy ? 'Working…' : confirmLabel}</Button>
        </>
      )}
    >
      {typeof message === 'string' ? <p className="text-sm text-muted">{message}</p> : message}
      {error && <div className="mt-3"><Alert>{error.message}</Alert></div>}
    </Modal>
  );
}

/** Shown when useUnsavedChanges blocked a navigation: stay on the page or discard the changes. */
export function UnsavedChangesDialog({ blocker }) {
  if (blocker.state !== 'blocked') {
    return null;
  }
  return (
    <ConfirmDialog
      title="Discard unsaved changes?"
      message="You have changes that are not saved yet. If you leave this page, they will be lost."
      confirmLabel="Discard changes"
      onConfirm={() => blocker.proceed()}
      onClose={() => blocker.reset()}
    />
  );
}
