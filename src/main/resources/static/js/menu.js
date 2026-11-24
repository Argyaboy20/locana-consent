(function () {
  const ITEMS = [
    { href: '/account', label: 'Akun Profil',
      icon: '<circle cx="12" cy="8" r="4"/><path d="M4 21c0-4 3.6-7 8-7s8 3 8 7"/>' },
    { href: '/history', label: 'Riwayat',
      icon: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>' },
    { href: '/system', label: 'Informasi Sistem',
      icon: '<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8h.01"/>' },
    { href: '/privacy', label: 'Kebijakan Privasi',
      icon: '<path d="M12 2l8 3v6c0 5-3.4 9.4-8 11-4.6-1.6-8-6-8-11V5l8-3z"/><path d="M8.5 12l2.5 2.5L16 9.5"/>' }
  ];

  function build() {
    const btn = document.getElementById('menuBtn');
    if (!btn) return;

    const overlay = document.createElement('div');
    overlay.className = 'mn-overlay';

    const panel = document.createElement('aside');
    panel.className = 'mn-panel';
    panel.setAttribute('role', 'dialog');
    panel.setAttribute('aria-label', 'Menu');

    const head = document.createElement('div');
    head.className = 'mn-head';
    const title = document.createElement('span');
    title.textContent = 'Menu';
    const closeBtn = document.createElement('button');
    closeBtn.type = 'button';
    closeBtn.className = 'mn-close';
    closeBtn.setAttribute('aria-label', 'Tutup menu');
    closeBtn.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18"/></svg>';
    head.append(title, closeBtn);

    const nav = document.createElement('nav');
    nav.className = 'mn-list';
    ITEMS.forEach(it => {
      const a = document.createElement('a');
      a.href = it.href;
      a.className = 'mn-item' + (location.pathname === it.href ? ' on' : '');
      a.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true">' + it.icon + '</svg>';
      const label = document.createElement('span');
      label.textContent = it.label;
      a.appendChild(label);
      nav.appendChild(a);
    });

    panel.append(head, nav);
    document.body.append(overlay, panel);

    let terbuka = false;

    function buka() {
      terbuka = true;
      overlay.classList.add('mn-show');
      panel.classList.add('mn-show');
      document.documentElement.classList.add('mn-lock');
      btn.setAttribute('aria-expanded', 'true');
      closeBtn.focus();
    }

    function tutup() {
      if (!terbuka) return;
      terbuka = false;
      overlay.classList.remove('mn-show');
      panel.classList.remove('mn-show');
      document.documentElement.classList.remove('mn-lock');
      btn.setAttribute('aria-expanded', 'false');
      btn.focus();
    }

    btn.addEventListener('click', buka);
    closeBtn.addEventListener('click', tutup);
    overlay.addEventListener('click', tutup);
    document.addEventListener('keydown', (e) => { if (e.key === 'Escape') tutup(); });
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', build);
  } else {
    build();
  }
})();