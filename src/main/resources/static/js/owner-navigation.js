document.addEventListener('change', event => {
  const select = event.target.closest('select[data-owner-route]');
  if (!select || !select.value) return;
  const route = select.dataset.ownerRoute;
  if (!['/weekly', '/shutdown', '/achievements'].includes(route)) return;
  window.location.assign(`${route}?ownerId=${encodeURIComponent(select.value)}`);
});
