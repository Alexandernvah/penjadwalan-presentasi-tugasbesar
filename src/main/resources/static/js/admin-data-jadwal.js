// admin-data-jadwal.js - Excel import and tables for Mata Kuliah, Mata Kuliah Buka, Kelas, Jadwal Kuliah, and Jadwal Ujian.
// Mata Kuliah Buka dan Kelas memakai SATU berkas Excel (satu baris per kelas) tetapi ditampilkan sebagai dua tabel terpisah.
(function () {
  'use strict';

  const portal = window.AdminPortal;
  const el = portal.el;

  const MAKS_FILE_BYTES = 25 * 1024 * 1024;
  const HARI_OPTIONS = [
    { value: '1', label: '1 - Senin' },
    { value: '2', label: '2 - Selasa' },
    { value: '3', label: '3 - Rabu' },
    { value: '4', label: '4 - Kamis' },
    { value: '5', label: '5 - Jumat' },
    { value: '6', label: '6 - Sabtu' },
    { value: '7', label: '7 - Minggu' }
  ];
  const NAMA_HARI = { 1: 'Senin', 2: 'Selasa', 3: 'Rabu', 4: 'Kamis', 5: 'Jumat', 6: 'Sabtu', 7: 'Minggu' };
  const TIPE_PERTEMUAN = ['KULIAH', 'PRAKTIKUM', 'RESPONSI'];

  // Satu tab bisa memuat lebih dari satu tabel: tab "kelas" menampilkan tabel Mata Kuliah Buka di atas dan tabel Kelas di bawah.
  const TABS = {
    'mata-kuliah': {
      key: 'mata-kuliah',
      title: 'Mata Kuliah',
      importJenis: null,
      usesSemester: false,
      tables: ['mata-kuliah', 'mata-kuliah-belum'],
      manual: {
        tableKey: 'mata-kuliah',
        description: 'Daftarkan mata kuliah baru ke data master (kode, nama, dan SKS). Mata kuliah yang sudah '
          + 'terdaftar dapat dibuka pada semester tertentu di tab Mata Kuliah Buka & Kelas. Mata kuliah yang sudah '
          + 'pernah dibuka hanya bisa diedit; yang belum terpakai juga bisa dihapus.',
        button: 'Tambah Mata Kuliah'
      }
    },
    kelas: {
      key: 'kelas',
      title: 'Mata Kuliah Buka & Kelas',
      importLabel: 'Mata Kuliah Buka & Kelas',
      importJenis: 'mata-kuliah-buka',
      usesSemester: true,
      tables: ['mata-kuliah-buka', 'kelas'],
      manual: {
        tableKey: 'kelas',
        description: 'Buka mata kuliah dari data master pada satu semester beserta kelas dan pemegang kelasnya, '
          + 'tanpa Excel.',
        button: 'Buka Mata Kuliah & Kelas'
      }
    },
    'jadwal-kuliah': {
      key: 'jadwal-kuliah',
      title: 'Jadwal Kuliah Reguler',
      importJenis: 'jadwal-kuliah',
      usesSemester: true,
      tables: ['jadwal-kuliah']
    },
    'jadwal-ujian': {
      key: 'jadwal-ujian',
      title: 'Jadwal Ujian (UTS / UAS)',
      importJenis: 'jadwal-ujian',
      usesSemester: true,
      tables: ['jadwal-ujian']
    }
  };

  const TABLES = {
    // Master mata kuliah dibagi dua: yang sudah pernah dibuka di suatu semester (hanya bisa diedit) dan yang belum
    // pernah dibuka (bisa diedit dan dihapus).
    'mata-kuliah': {
      masterEndpoint: 'mata-kuliah',
      params: { penggunaan: 'terpakai' },
      tableTitle: 'Mata Kuliah Terpakai (pernah dibuka pada suatu semester)',
      searchPlaceholder: 'Cari kode atau nama mata kuliah...',
      emptyText: 'Belum ada mata kuliah yang pernah dibuka pada semester mana pun.',
      canAdd: false
    },
    'mata-kuliah-belum': {
      masterEndpoint: 'mata-kuliah',
      params: { penggunaan: 'belum-terpakai' },
      tableTitle: 'Mata Kuliah Belum Terpakai (dapat dihapus)',
      searchPlaceholder: 'Cari kode atau nama mata kuliah...',
      emptyText: 'Tidak ada mata kuliah yang belum terpakai.',
      canAdd: false
    },
    'mata-kuliah-buka': {
      masterEndpoint: 'mata-kuliah-buka',
      tableTitle: 'Mata Kuliah Buka',
      searchPlaceholder: 'Cari kode, mata kuliah, atau koordinator...',
      canAdd: false
    },
    kelas: {
      masterEndpoint: 'kelas',
      tableTitle: 'Kelas',
      searchPlaceholder: 'Cari kode, mata kuliah, kelas, atau pemegang kelas...',
      canAdd: false
    },
    'jadwal-kuliah': {
      masterEndpoint: 'jadwal-kuliah',
      tableTitle: 'Daftar Jadwal Kuliah Reguler',
      searchPlaceholder: 'Cari mata kuliah, kelas, dosen, atau ruangan...',
      canAdd: true
    },
    'jadwal-ujian': {
      masterEndpoint: 'jadwal-ujian',
      tableTitle: 'Daftar Jadwal Ujian (UTS / UAS)',
      searchPlaceholder: 'Cari mata kuliah, jenis ujian, ruangan, atau dosen pengawas...',
      canAdd: true
    }
  };

  // Kedua tabel master mata kuliah memakai tampilan, form edit, dan data yang sama.
  function isMatkulTable(tableKey) {
    return tableKey === 'mata-kuliah' || tableKey === 'mata-kuliah-belum';
  }

  const state = {
    tab: 'kelas',
    semester: '',
    kodeSemesterAktif: '',
    semesterOptions: [],
    pageSize: 4,
    jenisMap: {},
    file: null,
    uploading: false,
    specOpen: false,
    cache: { matkul: null, dosen: null, kelasBySemester: {} }
  };

  const dom = {
    banner: document.getElementById('page-banner'),
    semesterSelect: document.getElementById('filter-semester'),
    semesterControl: document.getElementById('semester-control'),
    importCard: document.getElementById('import-card'),
    manualCard: document.getElementById('manual-card'),
    manualDesc: document.getElementById('manual-desc'),
    manualBtnLabel: document.getElementById('manual-btn-label'),
    btnManual: document.getElementById('btn-add-manual-card'),
    tabButtons: Array.from(document.querySelectorAll('.adm-tab-btn[data-tab]')),
    importTitle: document.getElementById('import-tab-title'),
    prereqText: document.getElementById('import-prereq-text'),
    btnTemplate: document.getElementById('btn-download-template'),
    btnToggleSpec: document.getElementById('btn-toggle-spec'),
    specPanel: document.getElementById('kolom-spec-panel'),
    specTbody: document.getElementById('kolom-spec-tbody'),
    uploadForm: document.getElementById('excel-upload-form'),
    dropzone: document.getElementById('excel-dropzone'),
    fileInput: document.getElementById('excel-file-input'),
    filePreview: document.getElementById('file-preview'),
    fileName: document.getElementById('file-name'),
    fileSize: document.getElementById('file-size'),
    btnRemoveFile: document.getElementById('btn-remove-file'),
    btnUploadSubmit: document.getElementById('btn-upload-submit'),
    importFeedback: document.getElementById('import-feedback')
  };

  // Setiap panel = satu kartu tabel lengkap dengan pencarian, paginasi, dan statusnya sendiri.
  function createPanel(suffix) {
    return {
      tableKey: null,
      page: 1,
      q: '',
      loadToken: 0,
      loadedKey: '',
      card: document.getElementById('table-card' + suffix),
      title: document.getElementById('table-title' + suffix),
      search: document.getElementById('table-search-input' + suffix),
      clear: document.getElementById('btn-clear-search' + suffix),
      add: document.getElementById('btn-add-manual' + suffix),
      thead: document.getElementById('data-table-head' + suffix),
      tbody: document.getElementById('data-table-body' + suffix),
      pagination: document.getElementById('table-pagination' + suffix)
    };
  }

  const panels = [createPanel(''), createPanel('-2')];

  function visiblePanels() {
    return panels.filter(function (panel) { return Boolean(panel.tableKey); });
  }

  function loadAllPanels() {
    return Promise.all(visiblePanels().map(loadPanel));
  }

  function setAddButtonsDisabled(disabled) {
    panels.forEach(function (panel) { panel.add.disabled = disabled; });
    dom.btnManual.disabled = disabled;
  }

  function resolveTabFromQuery() {
    const raw = new URLSearchParams(window.location.search).get('tab');
    if (!raw) return 'kelas';
    if (raw === 'mata-kuliah-buka') return 'kelas';
    return TABS[raw] ? raw : 'kelas';
  }

  function syncTabUrl(tabKey) {
    const url = new URL(window.location.href);
    url.searchParams.set('tab', tabKey);
    window.history.replaceState(null, '', url.pathname + url.search);
  }

  function activeTab() {
    return TABS[state.tab];
  }

  function formatJamRentang(mulai, selesai) {
    return (mulai || '-') + ' - ' + (selesai || '-');
  }

  function displayOrDash(value) {
    return value === null || value === undefined || value === '' ? '-' : String(value);
  }

  function formatSemesterDisplay(kode) {
    return portal.formatSemesterLabel(kode) || '-';
  }

  // Contoh: "26271" -> "semester Ganjil 2026/2027" (dipakai pada pesan konfirmasi agar semester yang dimaksud jelas).
  function formatSemesterLengkap(kode) {
    const clean = String(kode || '').trim();
    const periode = { '1': 'Ganjil', '2': 'Genap', '3': 'Pendek' }[clean.slice(4, 5)];
    return 'semester ' + (periode ? periode + ' ' : '') + formatSemesterDisplay(clean);
  }

  function deduplicateSemesterOptions(codes, preferredCode) {
    const ordered = [];
    const seenCode = {};
    function pushCode(raw) {
      const clean = String(raw || '').trim();
      if (clean && !seenCode[clean]) {
        seenCode[clean] = true;
        ordered.push(clean);
      }
    }

    pushCode(preferredCode);
    pushCode(state.kodeSemesterAktif);
    codes.forEach(pushCode);

    const byLabel = {};
    ordered.forEach(function (code) {
      const label = portal.formatSemesterLabel(code);
      if (label && !byLabel[label]) {
        byLabel[label] = code;
      }
    });

    return Object.keys(byLabel)
      .map(function (label) { return { value: byLabel[label], label: label }; })
      .sort(function (a, b) {
        // Terbaru di atas: urut menurun menurut tahun ajaran, lalu jenis semester (Pendek, Genap, Ganjil).
        return String(b.value).localeCompare(String(a.value));
      });
  }

  function buildModalSemesterOptions(selectedCode, includeFutureTerms) {
    const codes = state.semesterOptions.slice();
    if (selectedCode) codes.push(selectedCode);

    if (includeFutureTerms || !codes.length) {
      const anchor = codes.find(function (c) { return /^\d{5}$/.test(String(c || '').trim()); });
      const baseStart = anchor ? Number(String(anchor).trim().slice(0, 2)) : (new Date().getFullYear() % 100);
      [baseStart, (baseStart + 1) % 100].forEach(function (yy) {
        const nextYy = (yy + 1) % 100;
        const prefix = String(yy).padStart(2, '0') + String(nextYy).padStart(2, '0');
        codes.push(prefix + '1');
      });
    }

    return deduplicateSemesterOptions(codes, selectedCode);
  }

  async function loadSummary(preserveSelection) {
    const summary = await portal.apiFetch('/api/admin/master-data/ringkasan');
    state.kodeSemesterAktif = summary.kodeSemesterAktif ? String(summary.kodeSemesterAktif).trim() : '';

    const rawCodes = [];
    const seenCode = {};
    if (state.kodeSemesterAktif) {
      seenCode[state.kodeSemesterAktif] = true;
      rawCodes.push(state.kodeSemesterAktif);
    }
    (summary.semesterTersedia || []).forEach(function (sem) {
      const clean = String(sem || '').trim();
      if (clean && !seenCode[clean]) {
        seenCode[clean] = true;
        rawCodes.push(clean);
      }
    });
    state.semesterOptions = rawCodes;

    const previousValue = preserveSelection ? dom.semesterSelect.value : null;
    const filterOpts = deduplicateSemesterOptions(rawCodes, state.kodeSemesterAktif);

    portal.clear(dom.semesterSelect);
    if (filterOpts.length === 0) {
      const kosong = new Option('Belum ada data semester', '');
      kosong.disabled = true;
      dom.semesterSelect.add(kosong);
    }
    filterOpts.forEach(function (opt) {
      dom.semesterSelect.add(new Option(opt.label, opt.value));
    });

    const visibleValues = {};
    filterOpts.forEach(function (opt) { visibleValues[opt.value] = true; });
    const defaultSemester = visibleValues[state.kodeSemesterAktif]
      ? state.kodeSemesterAktif
      : (filterOpts[0] ? filterOpts[0].value : '');
    state.semester = (preserveSelection && previousValue !== null && visibleValues[previousValue])
      ? previousValue
      : defaultSemester;
    dom.semesterSelect.value = state.semester;
  }

  async function loadImportMetadata() {
    const list = await portal.apiFetch('/api/admin/import/jenis');
    const map = {};
    (list || []).forEach(function (item) {
      map[item.kode] = item;
    });
    state.jenisMap = map;
  }

  function renderImportMetadata() {
    const tab = activeTab();
    const meta = tab.importJenis ? state.jenisMap[tab.importJenis] : null;
    dom.importTitle.textContent = 'Import Excel: ' + (tab.importLabel || (meta ? meta.label : tab.title));
    dom.prereqText.textContent = meta && meta.prasyarat ? meta.prasyarat : 'Tidak ada.';

    portal.clear(dom.specTbody);
    const cols = meta && Array.isArray(meta.kolom) ? meta.kolom : [];
    cols.forEach(function (col) {
      const tr = el('tr');
      const nameTd = el('td');
      nameTd.appendChild(el('span', 'adm-spec-col-name', col.nama));

      const reqTd = el('td');
      reqTd.appendChild(el('span', 'adm-spec-req', col.wajib ? 'Wajib' : 'Opsional'));

      const exTd = el('td', null, col.contoh || '-');
      const descText = col.keterangan + (col.pilihan && col.pilihan.length ? ' (' + col.pilihan.join(' / ') + ')' : '');
      const descTd = el('td', null, descText);

      tr.append(nameTd, reqTd, exTd, descTd);
      dom.specTbody.appendChild(tr);
    });
  }

  function toggleSpecPanel(forceOpen) {
    state.specOpen = typeof forceOpen === 'boolean' ? forceOpen : !state.specOpen;
    dom.specPanel.classList.toggle('hidden', !state.specOpen);
    dom.btnToggleSpec.setAttribute('aria-expanded', String(state.specOpen));
    dom.btnToggleSpec.textContent = state.specOpen ? 'Sembunyikan Format Kolom' : 'Lihat Format Kolom';
  }

  function clearSelectedFile() {
    state.file = null;
    dom.fileInput.value = '';
    dom.filePreview.classList.add('hidden');
    dom.btnUploadSubmit.disabled = true;
  }

  function selectFile(file) {
    if (!file) return;
    if (!/\.xlsx$/i.test(file.name)) {
      clearSelectedFile();
      renderImportError({ message: 'Format file harus .xlsx.', errors: [] });
      return;
    }
    if (file.size > MAKS_FILE_BYTES) {
      clearSelectedFile();
      renderImportError({ message: 'Ukuran file maksimal 25 MB.', errors: [] });
      return;
    }
    state.file = file;
    dom.fileName.textContent = file.name;
    dom.fileSize.textContent = portal.formatBytes(file.size);
    dom.filePreview.classList.remove('hidden');
    dom.btnUploadSubmit.disabled = false;
    portal.clear(dom.importFeedback);
  }

  function renderImportSuccess(result) {
    portal.clear(dom.importFeedback);
    const box = el('div', 'adm-feedback-box adm-feedback-box-success');

    const head = el('div', 'adm-feedback-head');
    head.append(portal.icon('checkCircle'), el('span', null, result.pesan || 'Data Berhasil Disimpan'));

    const added = result.dibuat !== undefined ? result.dibuat : (result.ditambahkan || 0);
    const updated = result.diperbarui || 0;
    const unchanged = result.tidakBerubah || 0;
    const countsText = portal.formatAngka(result.totalBaris) + ' baris diproses: '
      + portal.formatAngka(added) + ' ditambahkan, '
      + portal.formatAngka(updated) + ' diperbarui, '
      + portal.formatAngka(unchanged) + ' tidak berubah.';

    box.append(head, el('div', null, countsText));
    if (result.catatan) {
      box.appendChild(el('div', 'adm-feedback-note', result.catatan));
    }
    dom.importFeedback.appendChild(box);
  }

  function renderImportError(detail) {
    portal.clear(dom.importFeedback);
    const box = el('div', 'adm-feedback-box adm-feedback-box-danger');

    const head = el('div', 'adm-feedback-head');
    head.append(portal.icon('warning'), el('span', null, 'Import Gagal - Tidak ada data yang disimpan'));

    const msg = el('div', null, (detail && detail.message) || 'Terjadi kesalahan saat memproses file Excel.');
    box.append(head, msg);

    const errors = detail && Array.isArray(detail.errors)
      ? detail.errors
      : (detail && Array.isArray(detail.daftarError) ? detail.daftarError : []);

    if (errors.length) {
      const wrap = el('div', 'adm-error-table-wrap');
      const table = el('table', 'adm-table');
      const thead = el('thead');
      const headRow = el('tr');
      ['Baris', 'Kolom', 'Pesan Kesalahan'].forEach(function (label) {
        headRow.appendChild(el('th', null, label));
      });
      thead.appendChild(headRow);

      const tbody = el('tbody');
      errors.forEach(function (item) {
        const tr = el('tr');
        tr.appendChild(el('td', null, item.baris === null || item.baris === undefined ? '-' : String(item.baris)));
        const colTd = el('td');
        if (item.kolom) colTd.appendChild(el('code', 'adm-code-pill', item.kolom));
        else colTd.textContent = '-';
        tr.append(colTd, el('td', null, item.pesan || '-'));
        tbody.appendChild(tr);
      });

      table.append(thead, tbody);
      wrap.appendChild(table);
      box.appendChild(wrap);

      const total = Number((detail && detail.totalError) || errors.length);
      if (total > errors.length) {
        box.appendChild(el('div', 'adm-feedback-note',
          'Menampilkan ' + errors.length + ' dari ' + portal.formatAngka(total) + ' kesalahan. Perbaiki file lalu unggah ulang.'));
      }
    }

    dom.importFeedback.appendChild(box);
  }

  async function downloadTemplate() {
    const tab = activeTab();
    dom.btnTemplate.disabled = true;
    try {
      const blob = await portal.apiFetch('/api/admin/import/' + encodeURIComponent(tab.importJenis) + '/template', {
        asBlob: true
      });
      const url = URL.createObjectURL(blob);
      const link = el('a');
      link.href = url;
      link.download = 'template-' + tab.importJenis + '.xlsx';
      document.body.appendChild(link);
      link.click();
      link.remove();
      window.setTimeout(function () { URL.revokeObjectURL(url); }, 1000);
    } catch (err) {
      portal.toast('danger', portal.errorMessage(err));
    } finally {
      dom.btnTemplate.disabled = false;
    }
  }

  async function submitUpload(event) {
    event.preventDefault();
    if (!state.file || state.uploading) return;

    const tab = activeTab();
    const labelEl = dom.btnUploadSubmit;
    state.uploading = true;
    labelEl.disabled = true;
    labelEl.textContent = 'Memproses...';
    portal.clear(dom.importFeedback);

    const formData = new FormData();
    formData.append('file', state.file);

    try {
      const result = await portal.apiFetch('/api/admin/import/' + encodeURIComponent(tab.importJenis), {
        method: 'POST',
        body: formData
      });
      clearSelectedFile();
      renderImportSuccess(result);
      portal.toast('success', 'Data Berhasil Disimpan');
      state.cache.matkul = null;
      state.cache.kelasBySemester = {};
      panels.forEach(function (panel) { panel.page = 1; });
      await Promise.all([loadSummary(true), loadAllPanels()]);
    } catch (err) {
      renderImportError(err.detail || { message: portal.errorMessage(err), errors: [] });
      portal.toast('danger', portal.errorMessage(err));
      labelEl.disabled = !state.file;
    } finally {
      state.uploading = false;
      labelEl.textContent = 'Unggah & Simpan';
    }
  }

  const TABLE_COLUMNS = {
    'mata-kuliah': [
      { label: 'Kode MK', align: 'adm-col-center' },
      { label: 'Nama Mata Kuliah', align: null },
      { label: 'SKS', align: 'adm-col-center' },
      { label: 'Aksi', align: 'adm-col-actions' }
    ],
    'mata-kuliah-buka': [
      { label: 'Kode MK', align: 'adm-col-center' },
      { label: 'Nama Mata Kuliah', align: null },
      { label: 'SKS', align: 'adm-col-center' },
      { label: 'Koordinator', align: null },
      { label: 'Aksi', align: 'adm-col-actions' }
    ],
    kelas: [
      { label: 'Kode MK', align: 'adm-col-center' },
      { label: 'Nama Mata Kuliah', align: null },
      { label: 'Kelas', align: 'adm-col-center' },
      { label: 'Pemegang Kelas', align: null },
      { label: 'Aksi', align: 'adm-col-actions' }
    ],
    'jadwal-kuliah': [
      { label: 'Semester', align: 'adm-col-center adm-nowrap' },
      { label: 'Mata Kuliah', align: null },
      { label: 'Kelas', align: 'adm-col-center' },
      { label: 'Hari & Jam', align: null },
      { label: 'Ruangan', align: null },
      { label: 'Tipe', align: 'adm-col-center' },
      { label: 'Dosen Pengajar', align: null },
      { label: 'Aksi', align: 'adm-col-actions' }
    ],
    'jadwal-ujian': [
      { label: 'Semester', align: 'adm-col-center adm-nowrap' },
      { label: 'Mata Kuliah', align: null },
      { label: 'Jenis', align: 'adm-col-center' },
      { label: 'Tanggal', align: 'adm-col-center' },
      { label: 'Jam', align: null },
      { label: 'Ruangan', align: null },
      { label: 'Dosen Pengawas', align: null },
      { label: 'Aksi', align: 'adm-col-actions' }
    ]
  };
  TABLE_COLUMNS['mata-kuliah-belum'] = TABLE_COLUMNS['mata-kuliah'];

  function renderTableHeaders(panel) {
    portal.clear(panel.thead);
    const tr = el('tr');
    (TABLE_COLUMNS[panel.tableKey] || []).forEach(function (col) {
      const th = el('th', col.align, col.label);
      th.scope = 'col';
      tr.appendChild(th);
    });
    panel.thead.appendChild(tr);
  }

  function buildRowActions(row, tableKey) {
    const td = el('td', 'adm-col-actions');
    const group = el('div', 'adm-row-actions');

    const editBtn = el('button', 'adm-action-btn');
    editBtn.type = 'button';
    editBtn.append(portal.icon('edit'), el('span', null, 'Edit'));
    editBtn.addEventListener('click', function () { openCrudModal(row, tableKey); });

    group.appendChild(editBtn);
    // Mata kuliah master yang sudah terpakai hanya boleh diedit; menghapusnya akan memutus data semester.
    if (tableKey !== 'mata-kuliah') {
      const delBtn = el('button', 'adm-action-btn adm-action-btn-danger');
      delBtn.type = 'button';
      delBtn.append(portal.icon('trash'), el('span', null, 'Hapus'));
      delBtn.addEventListener('click', function () { handleDelete(row, tableKey); });
      group.appendChild(delBtn);
    }
    td.appendChild(group);
    return td;
  }

  function extractProctorNames(row) {
    if (Array.isArray(row.daftarPengawas) && row.daftarPengawas.length) {
      return row.daftarPengawas
        .map(function (p) { return String((p && (p.nama || p.nidn)) || '').trim(); })
        .filter(Boolean);
    }
    return [
      row.pengawas1Nama || row.pengawas1Nidn,
      row.pengawas2Nama || row.pengawas2Nidn,
      row.pengawas3Nama || row.pengawas3Nidn
    ]
      .map(function (v) { return String(v || '').trim(); })
      .filter(Boolean);
  }

  function buildProctorCell(row) {
    const names = extractProctorNames(row);
    if (!names.length) return el('td', null, '-');
    const td = el('td');
    const list = el('div', 'adm-proctor-list');
    names.forEach(function (name, idx) {
      list.appendChild(el('div', 'adm-proctor-item', (idx + 1) + '. ' + name));
    });
    td.appendChild(list);
    return td;
  }

  function renderRowCells(row, tableKey) {
    const tr = el('tr');
    if (isMatkulTable(tableKey)) {
      const kodeTd = el('td', 'adm-col-center');
      kodeTd.appendChild(el('span', 'admin-cell-kode', displayOrDash(row.idMatkul)));
      tr.append(
        kodeTd,
        el('td', null, displayOrDash(row.nama)),
        el('td', 'adm-col-center', displayOrDash(row.sks)),
        buildRowActions(row, tableKey)
      );
      return tr;
    }

    if (tableKey === 'mata-kuliah-buka') {
      const kodeTd = el('td', 'adm-col-center');
      kodeTd.appendChild(el('span', 'admin-cell-kode', displayOrDash(row.idMatkul)));
      tr.append(
        kodeTd,
        el('td', null, displayOrDash(row.namaMatkul)),
        el('td', 'adm-col-center', displayOrDash(row.sks)),
        el('td', null, displayOrDash(row.namaKoordinator || row.nomorIndukKoordinator)),
        buildRowActions(row, tableKey)
      );
      return tr;
    }

    if (tableKey === 'kelas') {
      const kodeTd = el('td', 'adm-col-center');
      kodeTd.appendChild(el('span', 'admin-cell-kode', displayOrDash(row.idMatkul)));
      const kelasTd = el('td', 'adm-col-center');
      kelasTd.appendChild(el('span', 'admin-cell-kelas', displayOrDash(row.kodeKelas)));

      tr.append(
        kodeTd,
        el('td', null, displayOrDash(row.namaMatkul)),
        kelasTd,
        el('td', null, displayOrDash(row.namaPenanggungJawab || row.nomorIndukPenanggungJawab)),
        buildRowActions(row, tableKey)
      );
      return tr;
    }

    const matkulLabel = displayOrDash(String(row.namaMatkul || '').trim() || row.idMatkul);

    if (tableKey === 'jadwal-kuliah') {
      const kelasTd = el('td', 'adm-col-center');
      kelasTd.appendChild(el('span', 'admin-cell-kelas', displayOrDash(row.kodeKelas)));
      const hariLabel = (NAMA_HARI[row.hari] || 'Hari ' + row.hari) + ', ' + formatJamRentang(row.jamMulai, row.jamSelesai);
      const tipeTd = el('td', 'adm-col-center');
      tipeTd.appendChild(el('span', 'adm-badge adm-badge-neutral', displayOrDash(row.tipePertemuan)));

      tr.append(
        el('td', 'adm-col-center adm-nowrap', formatSemesterDisplay(row.semesterAkademik)),
        el('td', null, matkulLabel),
        kelasTd,
        el('td', null, hariLabel),
        el('td', null, displayOrDash(row.ruangan)),
        tipeTd,
        el('td', null, displayOrDash(row.namaPengajar || row.nomorIndukPengajar)),
        buildRowActions(row, tableKey)
      );
      return tr;
    }

    const jenisTd = el('td', 'adm-col-center');
    const isUas = String(row.jenisUjian || '').toUpperCase() === 'UAS';
    jenisTd.appendChild(el('span', 'adm-badge ' + (isUas ? 'adm-badge-warning' : 'adm-badge-primary'),
      displayOrDash(row.jenisUjian)));

    tr.append(
      el('td', 'adm-col-center adm-nowrap', formatSemesterDisplay(row.semesterAkademik)),
      el('td', null, matkulLabel),
      jenisTd,
      el('td', 'adm-col-center', displayOrDash(row.tanggal)),
      el('td', null, formatJamRentang(row.jamMulai, row.jamSelesai)),
      el('td', null, displayOrDash(row.ruangan)),
      buildProctorCell(row),
      buildRowActions(row, tableKey)
    );
    return tr;
  }

  function buildPageNumbers(current, totalPages) {
    if (totalPages <= 5) {
      const list = [];
      for (let i = 1; i <= totalPages; i++) list.push(i);
      return list;
    }
    const items = [1];
    const start = Math.max(2, current - 1);
    const end = Math.min(totalPages - 1, current + 1);
    if (start > 2) items.push('...');
    for (let i = start; i <= end; i++) items.push(i);
    if (end < totalPages - 1) items.push('...');
    items.push(totalPages);
    return items;
  }

  function renderPagination(panel, pageData) {
    portal.clear(panel.pagination);
    const current = Number(pageData.halaman || 1);
    const totalPages = Math.max(1, Number(pageData.totalHalaman || 1));

    if (totalPages <= 1) {
      panel.pagination.hidden = true;
      return;
    }
    panel.pagination.hidden = false;

    const controls = el('div', 'adm-pagination-controls');
    const prevBtn = el('button', 'adm-page-btn');
    prevBtn.type = 'button';
    prevBtn.disabled = current <= 1;
    prevBtn.append(portal.icon('chevronLeft'), el('span', null, 'Sebelumnya'));
    prevBtn.addEventListener('click', function () {
      panel.page = current - 1;
      loadPanel(panel);
    });
    controls.appendChild(prevBtn);

    buildPageNumbers(current, totalPages).forEach(function (item) {
      if (item === '...') {
        controls.appendChild(el('span', 'adm-page-ellipsis', '...'));
        return;
      }
      const isCurrent = item === current;
      const pageBtn = el('button', 'adm-page-num' + (isCurrent ? ' active' : ''), String(item));
      pageBtn.type = 'button';
      if (isCurrent) {
        pageBtn.setAttribute('aria-current', 'page');
        pageBtn.disabled = true;
      } else {
        pageBtn.addEventListener('click', function () {
          panel.page = item;
          loadPanel(panel);
        });
      }
      controls.appendChild(pageBtn);
    });

    const nextBtn = el('button', 'adm-page-btn');
    nextBtn.type = 'button';
    nextBtn.disabled = current >= totalPages;
    nextBtn.append(el('span', null, 'Berikutnya'), portal.icon('chevronRight'));
    nextBtn.addEventListener('click', function () {
      panel.page = current + 1;
      loadPanel(panel);
    });
    controls.appendChild(nextBtn);

    panel.pagination.appendChild(controls);
  }

  async function loadPanel(panel) {
    const token = ++panel.loadToken;
    const table = TABLES[panel.tableKey];
    renderTableHeaders(panel);
    const colSpan = panel.thead.querySelectorAll('th').length || 1;
    const keepExistingRows = panel.loadedKey === panel.tableKey
      && panel.tbody.children.length > 0
      && !panel.tbody.querySelector('.adm-table-empty');

    if (keepExistingRows) {
      panel.tbody.classList.add('is-loading');
    } else {
      panel.tbody.classList.remove('is-loading');
      portal.clear(panel.tbody);
      const loadingRow = el('tr');
      const loadingTd = el('td', 'adm-table-empty', 'Memuat data...');
      loadingTd.colSpan = colSpan;
      loadingRow.appendChild(loadingTd);
      panel.tbody.appendChild(loadingRow);
    }

    const params = new URLSearchParams({
      halaman: String(panel.page),
      ukuran: String(state.pageSize)
    });
    if (state.semester && activeTab().usesSemester !== false) params.set('semester', state.semester);
    if (panel.q.trim()) params.set('q', panel.q.trim());
    Object.keys(table.params || {}).forEach(function (key) { params.set(key, table.params[key]); });

    try {
      const data = await portal.apiFetch('/api/admin/master-data/' + table.masterEndpoint + '?' + params.toString());
      if (token !== panel.loadToken) return;

      const totalPages = Math.max(1, Number(data.totalHalaman || 1));
      if (panel.page > totalPages && (!data.baris || !data.baris.length)) {
        panel.page = totalPages;
        return loadPanel(panel);
      }

      panel.tbody.classList.remove('is-loading');
      portal.clear(panel.tbody);
      if (!data.baris || !data.baris.length) {
        const emptyRow = el('tr');
        const emptyTd = el('td', 'adm-table-empty', panel.q.trim()
          ? 'Tidak ada data yang cocok dengan pencarian.'
          : (table.emptyText || 'Belum ada data untuk filter saat ini. Gunakan Import Excel atau tombol Tambah Manual.'));
        emptyTd.colSpan = colSpan;
        emptyRow.appendChild(emptyTd);
        panel.tbody.appendChild(emptyRow);
      } else {
        data.baris.forEach(function (row) {
          panel.tbody.appendChild(renderRowCells(row, panel.tableKey));
        });
      }
      panel.loadedKey = panel.tableKey;
      renderPagination(panel, data);
    } catch (err) {
      if (token !== panel.loadToken) return;
      panel.tbody.classList.remove('is-loading');
      portal.clear(panel.tbody);
      const errRow = el('tr');
      const errTd = el('td', 'adm-table-empty text-danger', portal.errorMessage(err));
      errTd.colSpan = colSpan;
      errRow.appendChild(errTd);
      panel.tbody.appendChild(errRow);
      portal.clear(panel.pagination);
      panel.pagination.hidden = true;
    }
  }

  async function fetchAllMasterRows(endpoint, extraParams) {
    const rows = [];
    let page = 1;
    let totalPages = 1;
    do {
      const params = new URLSearchParams(Object.assign({ halaman: String(page), ukuran: '100' }, extraParams || {}));
      const res = await portal.apiFetch('/api/admin/master-data/' + endpoint + '?' + params.toString());
      if (Array.isArray(res.baris)) {
        res.baris.forEach(function (item) { rows.push(item); });
      }
      totalPages = Math.max(1, Number(res.totalHalaman || 1));
      page++;
    } while (page <= totalPages);
    return rows;
  }

  async function getMatkulOptions() {
    if (!state.cache.matkul) {
      state.cache.matkul = await fetchAllMasterRows('mata-kuliah');
    }
    return state.cache.matkul;
  }

  async function getDosenOptions() {
    if (!state.cache.dosen) {
      state.cache.dosen = await fetchAllMasterRows('dosen');
    }
    return state.cache.dosen;
  }

  async function getKelasOptions(semester) {
    const key = semester || '__ALL__';
    if (!state.cache.kelasBySemester[key]) {
      const extra = semester ? { semester: semester } : {};
      state.cache.kelasBySemester[key] = await fetchAllMasterRows('kelas', extra);
    }
    return state.cache.kelasBySemester[key];
  }

  function createFieldGroup(labelText, inputEl, opts) {
    const options = opts || {};
    const group = el('div', 'adm-form-group' + (options.full ? ' adm-form-group-full' : ''));
    const label = el('label', 'adm-form-label', labelText);
    const targetId = (inputEl.dataset && inputEl.dataset.labelFor) || inputEl.id;
    if (targetId) label.htmlFor = targetId;
    if (options.required) {
      label.appendChild(el('span', 'adm-required-mark', ' *'));
    }
    group.append(label, inputEl);
    if (options.hint) {
      group.appendChild(el('span', 'adm-form-hint', options.hint));
    }
    return group;
  }

  function createSelect(id, options, selectedValue, placeholder) {
    const select = el('select', 'adm-select');
    select.id = id;
    if (placeholder !== undefined && placeholder !== null) {
      select.add(new Option(placeholder, ''));
    }
    options.forEach(function (opt) {
      select.add(new Option(opt.label, opt.value));
    });
    if (selectedValue !== undefined && selectedValue !== null) {
      select.value = String(selectedValue);
    }
    return select;
  }

  function createInput(id, type, value, attrs) {
    const input = el('input', 'adm-input');
    input.id = id;
    input.type = type;
    if (value !== undefined && value !== null) input.value = String(value);
    Object.keys(attrs || {}).forEach(function (k) {
      if (attrs[k] === true) input.setAttribute(k, '');
      else if (attrs[k] !== false && attrs[k] !== undefined) input.setAttribute(k, String(attrs[k]));
    });
    return input;
  }

  function showModalError(alertBox, message) {
    portal.clear(alertBox);
    alertBox.className = 'adm-modal-alert';
    alertBox.setAttribute('role', 'alert');
    alertBox.append(portal.icon('warning'), el('div', null, message));
  }

  // Dropdown yang bisa dicari. options: [{ value, display, label, sub, search }]
  //   display = teks yang tampil di kotak input setelah dipilih, label/sub = teks di daftar, search = tambahan kata kunci.
  function createSearchableSelect(id, options, config) {
    const cfg = config || {};
    const wrap = el('div', 'adm-combobox');
    const input = el('input', 'adm-input adm-combobox-input');
    input.type = 'text';
    input.id = id;
    input.autocomplete = 'off';
    input.placeholder = cfg.placeholder || '';
    input.setAttribute('role', 'combobox');
    input.setAttribute('aria-autocomplete', 'list');
    input.setAttribute('aria-expanded', 'false');
    input.setAttribute('aria-controls', id + '-list');
    wrap.dataset.labelFor = id;

    const clearBtn = el('button', 'adm-combobox-clear hidden', '×');
    clearBtn.type = 'button';
    clearBtn.tabIndex = -1;
    clearBtn.setAttribute('aria-label', 'Hapus pilihan');

    const list = el('ul', 'adm-combobox-list hidden');
    list.id = id + '-list';
    list.setAttribute('role', 'listbox');

    wrap.append(input, clearBtn, list);
    // Menekan scrollbar daftar tidak boleh membuat kotak input kehilangan fokus (dan menutup daftar).
    list.addEventListener('mousedown', function (event) { event.preventDefault(); });

    let selected = null;
    let shown = [];
    let activeIndex = -1;

    function normalize(text) {
      return String(text || '').toLowerCase();
    }

    function matches(opt, query) {
      const haystack = normalize([opt.display, opt.label, opt.sub, opt.search].join(' '));
      return normalize(query).split(/\s+/).filter(Boolean).every(function (token) {
        return haystack.indexOf(token) !== -1;
      });
    }

    function setActive(index) {
      activeIndex = index;
      Array.from(list.children).forEach(function (node, i) {
        node.classList.toggle('is-active', i === index);
      });
      const node = list.children[index];
      if (node && typeof node.scrollIntoView === 'function') node.scrollIntoView({ block: 'nearest' });
    }

    function closeList() {
      list.classList.add('hidden');
      input.setAttribute('aria-expanded', 'false');
      activeIndex = -1;
    }

    function renderList(query) {
      portal.clear(list);
      shown = options.filter(function (opt) { return !query || matches(opt, query); });
      if (!shown.length) {
        list.appendChild(el('li', 'adm-combobox-empty', 'Tidak ada hasil yang cocok.'));
      }
      shown.forEach(function (opt, i) {
        const item = el('li', 'adm-combobox-option');
        item.setAttribute('role', 'option');
        item.setAttribute('aria-selected', selected && selected.value === opt.value ? 'true' : 'false');
        item.appendChild(document.createTextNode(opt.label || opt.display));
        if (opt.sub) item.appendChild(el('span', 'adm-combobox-option-sub', opt.sub));
        // mousedown (bukan click) agar kotak input tidak kehilangan fokus sebelum pilihan tercatat.
        item.addEventListener('mousedown', function (event) {
          event.preventDefault();
          choose(opt);
        });
        item.addEventListener('mousemove', function () { setActive(i); });
        list.appendChild(item);
      });
      list.classList.remove('hidden');
      input.setAttribute('aria-expanded', 'true');
      const selectedIndex = selected ? shown.indexOf(selected) : -1;
      setActive(selectedIndex >= 0 ? selectedIndex : (shown.length ? 0 : -1));
    }

    function syncClear() {
      clearBtn.classList.toggle('hidden', !input.value);
    }

    function choose(opt) {
      const changed = !selected || selected.value !== opt.value;
      selected = opt;
      input.value = opt.display;
      syncClear();
      closeList();
      if (changed && cfg.onChange) cfg.onChange(opt.value);
    }

    function reset() {
      const had = Boolean(selected);
      selected = null;
      input.value = '';
      syncClear();
      if (had && cfg.onChange) cfg.onChange('');
    }

    input.addEventListener('focus', function () {
      input.select();
      renderList('');
    });
    input.addEventListener('input', function () {
      const had = Boolean(selected);
      selected = null;
      syncClear();
      renderList(input.value.trim());
      if (had && cfg.onChange) cfg.onChange('');
    });
    input.addEventListener('keydown', function (event) {
      const open = !list.classList.contains('hidden');
      if (event.key === 'ArrowDown') {
        event.preventDefault();
        if (!open) renderList(selected ? '' : input.value.trim());
        else if (shown.length) setActive((activeIndex + 1) % shown.length);
      } else if (event.key === 'ArrowUp') {
        event.preventDefault();
        if (open && shown.length) setActive((activeIndex - 1 + shown.length) % shown.length);
      } else if (event.key === 'Enter') {
        if (open) {
          event.preventDefault();
          if (shown[activeIndex]) choose(shown[activeIndex]);
        }
      } else if (event.key === 'Escape') {
        if (open) {
          event.preventDefault();
          event.stopPropagation();
          closeList();
        }
      } else if (event.key === 'Tab') {
        closeList();
      }
    });
    input.addEventListener('blur', function () {
      closeList();
      // Pilihan yang sah selalu ditampilkan utuh. Teks yang diketik tetapi tidak dipilih dari daftar dibiarkan
      // agar terlihat, lalu ditolak saat Simpan dengan pesan yang jelas (lihat hasUnresolvedText).
      if (selected) input.value = selected.display;
      syncClear();
    });
    clearBtn.addEventListener('mousedown', function (event) {
      event.preventDefault();
      reset();
      input.focus();
    });

    return {
      element: wrap,
      input: input,
      getValue: function () { return selected ? selected.value : ''; },
      getOption: function () { return selected; },
      hasUnresolvedText: function () { return !selected && input.value.trim() !== ''; },
      setValue: function (value) {
        const found = options.find(function (opt) { return opt.value === value; });
        if (found) {
          selected = found;
          input.value = found.display;
        } else {
          selected = null;
          input.value = '';
        }
        syncClear();
      },
      setPlaceholder: function (text) { input.placeholder = text; }
    };
  }

  // Huruf kelas berikutnya (A..Z) yang belum dipakai; harus sama dengan AdminJadwalService.kodeKelasBerikutnya di backend.
  function kodeKelasBerikutnya(kodeTerpakai, jumlah) {
    const used = {};
    kodeTerpakai.forEach(function (kode) { used[String(kode || '').trim().toUpperCase()] = true; });
    const hasil = [];
    for (let code = 65; code <= 90 && hasil.length < jumlah; code++) {
      const huruf = String.fromCharCode(code);
      if (!used[huruf]) hasil.push(huruf);
    }
    return hasil;
  }

  function toMatkulOptions(matkulList) {
    return matkulList.map(function (m) {
      const kode = String(m.idMatkul || '').trim();
      return {
        value: kode,
        display: m.nama + ' (' + kode + ')',
        label: m.nama,
        sub: kode + ' \u00b7 ' + m.sks + ' SKS',
        search: kode
      };
    }).sort(function (a, b) { return a.label.localeCompare(b.label) || a.value.localeCompare(b.value); });
  }

  function toDosenOptions(dosenList) {
    return dosenList.map(function (d) {
      const nik = String(d.nomorIndukDosen || '').trim();
      return { value: nik, display: d.nama + ' (' + nik + ')', label: d.nama, sub: nik, search: nik };
    }).sort(function (a, b) { return a.label.localeCompare(b.label); });
  }

  const MAKS_KELAS_BUKA = 26;

  // Form "Tambah Manual" untuk tab Mata Kuliah Buka & Kelas: buka satu mata kuliah master pada satu semester
  // beserta N kelas sekaligus. Pemegang kelas yang dikosongkan diisi koordinator oleh backend.
  function buildBukaForm(matkulList, dosenList) {
    const semesterOpts = buildModalSemesterOptions('', true);
    const defaultSem = state.semester || state.kodeSemesterAktif || (semesterOpts[0] ? semesterOpts[0].value : '');

    const matkulOpts = toMatkulOptions(matkulList);
    const dosenOpts = toDosenOptions(dosenList);
    const dosenByNik = {};
    dosenOpts.forEach(function (opt) { dosenByNik[opt.value] = opt; });

    const semSelect = createSelect('fld-buka-semester', semesterOpts, defaultSem, 'Pilih Semester');
    const jumlahInput = createInput('fld-buka-jumlah', 'number', '', {
      min: 1,
      max: MAKS_KELAS_BUKA,
      step: 1,
      inputmode: 'numeric',
      placeholder: 'Contoh: 3'
    });
    const note = el('div', 'adm-form-note hidden');
    note.setAttribute('role', 'status');
    const emptyRows = el('div', 'adm-kelas-empty', 'Isi jumlah kelas untuk menentukan pemegang kelas tiap kelas.');
    const rowsBox = el('div', 'adm-kelas-rows hidden');

    const state2 = { existingCodes: [], existingKoordinator: '', pemegang: [] };
    const rowCtrls = [];
    let refreshToken = 0;

    const koorBox = createSearchableSelect('fld-buka-koordinator', dosenOpts, {
      placeholder: 'Cari nama atau nomor induk dosen...',
      onChange: updatePlaceholders
    });
    const matkulBox = createSearchableSelect('fld-buka-matkul', matkulOpts, {
      placeholder: 'Cari nama atau kode mata kuliah...',
      onChange: refreshExisting
    });

    function jumlahKelas() {
      const n = Number(jumlahInput.value);
      return Number.isInteger(n) && n >= 1 ? n : 0;
    }

    function updatePlaceholders() {
      const koor = dosenByNik[koorBox.getValue()];
      const text = koor ? 'Sama dengan koordinator: ' + koor.label : 'Sama dengan koordinator';
      rowCtrls.forEach(function (ctrl) { ctrl.box.setPlaceholder(text); });
    }

    function updateRowLabels() {
      const codes = kodeKelasBerikutnya(state2.existingCodes, rowCtrls.length);
      rowCtrls.forEach(function (ctrl, i) {
        ctrl.label.textContent = 'Kelas ' + (codes[i] || '?');
      });
    }

    function addRow(index) {
      const row = el('div', 'adm-kelas-row');
      const label = el('label', 'adm-kelas-row-label', 'Kelas');
      const id = 'fld-buka-pemegang-' + index;
      label.htmlFor = id;
      const box = createSearchableSelect(id, dosenOpts, {
        placeholder: 'Sama dengan koordinator',
        onChange: function (value) { state2.pemegang[index] = value; }
      });
      box.setValue(state2.pemegang[index] || '');
      row.append(label, box.element);
      rowsBox.appendChild(row);
      rowCtrls.push({ row: row, label: label, box: box });
    }

    function syncRows() {
      const maxAvailable = kodeKelasBerikutnya(state2.existingCodes, MAKS_KELAS_BUKA).length;
      jumlahInput.max = String(Math.max(1, maxAvailable));
      let n = jumlahKelas();
      if (n > maxAvailable) {
        n = maxAvailable;
        jumlahInput.value = n ? String(n) : '';
      }
      while (rowCtrls.length < n) addRow(rowCtrls.length);
      while (rowCtrls.length > n) {
        const removed = rowCtrls.pop();
        removed.row.remove();
      }
      rowsBox.classList.toggle('hidden', n === 0);
      emptyRows.classList.toggle('hidden', n !== 0);
      updateRowLabels();
      updatePlaceholders();
    }

    async function refreshExisting() {
      const token = ++refreshToken;
      const idMatkul = matkulBox.getValue();
      const semester = semSelect.value;
      state2.existingCodes = [];
      state2.existingKoordinator = '';
      note.classList.add('hidden');
      if (idMatkul && semester) {
        try {
          const rows = await getKelasOptions(semester);
          if (token !== refreshToken) return;
          const sama = rows.filter(function (r) { return String(r.idMatkul || '').trim() === idMatkul; });
          state2.existingCodes = sama.map(function (r) { return String(r.kodeKelas || '').trim().toUpperCase(); });
          if (sama.length) {
            state2.existingKoordinator = String(sama[0].nomorIndukKoordinator || '').trim();
            if (!koorBox.getValue() && dosenByNik[state2.existingKoordinator]) {
              koorBox.setValue(state2.existingKoordinator);
            }
          }
        } catch (err) {
          if (token !== refreshToken) return;
          // Gagal memuat kelas yang ada tidak menghalangi form; backend tetap menolak bila kode bentrok.
        }
        if (state2.existingCodes.length) {
          const berikut = kodeKelasBerikutnya(state2.existingCodes, 1)[0];
          note.textContent = 'Mata kuliah ini sudah dibuka pada ' + formatSemesterLengkap(semester)
            + ' dengan kelas ' + state2.existingCodes.slice().sort().join(', ')
            + '. Kelas baru akan ditambahkan ' + (berikut ? 'mulai dari kelas ' + berikut + '.' : 'bila kode masih tersedia.');
          note.classList.remove('hidden');
        }
      }
      syncRows();
    }

    semSelect.addEventListener('change', refreshExisting);
    jumlahInput.addEventListener('input', syncRows);
    syncRows();
    refreshExisting();

    const kelasSection = el('div', 'adm-form-group adm-form-group-full');
    kelasSection.append(
      el('span', 'adm-form-label', 'Pemegang Kelas'),
      emptyRows,
      rowsBox,
      el('span', 'adm-form-hint', 'Kosongkan pilihan dosen untuk menjadikan koordinator sebagai pemegang kelas.')
    );

    const grid = el('div', 'adm-form-grid');
    const matkulGroup = createFieldGroup('Mata Kuliah', matkulBox.element, {
      required: true,
      full: true,
      hint: 'Hanya mata kuliah yang sudah terdaftar pada data master.'
    });
    const koorGroup = createFieldGroup('Koordinator Mata Kuliah', koorBox.element, {
      required: true,
      full: true,
      hint: 'Satu koordinator per mata kuliah buka pada semester ini.'
    });
    grid.append(
      createFieldGroup('Semester Akademik', semSelect, { required: true, full: true }),
      matkulGroup,
      note,
      koorGroup,
      createFieldGroup('Jumlah Kelas yang Dibuka', jumlahInput, {
        required: true,
        full: true,
        hint: 'Kode kelas dibuat otomatis (A, B, C, ...). Maksimal ' + MAKS_KELAS_BUKA + ' kelas.'
      }),
      kelasSection
    );
    note.classList.add('adm-form-group-full');

    return {
      grid: grid,
      successMessage: function (hasil) {
        const kelas = (hasil && hasil.kelas) || [];
        const kode = kelas.map(function (k) { return k.kodeKelas; }).join(', ');
        return kelas.length + ' kelas berhasil dibuka' + (kode ? ' (' + kode + ')' : '') + '.';
      },
      collect: function () {
        const semester = semSelect.value.trim();
        const idMatkul = matkulBox.getValue();
        const koordinator = koorBox.getValue();
        const n = jumlahKelas();

        if (!semester) return { error: 'Semester akademik wajib dipilih.' };
        if (!idMatkul) {
          return { error: matkulBox.hasUnresolvedText()
            ? 'Pilih mata kuliah dari daftar yang muncul. Mata kuliah harus sudah terdaftar pada data master.'
            : 'Mata kuliah wajib dipilih.' };
        }
        if (!koordinator) {
          return { error: koorBox.hasUnresolvedText()
            ? 'Pilih dosen koordinator dari daftar yang muncul.'
            : 'Koordinator mata kuliah wajib dipilih.' };
        }
        const maxAvailable = kodeKelasBerikutnya(state2.existingCodes, MAKS_KELAS_BUKA).length;
        if (!n) return { error: 'Jumlah kelas yang dibuka wajib diisi (minimal 1).' };
        if (n > maxAvailable) {
          return { error: 'Jumlah kelas melebihi kode kelas (A-Z) yang masih tersedia untuk mata kuliah ini.' };
        }
        const codes = kodeKelasBerikutnya(state2.existingCodes, n);
        for (let i = 0; i < rowCtrls.length; i++) {
          if (rowCtrls[i].box.hasUnresolvedText()) {
            return { error: 'Pilih dosen pemegang kelas ' + codes[i] + ' dari daftar yang muncul, atau kosongkan.' };
          }
        }

        return {
          url: '/api/admin/mata-kuliah-buka',
          method: 'POST',
          payload: {
            semesterAkademik: semester,
            idMatkul: idMatkul,
            nomorIndukKoordinator: koordinator,
            pemegangKelas: rowCtrls.map(function (ctrl) { return ctrl.box.getValue() || null; })
          }
        };
      }
    };
  }

  // Form "Tambah Manual" pada tab Mata Kuliah: mendaftarkan mata kuliah baru ke master.
  // row == null -> tambah mata kuliah baru; row terisi -> edit nama dan SKS (kode tetap).
  // penggunaan = { idMatkul, semester: [...] } dari GET /api/admin/mata-kuliah/{id}/penggunaan (hanya untuk edit).
  function buildMatkulForm(row, penggunaan) {
    const isEdit = Boolean(row);
    const kodeInput = createInput('fld-matkul-kode', 'text', isEdit ? String(row.idMatkul || '').trim() : '', {
      maxlength: 10,
      placeholder: 'Contoh: IF2110',
      autocomplete: 'off'
    });
    if (isEdit) {
      kodeInput.disabled = true;
    } else {
      kodeInput.addEventListener('input', function () {
        const upper = kodeInput.value.toUpperCase();
        if (upper !== kodeInput.value) kodeInput.value = upper;
      });
    }
    const namaInput = createInput('fld-matkul-nama', 'text', isEdit ? String(row.nama || '') : '', {
      maxlength: 100,
      placeholder: 'Contoh: Algoritma dan Struktur Data',
      autocomplete: 'off'
    });
    const sksInput = createInput('fld-matkul-sks', 'number', isEdit ? String(row.sks ?? '') : '', {
      min: 1, max: 24, step: 1, placeholder: '1 - 24'
    });

    const grid = el('div', 'adm-form-grid');
    grid.append(
      createFieldGroup('Kode Mata Kuliah', kodeInput, {
        required: !isEdit,
        hint: isEdit
          ? 'Kode tidak dapat diubah. Untuk kode lain, tambahkan mata kuliah baru.'
          : 'Maksimal 10 karakter (huruf, angka, titik, atau strip). Kode tidak dapat diubah setelah disimpan.'
      }),
      createFieldGroup('SKS', sksInput, { required: true, hint: 'Bilangan bulat 1 sampai 24.' }),
      createFieldGroup('Nama Mata Kuliah', namaInput, { required: true, full: true })
    );

    if (isEdit) {
      const semesterPemakai = (penggunaan && Array.isArray(penggunaan.semester)) ? penggunaan.semester : [];
      const note = el('div', 'adm-form-note adm-form-note-warning');
      note.setAttribute('role', 'note');
      if (semesterPemakai.length === 0) {
        note.textContent = 'Mata kuliah ini belum pernah dibuka pada semester mana pun.\n Perubahan tidak memengaruhi data lain.';
      } else {
        note.textContent = 'Perubahan nama dan SKS berlaku untuk SEMUA data yang terkait pada: \n'
          + semesterPemakai.map(formatSemesterLengkap).join('\n')
          + '\n\nJadwal, kelas, dan peserta yang sudah ada akan menampilkan nama dan SKS yang baru.';
      }
      grid.appendChild(note);
      note.style.gridColumn = '1 / -1';
    }

    return {
      grid: grid,
      successMessage: function (hasil) {
        const kode = (hasil && hasil.idMatkul) || kodeInput.value.trim();
        return 'Mata kuliah ' + kode + (isEdit ? ' berhasil diperbarui.' : ' berhasil ditambahkan.');
      },
      collect: function () {
        const idMatkul = kodeInput.value.trim().toUpperCase();
        const nama = namaInput.value.trim();
        const sks = Number(sksInput.value);
        if (!idMatkul || idMatkul.length > 10 || !/^[A-Z0-9][A-Z0-9._-]*$/.test(idMatkul)) {
          return { error: 'Kode mata kuliah wajib diisi (maks. 10 karakter huruf, angka, titik, atau strip).' };
        }
        if (!nama) return { error: 'Nama mata kuliah wajib diisi.' };
        if (nama.length > 100) return { error: 'Nama mata kuliah maksimal 100 karakter.' };
        if (sksInput.value === '' || !Number.isInteger(sks) || sks < 1 || sks > 24) {
          return { error: 'Jumlah SKS harus bilangan bulat antara 1 sampai 24.' };
        }
        return {
          url: isEdit ? '/api/admin/mata-kuliah/' + encodeURIComponent(idMatkul) : '/api/admin/mata-kuliah',
          method: isEdit ? 'PUT' : 'POST',
          payload: { idMatkul: idMatkul, nama: nama, sks: sks }
        };
      }
    };
  }
  function createReadonlyInput(id, value) {
    const input = createInput(id, 'text', value, {});
    input.disabled = true;
    return input;
  }

  function buildEditMkbForm(row, dosenList) {
    const dosenOpts = toDosenOptions(dosenList);
    const koorBox = createSearchableSelect('fld-mkb-koordinator', dosenOpts, {
      placeholder: 'Cari nama atau nomor induk dosen...'
    });
    koorBox.setValue(String(row.nomorIndukKoordinator || '').trim());

    const grid = el('div', 'adm-form-grid');
    grid.append(
      createFieldGroup('Mata Kuliah',
        createReadonlyInput('fld-mkb-matkul', row.namaMatkul + ' (' + String(row.idMatkul || '').trim() + ')'),
        { full: true }),
      createFieldGroup('Semester Akademik',
        createReadonlyInput('fld-mkb-semester', formatSemesterDisplay(row.semesterAkademik)),
        { full: true }),
      createFieldGroup('Koordinator Mata Kuliah', koorBox.element, {
        required: true,
        full: true,
        hint: 'Hanya koordinator yang berubah. Kelas dan pemegang kelas yang sudah ada tidak ikut berubah.'
      })
    );

    return {
      grid: grid,
      successMessage: function (hasil) {
        return 'Koordinator diubah menjadi ' + ((hasil && hasil.namaKoordinator) || 'dosen terpilih') + '.';
      },
      collect: function () {
        const koordinator = koorBox.getValue();
        if (!koordinator) {
          return { error: koorBox.hasUnresolvedText()
            ? 'Pilih dosen koordinator dari daftar yang muncul.'
            : 'Koordinator mata kuliah wajib dipilih.' };
        }
        return {
          url: '/api/admin/mata-kuliah-buka/' + row.idMatkulBuka,
          method: 'PUT',
          payload: { nomorIndukKoordinator: koordinator }
        };
      }
    };
  }

  // Edit Kelas: hanya kode kelas dan pemegang kelas. Mata kuliah, semester, dan koordinator hanya ditampilkan.
  function buildEditKelasForm(row, dosenList) {
    const dosenOpts = toDosenOptions(dosenList);
    const kodeInput = createInput('fld-kelas-kode', 'text', row.kodeKelas || '', {
      maxlength: 5,
      placeholder: 'Contoh: A',
      autocomplete: 'off'
    });
    const koorNik = String(row.nomorIndukKoordinator || '').trim();
    const pemegangBox = createSearchableSelect('fld-kelas-pemegang', dosenOpts, {
      placeholder: 'Sama dengan koordinator: ' + (row.namaKoordinator || koorNik)
    });
    pemegangBox.setValue(String(row.nomorIndukPenanggungJawab || '').trim());

    const grid = el('div', 'adm-form-grid');
    grid.append(
      createFieldGroup('Mata Kuliah',
        createReadonlyInput('fld-kelas-matkul', row.namaMatkul + ' (' + String(row.idMatkul || '').trim() + ')'),
        { full: true }),
      createFieldGroup('Semester Akademik',
        createReadonlyInput('fld-kelas-semester', formatSemesterDisplay(row.semesterAkademik))),
      createFieldGroup('Koordinator',
        createReadonlyInput('fld-kelas-koordinator', (row.namaKoordinator || '') + (koorNik ? ' (' + koorNik + ')' : '')),
        { hint: 'Diubah lewat Edit pada tabel Mata Kuliah Buka.' }),
      createFieldGroup('Kode Kelas', kodeInput, { required: true, hint: 'Maksimal 5 karakter huruf/angka.' }),
      createFieldGroup('Pemegang Kelas', pemegangBox.element, {
        full: true,
        hint: 'Kosongkan untuk menjadikan koordinator sebagai pemegang kelas.'
      })
    );

    return {
      grid: grid,
      collect: function () {
        const kodeKelas = kodeInput.value.trim().toUpperCase();
        if (!kodeKelas || !/^[A-Z0-9]{1,5}$/.test(kodeKelas)) {
          return { error: 'Kode kelas wajib diisi (1 sampai 5 karakter huruf atau angka).' };
        }
        if (pemegangBox.hasUnresolvedText()) {
          return { error: 'Pilih dosen pemegang kelas dari daftar yang muncul, atau kosongkan.' };
        }
        return {
          url: '/api/admin/kelas/' + row.idKelas,
          method: 'PUT',
          payload: { kodeKelas: kodeKelas, nomorIndukPenanggungJawab: pemegangBox.getValue() || null }
        };
      }
    };
  }

  function buildKuliahForm(row, kelasList, dosenList) {
    const isEdit = Boolean(row);
    const kelasOpts = kelasList.map(function (k) {
      return {
        value: String(k.idKelas),
        label: formatSemesterDisplay(k.semesterAkademik) + ' | ' + k.idMatkul + ' - ' + k.namaMatkul + ' (Kelas ' + k.kodeKelas + ')'
      };
    });
    const dosenOpts = dosenList.map(function (d) {
      return { value: d.nomorIndukDosen, label: d.nomorIndukDosen + ' - ' + d.nama };
    });
    const tipeList = TIPE_PERTEMUAN.slice();
    if (isEdit && row.tipePertemuan && tipeList.indexOf(row.tipePertemuan.toUpperCase()) === -1) {
      tipeList.push(row.tipePertemuan);
    }
    const tipeOpts = tipeList.map(function (t) { return { value: t, label: t }; });

    // Edit jadwal selalu untuk kelas yang sama, jadi kelas hanya ditampilkan (tidak bisa diganti).
    const kelasField = isEdit
      ? createReadonlyInput('fld-kuliah-kelas',
        formatSemesterDisplay(row.semesterAkademik) + ' | ' + row.idMatkul + ' - ' + (row.namaMatkul || '') + ' (Kelas ' + row.kodeKelas + ')')
      : createSelect('fld-kuliah-kelas', kelasOpts, '', '-- Pilih Kelas --');
    const pengajarSelect = createSelect('fld-kuliah-pengajar', dosenOpts,
      isEdit ? row.nomorIndukPengajar : '', '-- Pilih Dosen Pengajar --');
    const hariSelect = createSelect('fld-kuliah-hari', HARI_OPTIONS, isEdit ? String(row.hari) : '1');
    const tipeSelect = createSelect('fld-kuliah-tipe', tipeOpts,
      isEdit && row.tipePertemuan ? row.tipePertemuan.toUpperCase() : 'KULIAH');
    const jamMulaiInput = createInput('fld-kuliah-mulai', 'time', isEdit ? row.jamMulai : '08:00');
    const jamSelesaiInput = createInput('fld-kuliah-selesai', 'time', isEdit ? row.jamSelesai : '10:00');
    const ruanganInput = createInput('fld-kuliah-ruangan', 'text', isEdit ? row.ruangan : '', {
      maxlength: 20,
      placeholder: 'Contoh: Lab Komputer 1 atau 9012'
    });

    const grid = el('div', 'adm-form-grid');
    grid.append(
      createFieldGroup('Kelas', kelasField, isEdit
        ? { full: true, hint: 'Kelas tidak dapat diubah. Untuk memindahkan jadwal ke kelas lain, hapus lalu tambahkan jadwal baru.' }
        : { required: true, full: true }),
      createFieldGroup('Dosen Pengajar', pengajarSelect, { required: true, full: true }),
      createFieldGroup('Hari', hariSelect, { required: true }),
      createFieldGroup('Tipe Pertemuan', tipeSelect, { required: true }),
      createFieldGroup('Jam Mulai', jamMulaiInput, { required: true }),
      createFieldGroup('Jam Selesai', jamSelesaiInput, { required: true }),
      createFieldGroup('Ruangan', ruanganInput, { required: true, full: true })
    );

    return {
      grid: grid,
      collect: function () {
        const idKelas = isEdit ? Number(row.idKelas) : Number(kelasField.value);
        const pengajar = pengajarSelect.value;
        const hari = Number(hariSelect.value);
        const jamMulai = jamMulaiInput.value;
        const jamSelesai = jamSelesaiInput.value;
        const ruangan = ruanganInput.value.trim();
        const tipe = tipeSelect.value;
        if (!idKelas) return { error: 'Kelas wajib dipilih.' };
        if (!pengajar) return { error: 'Dosen pengajar wajib dipilih.' };
        if (!jamMulai || !jamSelesai) return { error: 'Jam mulai dan jam selesai wajib diisi.' };
        if (jamSelesai <= jamMulai) return { error: 'Jam selesai harus setelah jam mulai.' };
        if (!ruangan) return { error: 'Ruangan wajib diisi.' };
        return {
          url: isEdit ? '/api/admin/jadwal-kuliah/' + row.idKuliah : '/api/admin/jadwal-kuliah',
          method: isEdit ? 'PUT' : 'POST',
          payload: {
            idKelas: idKelas,
            nomorIndukPengajar: pengajar,
            hari: hari,
            jamMulai: jamMulai,
            jamSelesai: jamSelesai,
            ruangan: ruangan,
            tipePertemuan: tipe
          }
        };
      }
    };
  }

  function buildUjianForm(row, matkulList, dosenList) {
    const isEdit = Boolean(row);
    const semesterOpts = buildModalSemesterOptions(isEdit ? row.semesterAkademik : '', false);
    const defaultSem = isEdit
      ? (row.semesterAkademik || '')
      : (state.semester || state.kodeSemesterAktif || (semesterOpts[0] ? semesterOpts[0].value : ''));
    const matkulOpts = matkulList.map(function (m) {
      return { value: m.idMatkul, label: m.idMatkul + ' - ' + m.nama };
    });
    const dosenOpts = (dosenList || []).map(function (d) {
      return { value: d.nomorIndukDosen, label: d.nomorIndukDosen + ' - ' + d.nama };
    });
    const existingNidns = isEdit
      ? (Array.isArray(row.daftarPengawas) && row.daftarPengawas.length
        ? row.daftarPengawas.map(function (p) { return String((p && p.nidn) || '').trim(); }).filter(Boolean)
        : [row.pengawas1Nidn, row.pengawas2Nidn, row.pengawas3Nidn]
            .map(function (v) { return String(v || '').trim(); })
            .filter(Boolean))
      : [];

    const semSelect = createSelect('fld-ujian-semester', semesterOpts, defaultSem, 'Pilih Semester');
    const matkulSelect = createSelect('fld-ujian-matkul', matkulOpts, isEdit ? row.idMatkul : '', '-- Pilih Mata Kuliah --');
    const jenisSelect = createSelect('fld-ujian-jenis', [
      { value: 'UTS', label: 'UTS' },
      { value: 'UAS', label: 'UAS' }
    ], isEdit ? row.jenisUjian : 'UTS');
    const tanggalInput = createInput('fld-ujian-tanggal', 'date', isEdit ? row.tanggal : '');
    const jamMulaiInput = createInput('fld-ujian-mulai', 'time', isEdit ? row.jamMulai : '08:00');
    const jamSelesaiInput = createInput('fld-ujian-selesai', 'time', isEdit ? row.jamSelesai : '10:00');
    const ruanganInput = createInput('fld-ujian-ruangan', 'text', isEdit ? row.ruangan : '', {
      maxlength: 20,
      placeholder: 'Contoh: Ruang 9012'
    });
    const pengawas1Select = createSelect(
      'fld-ujian-pengawas-1',
      dosenOpts,
      existingNidns[0] || '',
      '-- Pilih Dosen Pengawas 1 (Opsional) --'
    );
    const pengawas2Select = createSelect(
      'fld-ujian-pengawas-2',
      dosenOpts,
      existingNidns[1] || '',
      '-- Pilih Dosen Pengawas 2 (Opsional) --'
    );
    const pengawas3Select = createSelect(
      'fld-ujian-pengawas-3',
      dosenOpts,
      existingNidns[2] || '',
      '-- Pilih Dosen Pengawas 3 (Opsional) --'
    );

    const proctorSelects = [pengawas1Select, pengawas2Select, pengawas3Select];
    function syncProctorOptions() {
      const chosen = proctorSelects.map(function (sel) { return sel.value; });
      proctorSelects.forEach(function (sel, selIdx) {
        Array.from(sel.options).forEach(function (opt) {
          if (!opt.value) return;
          opt.disabled = chosen.some(function (val, otherIdx) {
            return otherIdx !== selIdx && val && val === opt.value;
          });
        });
      });
    }
    proctorSelects.forEach(function (sel) {
      sel.addEventListener('change', syncProctorOptions);
    });
    syncProctorOptions();

    const grid = el('div', 'adm-form-grid');
    grid.append(
      createFieldGroup('Semester Akademik', semSelect, { required: true, hint: 'Mata kuliah harus sudah dibuka pada semester ini' }),
      createFieldGroup('Jenis Ujian', jenisSelect, { required: true }),
      createFieldGroup('Mata Kuliah', matkulSelect, { required: true, full: true }),
      createFieldGroup('Tanggal Ujian', tanggalInput, { required: true }),
      createFieldGroup('Ruangan', ruanganInput, { required: true }),
      createFieldGroup('Jam Mulai', jamMulaiInput, { required: true }),
      createFieldGroup('Jam Selesai', jamSelesaiInput, { required: true }),
      createFieldGroup('Dosen Pengawas 1', pengawas1Select, { full: true }),
      createFieldGroup('Dosen Pengawas 2 (Opsional)', pengawas2Select, { full: true }),
      createFieldGroup('Dosen Pengawas 3 (Opsional)', pengawas3Select, { full: true })
    );

    return {
      grid: grid,
      collect: function () {
        const semester = semSelect.value.trim();
        const idMatkul = matkulSelect.value;
        const jenis = jenisSelect.value;
        const tanggal = tanggalInput.value;
        const jamMulai = jamMulaiInput.value;
        const jamSelesai = jamSelesaiInput.value;
        const ruangan = ruanganInput.value.trim();
        const pengawas1 = pengawas1Select.value.trim() || null;
        const pengawas2 = pengawas2Select.value.trim() || null;
        const pengawas3 = pengawas3Select.value.trim() || null;
        const chosenProctors = [pengawas1, pengawas2, pengawas3].filter(Boolean);

        if (!semester) return { error: 'Semester akademik wajib dipilih.' };
        if (!idMatkul) return { error: 'Mata kuliah wajib dipilih.' };
        if (!tanggal) return { error: 'Tanggal ujian wajib diisi.' };
        if (!jamMulai || !jamSelesai) return { error: 'Jam mulai dan jam selesai wajib diisi.' };
        if (jamSelesai <= jamMulai) return { error: 'Jam selesai harus setelah jam mulai.' };
        if (!ruangan) return { error: 'Ruangan wajib diisi.' };
        if (new Set(chosenProctors).size !== chosenProctors.length) {
          return { error: 'Dosen pengawas tidak boleh dipilih lebih dari satu kali pada jadwal ujian yang sama.' };
        }
        return {
          url: isEdit ? '/api/admin/jadwal-ujian/' + row.idUjian : '/api/admin/jadwal-ujian',
          method: isEdit ? 'PUT' : 'POST',
          payload: {
            idMatkulBuka: null,
            semesterAkademik: semester,
            idMatkul: idMatkul,
            jenisUjian: jenis,
            tanggal: tanggal,
            jamMulai: jamMulai,
            jamSelesai: jamSelesai,
            ruangan: ruangan,
            pengawas1: pengawas1,
            pengawas2: pengawas2,
            pengawas3: pengawas3
          }
        };
      }
    };
  }

  async function openCrudModal(row, tableKey) {
    const isEdit = Boolean(row);
    setAddButtonsDisabled(true);

    try {
      let formSpec;
      if (isMatkulTable(tableKey)) {
        if (isEdit) {
          const kode = encodeURIComponent(String(row.idMatkul || '').trim());
          formSpec = buildMatkulForm(row, await portal.apiFetch('/api/admin/mata-kuliah/' + kode + '/penggunaan'));
        } else {
          formSpec = buildMatkulForm();
        }
      } else if (tableKey === 'mata-kuliah-buka') {
        formSpec = buildEditMkbForm(row, await getDosenOptions());
      } else if (tableKey === 'kelas') {
        if (isEdit) {
          formSpec = buildEditKelasForm(row, await getDosenOptions());
        } else {
          const results = await Promise.all([getMatkulOptions(), getDosenOptions()]);
          formSpec = buildBukaForm(results[0], results[1]);
        }
      } else if (tableKey === 'jadwal-kuliah') {
        if (isEdit) {
          // Kelas tidak bisa diganti saat edit, jadi daftar kelas tidak perlu dimuat.
          formSpec = buildKuliahForm(row, [], await getDosenOptions());
        } else {
          const results = await Promise.all([getKelasOptions(state.semester), getDosenOptions()]);
          formSpec = buildKuliahForm(null, results[0], results[1]);
        }
      } else {
        const results = await Promise.all([getMatkulOptions(), getDosenOptions()]);
        formSpec = buildUjianForm(row, results[0], results[1]);
      }

      const alertBox = el('div', 'hidden');
      const form = el('form', 'adm-modal-form');
      form.noValidate = true;
      form.append(alertBox, formSpec.grid);

      const modalTitle = ({
        'mata-kuliah': isEdit ? 'Edit Mata Kuliah' : 'Tambah Mata Kuliah',
        'mata-kuliah-belum': 'Edit Mata Kuliah',
        'mata-kuliah-buka': 'Edit Mata Kuliah Buka'
      })[tableKey] || (tableKey === 'kelas'
        ? (isEdit ? 'Edit Kelas' : 'Buka Mata Kuliah & Kelas')
        : (isEdit ? 'Edit ' : 'Tambah ') + (tableKey === 'jadwal-kuliah' ? 'Jadwal Kuliah' : 'Jadwal Ujian'));

      let saving = false;
      async function submitModal(modal, saveBtn) {
        if (saving) return;
        const parsed = formSpec.collect();
        if (parsed.error) {
          showModalError(alertBox, parsed.error);
          return;
        }
        saving = true;
        saveBtn.disabled = true;
        saveBtn.textContent = 'Menyimpan...';
        alertBox.className = 'hidden';

        try {
          const hasil = await portal.apiFetch(parsed.url, {
            method: parsed.method,
            body: JSON.stringify(parsed.payload)
          });
          modal.close();
          portal.toast('success', formSpec.successMessage ? formSpec.successMessage(hasil) : 'Data Berhasil Disimpan');
          state.cache.matkul = null;
          state.cache.kelasBySemester = {};
          await Promise.all([loadSummary(true), loadAllPanels()]);
        } catch (err) {
          showModalError(alertBox, portal.errorMessage(err));
          saveBtn.disabled = false;
          saveBtn.textContent = 'Simpan';
        } finally {
          saving = false;
        }
      }

      const modal = portal.openModal({
        title: modalTitle,
        body: form,
        wide: true,
        actions: [
          { label: 'Batal', tone: 'neutral' },
          {
            label: 'Simpan',
            tone: 'primary',
            onClick: function (handle, button) {
              submitModal(handle, button);
            }
          }
        ]
      });

      const saveBtn = modal.footer.querySelector('.adm-btn-primary');
      form.addEventListener('submit', function (event) {
        event.preventDefault();
        submitModal(modal, saveBtn);
      });
    } catch (err) {
      portal.toast('danger', portal.errorMessage(err));
    } finally {
      setAddButtonsDisabled(false);
    }
  }

  async function handleDelete(row, tableKey) {
    let confirmConfig;
    let deleteUrl;
    if (tableKey === 'mata-kuliah-belum') {
      const kode = String(row.idMatkul || '').trim();
      const matkulLabel = [kode, row.nama].filter(Boolean).join(' - ');
      // Server tetap menolak (dengan menyebut semesternya) bila mata kuliah ini ternyata sudah dibuka sejak tabel dimuat.
      confirmConfig = {
        title: 'Hapus Mata Kuliah?',
        message: 'Mata kuliah ' + matkulLabel + ' belum pernah dibuka pada semester mana pun dan akan dihapus dari data master. '
          + 'Tindakan ini tidak dapat dibatalkan.',
        confirmLabel: 'Hapus',
        tone: 'danger'
      };
      deleteUrl = '/api/admin/mata-kuliah/' + encodeURIComponent(kode);
    } else if (tableKey === 'mata-kuliah-buka') {
      const matkulLabel = [row.idMatkul, row.namaMatkul].filter(Boolean).join(' - ');
      confirmConfig = {
        title: 'Hapus Mata Kuliah Buka?',
        message: 'Mata kuliah ' + matkulLabel + ' pada ' + formatSemesterLengkap(row.semesterAkademik)
          + ' akan dihapus dari daftar mata kuliah buka. Seluruh kelas yang dibuka pada mata kuliah ini di semester tersebut '
          + 'ikut terhapus, beserta jadwal kuliah, jadwal ujian, peserta kelas, dan kelompok tugas besar di dalamnya. '
          + 'Data mata kuliahnya sendiri tetap tersimpan. Tindakan ini tidak dapat dibatalkan.',
        confirmLabel: 'Hapus Semua',
        tone: 'danger'
      };
      deleteUrl = '/api/admin/mata-kuliah-buka/' + row.idMatkulBuka;
    } else {
      let targetLabel;
      if (tableKey === 'kelas') {
        targetLabel = 'kelas ' + row.idMatkul + ' - ' + row.kodeKelas + ' (' + formatSemesterDisplay(row.semesterAkademik) + ')';
        deleteUrl = '/api/admin/kelas/' + row.idKelas;
      } else if (tableKey === 'jadwal-kuliah') {
        targetLabel = 'jadwal kuliah ' + row.idMatkul + ' Kelas ' + row.kodeKelas + ' (' + formatJamRentang(row.jamMulai, row.jamSelesai) + ')';
        deleteUrl = '/api/admin/jadwal-kuliah/' + row.idKuliah;
      } else {
        targetLabel = 'jadwal ' + row.jenisUjian + ' ' + row.idMatkul + ' (' + row.tanggal + ')';
        deleteUrl = '/api/admin/jadwal-ujian/' + row.idUjian;
      }
      confirmConfig = {
        title: 'Konfirmasi Hapus Data',
        message: 'Apakah Anda yakin ingin menghapus ' + targetLabel + '? Tindakan ini tidak dapat dibatalkan.',
        confirmLabel: 'Hapus',
        tone: 'danger'
      };
    }

    const confirmed = await portal.confirmAction(confirmConfig);
    if (!confirmed) return;

    try {
      await portal.apiFetch(deleteUrl, { method: 'DELETE' });
      portal.toast('success', 'Data berhasil dihapus.');
      state.cache.kelasBySemester = {};
      await Promise.all([loadSummary(true), loadAllPanels()]);
    } catch (err) {
      portal.toast('danger', portal.errorMessage(err));
    }
  }

  function syncSearchClearVisibility(panel) {
    panel.clear.classList.toggle('hidden', !panel.search.value);
  }

  // Menyesuaikan halaman dengan tab aktif: tabel yang tampil, dropdown semester, dan kartu import.
  function applyTabChrome() {
    const tab = activeTab();
    dom.semesterControl.classList.toggle('hidden', tab.usesSemester === false);
    dom.importCard.classList.toggle('hidden', !tab.importJenis);
    dom.manualCard.classList.toggle('hidden', !tab.manual);
    if (tab.manual) {
      dom.manualDesc.textContent = tab.manual.description;
      dom.manualBtnLabel.textContent = tab.manual.button;
    }

    panels.forEach(function (panel, index) {
      const tableKey = tab.tables[index] || null;
      panel.tableKey = tableKey;
      panel.page = 1;
      panel.q = '';
      panel.loadedKey = '';
      panel.search.value = '';
      syncSearchClearVisibility(panel);
      panel.card.classList.toggle('hidden', !tableKey);
      if (!tableKey) return;

      const table = TABLES[tableKey];
      panel.title.textContent = table.tableTitle;
      panel.search.placeholder = table.searchPlaceholder;
      panel.add.classList.toggle('hidden', !table.canAdd);
    });
  }

  function switchTab(tabKey, skipHistory) {
    if (!TABS[tabKey] || state.uploading) return;
    state.tab = tabKey;
    applyTabChrome();

    dom.tabButtons.forEach(function (btn) {
      const active = btn.dataset.tab === tabKey;
      btn.classList.toggle('active', active);
      btn.setAttribute('aria-selected', String(active));
    });

    clearSelectedFile();
    portal.clear(dom.importFeedback);
    toggleSpecPanel(false);
    renderImportMetadata();
    if (!skipHistory) syncTabUrl(tabKey);
    loadAllPanels();
  }

  function wireEvents() {
    dom.tabButtons.forEach(function (btn) {
      btn.addEventListener('click', function () {
        if (btn.dataset.tab !== state.tab) switchTab(btn.dataset.tab);
      });
    });

    dom.semesterSelect.addEventListener('change', function () {
      state.semester = dom.semesterSelect.value;
      panels.forEach(function (panel) { panel.page = 1; });
      state.cache.kelasBySemester = {};
      loadAllPanels();
      if (state.tab === 'jadwal-kuliah') {
        getKelasOptions(state.semester).catch(function () {});
      }
    });

    dom.btnTemplate.addEventListener('click', downloadTemplate);
    dom.btnToggleSpec.addEventListener('click', function () { toggleSpecPanel(); });
    dom.btnRemoveFile.addEventListener('click', clearSelectedFile);
    dom.fileInput.addEventListener('change', function () { selectFile(dom.fileInput.files[0]); });

    ['dragenter', 'dragover'].forEach(function (evtName) {
      dom.dropzone.addEventListener(evtName, function (event) {
        event.preventDefault();
        dom.dropzone.classList.add('is-drag-over');
      });
    });
    ['dragleave', 'drop'].forEach(function (evtName) {
      dom.dropzone.addEventListener(evtName, function () {
        dom.dropzone.classList.remove('is-drag-over');
      });
    });
    dom.dropzone.addEventListener('drop', function (event) {
      event.preventDefault();
      const file = event.dataTransfer && event.dataTransfer.files[0];
      if (file) selectFile(file);
    });

    dom.uploadForm.addEventListener('submit', submitUpload);
    dom.btnManual.addEventListener('click', function () {
      const manual = activeTab().manual;
      if (manual) openCrudModal(null, manual.tableKey);
    });

    panels.forEach(function (panel) {
      panel.add.addEventListener('click', function () { openCrudModal(null, panel.tableKey); });

      const debouncedSearch = portal.debounce(function () {
        panel.q = panel.search.value;
        panel.page = 1;
        loadPanel(panel);
      }, 300);
      panel.search.addEventListener('input', function () {
        syncSearchClearVisibility(panel);
        debouncedSearch();
      });
      panel.clear.addEventListener('click', function () {
        panel.search.value = '';
        syncSearchClearVisibility(panel);
        panel.q = '';
        panel.page = 1;
        panel.search.focus();
        loadPanel(panel);
      });
    });
  }

  async function init() {
    wireEvents();
    const initialTab = resolveTabFromQuery();
    dom.tabButtons.forEach(function (btn) {
      const active = btn.dataset.tab === initialTab;
      btn.classList.toggle('active', active);
      btn.setAttribute('aria-selected', String(active));
    });
    state.tab = initialTab;
    applyTabChrome();

    portal.clearBanner(dom.banner);
    try {
      await Promise.all([loadSummary(false), loadImportMetadata()]);
      renderImportMetadata();
      await loadAllPanels();
    } catch (err) {
      portal.showBanner(dom.banner, 'danger', portal.errorMessage(err), { label: 'Coba Lagi', onClick: init });
    }
  }

  init();
})();
