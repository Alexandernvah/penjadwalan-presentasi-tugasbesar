/**
 * Utilitas bersama halaman Admin (dashboard.html, akun.html).
 * Memakai fetch sendiri untuk /api/admin/** agar tidak bergantung pada BASE_URL api.js.
 * Sesi login (cookie + token dari login.js/api.js) dikirim apa adanya; penjagaan halaman dan nama pengguna
 * di navbar ditangani auth-guard.js. 401 mengembalikan pengguna ke halaman login.
 */
const AdminUI = (() => {
  const escapeHtml = (nilai) => String(nilai ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');

  const formatBytes = (byte) => {
    if (byte < 1024) return `${byte} B`;
    if (byte < 1024 * 1024) return `${(byte / 1024).toFixed(1)} KB`;
    return `${(byte / (1024 * 1024)).toFixed(2)} MB`;
  };

  const formatAngka = (n) => Number(n ?? 0).toLocaleString('id-ID');

  const tokenOpsional = () => {
    try {
      return (typeof API !== 'undefined' && API.getToken) ? API.getToken() : null;
    } catch (e) {
      return null;
    }
  };

  const keLogin = () => {
    try {
      if (typeof API !== 'undefined' && API.clearAuth) API.clearAuth();
    } catch (e) { /* abaikan */ }
    window.location.replace('index.html');
  };

  /**
   * Memanggil API admin. Melempar Error dengan properti `detail` (ApiErrorDTO) bila gagal.
   */
  const panggil = async (url, opsi = {}) => {
    const headers = { ...(opsi.headers || {}) };
    const token = tokenOpsional();
    if (token) headers['Authorization'] = `Bearer ${token}`;
    if (opsi.body && !(opsi.body instanceof FormData)) headers['Content-Type'] = 'application/json';

    let respons;
    try {
      respons = await fetch(url, { credentials: 'include', ...opsi, headers });
    } catch (e) {
      const err = new Error('Tidak dapat terhubung ke server. Periksa koneksi lalu coba lagi.');
      err.detail = null;
      throw err;
    }

    if (respons.status === 401) {
      keLogin();
      const err = new Error('Sesi berakhir. Silakan login kembali.');
      err.status = 401;
      err.detail = null;
      throw err;
    }

    const tipe = respons.headers.get('content-type') || '';
    if (opsi.sebagai === 'blob' && respons.ok) return respons.blob();

    const data = tipe.includes('application/json') ? await respons.json() : null;
    if (!respons.ok) {
      const err = new Error((data && data.message) || `Permintaan gagal (HTTP ${respons.status}).`);
      err.status = respons.status;
      err.detail = data;
      throw err;
    }
    return data;
  };

  const tampilkanAlert = (wadah, jenis, pesan) => {
    wadah.className = `alert alert-${jenis}`;
    wadah.innerHTML = '';
    const isi = document.createElement('div');
    isi.className = 'flex-1';
    isi.textContent = pesan;
    wadah.appendChild(isi);
    const tutup = document.createElement('button');
    tutup.type = 'button';
    tutup.className = 'alert-close';
    tutup.setAttribute('aria-label', 'Tutup notifikasi');
    tutup.innerHTML = '&times;';
    tutup.addEventListener('click', () => wadah.classList.add('hidden'));
    wadah.appendChild(tutup);
    wadah.classList.remove('hidden');
  };

  const debounce = (fn, ms = 300) => {
    let timer;
    return (...arg) => {
      clearTimeout(timer);
      timer = setTimeout(() => fn(...arg), ms);
    };
  };

  /** Render kontrol paginasi sederhana ke wadah. */
  const renderPaginasi = (wadah, halaman, totalHalaman, totalBaris, onPindah) => {
    wadah.innerHTML = '';
    const info = document.createElement('span');
    info.className = 'pagination-info';
    info.textContent = `${formatAngka(totalBaris)} data · halaman ${halaman} dari ${totalHalaman}`;
    wadah.appendChild(info);

    const grup = document.createElement('div');
    grup.className = 'pagination-buttons';
    const tombol = (label, tujuan, nonaktif) => {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'btn btn-secondary btn-sm';
      b.textContent = label;
      b.disabled = nonaktif;
      b.addEventListener('click', () => onPindah(tujuan));
      grup.appendChild(b);
    };
    tombol('‹ Sebelumnya', halaman - 1, halaman <= 1);
    tombol('Berikutnya ›', halaman + 1, halaman >= totalHalaman);
    wadah.appendChild(grup);
  };

  return { escapeHtml, formatBytes, formatAngka, panggil, tampilkanAlert, debounce, renderPaginasi };
})();
