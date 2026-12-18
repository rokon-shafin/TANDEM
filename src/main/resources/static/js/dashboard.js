(() => {
  const greeting = document.getElementById('greeting-period');
  if (!greeting) return;
  const hour = new Date().getHours();
  greeting.textContent = hour < 12 ? 'morning' : hour < 18 ? 'afternoon' : 'evening';
})();
