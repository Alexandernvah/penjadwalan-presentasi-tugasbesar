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
    nomorMuat: 0,       // mencegah respons lama menimpa respons baru
    baris: [],          // baris yang sedang tampil (untuk Edit/Hapus)
    target: null        // { jenis, baris } yang sedang diedit/dihapus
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
    paginasi: $('data-pagination'),
    modalEdit: $('modal-edit'),
    editForm: $('edit-form'),
    editJudul: $('modal-edit-title'),
    editPeringatan: $('edit-peringatan'),
    editKonteks: $('edit-konteks'),
    editFields: $('edit-fields'),
    editError: $('edit-error'),
    editSimpan: $('edit-simpan'),
    modalHapus: $('modal-hapus'),
    hapusRingkasan: $('hapus-ringkasan'),
    hapusDampak: $('hapus-dampak'),
    hapusError: $('hapus-error'),
    hapusYa: $('hapus-ya')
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
    const ringkas = `${UI.formatAngka(r.totalBaris)} baris diproses · ${UI.formatAngka(r.dibuat)} data baru ditambahkan · `
      + `${UI.formatAngka(r.tidakBerubah)} sudah ada dengan isi sama (dilewati)`;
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
    state.baris = r.baris;
    const jumlahKolom = r.kolom.length + 1;
    el.thead.innerHTML = r.kolom.map((k) => `<th scope="col">${UI.escapeHtml(k)}</th>`).join('')
      + '<th scope="col" class="text-right">Aksi</th>';
    if (!r.baris.length) {
      el.tbody.innerHTML = `<tr><td colspan="${jumlahKolom}" class="text-center text-muted">Belum ada data. Unggah berkas Excel untuk mengisi.</td></tr>`;
    } else {
      el.tbody.innerHTML = r.baris.map((b, i) => `<tr>`
        + r.kolom.map((k) => `<td>${b[k] == null || b[k] === '' ? '–' : UI.escapeHtml(b[k])}</td>`).join('')
        + `<td class="aksi-sel">
             <button type="button" class="btn btn-secondary btn-sm btn-aksi-edit" data-idx="${i}" aria-label="Edit data baris ${i + 1}">✏️ Edit</button>
             <button type="button" class="btn btn-danger btn-sm btn-aksi-hapus" data-idx="${i}" aria-label="Hapus data baris ${i + 1}">🗑️ Hapus</button>
           </td></tr>`
      ).join('');
    }
    UI.renderPaginasi(el.paginasi, r.halaman, r.totalHalaman, r.totalBaris, (h) => {
      state.halaman = h;
      muatData();
    });
  }

  /* ---------- Edit & Hapus data tersimpan ---------- */

  const HARI = [[1, 'Senin'], [2, 'Selasa'], [3, 'Rabu'], [4, 'Kamis'], [5, 'Jumat'], [6, 'Sabtu'], [7, 'Minggu']];
  const JENIS_UJIAN = [['UTS', 'UTS'], ['UAS', 'UAS']];
  const PERINGATAN_UMUM = 'Perubahan langsung berlaku dan tidak bisa dibatalkan. Periksa kembali isian sebelum menyimpan.';

  /** Isian yang boleh diubah per jenis. Kunci identitas (NID, NPM, ID mata kuliah, semester) sengaja tidak bisa diubah. */
  const FORM_EDIT = {
    dosen: {
      judul: 'Edit Dosen',
      konteks: [['nomorIndukDosen', 'NID']],
      isian: [
        { k: 'nama', label: 'Nama', tipe: 'text', maks: 100, lebar: true },
        { k: 'email', label: 'Email', tipe: 'email', maks: 100, lebar: true,
          bantuan: 'Email dipakai untuk masuk ke sistem.' }
      ],
      peringatan: ['Mengganti email berarti dosen harus masuk dengan email yang baru. Email lama tidak bisa dipakai lagi.']
    },
    mahasiswa: {
      judul: 'Edit Mahasiswa',
      konteks: [['npm', 'NPM']],
      isian: [
        { k: 'nama', label: 'Nama', tipe: 'text', maks: 100, lebar: true },
        { k: 'email', label: 'Email', tipe: 'email', maks: 100, lebar: true,
          bantuan: 'Email dipakai untuk masuk ke sistem.' }
      ],
      peringatan: ['Mengganti email berarti mahasiswa harus masuk dengan email yang baru. Email lama tidak bisa dipakai lagi.']
    },
    'mata-kuliah': {
      judul: 'Edit Mata Kuliah',
      konteks: [['idMatkul', 'ID Mata Kuliah']],
      isian: [
        { k: 'nama', label: 'Nama mata kuliah', tipe: 'text', maks: 100, lebar: true },
        { k: 'sks', label: 'SKS', tipe: 'number', min: 1, max: 24 }
      ],
      peringatan: ['Nama dan SKS berlaku untuk semua semester tempat mata kuliah ini dibuka.']
    },
    'mata-kuliah-buka': {
      judul: 'Edit Kelas',
      konteks: [['semesterAkademik', 'Semester'], ['idMatkul', 'ID Mata Kuliah'], ['namaMatkul', 'Mata Kuliah']],
      isian: [
        { k: 'kodeKelas', label: 'Kode kelas', tipe: 'text', maks: 5 },
        { k: 'nomorIndukKoordinator', label: 'NID koordinator', tipe: 'text', maks: 10,
          bantuan: 'Berlaku untuk SEMUA kelas mata kuliah ini pada semester tersebut.' },
        { k: 'nomorIndukPenanggungJawab', label: 'NID penanggung jawab kelas (opsional)', tipe: 'text', maks: 10, lebar: true,
          bantuan: 'Kosongkan bila belum ada. Hanya berlaku untuk kelas ini.' }
      ],
      peringatan: [
        'Satu mata kuliah hanya dibuka satu kali per semester, jadi koordinator selalu sama untuk semua kelasnya. Mengganti koordinator di sini ikut mengganti koordinator kelas lain pada mata kuliah dan semester yang sama.',
        'NID harus sudah terdaftar sebagai dosen.'
      ]
    },
    'jadwal-kuliah': {
      judul: 'Edit Jadwal Kuliah',
      konteks: [['semesterAkademik', 'Semester'], ['idMatkul', 'ID Mata Kuliah'], ['kodeKelas', 'Kelas']],
      isian: [
        { k: 'nomorIndukPengajar', label: 'NID pengajar', tipe: 'text', maks: 10, lebar: true },
        { k: 'hari', label: 'Hari', tipe: 'select', pilihan: HARI, angka: true },
        { k: 'ruangan', label: 'Ruangan', tipe: 'text', maks: 20 },
        { k: 'jamMulai', label: 'Jam mulai', tipe: 'time' },
        { k: 'jamSelesai', label: 'Jam selesai', tipe: 'time' },
        { k: 'tipePertemuan', label: 'Tipe pertemuan', tipe: 'text', maks: 20, lebar: true,
          bantuan: 'Contoh: Teori, Praktikum, Responsi.' }
      ],
      peringatan: [
        'Jadwal presentasi yang sudah disusun tidak otomatis dihitung ulang. Setelah mengubah jadwal kuliah, periksa kembali jadwal presentasi yang terkait.',
        'Jam selesai harus lebih besar dari jam mulai dan tidak boleh sama persis dengan sesi lain pada kelas dan hari yang sama.'
      ]
    },
    'jadwal-ujian': {
      judul: 'Edit Jadwal Ujian',
      konteks: [['semesterAkademik', 'Semester'], ['idMatkul', 'ID Mata Kuliah']],
      isian: [
        { k: 'jenisUjian', label: 'Jenis ujian', tipe: 'select', pilihan: JENIS_UJIAN },
        { k: 'ruangan', label: 'Ruangan', tipe: 'text', maks: 20 },
        { k: 'tanggal', label: 'Tanggal', tipe: 'date', lebar: true },
        { k: 'jamMulai', label: 'Jam mulai', tipe: 'time' },
        { k: 'jamSelesai', label: 'Jam selesai', tipe: 'time' }
      ],
      peringatan: ['Pengawas yang sudah ditetapkan untuk ujian ini tetap tercatat. Pastikan jadwal baru tidak bentrok dengan jadwal mereka.']
    }
  };

  /** Penamaan baris untuk kalimat konfirmasi hapus. */
  function namaBaris(jenis, b) {
    const gabung = (...bagian) => bagian.filter((x) => x != null && x !== '').join(' · ');
    switch (jenis) {
      case 'dosen': return gabung(b.nomorIndukDosen, b.nama);
      case 'mahasiswa': return gabung(b.npm, b.nama);
      case 'mata-kuliah': return gabung(b.idMatkul, b.nama);
      case 'mata-kuliah-buka': return gabung(b.idMatkul, b.namaMatkul, `Kelas ${b.kodeKelas}`, b.semesterAkademik);
      case 'jadwal-kuliah': return gabung(b.idMatkul, `Kelas ${b.kodeKelas}`, b.semesterAkademik, `hari ${b.hari}`, `${b.jamMulai}–${b.jamSelesai}`);
      case 'jadwal-ujian': return gabung(b.idMatkul, b.jenisUjian, b.semesterAkademik, b.tanggal);
      default: return String(b.id);
    }
  }

  function bukaOverlay(overlay, fokus) {
    overlay.classList.add('active');
    if (fokus) setTimeout(() => fokus.focus(), 0);
  }

  function tutupOverlay(overlay) {
    overlay.classList.remove('active');
    state.target = null;
  }

  function ambilTarget(tombol) {
    const b = state.baris[Number(tombol.dataset.idx)];
    return b ? { jenis: state.aktif.kode, baris: b } : null;
  }

  /* --- Edit --- */

  function bukaEdit(target) {
    const cfg = FORM_EDIT[target.jenis];
    if (!cfg) return;
    state.target = target;
    el.editJudul.textContent = cfg.judul;
    el.editPeringatan.innerHTML = [PERINGATAN_UMUM, ...cfg.peringatan]
      .map((t) => `<li>${UI.escapeHtml(t)}</li>`).join('');
    el.editKonteks.innerHTML = cfg.konteks
      .map(([k, label]) => `<dt>${UI.escapeHtml(label)}</dt><dd>${UI.escapeHtml(target.baris[k] ?? '–')}</dd>`).join('');
    el.editFields.className = 'edit-grid';
    el.editFields.innerHTML = cfg.isian.map((f) => htmlIsian(f, target.baris[f.k])).join('');
    el.editError.classList.add('hidden');
    el.editSimpan.disabled = false;
    el.editSimpan.textContent = 'Simpan Perubahan';
    bukaOverlay(el.modalEdit, el.editFields.querySelector('input, select'));
  }

  function htmlIsian(f, nilai) {
    const v = nilai == null ? '' : String(nilai);
    const id = `edit-${f.k}`;
    const kelasGrup = `form-group${f.lebar ? ' form-group-lebar' : ''}`;
    let kontrol;
    if (f.tipe === 'select') {
      const opsi = f.pilihan.map(([nilaiOpsi, label]) =>
        `<option value="${UI.escapeHtml(nilaiOpsi)}"${String(nilaiOpsi) === v ? ' selected' : ''}>${UI.escapeHtml(label)}</option>`).join('');
      kontrol = `<select id="${id}" name="${f.k}" class="form-control">${opsi}</select>`;
    } else {
      const atribut = [
        f.maks ? `maxlength="${f.maks}"` : '',
        f.min != null ? `min="${f.min}"` : '',
        f.max != null ? `max="${f.max}"` : '',
        f.tipe === 'number' ? 'step="1"' : ''
      ].filter(Boolean).join(' ');
      kontrol = `<input type="${f.tipe}" id="${id}" name="${f.k}" class="form-control" value="${UI.escapeHtml(v)}" ${atribut}>`;
    }
    return `<div class="${kelasGrup}">
      <label class="form-label" for="${id}">${UI.escapeHtml(f.label)}</label>
      ${kontrol}
      ${f.bantuan ? `<span class="form-hint">${UI.escapeHtml(f.bantuan)}</span>` : ''}
      <span class="field-error hidden" id="err-${f.k}" role="alert"></span>
    </div>`;
  }

  function bersihkanErrorEdit() {
    el.editError.classList.add('hidden');
    el.editFields.querySelectorAll('.field-error').forEach((e) => { e.textContent = ''; e.classList.add('hidden'); });
    el.editFields.querySelectorAll('.is-invalid').forEach((e) => e.classList.remove('is-invalid'));
  }

  function kumpulkanIsian(cfg) {
    const data = {};
    cfg.isian.forEach((f) => {
      const kontrol = el.editFields.querySelector(`[name="${f.k}"]`);
      const mentah = kontrol.value.trim();
      if (f.tipe === 'number') data[f.k] = mentah === '' ? null : Number(mentah);
      else if (f.angka) data[f.k] = mentah === '' ? null : Number(mentah);
      else data[f.k] = mentah === '' ? null : mentah;
    });
    return data;
  }

  async function simpanEdit(e) {
    e.preventDefault();
    const target = state.target;
    if (!target || el.editSimpan.disabled) return;
    const cfg = FORM_EDIT[target.jenis];
    bersihkanErrorEdit();
    el.editSimpan.disabled = true;
    el.editSimpan.textContent = 'Menyimpan...';
    try {
      const r = await UI.panggil(
        `/api/admin/master-data/${encodeURIComponent(target.jenis)}/${encodeURIComponent(target.baris.id)}`,
        { method: 'PUT', body: JSON.stringify(kumpulkanIsian(cfg)) });
      tutupOverlay(el.modalEdit);
      UI.tampilkanAlert(el.alert, 'success', r.pesan || 'Data berhasil diperbarui.');
      await Promise.all([muatRingkasan(), muatData()]);
    } catch (err) {
      if (err.status === 401) return;
      tampilkanErrorEdit(err);
      el.editSimpan.disabled = false;
      el.editSimpan.textContent = 'Simpan Perubahan';
    }
  }

  function tampilkanErrorEdit(err) {
    const daftar = (err.detail && Array.isArray(err.detail.errors)) ? err.detail.errors : [];
    const umum = [];
    let fokus = null;
    daftar.forEach((x) => {
      const kontrol = x.kolom ? el.editFields.querySelector(`[name="${x.kolom}"]`) : null;
      const label = x.kolom ? $(`err-${x.kolom}`) : null;
      if (kontrol && label) {
        kontrol.classList.add('is-invalid');
        label.textContent = x.pesan;
        label.classList.remove('hidden');
        if (!fokus) fokus = kontrol;
      } else {
        umum.push(x.pesan);
      }
    });
    if (!daftar.length || umum.length) {
      UI.tampilkanAlert(el.editError, 'danger', umum.length ? umum.join(' ') : err.message);
      el.editError.querySelector('.alert-close')?.remove();
    } else {
      UI.tampilkanAlert(el.editError, 'danger', 'Perubahan belum disimpan. Perbaiki isian yang ditandai merah.');
      el.editError.querySelector('.alert-close')?.remove();
    }
    if (fokus) fokus.focus();
  }

  /* --- Hapus --- */

  async function bukaHapus(target) {
    state.target = target;
    el.hapusRingkasan.textContent = `Anda akan menghapus: ${namaBaris(target.jenis, target.baris)}`;
    el.hapusDampak.innerHTML = '<p class="text-muted">Memeriksa data yang terkait...</p>';
    el.hapusError.classList.add('hidden');
    el.hapusYa.disabled = true;
    el.hapusYa.textContent = 'Ya, Hapus Permanen';
    bukaOverlay(el.modalHapus, null);
    try {
      const d = await UI.panggil(
        `/api/admin/master-data/${encodeURIComponent(target.jenis)}/${encodeURIComponent(target.baris.id)}/dampak`);
      if (state.target !== target) return;   // modal sudah ditutup / diganti
      renderDampak(d);
    } catch (err) {
      if (state.target !== target) return;
      el.hapusDampak.innerHTML = '';
      UI.tampilkanAlert(el.hapusError, 'danger', err.message);
      el.hapusError.querySelector('.alert-close')?.remove();
    }
  }

  function renderDampak(d) {
    const butir = (d.terkait || []).map((t) =>
      `<li><strong>${UI.formatAngka(t.jumlah)}</strong> ${UI.escapeHtml(t.label)}</li>`).join('');
    if (!d.bisaDihapus) {
      el.hapusDampak.innerHTML = `
        <div class="alert alert-danger"><div class="flex-1"><strong>Tidak dapat dihapus.</strong> ${UI.escapeHtml(d.alasanBlokir || '')}</div></div>
        ${butir ? `<p class="mb-2">Masih dipakai oleh:</p><ul class="dampak-daftar">${butir}</ul>` : ''}
        <p class="dampak-catatan">Lepaskan atau hapus data yang memakainya terlebih dahulu, lalu coba lagi.</p>`;
      el.hapusYa.disabled = true;
      return;
    }
    el.hapusDampak.innerHTML = `
      <div class="alert alert-warning"><div class="flex-1"><strong>⚠️ Tindakan ini permanen dan tidak bisa dibatalkan.</strong></div></div>
      ${butir ? `<p class="mb-2">Data berikut ikut terhapus:</p><ul class="dampak-daftar">${butir}</ul>` : '<p class="dampak-catatan">Tidak ada data lain yang ikut terhapus.</p>'}
      ${d.catatan ? `<p class="dampak-catatan">${UI.escapeHtml(d.catatan)}</p>` : ''}`;
    el.hapusYa.disabled = false;
  }

  async function konfirmasiHapus() {
    const target = state.target;
    if (!target || el.hapusYa.disabled) return;
    el.hapusYa.disabled = true;
    el.hapusYa.textContent = 'Menghapus...';
    el.hapusError.classList.add('hidden');
    try {
      const r = await UI.panggil(
        `/api/admin/master-data/${encodeURIComponent(target.jenis)}/${encodeURIComponent(target.baris.id)}`,
        { method: 'DELETE' });
      const barisTerakhirDiHalaman = state.baris.length === 1;
      tutupOverlay(el.modalHapus);
      if (barisTerakhirDiHalaman && state.halaman > 1) state.halaman -= 1;
      UI.tampilkanAlert(el.alert, 'success', r.pesan || 'Data berhasil dihapus.');
      await Promise.all([muatRingkasan(), muatData()]);
    } catch (err) {
      if (err.status === 401) return;
      UI.tampilkanAlert(el.hapusError, 'danger', err.message);
      el.hapusError.querySelector('.alert-close')?.remove();
      el.hapusYa.disabled = err.status === 409;   // diblokir server: tidak boleh dicoba lagi
      el.hapusYa.textContent = 'Ya, Hapus Permanen';
    }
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

  el.tbody.addEventListener('click', (e) => {
    const edit = e.target.closest('.btn-aksi-edit');
    const hapus = e.target.closest('.btn-aksi-hapus');
    if (!edit && !hapus) return;
    const target = ambilTarget(edit || hapus);
    if (!target) return;
    if (edit) bukaEdit(target); else bukaHapus(target);
  });
  el.editForm.addEventListener('submit', simpanEdit);
  el.hapusYa.addEventListener('click', konfirmasiHapus);
  [['modal-edit-tutup', el.modalEdit], ['edit-batal', el.modalEdit], ['modal-hapus-tutup', el.modalHapus], ['hapus-batal', el.modalHapus]]
    .forEach(([id, overlay]) => $(id).addEventListener('click', () => tutupOverlay(overlay)));
  [el.modalEdit, el.modalHapus].forEach((overlay) =>
    overlay.addEventListener('mousedown', (e) => { if (e.target === overlay) tutupOverlay(overlay); }));
  document.addEventListener('keydown', (e) => {
    if (e.key !== 'Escape') return;
    [el.modalEdit, el.modalHapus].forEach((o) => { if (o.classList.contains('active')) tutupOverlay(o); });
  });

  el.cari.addEventListener('input', UI.debounce(() => { state.halaman = 1; muatData(); }));
  el.semester.addEventListener('change', () => { state.halaman = 1; muatData(); });

  muatRingkasan();
  muatJenis();
})();
