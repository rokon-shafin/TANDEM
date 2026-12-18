(() => {
  const destructiveForm = /\/(delete|remove|cleanup|purge)(\/|$)/i;
  const dialog = document.createElement('dialog');
  dialog.className = 'confirm-dialog';
  dialog.setAttribute('aria-labelledby', 'confirm-title');
  dialog.innerHTML = '<form method="dialog"><h2 id="confirm-title">Confirm action</h2><p class="confirm-message"></p><div class="confirm-actions"><button value="cancel" class="secondary" autofocus>Cancel</button><button type="submit" value="confirm" class="danger">Continue</button></div></form>';
  document.body.append(dialog);
  let pending = null;
  const confirmed = new WeakSet();

  document.addEventListener('submit', event => {
    const form = event.target;
    if (!(form instanceof HTMLFormElement) || form.closest('.confirm-dialog')) return;
    const button = event.submitter;
    if (confirmed.has(form)) { confirmed.delete(form); return; }
    const excluded = form.closest('.planner-form, .compact-edit, .timeline-panel, .timer-panel');
    const action = new URL(form.action, location.href).pathname;
    const isDestructive = destructiveForm.test(action)
      || /\b(delete|remove|revoke|purge)\b/i.test(`${button?.textContent || ''} ${button?.name || ''}`);
    if (excluded || (!form.hasAttribute('data-confirm') && !button?.hasAttribute('data-confirm') && !isDestructive)) return;
    event.preventDefault();
    pending = { form, button };
    dialog.querySelector('.confirm-message').textContent = form.dataset.confirm || button?.dataset.confirm || `Are you sure you want to ${button?.textContent.trim().toLowerCase() || 'continue'}?`;
    dialog.showModal();
  });

  dialog.addEventListener('close', () => {
    if (dialog.returnValue === 'confirm' && pending?.form) {
      confirmed.add(pending.form);
      if (pending.button) pending.form.requestSubmit(pending.button);
      else pending.form.requestSubmit();
    }
    pending = null;
  });
})();
