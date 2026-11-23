'use strict';

const reportRange = document.getElementById('report-range');
reportRange?.addEventListener('change', () => {
  const params = new URLSearchParams();
  for (const key of ['start', 'end']) {
    const value = reportRange.elements.namedItem(key)?.value;
    if (value) params.set(key, value);
  }
  document.querySelectorAll('.report-links a').forEach((link) => {
    const url = new URL(link.href, window.location.href);
    url.search = params.toString();
    link.href = url.toString();
  });
});

document.querySelector('[data-print-page]')?.addEventListener('click', () => window.print());

const dateTarget = document.getElementById('today');
const dayTarget = document.getElementById('welcome-day');
if (dateTarget || dayTarget) {
  const now = new Date();
  const zone = document.querySelector('meta[name="tandem-timezone"]')?.content || 'Asia/Dhaka';
  if (dateTarget) dateTarget.textContent = new Intl.DateTimeFormat('en', {
    weekday: 'short', month: 'short', day: 'numeric', timeZone: zone,
  }).format(now);
  if (dayTarget) dayTarget.textContent = `${new Intl.DateTimeFormat('en', {
    weekday: 'long', timeZone: zone,
  }).format(now).toUpperCase()} · PLAN · EXECUTE · IMPROVE`;
}

document.querySelectorAll('input[type="range"][data-progress-input]').forEach((range) => {
  const label = range.previousElementSibling?.matches('[data-progress-label]') ? range.previousElementSibling : null;
  const update = () => { if (label) label.textContent = range.dataset.unit
    ? `${range.value} / ${range.max} ${range.dataset.unit}` : `${range.value}%`; };
  range.addEventListener('input', update);
});
