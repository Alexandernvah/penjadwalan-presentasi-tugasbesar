/**
 * Halaman Kelola Akun (admin/akun.html): daftar akun + aktivasi/nonaktivasi dengan konfirmasi.
 */
(() => {
  const UI = AdminUI;
  const $ = (id) => document.getElementById(id);

  const state = { halaman: 1, ukuran: 10, nomorMuat: 0, target: null };

  const el = {
    alert: $('akun-alert'),
    cari: $('akun-search-input'),
    role: $('akun-filter-role'),
    status: $('akun-filter-status'),
    tbody: $('akun-tbody'),
    paginasi: $('akun-pagination'),
    modal: $('modal-status'),
    modalJudul: $('modal-status-title'),
    modalIsi: $('modal-status-isi'),
    modalYa: $('modal-status-ya')
  };

  const KELAS_ROLE = { ADMIN: 'role-badge-admin', DOSEN: 'role-badge-dosen', MAHASISWA: 'role-badge-mahasiswa' };

  async function muat() {
    const nomor = ++state.nomorMuat;
    const params = new URLSearchParams({ halaman: state.halaman, ukuran: state.ukuran });
    if (el.cari.value.trim()) params.set('q', el.cari.value.trim());
    if (el.role.value) params.set('role', el.role.value);
    if (el.status.value) params.set('status', el.status.value);

    try {
      const r = await UI.panggil(`/api/admin/akun?${params}`);
      if (nomor !== state.nomorMuat) return;
      render(r);
    } catch (e) {
      if (nomor !== state.nomorMuat) return;
      el.tbody.innerHTML = `<tr><td colspan="7" class="text-center text-danger">${UI.escapeHtml(e.message)}</td></tr>`;
      el.paginasi.innerHTML = '';
    }
  }

  function render(r) {
    if (!r.akun.length) {
      el.tbody.innerHTML = '<tr><td colspan="7" class="text-center text-muted">Tidak ada akun yang cocok.</td></tr>';
    } else {
      el.tbody.innerHTML = r.akun.map((a) => `
        <tr>
          <td>${UI.escapeHtml(a.idAkun)}</td>
          <td>${UI.escapeHtml(a.identitas)}</td>
          <td>${UI.escapeHtml(a.nama)}</td>
          <td>${UI.escapeHtml(a.email)}</td>
          <td><span class="badge ${KELAS_ROLE[a.role] || 'badge-neutral'}">${UI.escapeHtml(a.role)}</span></td>
          <td>${a.aktif ? '<span class="badge badge-success">Aktif</span>' : '<span class="badge badge-danger">Nonaktif</span>'}</td>
          <td class="text-right">
            <button type="button" class="btn btn-sm ${a.aktif ? 'btn-danger' : 'btn-success'} btn-ubah-status"
                    data-id="${UI.escapeHtml(a.idAkun)}" data-aktif="${a.aktif}"
                    data-nama="${UI.escapeHtml(a.nama)}">
              ${a.aktif ? 'Nonaktifkan' : 'Aktifkan'}
            </button>
          </td>
        </tr>`).join('');
    }
    UI.renderPaginasi(el.paginasi, r.halaman, r.totalHalaman, r.totalAkun, (h) => { state.halaman = h; muat(); });
  }

  function bukaModal(id, aktifSaatIni, nama) {
    const nonaktifkan = aktifSaatIni;
    state.target = { id, aktifBaru: !aktifSaatIni };
    el.modalJudul.textContent = nonaktifkan ? 'Nonaktifkan Akun' : 'Aktifkan Akun';
    el.modalIsi.textContent = nonaktifkan
      ? `Akun ${nama} tidak akan dapat masuk ke sistem. Seluruh data tetap tersimpan dan akun dapat diaktifkan kembali kapan saja.`
      : `Akun ${nama} akan dapat masuk ke sistem kembali.`;
    el.modalYa.className = `btn ${nonaktifkan ? 'btn-danger' : 'btn-success'}`;
    el.modalYa.disabled = false;
    el.modal.classList.add('active');
    el.modalYa.focus();
  }

  function tutupModal() {
    el.modal.classList.remove('active');
    state.target = null;
  }

  async function konfirmasi() {
    if (!state.target) return;
    const { id, aktifBaru } = state.target;
    el.modalYa.disabled = true;
    try {
      await UI.panggil(`/api/admin/akun/${encodeURIComponent(id)}/status`, {
        method: 'PATCH',
        body: JSON.stringify({ aktif: aktifBaru })
      });
      tutupModal();
      UI.tampilkanAlert(el.alert, 'success', aktifBaru ? 'Akun berhasil diaktifkan.' : 'Akun berhasil dinonaktifkan. Data pengguna tetap tersimpan.');
      await muat();
    } catch (e) {
      tutupModal();
      UI.tampilkanAlert(el.alert, 'danger', e.message);
    }
  }

  el.tbody.addEventListener('click', (e) => {
    const tombol = e.target.closest('.btn-ubah-status');
    if (!tombol) return;
    bukaModal(tombol.dataset.id, tombol.dataset.aktif === 'true', tombol.dataset.nama);
  });
  el.modalYa.addEventListener('click', konfirmasi);
  $('modal-status-batal').addEventListener('click', tutupModal);
  $('modal-status-tutup').addEventListener('click', tutupModal);
  el.modal.addEventListener('click', (e) => { if (e.target === el.modal) tutupModal(); });
  document.addEventListener('keydown', (e) => { if (e.key === 'Escape') tutupModal(); });

  el.cari.addEventListener('input', UI.debounce(() => { state.halaman = 1; muat(); }));
  el.role.addEventListener('change', () => { state.halaman = 1; muat(); });
  el.status.addEventListener('change', () => { state.halaman = 1; muat(); });

  muat();
})();
