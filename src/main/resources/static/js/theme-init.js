(() => {
  const root = document.documentElement;
  const read = (name, fallback) => document.querySelector(`meta[name="tandem-${name}"]`)?.content || fallback;
  const meta = document.querySelector('meta[name="tandem-theme"]');
  const getLocal = (key, fallback) => { try { return localStorage.getItem(key) || fallback; } catch { return fallback; } };
  root.dataset.theme = (meta ? read('theme', 'LIGHT') : getLocal('tandem-mode', 'LIGHT')).toLowerCase();
  root.dataset.palette = (meta ? read('palette', 'OCEAN') : getLocal('tandem-theme', 'OCEAN')).toLowerCase();
  root.dataset.bg = (meta ? read('background', 'CLOUD') : getLocal('tandem-background', 'CLOUD')).toLowerCase();
  root.classList.toggle('reduce-motion', meta ? read('motion', 'false') === 'true' : getLocal('tandem-motion', 'on') === 'off');
  root.classList.toggle('compact-density', meta ? read('density', 'false') === 'true' : false);
})();
