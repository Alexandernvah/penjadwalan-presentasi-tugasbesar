/**
 * Halaman Import Data Master (admin/dashboard.html).
 * Seluruh data dinamis (termasuk isi Excel yang dikembalikan server) di-escape sebelum masuk ke DOM.
 */
(() => {
  const UI = AdminUI;
  const $ = (id) => document.getElementById(id);

  const MAKS_BYTE = 25 * 1024 * 1024;

  const state = {
    jenis: [],
    aktif: null,        // objek jenis terpilih
    berkas: null,       // File terpilih
    halaman: 1,
    ukuran: 10,
    sedangUpload: false,
    nomorMuat: 0        // mencegah respons lama menimpa respons baru
  };

  const el = {
    alert: $('admin-notification-alert'),
    tabs: $('jenis-tabs'),
    info: $('jenis-info'),
    form: $('excel-upload-form'),
    dropzone: $('excel-dropzone'),
    input: $('excel-file-input'),
    preview: $('file-preview-card'),
    previewNama: $('file-preview-name'),
    previewUkuran: $('file-preview-size'),
    hapus: $('btn-remove-file'),
    kirim: $('btn-submit-upload'),
    unduh: $('btn-download-template'),
    hasil: $('import-result'),
    judulUpload: $('upload-title'),
    judulData: $('data-title'),
    cari: $('data-search-input'),
    wadahSemester: $('data-filter-semester'),
    semester: $('data-semester-select'),
    thead: $('data-thead-row'),
    tbody: $('data-tbody'),
    paginasi: $('data-pagination')
  };

  /* ---------- Ringkasan ---------- */

  async function muatRingkasan() {
    try {
      const r = await UI.panggil('/api/admin/master-data/ringkasan');
      $('stat-total-dosen').textContent = UI.formatAngka(r.totalDosen);
      $('stat-total-mahasiswa').textContent = UI.formatAngka(r.totalMahasiswa);
      $('stat-total-matkul').textContent = UI.formatAngka(r.totalMataKuliah);
      $('stat-total-kelas').textContent = UI.formatAngka(r.totalKelas);
      $('stat-total-kuliah').textContent = UI.formatAngka(r.totalJadwalKuliah);
      $('stat-total-ujian').textContent = UI.formatAngka(r.totalJadwalUjian);
      isiSemester(r.semesterTersedia || []);
    } catch (e) {
      UI.tampilkanAlert(el.alert, 'danger', e.message);
    }
  }

  function isiSemester(daftar) {
    const dipilih = el.semester.value;
    el.semester.innerHTML = '';
    const semua = new Option('Semua semester', '');
    el.semester.add(semua);
    daftar.forEach((s) => el.semester.add(new Option(s, s)));
    if (daftar.includes(dipilih)) el.semester.value = dipilih;
  }

  /* ---------- Jenis data ---------- */

  async function muatJenis() {
    try {
      state.jenis = await UI.panggil('/api/admin/import/jenis');
    } catch (e) {
      UI.tampilkanAlert(el.alert, 'danger', e.message);
      return;
    }
    el.tabs.innerHTML = '';
    state.jenis.forEach((j) => {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'tab-btn';
      b.id = `tab-${j.kode}`;
      b.setAttribute('role', 'tab');
      b.textContent = j.label;
      b.addEventListener('click', () => pilihJenis(j.kode));
      el.tabs.appendChild(b);
    });
    if (state.jenis.length) pilihJenis(state.jenis[0].kode);
  }

  function pilihJenis(kode) {
    if (state.sedangUpload) return;
    state.aktif = state.jenis.find((j) => j.kode === kode);
    el.tabs.querySelectorAll('.tab-btn').forEach((b) => {
      const aktif = b.id === `tab-${kode}`;
      b.classList.toggle('active', aktif);
      b.setAttribute('aria-selected', String(aktif));
    });
    kosongkanBerkas();
    el.hasil.classList.add('hidden');
    el.hasil.innerHTML = '';
    renderInfo();
    el.judulUpload.textContent = `Unggah ${state.aktif.label} (.xlsx)`;
    el.judulData.textContent = `Data Tersimpan: ${state.aktif.label}`;
    el.wadahSemester.classList.toggle('hidden', !state.aktif.memakaiSemester);
    el.semester.value = '';
    el.cari.value = '';
    state.halaman = 1;
    muatData();
  }

  function renderInfo() {
    const j = state.aktif;
    const baris = j.kolom.map((k) => `
      <tr>
        <td><code>${UI.escapeHtml(k.nama)}</code></td>
        <td>${k.wajib ? '<span class="badge badge-danger">Wajib</span>' : '<span class="badge badge-neutral">Opsional</span>'}</td>
        <td>${UI.escapeHtml(k.keterangan)}${k.pilihan && k.pilihan.length ? ` (${UI.escapeHtml(k.pilihan.join(' / '))})` : ''}</td>
        <td class="text-muted">${UI.escapeHtml(k.contoh)}</td>
      </tr>`).join('');

    el.info.innerHTML = `
      <p class="text-sm-sub">${UI.escapeHtml(j.deskripsi)}</p>
      ${j.prasyarat ? `<p class="jenis-prasyarat"><strong>Prasyarat:</strong> ${UI.escapeHtml(j.prasyarat)}</p>` : ''}
      <details class="jenis-kolom">
        <summary>Lihat format kolom (${j.kolom.length})</summary>
        <div class="table-responsive">
          <table class="table">
            <thead><tr><th>Kolom</th><th>Isian</th><th>Keterangan</th><th>Contoh</th></tr></thead>
            <tbody>${baris}</tbody>
          </table>
        </div>
      </details>`;
  }

  /* ---------- Template ---------- */

  async function unduhTemplate() {
    if (!state.aktif) return;
    el.unduh.disabled = true;
    try {
      const blob = await UI.panggil(`/api/admin/import/${encodeURIComponent(state.aktif.kode)}/template`, { sebagai: 'blob' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `template-${state.aktif.kode}.xlsx`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch (e) {
      UI.tampilkanAlert(el.alert, 'danger', e.message);
    } finally {
      el.unduh.disabled = false;
    }
  }

  /* ---------- Pilih berkas ---------- */

  function setBerkas(file) {
    state.berkas = file;
    el.previewNama.textContent = file.name;
    el.previewUkuran.textContent = UI.formatBytes(file.size);
    el.preview.classList.remove('hidden');
    el.kirim.disabled = false;
    el.hasil.classList.add('hidden');
  }

  function kosongkanBerkas() {
    state.berkas = null;
    el.input.value = '';
    el.preview.classList.add('hidden');
    el.kirim.disabled = true;
  }

  function terimaBerkas(file) {
    if (!file) return;
    // Pemeriksaan awal di sisi klien hanya untuk kenyamanan; server tetap memvalidasi ulang secara penuh.
    if (!/\.xlsx$/i.test(file.name)) {
      kosongkanBerkas();
      tampilkanGagal({ kode: 'FORMAT_FILE', message: 'Format berkas tidak didukung. Gunakan berkas Excel dengan ekstensi .xlsx.', errors: [] });
      return;
    }
    if (file.size > MAKS_BYTE) {
      kosongkanBerkas();
      tampilkanGagal({ kode: 'FORMAT_FILE', message: 'Ukuran berkas melebihi batas 25 MB.', errors: [] });
      return;
    }
    setBerkas(file);
  }

  /* ---------- Kirim ---------- */

  async function kirim(e) {
    e.preventDefault();
    if (!state.berkas || !state.aktif || state.sedangUpload) return;

    state.sedangUpload = true;
    el.kirim.disabled = true;
    el.kirim.textContent = 'Memproses...';
    el.hasil.classList.add('hidden');

    const data = new FormData();
    data.append('file', state.berkas);
    try {
      const r = await UI.panggil(`/api/admin/import/${encodeURIComponent(state.aktif.kode)}`, { method: 'POST', body: data });
      tampilkanSukses(r);
      kosongkanBerkas();
      state.halaman = 1;
      await Promise.all([muatRingkasan(), muatData()]);
    } catch (err) {
      tampilkanGagal(err.detail || { message: err.message, errors: [] });
      el.kirim.disabled = false;
    } finally {
      state.sedangUpload = false;
      el.kirim.textContent = 'Proses & Simpan Data';
    }
  }

  function tampilkanSukses(r) {
    const ringkas = `${UI.formatAngka(r.totalBaris)} baris diproses · ${UI.formatAngka(r.dibuat)} baru · `
      + `${UI.formatAngka(r.diperbarui)} diperbarui · ${UI.formatAngka(r.tidakBerubah)} tidak berubah`;
    el.hasil.className = 'import-result import-result-sukses';
    el.hasil.innerHTML = `
      <div class="import-result-judul">✅ ${UI.escapeHtml(r.pesan)}</div>
      <div>${UI.escapeHtml(ringkas)}</div>
      ${r.catatan ? `<div class="text-muted mt-1">${UI.escapeHtml(r.catatan)}</div>` : ''}`;
  }

  function tampilkanGagal(d) {
    const errors = Array.isArray(d.errors) ? d.errors : [];
    let tabel = '';
    if (errors.length) {
      const baris = errors.map((x) => `
        <tr>
          <td>${x.baris == null ? '–' : UI.escapeHtml(x.baris)}</td>
          <td>${x.kolom ? `<code>${UI.escapeHtml(x.kolom)}</code>` : '–'}</td>
          <td>${UI.escapeHtml(x.pesan)}</td>
        </tr>`).join('');
      const total = Number(d.totalError || errors.length);
      const catatan = total > errors.length
        ? `<p class="text-muted mt-1">Menampilkan ${errors.length} dari ${UI.formatAngka(total)} kesalahan. Perbaiki lalu unggah ulang untuk melihat sisanya.</p>`
        : '';
      tabel = `
        <div class="table-responsive error-table">
          <table class="table">
            <thead><tr><th>Baris</th><th>Kolom</th><th>Keterangan</th></tr></thead>
            <tbody>${baris}</tbody>
          </table>
        </div>${catatan}`;
    }
    el.hasil.className = 'import-result import-result-gagal';
    el.hasil.innerHTML = `
      <div class="import-result-judul">⚠️ Import Gagal – tidak ada data yang disimpan</div>
      <div>${UI.escapeHtml(d.message || 'Terjadi kesalahan saat memproses berkas.')}</div>
      ${tabel}`;
  }

  /* ---------- Data tersimpan ---------- */

  async function muatData() {
    if (!state.aktif) return;
    const nomor = ++state.nomorMuat;
    const params = new URLSearchParams({ halaman: state.halaman, ukuran: state.ukuran });
    if (el.cari.value.trim()) params.set('q', el.cari.value.trim());
    if (state.aktif.memakaiSemester && el.semester.value) params.set('semester', el.semester.value);

    try {
      const r = await UI.panggil(`/api/admin/master-data/${encodeURIComponent(state.aktif.kode)}?${params}`);
      if (nomor !== state.nomorMuat) return;
      renderTabel(r);
    } catch (e) {
      if (nomor !== state.nomorMuat) return;
      el.thead.innerHTML = '';
      el.tbody.innerHTML = `<tr><td class="text-center text-danger">${UI.escapeHtml(e.message)}</td></tr>`;
      el.paginasi.innerHTML = '';
    }
  }

  function renderTabel(r) {
    el.thead.innerHTML = r.kolom.map((k) => `<th scope="col">${UI.escapeHtml(k)}</th>`).join('');
    if (!r.baris.length) {
      el.tbody.innerHTML = `<tr><td colspan="${r.kolom.length}" class="text-center text-muted">Belum ada data. Unggah berkas Excel untuk mengisi.</td></tr>`;
    } else {
      el.tbody.innerHTML = r.baris.map((b) =>
        `<tr>${r.kolom.map((k) => `<td>${b[k] == null || b[k] === '' ? '–' : UI.escapeHtml(b[k])}</td>`).join('')}</tr>`
      ).join('');
    }
    UI.renderPaginasi(el.paginasi, r.halaman, r.totalHalaman, r.totalBaris, (h) => {
      state.halaman = h;
      muatData();
    });
  }

  /* ---------- Pemasangan event ---------- */

  el.unduh.addEventListener('click', unduhTemplate);
  el.form.addEventListener('submit', kirim);
  el.hapus.addEventListener('click', kosongkanBerkas);
  el.input.addEventListener('change', () => terimaBerkas(el.input.files[0]));

  ['dragenter', 'dragover'].forEach((nama) => el.dropzone.addEventListener(nama, (e) => {
    e.preventDefault();
    el.dropzone.classList.add('drag-over');
  }));
  ['dragleave', 'drop'].forEach((nama) => el.dropzone.addEventListener(nama, () => el.dropzone.classList.remove('drag-over')));
  el.dropzone.addEventListener('drop', (e) => {
    e.preventDefault();
    const file = e.dataTransfer && e.dataTransfer.files[0];
    if (file) terimaBerkas(file);
  });

  el.cari.addEventListener('input', UI.debounce(() => { state.halaman = 1; muatData(); }));
  el.semester.addEventListener('change', () => { state.halaman = 1; muatData(); });

  muatRingkasan();
  muatJenis();
})();
