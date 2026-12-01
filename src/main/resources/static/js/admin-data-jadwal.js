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
      title: '1. Mata Kuliah Buka & Kelas',
      importJenis: 'mata-kuliah-buka',
      masterEndpoint: 'kelas',
      crudPath: '/api/admin/kelas',
      tableTitle: 'Daftar Mata Kuliah Buka & Kelas',
      searchPlaceholder: 'Cari kode/nama mata kuliah, kelas, atau koordinator...'
    },
    'jadwal-kuliah': {
      key: 'jadwal-kuliah',
      title: '2. Jadwal Kuliah Reguler',
      importJenis: 'jadwal-kuliah',
      masterEndpoint: 'jadwal-kuliah',
      crudPath: '/api/admin/jadwal-kuliah',
      tableTitle: 'Daftar Jadwal Kuliah Reguler',
      searchPlaceholder: 'Cari mata kuliah, kelas, dosen pengajar, atau ruangan...'
    },
    'jadwal-ujian': {
      key: 'jadwal-ujian',
      title: '3. Jadwal Ujian (UTS / UAS)',
      importJenis: 'jadwal-ujian',
      masterEndpoint: 'jadwal-ujian',
      crudPath: '/api/admin/jadwal-ujian',
      tableTitle: 'Daftar Jadwal Ujian (UTS / UAS)',
      searchPlaceholder: 'Cari mata kuliah, jenis ujian (UTS/UAS), atau ruangan...'
    }
  };

  const state = {
    tab: 'kelas',
    semester: '',
    kodeSemesterAktif: '',
    q: '',
    page: 1,
    pageSize: 10,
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
    importDesc: document.getElementById('import-tab-desc'),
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
    countBadge: document.getElementById('table-count-badge'),
    btnAddManual: document.getElementById('btn-add-manual'),
    searchInput: document.getElementById('table-search-input'),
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

  async function loadSummary(preserveSelection) {
    const summary = await portal.apiFetch('/api/admin/master-data/ringkasan');
    portal.showSemester(summary.labelSemesterAktif);
    state.kodeSemesterAktif = summary.kodeSemesterAktif || '';

    const options = [];
    const seen = {};
    if (summary.kodeSemesterAktif) {
      seen[summary.kodeSemesterAktif] = true;
      options.push(summary.kodeSemesterAktif);
    }
    (summary.semesterTersedia || []).forEach(function (sem) {
      if (sem && !seen[sem]) {
        seen[sem] = true;
        options.push(sem);
      }
    });

    const previousValue = preserveSelection ? dom.semesterSelect.value : null;
    portal.clear(dom.semesterSelect);
    dom.semesterSelect.add(new Option('Semua Semester', ''));
    options.forEach(function (sem) {
      dom.semesterSelect.add(new Option(sem, sem));
    });

    if (preserveSelection && (previousValue === '' || seen[previousValue])) {
      state.semester = previousValue;
    } else if (!preserveSelection) {
      state.semester = state.kodeSemesterAktif || '';
    } else {
      state.semester = '';
    }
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
    dom.importTitle.textContent = 'Import Excel: ' + (meta ? meta.label : tab.title);
    dom.importDesc.textContent = meta ? meta.deskripsi : 'Unggah berkas Excel (.xlsx) sesuai format template.';
    dom.prereqText.textContent = meta && meta.prasyarat ? meta.prasyarat : 'Tidak ada.';

    portal.clear(dom.specTbody);
    const cols = meta && Array.isArray(meta.kolom) ? meta.kolom : [];
    cols.forEach(function (col) {
      const tr = el('tr');
      const nameTd = el('td');
      nameTd.appendChild(el('code', 'adm-code-pill', col.nama));

      const reqTd = el('td');
      reqTd.appendChild(el('span', 'adm-badge ' + (col.wajib ? 'adm-badge-danger' : 'adm-badge-neutral'),
        col.wajib ? 'Wajib' : 'Opsional'));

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
      renderImportError({ message: 'Format berkas tidak didukung. Gunakan berkas Excel (.xlsx).', errors: [] });
      return;
    }
    if (file.size > MAKS_FILE_BYTES) {
      clearSelectedFile();
      renderImportError({ message: 'Ukuran berkas melebihi batas maksimum 25 MB.', errors: [] });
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

    const msg = el('div', null, (detail && detail.message) || 'Terjadi kesalahan saat memproses berkas Excel.');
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
          'Menampilkan ' + errors.length + ' dari ' + portal.formatAngka(total) + ' kesalahan. Perbaiki berkas lalu unggah ulang.'));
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

  function renderTableHeaders() {
    portal.clear(dom.thead);
    const tr = el('tr');
    const headers = state.tab === 'kelas'
      ? ['Semester', 'Kode MK', 'Nama Mata Kuliah', 'Kelas', 'Koordinator', 'Penanggung Jawab', 'Aksi']
      : (state.tab === 'jadwal-kuliah'
        ? ['Semester', 'Mata Kuliah', 'Kelas', 'Hari & Jam', 'Ruangan', 'Tipe', 'Dosen Pengajar', 'Aksi']
        : ['Semester', 'Mata Kuliah', 'Jenis', 'Tanggal', 'Jam', 'Ruangan', 'Aksi']);

    headers.forEach(function (label, index) {
      const th = el('th', index === headers.length - 1 ? 'adm-table-col-actions' : null, label);
      th.scope = 'col';
      tr.appendChild(th);
    });
    dom.thead.appendChild(tr);
  }

  function buildRowActions(row) {
    const td = el('td', 'adm-table-col-actions');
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

  function renderRowCells(row) {
    const tr = el('tr');
    if (state.tab === 'kelas') {
      const pjText = row.namaPenanggungJawab
        ? row.namaPenanggungJawab
        : (row.nomorIndukPenanggungJawab ? row.nomorIndukPenanggungJawab : 'Mengikuti Koordinator');
      const kodeTd = el('td');
      kodeTd.appendChild(el('code', 'adm-code-pill', displayOrDash(row.idMatkul)));
      const kelasTd = el('td');
      kelasTd.appendChild(el('span', 'adm-badge adm-badge-primary', displayOrDash(row.kodeKelas)));

      tr.append(
        el('td', null, displayOrDash(row.semesterAkademik)),
        kodeTd,
        el('td', null, displayOrDash(row.namaMatkul)),
        kelasTd,
        el('td', null, displayOrDash(row.namaKoordinator || row.nomorIndukKoordinator)),
        el('td', null, pjText),
        buildRowActions(row)
      );
      return tr;
    }

    if (state.tab === 'jadwal-kuliah') {
      const matkulLabel = (row.idMatkul || '') + (row.namaMatkul ? ' - ' + row.namaMatkul : '');
      const kelasTd = el('td');
      kelasTd.appendChild(el('span', 'adm-badge adm-badge-primary', displayOrDash(row.kodeKelas)));
      const hariLabel = (NAMA_HARI[row.hari] || 'Hari ' + row.hari) + ', ' + formatJamRentang(row.jamMulai, row.jamSelesai);
      const tipeTd = el('td');
      tipeTd.appendChild(el('span', 'adm-badge adm-badge-neutral', displayOrDash(row.tipePertemuan)));

      tr.append(
        el('td', null, displayOrDash(row.semesterAkademik)),
        el('td', null, displayOrDash(matkulLabel)),
        kelasTd,
        el('td', null, hariLabel),
        el('td', null, displayOrDash(row.ruangan)),
        tipeTd,
        el('td', null, displayOrDash(row.namaPengajar || row.nomorIndukPengajar)),
        buildRowActions(row)
      );
      return tr;
    }

    const matkulUjian = (row.idMatkul || '') + (row.namaMatkul ? ' - ' + row.namaMatkul : '');
    const jenisTd = el('td');
    const isUas = String(row.jenisUjian || '').toUpperCase() === 'UAS';
    jenisTd.appendChild(el('span', 'adm-badge ' + (isUas ? 'adm-badge-warning' : 'adm-badge-primary'),
      displayOrDash(row.jenisUjian)));

    tr.append(
      el('td', null, displayOrDash(row.semesterAkademik)),
      el('td', null, displayOrDash(matkulUjian)),
      jenisTd,
      el('td', null, displayOrDash(row.tanggal)),
      el('td', null, formatJamRentang(row.jamMulai, row.jamSelesai)),
      el('td', null, displayOrDash(row.ruangan)),
      buildRowActions(row)
    );
    return tr;
  }

  function renderPagination(pageData) {
    portal.clear(dom.pagination);
    const total = Number(pageData.totalBaris || 0);
    const current = Number(pageData.halaman || 1);
    const totalPages = Math.max(1, Number(pageData.totalHalaman || 1));

    dom.pagination.appendChild(
      el('span', 'adm-pagination-info',
        portal.formatAngka(total) + ' data | Halaman ' + current + ' dari ' + totalPages)
    );

    const buttons = el('div', 'adm-pagination-buttons');
    const prevBtn = el('button', 'adm-btn adm-btn-neutral adm-btn-sm');
    prevBtn.type = 'button';
    prevBtn.disabled = current <= 1;
    prevBtn.append(portal.icon('chevronLeft'), el('span', null, 'Sebelumnya'));
    prevBtn.addEventListener('click', function () {
      state.page = current - 1;
      loadTable();
    });

    const pageLabel = el('span', 'adm-pagination-info', 'Halaman ' + current + ' dari ' + totalPages);

    const nextBtn = el('button', 'adm-btn adm-btn-neutral adm-btn-sm');
    nextBtn.type = 'button';
    nextBtn.disabled = current >= totalPages;
    nextBtn.append(el('span', null, 'Berikutnya'), portal.icon('chevronRight'));
    nextBtn.addEventListener('click', function () {
      state.page = current + 1;
      loadTable();
    });

    buttons.append(prevBtn, pageLabel, nextBtn);
    dom.pagination.appendChild(buttons);
  }

  async function loadTable() {
    const token = ++state.loadToken;
    const tab = activeTab();
    renderTableHeaders();
    const colSpan = dom.thead.querySelectorAll('th').length || 1;

    portal.clear(dom.tbody);
    const loadingRow = el('tr');
    const loadingTd = el('td', 'adm-table-empty', 'Memuat data...');
    loadingTd.colSpan = colSpan;
    loadingRow.appendChild(loadingTd);
    dom.tbody.appendChild(loadingRow);

    const params = new URLSearchParams({
      halaman: String(state.page),
      ukuran: String(state.pageSize)
    });
    if (state.semester) params.set('semester', state.semester);
    if (state.q.trim()) params.set('q', state.q.trim());

    try {
      const data = await portal.apiFetch('/api/admin/master-data/' + tab.masterEndpoint + '?' + params.toString());
      if (token !== state.loadToken) return;

      dom.countBadge.textContent = portal.formatAngka(data.totalBaris) + ' data';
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
      renderPagination(data);
    } catch (err) {
      if (token !== state.loadToken) return;
      dom.countBadge.textContent = '0 data';
      portal.clear(dom.tbody);
      const errRow = el('tr');
      const errTd = el('td', 'adm-table-empty text-danger', portal.errorMessage(err));
      errTd.colSpan = colSpan;
      errRow.appendChild(errTd);
      dom.tbody.appendChild(errRow);
      portal.clear(dom.pagination);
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
    const defaultSem = isEdit ? (row.semesterAkademik || '') : (state.semester || state.kodeSemesterAktif || '');
    const dosenOpts = dosenList.map(function (d) {
      return { value: d.nomorIndukDosen, label: d.nomorIndukDosen + ' - ' + d.nama };
    });
    const matkulOpts = matkulList.map(function (m) {
      return { value: m.idMatkul, label: m.idMatkul + ' - ' + m.nama };
    });

    const semInput = createInput('fld-kelas-semester', 'text', defaultSem, {
      maxlength: 5,
      placeholder: 'Contoh: 26271',
      disabled: isEdit
    });
    const matkulSelect = createSelect('fld-kelas-matkul', matkulOpts, isEdit ? row.idMatkul : '', '-- Pilih Mata Kuliah --');
    if (isEdit) matkulSelect.disabled = true;

    const koorSelect = createSelect('fld-kelas-koordinator', dosenOpts,
      isEdit ? row.nomorIndukKoordinator : '', '-- Pilih Dosen Koordinator --');
    const kodeKelasInput = createInput('fld-kelas-kode', 'text', isEdit ? row.kodeKelas : '', {
      maxlength: 5,
      placeholder: 'Contoh: A'
    });
    const pjSelect = createSelect('fld-kelas-pj', dosenOpts,
      isEdit ? (row.nomorIndukPenanggungJawab || '') : '', '-- Sama dengan Koordinator / Opsional --');

    const grid = el('div', 'adm-form-grid');
    grid.append(
      createFieldGroup('Semester Akademik', semInput, { required: !isEdit, hint: 'Format 5 digit, mis. 26271' }),
      createFieldGroup('Kode Kelas', kodeKelasInput, { required: true, hint: 'Maksimal 5 karakter huruf/angka' }),
      createFieldGroup('Mata Kuliah', matkulSelect, { required: !isEdit, full: true }),
      createFieldGroup('Dosen Koordinator', koorSelect, { required: true, full: true }),
      createFieldGroup('Penanggung Jawab Kelas', pjSelect, { full: true })
    );

    return {
      grid: grid,
      collect: function () {
        const semester = semInput.value.trim();
        const idMatkul = matkulSelect.value;
        const koordinator = koorSelect.value;
        const kodeKelas = kodeKelasInput.value.trim().toUpperCase();
        if (!isEdit && !/^\d{5}$/.test(semester)) {
          return { error: 'Semester akademik wajib 5 digit angka (contoh: 26271).' };
        }
        if (!isEdit && !idMatkul) return { error: 'Mata kuliah wajib dipilih.' };
        if (!koordinator) return { error: 'Dosen koordinator wajib dipilih.' };
        if (!kodeKelas) return { error: 'Kode kelas wajib diisi.' };
        return {
          url: isEdit ? '/api/admin/kelas/' + row.idKelas : '/api/admin/kelas',
          method: isEdit ? 'PUT' : 'POST',
          payload: {
            semesterAkademik: semester,
            idMatkul: idMatkul,
            nomorIndukKoordinator: koordinator,
            kodeKelas: kodeKelas,
            nomorIndukPenanggungJawab: pjSelect.value || null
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
        label: k.semesterAkademik + ' | ' + k.idMatkul + ' - ' + k.namaMatkul + ' (Kelas ' + k.kodeKelas + ')'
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

  function buildUjianForm(row, matkulList) {
    const isEdit = Boolean(row);
    const defaultSem = isEdit ? (row.semesterAkademik || '') : (state.semester || state.kodeSemesterAktif || '');
    const matkulOpts = matkulList.map(function (m) {
      return { value: m.idMatkul, label: m.idMatkul + ' - ' + m.nama };
    });

    const semInput = createInput('fld-ujian-semester', 'text', defaultSem, {
      maxlength: 5,
      placeholder: 'Contoh: 26271'
    });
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

    const grid = el('div', 'adm-form-grid');
    grid.append(
      createFieldGroup('Semester Akademik', semInput, { required: true, hint: 'Mata kuliah harus sudah dibuka di semester ini' }),
      createFieldGroup('Jenis Ujian', jenisSelect, { required: true }),
      createFieldGroup('Mata Kuliah', matkulSelect, { required: true, full: true }),
      createFieldGroup('Tanggal Ujian', tanggalInput, { required: true }),
      createFieldGroup('Ruangan', ruanganInput, { required: true }),
      createFieldGroup('Jam Mulai', jamMulaiInput, { required: true }),
      createFieldGroup('Jam Selesai', jamSelesaiInput, { required: true })
    );

    return {
      grid: grid,
      collect: function () {
        const semester = semInput.value.trim();
        const idMatkul = matkulSelect.value;
        const jenis = jenisSelect.value;
        const tanggal = tanggalInput.value;
        const jamMulai = jamMulaiInput.value;
        const jamSelesai = jamSelesaiInput.value;
        const ruangan = ruanganInput.value.trim();
        if (!/^\d{5}$/.test(semester)) return { error: 'Semester akademik wajib 5 digit angka (contoh: 26271).' };
        if (!idMatkul) return { error: 'Mata kuliah wajib dipilih.' };
        if (!tanggal) return { error: 'Tanggal ujian wajib diisi.' };
        if (!jamMulai || !jamSelesai) return { error: 'Jam mulai dan jam selesai wajib diisi.' };
        if (jamSelesai <= jamMulai) return { error: 'Jam selesai harus setelah jam mulai.' };
        if (!ruangan) return { error: 'Ruangan wajib diisi.' };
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
            ruangan: ruangan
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
        const matkulList = await getMatkulOptions();
        formSpec = buildUjianForm(row, matkulList);
      }

      const alertBox = el('div', 'hidden');
      const form = el('form', 'adm-modal-form');
      form.noValidate = true;
      form.append(alertBox, formSpec.grid);

      const modalTitle = (isEdit ? 'Edit ' : 'Tambah ')
        + (state.tab === 'kelas' ? 'Kelas' : (state.tab === 'jadwal-kuliah' ? 'Jadwal Kuliah' : 'Jadwal Ujian'));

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
      targetLabel = 'kelas ' + row.idMatkul + ' - ' + row.kodeKelas + ' (' + row.semesterAkademik + ')';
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

  function switchTab(tabKey, skipHistory) {
    if (!TABS[tabKey] || state.uploading) return;
    state.tab = tabKey;
    state.q = '';
    state.page = 1;
    dom.searchInput.value = '';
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
      loadTable();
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
    dom.searchInput.addEventListener('input', portal.debounce(function () {
      state.q = dom.searchInput.value;
      state.page = 1;
      loadTable();
    }, 300));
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
