(() => {
  const touchInput = window.matchMedia?.('(pointer: coarse)').matches ?? false;
  if (touchInput) return; // Keep the operating-system picker on touch devices.
  const pad = value => String(value).padStart(2, '0');
  const hourOptions = Array.from({ length: 24 }, (_, hour) => `<option value="${pad(hour)}">${pad(hour)}</option>`).join('');
  const minuteOptions = Array.from({ length: 12 }, (_, index) => `<option value="${pad(index * 5)}">${pad(index * 5)}</option>`).join('');

  document.querySelectorAll('input[type="time"]:not([data-native-time])').forEach(input => {
    // Preserve the excluded Planner and Time Tracking controls exactly as authored.
    if (input.closest('.planner-form, .compact-edit, .timeline-panel, .timer-panel, .time-tracking-form')) return;
    const label = input.closest('label');
    const fieldName = label?.childNodes[0]?.textContent?.trim() || input.getAttribute('aria-label') || 'Time';
    const picker = document.createElement('span');
    picker.className = 'time-picker';
    picker.setAttribute('role', 'group');
    picker.setAttribute('aria-label', `${fieldName} selector`);
    picker.innerHTML = `<select class="time-picker-hour" aria-label="${fieldName} hour"><option value="">HH</option>${hourOptions}</select><span aria-hidden="true">:</span><select class="time-picker-minute" aria-label="${fieldName} minute"><option value="">MM</option>${minuteOptions}<option value="custom">Custom minute…</option></select><input class="time-picker-custom" type="number" min="0" max="59" step="1" inputmode="numeric" aria-label="${fieldName} custom minute" placeholder="MM" hidden>`;
    const hour = picker.querySelector('.time-picker-hour');
    const minute = picker.querySelector('.time-picker-minute');
    const customMinute = picker.querySelector('.time-picker-custom');
    const wasRequired = input.required;
    const syncFromInput = () => {
      const match = /^(\d{2}):(\d{2})/.exec(input.value || '');
      hour.value = match?.[1] ?? '';
      const value = match?.[2] ?? '';
      if (!value || Number(value) % 5 === 0) { minute.value = value; customMinute.value = ''; }
      else { minute.value = 'custom'; customMinute.value = String(Number(value)); }
      customMinute.hidden = minute.value !== 'custom';
    };
    const syncToInput = () => {
      const minuteValue = minute.value === 'custom' ? customMinute.value : minute.value;
      const valid = hour.value !== '' && minuteValue !== '' && Number(minuteValue) >= 0 && Number(minuteValue) <= 59;
      input.value = valid ? `${hour.value}:${pad(Number(minuteValue))}` : '';
      input.dispatchEvent(new Event('input', { bubbles: true }));
      input.dispatchEvent(new Event('change', { bubbles: true }));
      picker.classList.toggle('has-value', Boolean(input.value));
    };
    syncFromInput();
    customMinute.required = !customMinute.hidden && wasRequired;
    if (input.value) picker.classList.add('has-value');
    hour.required = wasRequired; minute.required = wasRequired;
    input.required = false;
    minute.addEventListener('change', () => { customMinute.hidden = minute.value !== 'custom'; customMinute.required = !customMinute.hidden && wasRequired; syncToInput(); if (!customMinute.hidden) customMinute.focus(); });
    hour.addEventListener('change', syncToInput);
    customMinute.addEventListener('input', syncToInput);
    input.addEventListener('change', () => { syncFromInput(); picker.classList.toggle('has-value', Boolean(input.value)); });
    input.tabIndex = -1;
    input.setAttribute('aria-hidden', 'true');
    input.classList.add('time-picker-source');
    input.insertAdjacentElement('afterend', picker);
    input.form?.addEventListener('reset', () => requestAnimationFrame(() => { syncFromInput(); picker.classList.toggle('has-value', Boolean(input.value)); }));
  });
})();
