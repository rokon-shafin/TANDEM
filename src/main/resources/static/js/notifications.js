(() => {
  if (!('Notification' in window)) return;
  const userId = document.querySelector('.sidebar')?.dataset.userId || 'current';
  const cursorKey = `tandem-notification-cursor-${userId}`;
  let cursor;
  try { cursor = localStorage.getItem(cursorKey); } catch {}
  const channel = 'BroadcastChannel' in window ? new BroadcastChannel(`tandem-notifications-${userId}`) : null;
  channel?.addEventListener('message', event => {
    if (Number.isFinite(event.data?.cursor)) cursor = String(Math.max(Number(cursor || 0), event.data.cursor));
  });
  const saveCursor = value => {
    cursor = String(value);
    try { localStorage.setItem(cursorKey, cursor); } catch {}
    channel?.postMessage({ cursor: Number(value) });
  };
  const deliver = item => {
    if (Notification.permission !== 'granted') return;
    const options = { body: item.body, icon: '/icons/tandem.svg', tag: `tandem-${item.id}`, data: { link: item.link || '/notifications' } };
    if (navigator.serviceWorker?.controller) navigator.serviceWorker.ready.then(registration => registration.showNotification(item.title, options)).catch(() => new Notification(item.title, options));
    else new Notification(item.title, options);
  };
  const poll = async () => {
    try {
      const query = cursor == null ? '' : `?afterId=${encodeURIComponent(cursor)}`;
      const response = await fetch(`/notifications/poll${query}`, { credentials: 'same-origin', headers: { Accept: 'application/json' } });
      if (!response.ok) return;
      const batch = await response.json();
      // Persist before display so separate tabs do not repeatedly notify for a batch.
      saveCursor(batch.nextAfterId);
      batch.notifications.forEach(deliver);
    } catch { /* The in-app inbox remains available if browser polling is offline. */ }
  };
  poll();
  window.setInterval(poll, 45000);
})();
