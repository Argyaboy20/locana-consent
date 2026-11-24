(function () {
  const token = localStorage.getItem('locana_token');
  if (!token) {
    window.location.href = '/login';
  }
  window.LOCANA_TOKEN = token;
  window.LOCANA_USER_ID = localStorage.getItem('locana_userId');

  document.addEventListener('DOMContentLoaded', () => {
    const logoutBtn = document.getElementById('logoutBtn');
    if (logoutBtn) {
      logoutBtn.addEventListener('click', () => {
        localStorage.removeItem('locana_token');
        localStorage.removeItem('locana_userId');
        window.location.href = '/';
      });
    }
  });
})();
