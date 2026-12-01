(function () {
  'use strict';

  const portal = window.AdminPortal;
  const el = portal.el;
  const MAKS_FILE_BYTES = 25 * 1024 * 1024;
  const PAGE_SIZE = 4;

  const ROLE_BADGE_CLASS = {
    ADMIN: 'adm-badge-primary',
    DOSEN: 'adm-badge-warning',
    MAHASISWA: 'adm-badge-neutral'
  };

  const TABS = {
    dosen: {
      key: 'dosen',
      pillLabel: 'Dosen',
      importJenis: 'dosen',
      importTitle: 'Import Excel: Data Dosen',
      tableTitle: 'Daftar Dosen',
      masterEndpoint: 'dosen',
      crudPath: '/api/admin/dosen',
      searchPlaceholder: 'Cari NIDN, nama dosen, atau email...',
      personConfig: {
        entityLabel: 'Dosen',
        idField: 'nomorIndukDosen',
        idLabel: 'Nomor Induk Dosen (NIDN)',
        idPlaceholder: 'Contoh: 1975031501',
        namePlaceholder: 'Contoh: Dr. Budi Santoso',
        emailPlaceholder: 'Contoh: budi.santoso@unpar.ac.id'
      },
      columns: [
        { label: 'NIDN', align: null },
        { label: 'Nama Dosen', align: null },
        { label: 'Email', align: null },
        { label: 'Status Akun', align: 'adm-col-center' },
        { label: 'Aksi', align: 'adm-col-actions' }
      ]
    },
    mahasiswa: {
      key: 'mahasiswa',
      pillLabel: 'Mahasiswa',
      importJenis: 'mahasiswa',
      importTitle: 'Import Excel: Data Mahasiswa',
      tableTitle: 'Daftar Mahasiswa',
      masterEndpoint: 'mahasiswa',
      crudPath: '/api/admin/mahasiswa',
      searchPlaceholder: 'Cari NPM, nama mahasiswa, atau email...',
      personConfig: {
        entityLabel: 'Mahasiswa',
        idField: 'npm',
        idLabel: 'NPM',
        idPlaceholder: 'Contoh: 6182101033',
        namePlaceholder: 'Contoh: Andrea Puspita Sari',
        emailPlaceholder: 'Contoh: 6182101033@student.unpar.ac.id'
      },
      columns: [
        { label: 'NPM', align: null },
        { label: 'Nama Mahasiswa', align: null },
        { label: 'Email', align: null },
        { label: 'Status Akun', align: 'adm-col-center' },
        { label: 'Aksi', align: 'adm-col-actions' }
      ]
    },
    akun: {
      key: 'akun',
      pillLabel: 'Status Akun',
      importJenis: null,
      tableTitle: 'Daftar Status Akun Pengguna',
      searchPlaceholder: 'Cari email, nama pemilik, atau NIDN / NPM...',
      columns: [
        { label: 'Email', align: null },
        { label: 'Nama Pemilik', align: null },
        { label: 'Nomor Induk / NPM', align: null },
        { label: 'Role', align: 'adm-col-center' },
        { label: 'Status', align: 'adm-col-center' },
        { label: 'Aksi', align: 'adm-col-actions' }
      ]
    }
  };

  const state = {
    tab: null,
    loadedTab: '',
    q: '',
    akunRole: '',
    akunStatus: '',
    page: 1,
    pageSize: PAGE_SIZE,
    jenisMap: {},
    file: null,
    uploading: false,
    specOpen: false,
    loadToken: 0
  };

  const dom = {
    banner: document.getElementById('page-banner'),
    hubView: document.getElementById('hub-view'),
    detailView: document.getElementById('detail-view'),
    hubCards: document.querySelectorAll('[data-hub-tab]'),
    btnBackHub: document.getElementById('btn-back-hub'),
    pillTabs: document.querySelectorAll('[data-tab]'),
    importSection: document.getElementById('import-section'),
    importTitle: document.getElementById('import-tab-title'),
    prereqBox: document.getElementById('import-prereq-box'),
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
    searchInput: document.getElementById('table-search-input'),
    btnClearSearch: document.getElementById('btn-clear-search'),
    akunFilters: document.getElementById('akun-filters'),
    akunFilterRole: document.getElementById('akun-filter-role'),
    akunFilterStatus: document.getElementById('akun-filter-status'),
    btnAddManual: document.getElementById('btn-add-manual'),
    thead: document.getElementById('data-table-head'),
    tbody: document.getElementById('data-table-body'),
    pagination: document.getElementById('table-pagination')
  };

  function activeTab() {
    return state.tab ? TABS[state.tab] : null;
  }

  function displayOrDash(value) {
    return value === null || value === undefined || value === '' ? '-' : String(value);
  }

  function resolveTabFromQuery() {
    const raw = new URLSearchParams(window.location.search).get('tab');
    return raw && TABS[raw] ? raw : null;
  }

  function syncTabUrl(tabKey) {
    const url = new URL(window.location.href);
    if (tabKey) url.searchParams.set('tab', tabKey);
    else url.searchParams.delete('tab');
    window.history.replaceState(null, '', url.pathname + url.search + url.hash);
  }

  async function loadActiveSemester() {
    const summary = await portal.apiFetch('/api/admin/master-data/ringkasan');
    const semText = summary.kodeSemesterAktif
      ? 'Semester ' + portal.formatSemesterLabel(summary.kodeSemesterAktif)
      : null;
    portal.showSemester(semText);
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
    if (!tab || !tab.importJenis) return;
    const meta = state.jenisMap[tab.importJenis];
    dom.importTitle.textContent = tab.importTitle;

    const prereq = meta && meta.prasyarat ? String(meta.prasyarat).trim() : '';
    const hasPrereq = Boolean(prereq) && prereq !== 'Tidak ada.';
    dom.prereqBox.classList.toggle('hidden', !hasPrereq);
    dom.prereqText.textContent = hasPrereq ? prereq : '';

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
        colTd.appendChild(el('span', item.kolom ? 'adm-spec-col-name' : null, item.kolom || '-'));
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
    if (!tab || !tab.importJenis) return;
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
    const tab = activeTab();
    if (!tab || !tab.importJenis || !state.file || state.uploading) return;

    state.uploading = true;
    dom.btnUploadSubmit.disabled = true;
    dom.btnUploadSubmit.textContent = 'Memproses...';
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
      state.page = 1;
      await loadTable();
    } catch (err) {
      renderImportError(err.detail || { message: portal.errorMessage(err), errors: [] });
      portal.toast('danger', portal.errorMessage(err));
      dom.btnUploadSubmit.disabled = !state.file;
    } finally {
      state.uploading = false;
      dom.btnUploadSubmit.textContent = 'Unggah & Simpan';
    }
  }

  function statusBadgeCell(aktif, centered) {
    const td = el('td', centered ? 'adm-col-center' : null);
    td.appendChild(el('span', 'adm-badge ' + (aktif ? 'adm-badge-success' : 'adm-badge-neutral'),
      aktif ? 'Aktif' : 'Nonaktif'));
    return td;
  }

  function renderTableHeaders() {
    const tab = activeTab();
    portal.clear(dom.thead);
    if (!tab) return;
    const tr = el('tr');
    tab.columns.forEach(function (col) {
      const th = el('th', col.align, col.label);
      th.scope = 'col';
      tr.appendChild(th);
    });
    dom.thead.appendChild(tr);
  }

  function buildCrudRowActions(row) {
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

  function buildAccountStatusAction(row) {
    const td = el('td', 'adm-col-actions');
    const group = el('div', 'adm-row-actions');
    const isActive = Boolean(row.aktif);

    const toggleBtn = el('button',
      'adm-action-btn ' + (isActive ? 'adm-action-btn-danger' : 'adm-action-btn-success'),
      isActive ? 'Nonaktifkan' : 'Aktifkan');
    toggleBtn.type = 'button';
    toggleBtn.addEventListener('click', function () { handleToggleAccountStatus(row); });

    group.appendChild(toggleBtn);
    td.appendChild(group);
    return td;
  }

  function renderRowCells(row) {
    const tr = el('tr');
    if (state.tab === 'dosen' || state.tab === 'mahasiswa') {
      const idKey = state.tab === 'dosen' ? 'nomorIndukDosen' : 'npm';
      tr.append(
        el('td', 'adm-nowrap', displayOrDash(row[idKey])),
        el('td', null, displayOrDash(row.nama)),
        el('td', null, displayOrDash(row.email)),
        statusBadgeCell(Boolean(row.aktif), true),
        buildCrudRowActions(row)
      );
      return tr;
    }

    const roleName = String(row.role || '').toUpperCase();
    const roleTd = el('td', 'adm-col-center');
    roleTd.appendChild(el('span', 'adm-badge ' + (ROLE_BADGE_CLASS[roleName] || 'adm-badge-neutral'),
      displayOrDash(roleName)));

    tr.append(
      el('td', null, displayOrDash(row.email)),
      el('td', null, displayOrDash(row.nama)),
      el('td', 'adm-nowrap', displayOrDash(row.identitas)),
      roleTd,
      statusBadgeCell(Boolean(row.aktif), true),
      buildAccountStatusAction(row)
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
    const tab = activeTab();
    if (!tab) return;

    const token = ++state.loadToken;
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
    if (state.q.trim()) params.set('q', state.q.trim());

    let url;
    if (tab.key === 'akun') {
      if (state.akunRole) params.set('role', state.akunRole);
      if (state.akunStatus) params.set('status', state.akunStatus);
      url = '/api/admin/akun?' + params.toString();
    } else {
      url = '/api/admin/master-data/' + tab.masterEndpoint + '?' + params.toString();
    }

    try {
      const data = await portal.apiFetch(url);
      if (token !== state.loadToken) return;

      const rows = tab.key === 'akun' ? (data.akun || []) : (data.baris || []);
      const totalPages = Math.max(1, Number(data.totalHalaman || 1));
      if (state.page > totalPages && !rows.length) {
        state.page = totalPages;
        return loadTable();
      }

      dom.tbody.classList.remove('is-loading');
      portal.clear(dom.tbody);
      if (!rows.length) {
        const emptyMsg = tab.key === 'akun'
          ? 'Tidak ada akun yang sesuai dengan filter saat ini.'
          : 'Belum ada data untuk pencarian saat ini. Gunakan Import Excel atau tombol Tambah Manual.';
        const emptyRow = el('tr');
        const emptyTd = el('td', 'adm-table-empty', emptyMsg);
        emptyTd.colSpan = colSpan;
        emptyRow.appendChild(emptyTd);
        dom.tbody.appendChild(emptyRow);
      } else {
        rows.forEach(function (row) {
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

  function createFieldGroup(labelText, inputEl, opts) {
    const options = opts || {};
    const group = el('div', 'adm-form-group' + (options.full ? ' adm-form-group-full' : ''));
    const label = el('label', 'adm-form-label', labelText + ' ');
    label.htmlFor = inputEl.id;
    if (options.required) label.appendChild(el('span', 'adm-required-mark', '*'));
    group.append(label, inputEl);
    if (options.hint) group.appendChild(el('span', 'adm-form-hint', options.hint));
    return group;
  }

  function showModalError(alertBox, message) {
    portal.clear(alertBox);
    alertBox.className = 'adm-modal-alert';
    alertBox.append(portal.icon('warning'), el('span', null, message));
  }

  function buildPersonForm(tab, row) {
    const cfg = tab.personConfig;
    const isEdit = Boolean(row);
    const grid = el('div', 'adm-form-grid');

    const idInput = el('input', 'adm-input');
    idInput.id = 'fld-person-id';
    idInput.type = 'text';
    idInput.maxLength = 10;
    idInput.placeholder = cfg.idPlaceholder;
    idInput.value = isEdit ? (row[cfg.idField] || '') : '';
    idInput.disabled = isEdit;

    const nameInput = el('input', 'adm-input');
    nameInput.id = 'fld-person-nama';
    nameInput.type = 'text';
    nameInput.maxLength = 100;
    nameInput.placeholder = cfg.namePlaceholder;
    nameInput.value = isEdit ? (row.nama || '') : '';

    const emailInput = el('input', 'adm-input');
    emailInput.id = 'fld-person-email';
    emailInput.type = 'email';
    emailInput.maxLength = 100;
    emailInput.placeholder = cfg.emailPlaceholder;
    emailInput.value = isEdit ? (row.email || '') : '';

    grid.append(
      createFieldGroup(cfg.idLabel, idInput, {
        required: !isEdit,
        hint: isEdit ? 'Identitas tidak dapat diubah.' : '1 sampai 10 karakter huruf atau angka.'
      }),
      createFieldGroup('Nama Lengkap', nameInput, { required: true }),
      createFieldGroup('Email', emailInput, { required: true, full: !isEdit })
    );

    let statusSelect = null;
    if (isEdit) {
      statusSelect = el('select', 'adm-select');
      statusSelect.id = 'fld-person-status';
      statusSelect.add(new Option('Aktif', 'true'));
      statusSelect.add(new Option('Nonaktif', 'false'));
      statusSelect.value = row.aktif ? 'true' : 'false';
      grid.appendChild(createFieldGroup('Status Akun', statusSelect, { required: true }));
    }

    return {
      grid: grid,
      title: (isEdit ? 'Edit ' : 'Tambah ') + cfg.entityLabel,
      collect: function () {
        const idValue = isEdit ? String(row[cfg.idField] || '').trim() : idInput.value.trim();
        const nama = nameInput.value.trim();
        const email = emailInput.value.trim().toLowerCase();

        if (!isEdit && !/^[A-Za-z0-9]{1,10}$/.test(idValue)) {
          return { error: cfg.idLabel + ' wajib diisi (1 sampai 10 karakter huruf atau angka).' };
        }
        if (!nama) return { error: 'Nama lengkap wajib diisi.' };
        if (nama.length > 100) return { error: 'Nama lengkap maksimal 100 karakter.' };
        if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) || email.length > 100) {
          return { error: 'Format email tidak valid.' };
        }

        const payload = {
          nama: nama,
          email: email,
          password: null,
          aktif: isEdit ? statusSelect.value === 'true' : true
        };
        payload[cfg.idField] = idValue;

        return {
          method: isEdit ? 'PUT' : 'POST',
          url: isEdit ? tab.crudPath + '/' + encodeURIComponent(idValue) : tab.crudPath,
          payload: payload
        };
      }
    };
  }

  function openCrudModal(row) {
    const tab = activeTab();
    if (!tab || !tab.personConfig) return;

    const formSpec = buildPersonForm(tab, row);
    const alertBox = el('div', 'hidden');
    alertBox.setAttribute('role', 'alert');

    const form = el('form', 'adm-modal-form');
    form.noValidate = true;
    form.append(alertBox, formSpec.grid);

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
        await loadTable();
      } catch (err) {
        showModalError(alertBox, portal.errorMessage(err));
        saveBtn.disabled = false;
        saveBtn.textContent = 'Simpan';
      } finally {
        saving = false;
      }
    }

    const modal = portal.openModal({
      title: formSpec.title,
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
  }

  async function handleDelete(row) {
    const tab = activeTab();
    if (!tab || !tab.personConfig) return;

    const idVal = row[tab.personConfig.idField];
    const targetLabel = tab.personConfig.entityLabel.toLowerCase() + ' ' + row.nama + ' (' + idVal + ')';

    const confirmed = await portal.confirmAction({
      title: 'Konfirmasi Hapus Data',
      message: 'Apakah Anda yakin ingin menghapus ' + targetLabel + '? Tindakan ini tidak dapat dibatalkan.',
      confirmLabel: 'Hapus',
      tone: 'danger'
    });
    if (!confirmed) return;

    try {
      await portal.apiFetch(tab.crudPath + '/' + encodeURIComponent(idVal), { method: 'DELETE' });
      portal.toast('success', 'Data berhasil dihapus.');
      await loadTable();
    } catch (err) {
      portal.toast('danger', portal.errorMessage(err));
    }
  }

  async function handleToggleAccountStatus(row) {
    const nextActive = !Boolean(row.aktif);
    const verb = nextActive ? 'mengaktifkan' : 'menonaktifkan';
    const actionLabel = nextActive ? 'Aktifkan' : 'Nonaktifkan';

    const confirmed = await portal.confirmAction({
      title: 'Konfirmasi Perubahan Status Akun',
      message: 'Apakah Anda yakin ingin ' + verb + ' akun ' + row.nama + ' (' + row.email + ')?',
      confirmLabel: actionLabel,
      tone: nextActive ? 'primary' : 'danger'
    });
    if (!confirmed) return;

    try {
      await portal.apiFetch('/api/admin/akun/' + encodeURIComponent(row.idAkun) + '/status', {
        method: 'PATCH',
        body: JSON.stringify({ aktif: nextActive })
      });
      portal.toast('success', 'Status akun berhasil diperbarui.');
      await loadTable();
    } catch (err) {
      portal.toast('danger', portal.errorMessage(err));
    }
  }

  function syncSearchClearVisibility() {
    dom.btnClearSearch.classList.toggle('hidden', !dom.searchInput.value);
  }

  function openHub(skipHistory) {
    if (state.uploading) return;
    state.tab = null;
    state.loadedTab = '';
    state.loadToken++;
    clearSelectedFile();
    portal.clear(dom.importFeedback);
    toggleSpecPanel(false);
    dom.detailView.classList.add('hidden');
    dom.hubView.classList.remove('hidden');
    if (!skipHistory) syncTabUrl(null);
  }

  function openTab(tabKey, skipHistory) {
    const tab = TABS[tabKey];
    if (!tab || state.uploading) return;

    state.tab = tabKey;
    state.q = '';
    state.akunRole = '';
    state.akunStatus = '';
    state.page = 1;

    dom.hubView.classList.add('hidden');
    dom.detailView.classList.remove('hidden');

    dom.pillTabs.forEach(function (btn) {
      const active = btn.dataset.tab === tabKey;
      btn.classList.toggle('active', active);
      btn.setAttribute('aria-selected', String(active));
    });

    const isAccountTab = tabKey === 'akun';
    dom.importSection.classList.toggle('hidden', isAccountTab);
    dom.akunFilters.classList.toggle('hidden', !isAccountTab);
    dom.btnAddManual.classList.toggle('hidden', isAccountTab);

    dom.searchInput.value = '';
    syncSearchClearVisibility();
    dom.searchInput.placeholder = tab.searchPlaceholder;
    dom.akunFilterRole.value = '';
    dom.akunFilterStatus.value = '';
    dom.tableTitle.textContent = tab.tableTitle;

    clearSelectedFile();
    portal.clear(dom.importFeedback);
    toggleSpecPanel(false);
    if (!isAccountTab) renderImportMetadata();
    if (!skipHistory) syncTabUrl(tabKey);
    loadTable();
  }

  function wireEvents() {
    dom.hubCards.forEach(function (card) {
      card.addEventListener('click', function () {
        openTab(card.dataset.hubTab, false);
      });
    });

    dom.btnBackHub.addEventListener('click', function () {
      openHub(false);
    });

    dom.pillTabs.forEach(function (btn) {
      btn.addEventListener('click', function () {
        openTab(btn.dataset.tab, false);
      });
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

    dom.akunFilterRole.addEventListener('change', function () {
      state.akunRole = dom.akunFilterRole.value;
      state.page = 1;
      loadTable();
    });
    dom.akunFilterStatus.addEventListener('change', function () {
      state.akunStatus = dom.akunFilterStatus.value;
      state.page = 1;
      loadTable();
    });
  }

  async function init() {
    const queryTab = new URLSearchParams(window.location.search).get('tab');
    if (queryTab === 'mata-kuliah') {
      window.location.replace('/admin/data-jadwal.html?tab=kelas');
      return;
    }

    wireEvents();
    const initialTab = resolveTabFromQuery();
    if (initialTab) {
      dom.hubView.classList.add('hidden');
      dom.detailView.classList.remove('hidden');
    }
    portal.clearBanner(dom.banner);

    try {
      await Promise.all([loadActiveSemester(), loadImportMetadata()]);
      if (initialTab) openTab(initialTab, true);
      else openHub(true);
    } catch (err) {
      portal.showBanner(dom.banner, 'danger', portal.errorMessage(err), { label: 'Coba Lagi', onClick: init });
    }
  }

  init();
})();
