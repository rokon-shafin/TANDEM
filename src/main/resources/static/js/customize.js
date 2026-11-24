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
  const topbar = document.querySelector('.topbar');
  if (topbar && !document.getElementById('quickThemeToggle')) {
    const themeButton = document.createElement('button');
    themeButton.type = 'button';
    themeButton.id = 'quickThemeToggle';
    themeButton.className = 'theme-toggle';
    const renderThemeButton = () => {
      const dark = root.dataset.theme === 'dark';
      const icon = dark
        ? '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="4"></circle><path d="M12 2v2m0 16v2M4.93 4.93l1.42 1.42m11.3 11.3 1.42 1.42M2 12h2m16 0h2M4.93 19.07l1.42-1.42m11.3-11.3 1.42-1.42"></path></svg>'
        : '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20.5 15.2A8.7 8.7 0 0 1 8.8 3.5 8.9 8.9 0 1 0 20.5 15.2Z"></path></svg>';
      const action = dark ? 'Light mode' : 'Dark mode';
      themeButton.innerHTML = `${icon}<span>${action}</span>`;
      themeButton.setAttribute('aria-label', `Switch to ${action.toLowerCase()}`);
      themeButton.setAttribute('aria-pressed', String(dark));
      themeButton.title = `Switch to ${action.toLowerCase()}`;
    };
    renderThemeButton();
    const actionHost = topbar.querySelector('.dashboard-actions, .top-actions');
    (actionHost || topbar).append(themeButton);
    themeButton.addEventListener('click', async () => {
      if (themeButton.disabled) return;
      themeButton.disabled = true;
      const csrf = sidebar.querySelector('input[name="_csrf"]')?.value;
      try {
        const response = await fetch('/profile/theme', {
          method: 'POST', credentials: 'same-origin',
          headers: { Accept: 'application/json', ...(csrf ? { 'X-CSRF-TOKEN': csrf } : {}) }
        });
        if (!response.ok) throw new Error('Theme preference could not be saved.');
        const result = await response.json();
        root.dataset.theme = String(result.theme).toLowerCase();
        sidebar.dataset.theme = result.theme;
        write('tandem-mode', result.theme);
        document.querySelectorAll('#modeChoice,#pageModeChoice').forEach(choice => { choice.value = result.theme; });
        document.querySelector('meta[name="tandem-theme"]')?.setAttribute('content', result.theme);
        renderThemeButton();
      } catch {
        themeButton.title = 'Could not save the theme. Please try again.';
      } finally {
        themeButton.disabled = false;
      }
    });
  }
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
  menu.setAttribute('aria-controls', 'main-navigation'); menu.setAttribute('aria-expanded', 'false');
  document.body.appendChild(menu);
  const overlay = document.createElement('button'); overlay.type = 'button'; overlay.className = 'mobile-overlay'; overlay.setAttribute('aria-label', 'Close navigation'); document.body.appendChild(overlay);
  const mobileBreakpoint = window.matchMedia('(max-width: 780px)');
  const syncDrawerState = () => {
    if (!mobileBreakpoint.matches) { body.classList.remove('sidebar-open'); menu.setAttribute('aria-expanded', 'false'); sidebar.inert = false; sidebar.removeAttribute('aria-hidden'); return; }
    const closed = !body.classList.contains('sidebar-open');
    sidebar.inert = closed; sidebar.setAttribute('aria-hidden', String(closed));
    menu.setAttribute('aria-expanded', String(!closed));
  };
  const closeDrawer = (returnFocus = false) => { body.classList.remove('sidebar-open'); syncDrawerState(); if (returnFocus) menu.focus(); };
  menu.addEventListener('click', () => { body.classList.add('sidebar-open'); syncDrawerState(); sidebar.querySelector('.nav-link')?.focus(); });
  overlay.addEventListener('click', () => closeDrawer(true));
  sidebar.querySelectorAll('a.nav-link').forEach(link => link.addEventListener('click', () => closeDrawer()));
  document.addEventListener('keydown', event => {
    if (!body.classList.contains('sidebar-open')) return;
    if (event.key === 'Escape') { closeDrawer(true); return; }
    if (event.key === 'Tab') {
      const focusable = [...sidebar.querySelectorAll('a[href], button:not([disabled]), input:not([disabled])')];
      const first = focusable[0], last = focusable.at(-1);
      if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last?.focus(); }
      else if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first?.focus(); }
    }
  });
  mobileBreakpoint.addEventListener?.('change', syncDrawerState);
  syncDrawerState();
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
