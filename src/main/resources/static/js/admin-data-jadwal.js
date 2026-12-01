// admin-data-jadwal.js - 3-step swimlane Excel import and manual CRUD for Kelas, Jadwal Kuliah, and Jadwal Ujian.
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

  const TABS = {
    kelas: {
      key: 'kelas',
      title: 'Mata Kuliah & Kelas',
      importLabel: 'Mata Kuliah & Kelas',
      importJenis: 'mata-kuliah-buka',
      masterEndpoint: 'kelas',
      crudPath: '/api/admin/kelas',
      tableTitle: 'Daftar Mata Kuliah & Kelas',
      searchPlaceholder: 'Cari kode, mata kuliah, kelas, atau dosen...'
    },
    'jadwal-kuliah': {
      key: 'jadwal-kuliah',
      title: 'Jadwal Kuliah Reguler',
      importJenis: 'jadwal-kuliah',
      masterEndpoint: 'jadwal-kuliah',
      crudPath: '/api/admin/jadwal-kuliah',
      tableTitle: 'Daftar Jadwal Kuliah Reguler',
      searchPlaceholder: 'Cari mata kuliah, kelas, dosen, atau ruangan...'
    },
    'jadwal-ujian': {
      key: 'jadwal-ujian',
      title: 'Jadwal Ujian (UTS / UAS)',
      importJenis: 'jadwal-ujian',
      masterEndpoint: 'jadwal-ujian',
      crudPath: '/api/admin/jadwal-ujian',
      tableTitle: 'Daftar Jadwal Ujian (UTS / UAS)',
      searchPlaceholder: 'Cari mata kuliah, jenis ujian, ruangan, atau dosen pengawas...'
    }
  };

  const state = {
    tab: 'kelas',
    loadedTab: '',
    semester: '',
    kodeSemesterAktif: '',
    semesterOptions: [],
    q: '',
    page: 1,
    pageSize: 4,
    jenisMap: {},
    file: null,
    uploading: false,
    specOpen: false,
    loadToken: 0,
    cache: { matkul: null, dosen: null, kelasBySemester: {} }
  };

  const dom = {
    banner: document.getElementById('page-banner'),
    semesterSelect: document.getElementById('filter-semester'),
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
    importFeedback: document.getElementById('import-feedback'),
    tableTitle: document.getElementById('table-title'),
    btnAddManual: document.getElementById('btn-add-manual'),
    searchInput: document.getElementById('table-search-input'),
    btnClearSearch: document.getElementById('btn-clear-search'),
    thead: document.getElementById('data-table-head'),
    tbody: document.getElementById('data-table-body'),
    pagination: document.getElementById('table-pagination')
  };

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
      .sort(function (a, b) { return b.label.localeCompare(a.label); });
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
    const preferredCode = preserveSelection && previousValue ? previousValue : state.kodeSemesterAktif;
    const filterOpts = deduplicateSemesterOptions(rawCodes, preferredCode);

    portal.clear(dom.semesterSelect);
    filterOpts.forEach(function (opt) {
      dom.semesterSelect.add(new Option(opt.label, opt.value));
    });

    const visibleValues = {};
    filterOpts.forEach(function (opt) { visibleValues[opt.value] = true; });
    const defaultSemester = visibleValues[state.kodeSemesterAktif]
      ? state.kodeSemesterAktif
      : (filterOpts[0] ? filterOpts[0].value : '');
    state.semester = (preserveSelection && previousValue && visibleValues[previousValue])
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
    const meta = state.jenisMap[tab.importJenis];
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
      state.page = 1;
      await Promise.all([loadSummary(true), loadTable()]);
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
    kelas: [
      { label: 'Semester', align: 'adm-col-center adm-nowrap' },
      { label: 'Kode MK', align: 'adm-col-center' },
      { label: 'Nama Mata Kuliah', align: null },
      { label: 'SKS', align: 'adm-col-center' },
      { label: 'Kelas', align: 'adm-col-center' },
      { label: 'Dosen', align: null },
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

  function renderTableHeaders() {
    portal.clear(dom.thead);
    const tr = el('tr');
    (TABLE_COLUMNS[state.tab] || []).forEach(function (col) {
      const th = el('th', col.align, col.label);
      th.scope = 'col';
      tr.appendChild(th);
    });
    dom.thead.appendChild(tr);
  }

  function buildRowActions(row) {
    const td = el('td', 'adm-col-actions');
    const group = el('div', 'adm-row-actions');

    const editBtn = el('button', 'adm-action-btn');
    editBtn.type = 'button';
    editBtn.append(portal.icon('edit'), el('span', null, 'Edit'));
    editBtn.addEventListener('click', function () { openCrudModal(row); });

    const delBtn = el('button', 'adm-action-btn adm-action-btn-danger');
    delBtn.type = 'button';
    delBtn.append(portal.icon('trash'), el('span', null, 'Hapus'));
    delBtn.addEventListener('click', function () { handleDelete(row); });

    group.append(editBtn, delBtn);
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

  function renderRowCells(row) {
    const tr = el('tr');
    if (state.tab === 'kelas') {
      const kodeTd = el('td', 'adm-col-center');
      kodeTd.appendChild(el('span', 'admin-cell-kode', displayOrDash(row.idMatkul)));
      const kelasTd = el('td', 'adm-col-center');
      kelasTd.appendChild(el('span', 'admin-cell-kelas', displayOrDash(row.kodeKelas)));

      tr.append(
        el('td', 'adm-col-center adm-nowrap', formatSemesterDisplay(row.semesterAkademik)),
        kodeTd,
        el('td', null, displayOrDash(row.namaMatkul)),
        el('td', 'adm-col-center', displayOrDash(row.sks)),
        kelasTd,
        el('td', null, displayOrDash(row.namaKoordinator || row.nomorIndukKoordinator)),
        buildRowActions(row)
      );
      return tr;
    }

    const matkulLabel = displayOrDash(String(row.namaMatkul || '').trim() || row.idMatkul);

    if (state.tab === 'jadwal-kuliah') {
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
        buildRowActions(row)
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
      buildRowActions(row)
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

  function renderPagination(pageData) {
    portal.clear(dom.pagination);
    const current = Number(pageData.halaman || 1);
    const totalPages = Math.max(1, Number(pageData.totalHalaman || 1));

    if (totalPages <= 1) {
      dom.pagination.hidden = true;
      return;
    }
    dom.pagination.hidden = false;

    const controls = el('div', 'adm-pagination-controls');
    const prevBtn = el('button', 'adm-page-btn');
    prevBtn.type = 'button';
    prevBtn.disabled = current <= 1;
    prevBtn.append(portal.icon('chevronLeft'), el('span', null, 'Sebelumnya'));
    prevBtn.addEventListener('click', function () {
      state.page = current - 1;
      loadTable();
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
          state.page = item;
          loadTable();
        });
      }
      controls.appendChild(pageBtn);
    });

    const nextBtn = el('button', 'adm-page-btn');
    nextBtn.type = 'button';
    nextBtn.disabled = current >= totalPages;
    nextBtn.append(el('span', null, 'Berikutnya'), portal.icon('chevronRight'));
    nextBtn.addEventListener('click', function () {
      state.page = current + 1;
      loadTable();
    });
    controls.appendChild(nextBtn);

    dom.pagination.appendChild(controls);
  }

  async function loadTable() {
    const token = ++state.loadToken;
    const tab = activeTab();
    renderTableHeaders();
    const colSpan = dom.thead.querySelectorAll('th').length || 1;
    const keepExistingRows = state.loadedTab === tab.key
      && dom.tbody.children.length > 0
      && !dom.tbody.querySelector('.adm-table-empty');

    if (keepExistingRows) {
      dom.tbody.classList.add('is-loading');
    } else {
      dom.tbody.classList.remove('is-loading');
      portal.clear(dom.tbody);
      const loadingRow = el('tr');
      const loadingTd = el('td', 'adm-table-empty', 'Memuat data...');
      loadingTd.colSpan = colSpan;
      loadingRow.appendChild(loadingTd);
      dom.tbody.appendChild(loadingRow);
    }

    const params = new URLSearchParams({
      halaman: String(state.page),
      ukuran: String(state.pageSize)
    });
    if (state.semester) params.set('semester', state.semester);
    if (state.q.trim()) params.set('q', state.q.trim());

    try {
      const data = await portal.apiFetch('/api/admin/master-data/' + tab.masterEndpoint + '?' + params.toString());
      if (token !== state.loadToken) return;

      const totalPages = Math.max(1, Number(data.totalHalaman || 1));
      if (state.page > totalPages && (!data.baris || !data.baris.length)) {
        state.page = totalPages;
        return loadTable();
      }

      dom.tbody.classList.remove('is-loading');
      portal.clear(dom.tbody);
      if (!data.baris || !data.baris.length) {
        const emptyRow = el('tr');
        const emptyTd = el('td', 'adm-table-empty',
          'Belum ada data untuk filter saat ini. Gunakan Import Excel atau tombol Tambah Manual.');
        emptyTd.colSpan = colSpan;
        emptyRow.appendChild(emptyTd);
        dom.tbody.appendChild(emptyRow);
      } else {
        data.baris.forEach(function (row) {
          dom.tbody.appendChild(renderRowCells(row));
        });
      }
      state.loadedTab = tab.key;
      renderPagination(data);
    } catch (err) {
      if (token !== state.loadToken) return;
      dom.tbody.classList.remove('is-loading');
      portal.clear(dom.tbody);
      const errRow = el('tr');
      const errTd = el('td', 'adm-table-empty text-danger', portal.errorMessage(err));
      errTd.colSpan = colSpan;
      errRow.appendChild(errTd);
      dom.tbody.appendChild(errRow);
      portal.clear(dom.pagination);
      dom.pagination.hidden = true;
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
    label.htmlFor = inputEl.id;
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

  function buildKelasForm(row, matkulList, dosenList) {
    const isEdit = Boolean(row);
    const semesterOpts = buildModalSemesterOptions(isEdit ? row.semesterAkademik : '', true);
    const defaultSem = isEdit
      ? (row.semesterAkademik || '')
      : (state.semester || state.kodeSemesterAktif || (semesterOpts[0] ? semesterOpts[0].value : ''));
    const dosenOpts = dosenList.map(function (d) {
      return { value: d.nomorIndukDosen, label: d.nomorIndukDosen + ' - ' + d.nama };
    });

    const semSelect = createSelect('fld-kelas-semester', semesterOpts, defaultSem, 'Pilih Semester');
    if (isEdit) semSelect.disabled = true;

    const kodeMkInput = createInput('fld-kelas-id-matkul', 'text', isEdit ? row.idMatkul : '', {
      maxlength: 10,
      placeholder: 'Contoh: IF2110'
    });
    if (isEdit) kodeMkInput.disabled = true;

    const sksInput = createInput('fld-kelas-sks', 'number',
      isEdit && row.sks !== undefined && row.sks !== null ? row.sks : '', {
        min: 1,
        max: 24,
        placeholder: '1 - 24'
      });

    const namaMkInput = createInput('fld-kelas-nama-matkul', 'text', isEdit ? row.namaMatkul : '', {
      maxlength: 100,
      placeholder: 'Contoh: Algoritma dan Struktur Data'
    });

    const koorSelect = createSelect('fld-kelas-koordinator', dosenOpts,
      isEdit ? row.nomorIndukKoordinator : '', 'Pilih Dosen');
    const kodeKelasInput = createInput('fld-kelas-kode', 'text', isEdit ? row.kodeKelas : '', {
      maxlength: 5,
      placeholder: 'Contoh: A'
    });

    const grid = el('div', 'adm-form-grid');
    if (!isEdit) {
      const matkulById = {};
      const matkulOpts = matkulList.map(function (m) {
        matkulById[m.idMatkul] = m;
        return { value: m.idMatkul, label: m.idMatkul + ' - ' + m.nama + ' (' + m.sks + ' SKS)' };
      });
      const matkulSelect = createSelect('fld-kelas-matkul', matkulOpts, '', '-- Tambah Mata Kuliah Baru --');
      matkulSelect.addEventListener('change', function () {
        const picked = matkulById[matkulSelect.value];
        kodeMkInput.value = picked ? picked.idMatkul : '';
        namaMkInput.value = picked ? (picked.nama || '') : '';
        sksInput.value = picked && picked.sks !== undefined ? String(picked.sks) : '';
      });
      kodeMkInput.addEventListener('input', function () {
        if (matkulSelect.value !== kodeMkInput.value.trim().toUpperCase()) {
          matkulSelect.value = '';
        }
      });
      grid.appendChild(createFieldGroup('Pilih Mata Kuliah Terdaftar', matkulSelect, {
        full: true,
        hint: 'Pilih mata kuliah yang sudah ada, atau kosongkan untuk mendaftarkan mata kuliah baru di bawah.'
      }));
    }

    grid.append(
      createFieldGroup('Semester Akademik', semSelect, { required: !isEdit }),
      createFieldGroup('Kode Kelas', kodeKelasInput, { required: true, hint: 'Maksimal 5 karakter huruf/angka' }),
      createFieldGroup('Kode MK', kodeMkInput, {
        required: !isEdit,
        hint: isEdit ? 'Kode mata kuliah tidak dapat diubah.' : 'Maksimal 10 karakter (huruf, angka, titik, atau strip).'
      }),
      createFieldGroup('SKS', sksInput, { required: true, hint: 'Bilangan bulat 1 sampai 24.' }),
      createFieldGroup('Nama Mata Kuliah', namaMkInput, { required: true, full: true }),
      createFieldGroup('Dosen', koorSelect, { required: true, full: true })
    );

    return {
      grid: grid,
      collect: function () {
        const semester = semSelect.value.trim();
        const idMatkul = (isEdit ? String(row.idMatkul || '') : kodeMkInput.value).trim().toUpperCase();
        const namaMatkul = namaMkInput.value.trim();
        const sks = Number(sksInput.value);
        const koordinator = koorSelect.value;
        const kodeKelas = kodeKelasInput.value.trim().toUpperCase();

        if (!isEdit && !semester) return { error: 'Semester akademik wajib dipilih.' };
        if (!isEdit && (!idMatkul || idMatkul.length > 10 || !/^[A-Z0-9][A-Z0-9._-]*$/.test(idMatkul))) {
          return { error: 'Kode mata kuliah wajib diisi (maks. 10 karakter huruf, angka, titik, atau strip).' };
        }
        if (!namaMatkul) return { error: 'Nama mata kuliah wajib diisi.' };
        if (namaMatkul.length > 100) return { error: 'Nama mata kuliah maksimal 100 karakter.' };
        if (!Number.isInteger(sks) || sks < 1 || sks > 24) {
          return { error: 'Jumlah SKS harus bilangan bulat antara 1 sampai 24.' };
        }
        if (!koordinator) return { error: 'Dosen wajib dipilih.' };
        if (!kodeKelas || !/^[A-Z0-9]{1,5}$/.test(kodeKelas)) {
          return { error: 'Kode kelas wajib diisi (1 sampai 5 karakter huruf atau angka).' };
        }

        return {
          url: isEdit ? '/api/admin/kelas/' + row.idKelas : '/api/admin/kelas',
          method: isEdit ? 'PUT' : 'POST',
          payload: {
            semesterAkademik: semester,
            idMatkul: idMatkul,
            namaMatkul: namaMatkul,
            sks: sks,
            nomorIndukKoordinator: koordinator,
            kodeKelas: kodeKelas,
            nomorIndukPenanggungJawab: null
          }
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

    const kelasSelect = createSelect('fld-kuliah-kelas', kelasOpts, isEdit ? String(row.idKelas) : '', '-- Pilih Kelas --');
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
      createFieldGroup('Kelas', kelasSelect, { required: true, full: true }),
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
        const idKelas = Number(kelasSelect.value);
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

  async function openCrudModal(row) {
    const isEdit = Boolean(row);
    dom.btnAddManual.disabled = true;

    try {
      let formSpec;
      if (state.tab === 'kelas') {
        const results = await Promise.all([getMatkulOptions(), getDosenOptions()]);
        formSpec = buildKelasForm(row, results[0], results[1]);
      } else if (state.tab === 'jadwal-kuliah') {
        const targetSemester = isEdit ? (row.semesterAkademik || state.semester) : state.semester;
        const results = await Promise.all([getKelasOptions(targetSemester), getDosenOptions()]);
        formSpec = buildKuliahForm(row, results[0], results[1]);
      } else {
        const results = await Promise.all([getMatkulOptions(), getDosenOptions()]);
        formSpec = buildUjianForm(row, results[0], results[1]);
      }

      const alertBox = el('div', 'hidden');
      const form = el('form', 'adm-modal-form');
      form.noValidate = true;
      form.append(alertBox, formSpec.grid);

      const modalTitle = (isEdit ? 'Edit ' : 'Tambah ')
        + (state.tab === 'kelas' ? 'Mata Kuliah & Kelas' : (state.tab === 'jadwal-kuliah' ? 'Jadwal Kuliah' : 'Jadwal Ujian'));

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
          await portal.apiFetch(parsed.url, {
            method: parsed.method,
            body: JSON.stringify(parsed.payload)
          });
          modal.close();
          portal.toast('success', 'Data Berhasil Disimpan');
          state.cache.matkul = null;
          state.cache.kelasBySemester = {};
          await Promise.all([loadSummary(true), loadTable()]);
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
      dom.btnAddManual.disabled = false;
    }
  }

  async function handleDelete(row) {
    let targetLabel;
    let deleteUrl;
    if (state.tab === 'kelas') {
      targetLabel = 'kelas ' + row.idMatkul + ' - ' + row.kodeKelas + ' (' + formatSemesterDisplay(row.semesterAkademik) + ')';
      deleteUrl = '/api/admin/kelas/' + row.idKelas;
    } else if (state.tab === 'jadwal-kuliah') {
      targetLabel = 'jadwal kuliah ' + row.idMatkul + ' Kelas ' + row.kodeKelas + ' (' + formatJamRentang(row.jamMulai, row.jamSelesai) + ')';
      deleteUrl = '/api/admin/jadwal-kuliah/' + row.idKuliah;
    } else {
      targetLabel = 'jadwal ' + row.jenisUjian + ' ' + row.idMatkul + ' (' + row.tanggal + ')';
      deleteUrl = '/api/admin/jadwal-ujian/' + row.idUjian;
    }

    const confirmed = await portal.confirmAction({
      title: 'Konfirmasi Hapus Data',
      message: 'Apakah Anda yakin ingin menghapus ' + targetLabel + '? Tindakan ini tidak dapat dibatalkan.',
      confirmLabel: 'Hapus',
      tone: 'danger'
    });
    if (!confirmed) return;

    try {
      await portal.apiFetch(deleteUrl, { method: 'DELETE' });
      portal.toast('success', 'Data berhasil dihapus.');
      state.cache.kelasBySemester = {};
      await Promise.all([loadSummary(true), loadTable()]);
    } catch (err) {
      portal.toast('danger', portal.errorMessage(err));
    }
  }

  function syncSearchClearVisibility() {
    dom.btnClearSearch.classList.toggle('hidden', !dom.searchInput.value);
  }

  function switchTab(tabKey, skipHistory) {
    if (!TABS[tabKey] || state.uploading) return;
    state.tab = tabKey;
    state.q = '';
    state.page = 1;
    dom.searchInput.value = '';
    syncSearchClearVisibility();
    dom.searchInput.placeholder = activeTab().searchPlaceholder;
    dom.tableTitle.textContent = activeTab().tableTitle;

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
    loadTable();
  }

  function wireEvents() {
    dom.tabButtons.forEach(function (btn) {
      btn.addEventListener('click', function () {
        if (btn.dataset.tab !== state.tab) switchTab(btn.dataset.tab);
      });
    });

    dom.semesterSelect.addEventListener('change', function () {
      state.semester = dom.semesterSelect.value;
      state.page = 1;
      state.cache.kelasBySemester = {};
      loadTable();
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
    dom.btnAddManual.addEventListener('click', function () { openCrudModal(null); });
    const debouncedSearch = portal.debounce(function () {
      state.q = dom.searchInput.value;
      state.page = 1;
      loadTable();
    }, 300);
    dom.searchInput.addEventListener('input', function () {
      syncSearchClearVisibility();
      debouncedSearch();
    });
    dom.btnClearSearch.addEventListener('click', function () {
      dom.searchInput.value = '';
      syncSearchClearVisibility();
      state.q = '';
      state.page = 1;
      dom.searchInput.focus();
      loadTable();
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
    dom.searchInput.placeholder = activeTab().searchPlaceholder;
    dom.tableTitle.textContent = activeTab().tableTitle;

    portal.clearBanner(dom.banner);
    try {
      await Promise.all([loadSummary(false), loadImportMetadata()]);
      renderImportMetadata();
      await loadTable();
    } catch (err) {
      portal.showBanner(dom.banner, 'danger', portal.errorMessage(err), { label: 'Coba Lagi', onClick: init });
    }
  }

  init();
})();
