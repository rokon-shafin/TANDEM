'use strict';

// Sets the time-of-day word in the Overview greeting ("Good morning, ...").
// Kept in an external file so the page satisfies the `script-src 'self'` CSP.
(() => {
  const target = document.getElementById('greeting-period');
  if (!target) return;
  const hour = new Date().getHours();
  target.textContent = hour < 12 ? 'morning' : hour < 18 ? 'afternoon' : 'evening';
})();
