// The shell markup reuses the .dosen-* classes so the Admin portal matches the Mahasiswa portal.
(function () {
  'use strict';

  const LOGIN_URL = '/admin/index.html';
  const TOAST_MS = { success: 4000, info: 4000, warning: 6000, danger: 8000 };

  const SVG_OPEN = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">';
  const ICON_PATHS = {
    grid: '<rect x="3" y="3" width="7" height="7"></rect><rect x="14" y="3" width="7" height="7"></rect><rect x="14" y="14" width="7" height="7"></rect><rect x="3" y="14" width="7" height="7"></rect>',
    book: '<path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20"></path><path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z"></path>',
    database: '<ellipse cx="12" cy="5" rx="9" ry="3"></ellipse><path d="M21 12c0 1.66-4 3-9 3s-9-1.34-9-3"></path><path d="M3 5v14c0 1.66 4 3 9 3s9-1.34 9-3V5"></path>',
    calendar: '<rect x="3" y="4" width="18" height="18" rx="2" ry="2"></rect><line x1="16" y1="2" x2="16" y2="6"></line><line x1="8" y1="2" x2="8" y2="6"></line><line x1="3" y1="10" x2="21" y2="10"></line>',
    user: '<path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"></path><circle cx="12" cy="7" r="4"></circle>',
    chevronDown: '<polyline points="6 9 12 15 18 9"></polyline>',
    logout: '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"></path><polyline points="16 17 21 12 16 7"></polyline><line x1="21" y1="12" x2="9" y2="12"></line>',
    warning: '<path d="M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"></path><line x1="12" y1="9" x2="12" y2="13"></line><line x1="12" y1="17" x2="12.01" y2="17"></line>',
    infoCircle: '<circle cx="12" cy="12" r="10"></circle><line x1="12" y1="16" x2="12" y2="12"></line><line x1="12" y1="8" x2="12.01" y2="8"></line>',
    checkCircle: '<path d="M22 11.08V12a10 10 0 1 1-5.93-9.14"></path><polyline points="22 4 12 14.01 9 11.01"></polyline>',
    arrowRight: '<line x1="5" y1="12" x2="19" y2="12"></line><polyline points="12 5 19 12 12 19"></polyline>',
    close: '<line x1="18" y1="6" x2="6" y2="18"></line><line x1="6" y1="6" x2="18" y2="18"></line>',
    upload: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"></path><polyline points="17 8 12 3 7 8"></polyline><line x1="12" y1="3" x2="12" y2="15"></line>',
    download: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"></path><polyline points="7 10 12 15 17 10"></polyline><line x1="12" y1="15" x2="12" y2="3"></line>',
    file: '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"></path><polyline points="14 2 14 8 20 8"></polyline>',
    search: '<circle cx="11" cy="11" r="8"></circle><line x1="21" y1="21" x2="16.65" y2="16.65"></line>',
    plus: '<line x1="12" y1="5" x2="12" y2="19"></line><line x1="5" y1="12" x2="19" y2="12"></line>',
    edit: '<path d="M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7"></path><path d="M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z"></path>',
    trash: '<polyline points="3 6 5 6 21 6"></polyline><path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6m3 0V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"></path>',
    chevronLeft: '<polyline points="15 18 9 12 15 6"></polyline>',
    chevronRight: '<polyline points="9 18 15 12 9 6"></polyline>',
    clock: '<circle cx="12" cy="12" r="10"></circle><polyline points="12 6 12 12 16 14"></polyline>',
    mapPin: '<path d="M21 10c0 7-9 13-9 13s-9-6-9-13a9 9 0 0 1 18 0z"></path><circle cx="12" cy="10" r="3"></circle>',
    users: '<path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"></path><circle cx="9" cy="7" r="4"></circle><path d="M23 21v-2a4 4 0 0 0-3-3.87"></path><path d="M16 3.13a4 4 0 0 1 0 7.75"></path>',
    rotateCcw: '<polyline points="1 4 1 10 7 10"></polyline><path d="M3.51 15a9 9 0 1 0 2.13-9.36L1 10"></path>'
  };

  const NAV_ITEMS = [
    { href: '/admin/dashboard.html', label: 'Dashboard', icon: 'grid' },
    { href: '/admin/data-jadwal.html', label: 'Data Mata Kuliah & Jadwal', icon: 'book' },
    { href: '/admin/data-master.html', label: 'Kelola Data Mahasiswa & Dosen', icon: 'database' },
    { href: '/admin/peserta-kelas.html', label: 'Peserta Kelas', icon: 'users' },
    { href: '/admin/lihat-jadwal.html', label: 'Lihat Jadwal', icon: 'calendar' }
  ];

  function el(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined && text !== null) node.textContent = text;
    return node;
  }

  function icon(name) {
    const holder = document.createElement('template');
    holder.innerHTML = SVG_OPEN + ICON_PATHS[name] + '</svg>';
    return holder.content.firstElementChild;
  }

  function clear(node) {
    while (node.firstChild) node.removeChild(node.firstChild);
  }

  function formatAngka(value) {
    return Number(value || 0).toLocaleString('id-ID');
  }

  function formatSemesterLabel(kode) {
    const trimmed = String(kode || '').trim();
    if (!trimmed) return '';
    if (/^\d{5}$/.test(trimmed)) {
      const years = '20' + trimmed.slice(0, 2) + '/20' + trimmed.slice(2, 4);
      const term = { '1': 'Ganjil', '2': 'Genap', '3': 'Pendek' }[trimmed.slice(4, 5)];
      return term ? years + ' - ' + term : years;
    }
    return trimmed;
  }

  function formatBytes(bytes) {
    const n = Number(bytes || 0);
    if (n < 1024) return n + ' B';
    if (n < 1024 * 1024) return (n / 1024).toFixed(1) + ' KB';
    return (n / (1024 * 1024)).toFixed(2) + ' MB';
  }

  function debounce(fn, ms) {
    let timer = null;
    const delay = ms === undefined ? 300 : ms;
    return function () {
      const args = arguments;
      window.clearTimeout(timer);
      timer = window.setTimeout(function () {
        fn.apply(null, args);
      }, delay);
    };
  }

  function errorMessage(err) {
    return (err && err.message) || 'Terjadi kesalahan. Silakan coba lagi.';
  }

  function failure(message, status, detail) {
    const err = new Error(message);
    err.status = status;
    err.detail = detail;
    return err;
  }

  function redirectToLogin() {
    if (typeof API !== 'undefined' && API.clearAuth) API.clearAuth();
    window.location.replace(LOGIN_URL);
  }

  // Calls an /api/admin endpoint. Rejects with an Error carrying `status` and the parsed error body in `detail`.
  async function apiFetch(url, options) {
    const { asBlob, ...fetchOptions } = options || {};
    const headers = Object.assign({}, fetchOptions.headers);
    const token = (typeof API !== 'undefined' && API.getToken) ? API.getToken() : null;
    if (token) headers.Authorization = 'Bearer ' + token;
    if (fetchOptions.body && !(fetchOptions.body instanceof FormData)) headers['Content-Type'] = 'application/json';

    let response;
    try {
      response = await fetch(url, Object.assign({ credentials: 'include' }, fetchOptions, { headers: headers }));
    } catch (networkError) {
      throw failure('Tidak dapat terhubung ke server. Periksa koneksi Anda lalu coba lagi.', 0, null);
    }

    if (response.status === 401) {
      redirectToLogin();
      throw failure('Sesi berakhir. Silakan masuk kembali.', 401, null);
    }
    if (asBlob && response.ok) return response.blob();

    const isJson = (response.headers.get('content-type') || '').includes('application/json');
    const data = isJson ? await response.json() : null;
    if (!response.ok) {
      throw failure((data && data.message) || 'Permintaan gagal (HTTP ' + response.status + ').', response.status, data);
    }
    return data;
  }

  // type is "success", "danger", "warning" or "info"
  function showBanner(container, type, message, action) {
    clear(container);
    const banner = el('div', 'alert alert-' + type);
    banner.setAttribute('role', type === 'danger' ? 'alert' : 'status');
    if (type !== 'info') {
      const iconHolder = el('span', 'alert-icon');
      iconHolder.appendChild(icon(type === 'success' ? 'checkCircle' : 'warning'));
      banner.appendChild(iconHolder);
    }
    banner.appendChild(el('div', 'flex-1', message));
    if (action) {
      const button = el('button', 'adm-banner-action', action.label);
      button.type = 'button';
      button.addEventListener('click', action.onClick);
      banner.appendChild(button);
    }
    container.appendChild(banner);
  }

  function clearBanner(container) {
    clear(container);
  }

  function getToastStack() {
    let stack = document.getElementById('adm-toast-stack');
    if (!stack) {
      stack = el('div', 'adm-toast-stack');
      stack.id = 'adm-toast-stack';
      stack.setAttribute('role', 'region');
      stack.setAttribute('aria-label', 'Notifikasi');
      document.body.appendChild(stack);
    }
    return stack;
  }

  function toast(type, message) {
    const kind = TOAST_MS[type] ? type : 'info';
    const node = el('div', 'adm-toast adm-toast-' + kind);
    node.setAttribute('role', kind === 'danger' ? 'alert' : 'status');

    const iconHolder = el('span', 'adm-toast-icon');
    iconHolder.appendChild(icon(kind === 'success' ? 'checkCircle' : (kind === 'info' ? 'infoCircle' : 'warning')));
    const close = el('button', 'adm-toast-close');
    close.type = 'button';
    close.setAttribute('aria-label', 'Tutup notifikasi');
    close.appendChild(icon('close'));
    node.append(iconHolder, el('div', 'adm-toast-message', message), close);

    let timer = null;
    function dismiss() {
      window.clearTimeout(timer);
      node.classList.add('adm-toast-leave');
      window.setTimeout(function () { node.remove(); }, 200);
    }
    close.addEventListener('click', dismiss);
    timer = window.setTimeout(dismiss, TOAST_MS[kind]);
    getToastStack().appendChild(node);
    return dismiss;
  }

  // config: { title, body (Node or string), actions: [{ label, tone, onClick }], wide }
  // onClick receives the handle and may call handle.close(). Returns { dialog, body, footer, close }.
  function openModal(config) {
    const dialog = el('dialog', 'adm-modal' + (config.wide ? ' adm-modal-wide' : ''));
    const titleId = 'adm-modal-title-' + Date.now();
    dialog.setAttribute('aria-labelledby', titleId);

    const panel = el('div', 'adm-modal-panel');
    const header = el('div', 'adm-modal-header');
    const title = el('h2', 'adm-modal-title', config.title);
    title.id = titleId;
    const closeButton = el('button', 'adm-modal-close');
    closeButton.type = 'button';
    closeButton.setAttribute('aria-label', 'Tutup');
    closeButton.appendChild(icon('close'));
    header.append(title, closeButton);

    const body = el('div', 'adm-modal-body');
    if (typeof config.body === 'string') {
      body.appendChild(el('p', 'adm-modal-text', config.body));
    } else if (config.body) {
      body.appendChild(config.body);
    }

    const footer = el('div', 'adm-modal-footer');
    panel.append(header, body, footer);
    dialog.appendChild(panel);

    const handle = {
      dialog: dialog,
      body: body,
      footer: footer,
      close: function () {
        if (dialog.open) dialog.close();
      }
    };

    (config.actions || []).forEach(function (action) {
      const button = el('button', 'adm-btn adm-btn-' + (action.tone || 'neutral'), action.label);
      button.type = 'button';
      button.addEventListener('click', function () {
        if (action.onClick) action.onClick(handle, button);
        else handle.close();
      });
      footer.appendChild(button);
    });

    closeButton.addEventListener('click', handle.close);
    dialog.addEventListener('click', function (event) {
      if (event.target === dialog) handle.close();
    });
    dialog.addEventListener('close', function () { dialog.remove(); });

    document.body.appendChild(dialog);
    dialog.showModal();
    return handle;
  }

  // Resolves true when confirmed and false when cancelled or dismissed.
  function confirmAction(config) {
    return new Promise(function (resolve) {
      let answer = false;
      const handle = openModal({
        title: config.title,
        body: config.message,
        actions: [
          { label: config.cancelLabel || 'Batal', tone: 'neutral' },
          {
            label: config.confirmLabel || 'Ya, Lanjutkan',
            tone: config.tone || 'primary',
            onClick: function (modal) {
              answer = true;
              modal.close();
            }
          }
        ]
      });
      handle.dialog.addEventListener('close', function () { resolve(answer); });
    });
  }

  function buildBrand() {
    const header = el('div', 'dosen-sidebar-header');
    const badge = el('div', 'dosen-brand-badge');
    [['/images/logo-unpar.png', 'Logo UNPAR'], ['/images/LogoInformatika2.jpg', 'Logo Informatika UNPAR']].forEach(function (logo) {
      const img = el('img', 'dosen-brand-logo-img');
      img.src = logo[0];
      img.alt = logo[1];
      img.width = 40;
      img.height = 40;
      badge.appendChild(img);
    });
    header.appendChild(badge);
    return header;
  }

  function buildSidebar() {
    const currentPath = window.location.pathname.replace(/\/+$/, '');
    const sidebar = el('aside', 'dosen-sidebar');
    sidebar.setAttribute('aria-label', 'Sidebar Navigasi Admin');
    sidebar.appendChild(buildBrand());

    const nav = el('nav');
    nav.setAttribute('aria-label', 'Navigasi Utama');
    const list = el('ul', 'dosen-nav-list');
    NAV_ITEMS.forEach(function (item) {
      const active = item.href === currentPath;
      const link = el('a', 'dosen-nav-link' + (active ? ' active' : ''));
      link.href = item.href;
      if (active) link.setAttribute('aria-current', 'page');
      const iconHolder = el('span', 'dosen-nav-icon');
      iconHolder.setAttribute('aria-hidden', 'true');
      iconHolder.appendChild(icon(item.icon));
      link.append(iconHolder, el('span', null, item.label));
      const row = el('li', 'dosen-nav-item');
      row.appendChild(link);
      list.appendChild(row);
    });
    nav.appendChild(list);
    sidebar.appendChild(nav);
    return sidebar;
  }

  function wireProfileMenu(button, panel) {
    function setOpen(open) {
      button.setAttribute('aria-expanded', String(open));
      panel.classList.toggle('show', open);
    }
    button.addEventListener('click', function (event) {
      event.stopPropagation();
      setOpen(button.getAttribute('aria-expanded') !== 'true');
    });
    document.addEventListener('click', function () { setOpen(false); });
    document.addEventListener('keydown', function (event) {
      if (event.key === 'Escape' && panel.classList.contains('show')) {
        setOpen(false);
        button.focus();
      }
    });
  }

  // Element ids current-user-name, dropdown-lecturer-name and dropdown-lecturer-email are filled by auth-guard.js.
  function buildTopbar() {
    const topbar = el('header', 'dosen-topbar');
    topbar.appendChild(el('div', 'dosen-topbar-spacer'));

    const menu = el('div', 'dosen-profile-menu');
    const button = el('button', 'dosen-profile-btn');
    button.type = 'button';
    button.setAttribute('aria-haspopup', 'true');
    button.setAttribute('aria-expanded', 'false');
    button.setAttribute('aria-controls', 'admin-dropdown-panel');
    const userIcon = icon('user');
    userIcon.classList.add('dosen-profile-icon');
    const nameLabel = el('span', null, 'Administrator');
    nameLabel.id = 'current-user-name';
    const arrow = icon('chevronDown');
    arrow.classList.add('dosen-dropdown-arrow');
    button.append(userIcon, nameLabel, arrow);

    const panel = el('div', 'dosen-dropdown-menu');
    panel.id = 'admin-dropdown-panel';
    const panelHeader = el('div', 'dosen-dropdown-header');
    const panelName = el('div', 'dosen-dropdown-name', 'Administrator');
    panelName.id = 'dropdown-lecturer-name';
    const panelDetail = el('div', 'dosen-dropdown-email', 'Admin Informatika');
    panelDetail.id = 'dropdown-lecturer-email';
    panelHeader.append(panelName, panelDetail);

    const logout = el('button', 'dosen-dropdown-item text-danger');
    logout.type = 'button';
    const logoutIcon = icon('logout');
    logoutIcon.classList.add('dosen-menu-svg');
    logout.append(logoutIcon, el('span', null, 'Keluar'));
    logout.addEventListener('click', function () {
      if (typeof API !== 'undefined' && API.logout) {
        API.logout(LOGIN_URL);
        return;
      }
      window.location.replace(LOGIN_URL);
    });

    panel.append(panelHeader, logout);
    menu.append(button, panel);
    topbar.appendChild(menu);
    wireProfileMenu(button, panel);
    return topbar;
  }

  function buildShell() {
    const main = document.getElementById('main-content');
    if (!main) return;
    const layout = el('div', 'dosen-layout');
    const container = el('div', 'dosen-main-container');
    container.append(buildTopbar(), main);
    layout.append(buildSidebar(), container);

    const skipLink = el('a', 'adm-skip-link', 'Lewati ke konten utama');
    skipLink.href = '#main-content';
    document.body.prepend(layout);
    document.body.prepend(skipLink);
  }

  function hydrateCachedIdentity() {
    try {
      const profile = JSON.parse(localStorage.getItem('user_profile') || 'null');
      if (profile && profile.email) {
        document.getElementById('dropdown-lecturer-email').textContent = profile.email;
      }
    } catch (ignored) {
      // A malformed cache is overwritten on the next session check.
    }
  }

  buildShell();
  hydrateCachedIdentity();

  window.AdminPortal = {
    el: el,
    icon: icon,
    clear: clear,
    formatAngka: formatAngka,
    formatSemesterLabel: formatSemesterLabel,
    formatBytes: formatBytes,
    debounce: debounce,
    errorMessage: errorMessage,
    apiFetch: apiFetch,
    showBanner: showBanner,
    clearBanner: clearBanner,
    toast: toast,
    openModal: openModal,
    confirmAction: confirmAction
  };
})();
