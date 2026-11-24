(() => {
  const pad = value => String(value).padStart(2, '0');
  const hours = Array.from({ length: 12 }, (_, index) => {
    const hour = index + 1;
    return `<option value="${hour}">${pad(hour)}</option>`;
  }).join('');
  const minutes = Array.from({ length: 60 }, (_, minute) =>
    `<option value="${pad(minute)}">${pad(minute)}</option>`).join('');

  document.querySelectorAll('input[type="time"]').forEach(input => {
    if (input.dataset.twelveHourPicker === 'true') return;
    input.dataset.twelveHourPicker = 'true';
    const label = input.closest('label');
    const fieldName = label?.childNodes[0]?.textContent?.trim() || input.getAttribute('aria-label') || 'Time';
    const picker = document.createElement('span');
    picker.className = 'time-picker';
    picker.setAttribute('role', 'group');
    picker.setAttribute('aria-label', `${fieldName}, 12-hour time selector`);
    picker.innerHTML = `<select class="time-picker-hour" aria-label="${fieldName} hour"><option value="">HH</option>${hours}</select><span aria-hidden="true">:</span><select class="time-picker-minute" aria-label="${fieldName} minute"><option value="">MM</option>${minutes}</select><select class="time-picker-period" aria-label="${fieldName} AM or PM"><option value="">AM/PM</option><option value="AM">AM</option><option value="PM">PM</option></select>`;
    const hour = picker.querySelector('.time-picker-hour');
    const minute = picker.querySelector('.time-picker-minute');
    const period = picker.querySelector('.time-picker-period');
    const wasRequired = input.required;
    const syncFromInput = () => {
      const match = /^(\d{2}):(\d{2})/.exec(input.value || '');
      if (!match) {
        hour.value = '';
        minute.value = '';
        period.value = '';
        return;
      }
      const hour24 = Number(match[1]);
      hour.value = String(hour24 % 12 || 12);
      minute.value = match[2];
      period.value = hour24 >= 12 ? 'PM' : 'AM';
    };
    const syncToInput = () => {
      const valid = hour.value !== '' && minute.value !== '' && period.value !== '';
      if (!valid) {
        input.value = '';
        picker.classList.remove('has-value');
        return;
      }
      let hour24 = Number(hour.value) % 12;
      if (period.value === 'PM') hour24 += 12;
      input.value = `${pad(hour24)}:${minute.value}`;
      input.dispatchEvent(new Event('input', { bubbles: true }));
      input.dispatchEvent(new Event('change', { bubbles: true }));
      picker.classList.toggle('has-value', Boolean(input.value));
    };
    syncFromInput();
    if (input.value) picker.classList.add('has-value');
    hour.required = wasRequired;
    minute.required = wasRequired;
    period.required = wasRequired;
    hour.disabled = input.disabled;
    minute.disabled = input.disabled;
    period.disabled = input.disabled;
    input.required = false;
    input.tabIndex = -1;
    input.setAttribute('aria-hidden', 'true');
    input.classList.add('time-picker-source');
    [hour, minute, period].forEach(select => select.addEventListener('change', syncToInput));
    input.addEventListener('change', () => {
      syncFromInput();
      picker.classList.toggle('has-value', Boolean(input.value));
    });
    input.insertAdjacentElement('afterend', picker);
    input.form?.addEventListener('reset', () => requestAnimationFrame(() => {
      syncFromInput();
      picker.classList.toggle('has-value', Boolean(input.value));
    }));
  });
})();
