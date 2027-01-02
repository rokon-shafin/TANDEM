document.addEventListener('DOMContentLoaded', () => {
  const accountSelect = document.getElementById('sharing-account-select');
  accountSelect?.addEventListener('change', () => accountSelect.form?.requestSubmit());

  const button = document.getElementById('publish-browser-location');
  const form = document.getElementById('browser-location-form');
  if (!button || !form) return;
  button.addEventListener('click', () => {
    if (!navigator.geolocation) {
      button.insertAdjacentText('afterend', ' This browser does not support location.');
      return;
    }
    button.disabled = true;
    navigator.geolocation.getCurrentPosition(position => {
      form.elements.latitude.value = position.coords.latitude;
      form.elements.longitude.value = position.coords.longitude;
      form.elements.accuracyMeters.value = position.coords.accuracy;
      form.submit();
    }, error => {
      const messages = {
        1: 'Location permission was denied. Allow it in the browser site settings to share a fix.',
        2: 'The device could not determine a location. Try again with location services enabled.',
        3: 'The location request timed out. Try again.'
      };
      button.disabled = false;
      button.insertAdjacentText('afterend', ` ${messages[error.code] || 'Could not read the current location.'}`);
    }, { enableHighAccuracy: true, timeout: 15000, maximumAge: 0 });
  });
});
