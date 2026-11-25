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
  const viewportMeta = document.querySelector('meta[name="viewport"]');
  const mobileViewportContent = viewportMeta?.content || 'width=device-width,initial-scale=1,viewport-fit=cover';
  const setDesktopSite = enabled => {
    write('tandem-desktop-site', enabled ? 'on' : 'off');
    const fitScale = Math.min(1, (window.screen?.width || window.innerWidth) / 1024);
    if (viewportMeta) viewportMeta.content = enabled ? `width=1024,initial-scale=${fitScale.toFixed(2)},maximum-scale=5` : mobileViewportContent;
    document.body.classList.toggle('desktop-site', enabled);
  };
  setDesktopSite(read('tandem-desktop-site', 'off') === 'on');
  if (read('tandem-sidebar', 'open') === 'closed' && innerWidth > 780) body.classList.add('sidebar-collapsed');

  const sidebar = document.querySelector('.sidebar');
  const collapse = document.getElementById('sidebarToggle');
  const customize = document.getElementById('customizeToggle');
  const customizer = document.getElementById('customizer');
  if (!sidebar) return;
  const routineDialog = document.createElement('dialog');
  routineDialog.className = 'routine-editor-dialog';
  routineDialog.setAttribute('aria-label', 'Edit class routine');
  document.body.appendChild(routineDialog);
  let restoreRoutineForm = null;
  const topbar = document.querySelector('.topbar');
  const topActions = topbar ? (topbar.querySelector('.dashboard-actions, .top-actions') || (() => {
    const host = document.createElement('div');
    host.className = 'top-actions';
    topbar.append(host);
    return host;
  })()) : null;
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
    (topActions || topbar).append(themeButton);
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
  if (topbar && !document.getElementById('desktopSiteToggle')) {
    const desktopButton = document.createElement('button');
    desktopButton.type = 'button';
    desktopButton.id = 'desktopSiteToggle';
    desktopButton.className = 'desktop-site-toggle';
    const renderDesktopButton = () => {
      const enabled = read('tandem-desktop-site', 'off') === 'on';
      desktopButton.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="4" width="18" height="13" rx="2"></rect><path d="M8 21h8m-4-4v4"></path></svg><span>Desktop site</span>';
      desktopButton.setAttribute('aria-pressed', String(enabled));
      desktopButton.setAttribute('aria-label', `Turn desktop site ${enabled ? 'off' : 'on'}`);
      desktopButton.title = `Desktop site ${enabled ? 'on' : 'off'}`;
      desktopButton.classList.toggle('active', enabled);
    };
    (topActions || topbar).append(desktopButton);
    renderDesktopButton();
    desktopButton.addEventListener('click', () => {
      setDesktopSite(read('tandem-desktop-site', 'off') !== 'on');
      renderDesktopButton();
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
  const drawer = document.createElement('dialog');
  drawer.className = 'mobile-navigation-dialog';
  drawer.setAttribute('aria-label', 'Main navigation');
  document.body.appendChild(drawer);
  const originalSidebarParent = sidebar.parentElement;
  const sidebarPlaceholder = document.createComment('main-navigation-placeholder');
  sidebar.before(sidebarPlaceholder);
  drawer.append(sidebar);
  const close = document.createElement('button');
  close.type = 'button'; close.className = 'mobile-drawer-close'; close.textContent = '×';
  close.setAttribute('aria-label', 'Close navigation');
  sidebar.querySelector('.brand-line')?.append(close);
  const mobileBreakpoint = window.matchMedia('(max-width: 780px)');
  let linkNavigation = false;
  const restoreSidebar = () => {
    if (sidebar.parentElement === drawer) {
      if (sidebarPlaceholder.isConnected) sidebarPlaceholder.replaceWith(sidebar);
      else originalSidebarParent.append(sidebar);
    }
    sidebar.inert = false;
    sidebar.removeAttribute('aria-hidden');
  };
  const closeDrawer = (returnFocus = false, afterNavigation = false) => {
    body.classList.remove('sidebar-open');
    linkNavigation = afterNavigation;
    if (drawer.open) drawer.close();
    if (!mobileBreakpoint.matches) restoreSidebar();
    if (returnFocus) menu.focus();
  };
  const syncDrawerState = () => {
    if (mobileBreakpoint.matches) {
      if (sidebar.parentElement !== drawer) {
        if (!sidebarPlaceholder.isConnected) sidebar.before(sidebarPlaceholder);
        drawer.append(sidebar);
      }
      sidebar.inert = !drawer.open;
      sidebar.setAttribute('aria-hidden', String(!drawer.open));
      if (!drawer.open) body.classList.remove('sidebar-open');
      return;
    }
    body.classList.remove('sidebar-open');
    if (drawer.open) drawer.close();
    restoreSidebar();
    menu.setAttribute('aria-expanded', 'false');
  };
  menu.addEventListener('click', () => {
    if (!mobileBreakpoint.matches) return;
    sidebar.inert = false;
    sidebar.removeAttribute('aria-hidden');
    body.classList.add('sidebar-open');
    drawer.showModal();
    menu.setAttribute('aria-expanded', 'true');
    close.focus();
  });
  close.addEventListener('click', () => closeDrawer(true));
  drawer.addEventListener('click', event => { if (event.target === drawer) closeDrawer(true); });
  drawer.addEventListener('close', () => {
    body.classList.remove('sidebar-open');
    menu.setAttribute('aria-expanded', 'false');
    if (mobileBreakpoint.matches) {
      if (linkNavigation) requestAnimationFrame(() => { sidebar.inert = true; sidebar.setAttribute('aria-hidden', 'true'); });
      else { sidebar.inert = true; sidebar.setAttribute('aria-hidden', 'true'); menu.focus(); }
    } else restoreSidebar();
    linkNavigation = false;
  });
  sidebar.querySelectorAll('a.nav-link').forEach(link => link.addEventListener('click', () => closeDrawer(false, true)));
  document.addEventListener('click', event => {
    const target = event.target instanceof Element ? event.target : null;
    const summary = target?.closest('.routine-edit > summary');
    if (!summary) return;
    const form = summary.parentElement.querySelector(':scope > form');
    if (!form) return;
    event.preventDefault();
    if (routineDialog.open) return;
    const placeholder = document.createComment('routine-editor-placeholder');
    form.before(placeholder);
    form.classList.add('routine-editor-form');
    restoreRoutineForm = () => {
      placeholder.replaceWith(form);
      form.classList.remove('routine-editor-form');
      restoreRoutineForm = null;
    };
    const heading = document.createElement('h2');
    heading.textContent = 'Edit class routine';
    routineDialog.replaceChildren(heading, form);
    routineDialog.showModal();
  });
  document.addEventListener('click', event => {
    const target = event.target instanceof Element ? event.target : null;
    if (target?.closest('.routine-edit-close')) routineDialog.close();
  });
  routineDialog.addEventListener('click', event => { if (event.target === routineDialog) routineDialog.close(); });
  routineDialog.addEventListener('close', () => {
    restoreRoutineForm?.();
    routineDialog.replaceChildren();
  });
  mobileBreakpoint.addEventListener?.('change', syncDrawerState);
  syncDrawerState();
  collapse?.addEventListener('click', () => {
    if (innerWidth <= 780) closeDrawer(true);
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
