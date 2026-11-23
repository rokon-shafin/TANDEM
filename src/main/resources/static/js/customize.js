(() => {
  const root = document.documentElement;
  const body = document.body;
  const read = (key, fallback) => { try { return localStorage.getItem(key) ?? fallback; } catch { return fallback; } };
  const write = (key, value) => { try { localStorage.setItem(key, value); } catch {} };
  const serverPrefs = document.querySelector('.sidebar')?.dataset || {};
  root.dataset.theme = (serverPrefs.theme || read('tandem-mode', 'LIGHT')).toLowerCase();
  root.dataset.palette = (serverPrefs.palette || read('tandem-theme', 'OCEAN')).toLowerCase();
  root.dataset.bg = (serverPrefs.background || read('tandem-background', 'CLOUD')).toLowerCase();
  root.classList.toggle('reduce-motion', serverPrefs.reduceMotion === 'true' || read('tandem-motion', 'on') === 'off');
  root.classList.toggle('compact-density', serverPrefs.compact === 'true');
  if (read('tandem-sidebar', 'open') === 'closed' && innerWidth > 780) body.classList.add('sidebar-collapsed');

  const sidebar = document.querySelector('.sidebar');
  const collapse = document.getElementById('sidebarToggle');
  const customize = document.getElementById('customizeToggle');
  const customizer = document.getElementById('customizer');
  if (!sidebar) return;
  const currentPath = location.pathname.replace(/\/$/, '') || '/';
  let activeLink = null;
  sidebar.querySelectorAll('.nav-link').forEach(link => {
    if (link.title) link.setAttribute('aria-label', link.title);
    const path = new URL(link.href).pathname.replace(/\/$/, '') || '/';
    if (path === currentPath || path !== '/' && currentPath.startsWith(path + '/')) {
      if (!activeLink || link.href.length > activeLink.href.length) activeLink = link;
    }
  });
  if (activeLink) { activeLink.classList.add('active'); activeLink.setAttribute('aria-current', 'page'); activeLink.closest('details')?.setAttribute('open', ''); }
  const menu = document.createElement('button');
  menu.className = 'mobile-menu-trigger'; menu.type = 'button'; menu.textContent = '☰'; menu.setAttribute('aria-label', 'Open navigation');
  document.body.appendChild(menu);
  const overlay = document.createElement('div'); overlay.className = 'mobile-overlay'; overlay.setAttribute('aria-hidden','true'); document.body.appendChild(overlay);
  menu.addEventListener('click', () => body.classList.add('sidebar-open'));
  overlay.addEventListener('click', () => body.classList.remove('sidebar-open'));
  collapse?.addEventListener('click', () => {
    if (innerWidth <= 780) body.classList.remove('sidebar-open');
    else { body.classList.toggle('sidebar-collapsed'); write('tandem-sidebar', body.classList.contains('sidebar-collapsed') ? 'closed' : 'open'); }
  });
  customize?.addEventListener('click', () => customizer?.classList.toggle('open'));

  document.querySelectorAll('#themeChoice,#pagePaletteChoice').forEach(theme => { theme.value = root.dataset.palette.toUpperCase(); theme.addEventListener('change', () => { root.dataset.palette = theme.value.toLowerCase(); write('tandem-theme', theme.value); document.querySelectorAll('#themeChoice,#pagePaletteChoice').forEach(x => x.value=theme.value); }); });
  document.querySelectorAll('#modeChoice,#pageModeChoice').forEach(mode => { mode.value = root.dataset.theme.toUpperCase(); mode.addEventListener('change', () => { root.dataset.theme = mode.value.toLowerCase(); write('tandem-mode', mode.value); document.querySelectorAll('#modeChoice,#pageModeChoice').forEach(x => x.value=mode.value); }); });
  document.querySelectorAll('#backgroundChoice,#pageBackgroundChoice').forEach(background => { background.value = root.dataset.bg.toUpperCase(); background.addEventListener('change', () => { root.dataset.bg = background.value.toLowerCase(); write('tandem-background', background.value); document.querySelectorAll('#backgroundChoice,#pageBackgroundChoice').forEach(x => x.value=background.value); }); });
  document.querySelectorAll('#motionChoice,#pageReduceMotion').forEach(motion => { motion.checked = root.classList.contains('reduce-motion'); motion.addEventListener('change', () => { root.classList.toggle('reduce-motion', motion.checked); write('tandem-motion', motion.checked ? 'off' : 'on'); document.querySelectorAll('#motionChoice,#pageReduceMotion').forEach(x=>x.checked=motion.checked); }); });
  document.querySelectorAll('#densityChoice,#pageCompact').forEach(density => { density.checked=root.classList.contains('compact-density');density.addEventListener('change', () => { root.classList.toggle('compact-density', density.checked);document.querySelectorAll('#densityChoice,#pageCompact').forEach(x=>x.checked=density.checked); }); });
  document.querySelectorAll('#appearanceForm,#pageAppearanceForm').forEach(appearanceForm => appearanceForm.addEventListener('submit', async event => {
    event.preventDefault(); const button = appearanceForm.querySelector('button[type="submit"]');
    try { const response = await fetch(appearanceForm.action, { method:'POST', body:new FormData(appearanceForm), credentials:'same-origin' }); if (!response.ok) throw new Error(); if (button) { const previous=button.textContent; button.textContent='Saved'; setTimeout(()=>button.textContent=previous,1500); } }
    catch { appearanceForm.submit(); }
  }));

  if ('serviceWorker' in navigator) navigator.serviceWorker.register('/service-worker.js').catch(() => {});
  let installPrompt;
  const install = document.getElementById('installAppButton');
  window.addEventListener('beforeinstallprompt', event => { event.preventDefault(); installPrompt = event; if (install) { install.hidden = false; customizer?.classList.add('open'); } });
  install?.addEventListener('click', async () => { if (!installPrompt) return; installPrompt.prompt(); await installPrompt.userChoice; installPrompt = null; install.hidden = true; });

  const permissionButton = document.getElementById('enableBrowserNotifications');
  const permissionState = document.getElementById('notificationPermissionState');
  const showPermission = () => { if (permissionState && 'Notification' in window) permissionState.textContent = `Permission: ${Notification.permission}`; };
  showPermission();
  permissionButton?.addEventListener('click', async () => {
    if (!('Notification' in window)) { if (permissionState) permissionState.textContent = 'Notifications are not supported in this browser.'; return; }
    await Notification.requestPermission(); showPermission();
  });
})();
