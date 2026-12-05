// admin-peserta-kelas.js - peserta kelas: pilihan mata kuliah per mahasiswa (dengan reset) dan peserta per kelas.
(function () {
  'use strict';

  const portal = window.AdminPortal;
  const el = portal.el;

  const ENDPOINT = '/api/admin/peserta-kelas';
  const PAGE_SIZE = 10;
  const TERM_NAME = { '1': 'Ganjil', '2': 'Genap', '3': 'Pendek' };

  const state = {
    tab: 'mahasiswa',
    semester: '',
    mahasiswa: { page: 1, q: '', status: 'semua', token: 0, loaded: false },
    kelas: { q: '', token: 0, loaded: false, rows: [] }
  };

  const dom = {
    banner: document.getElementById('page-banner'),
    semesterSelect: document.getElementById('filter-semester'),
    tabButtons: document.querySelectorAll('[data-tab]'),
    panelMahasiswa: document.getElementById('panel-mahasiswa'),
    panelKelas: document.getElementById('panel-kelas'),
    mahasiswaSummary: document.getElementById('mahasiswa-summary'),
    mahasiswaSearch: document.getElementById('mahasiswa-search'),
    mahasiswaSearchClear: document.getElementById('mahasiswa-search-clear'),
    mahasiswaStatus: document.getElementById('mahasiswa-status'),
    mahasiswaTbody: document.getElementById('mahasiswa-tbody'),
    mahasiswaPagination: document.getElementById('mahasiswa-pagination'),
    kelasSummary: document.getElementById('kelas-summary'),
    kelasSearch: document.getElementById('kelas-search'),
    kelasSearchClear: document.getElementById('kelas-search-clear'),
    kelasOpenAll: document.getElementById('kelas-open-all'),
    kelasCloseAll: document.getElementById('kelas-close-all'),
    kelasList: document.getElementById('kelas-list')
  };

  // ---------- util ----------

  function semesterLabel(kode) {
    const clean = String(kode || '').trim();
    const term = TERM_NAME[clean.slice(4, 5)];
    const year = portal.formatSemesterLabel(clean);
    return term ? term + ' ' + year : year;
  }

  function resolveTabFromQuery() {
    return new URLSearchParams(window.location.search).get('tab') === 'kelas' ? 'kelas' : 'mahasiswa';
  }

  function syncUrlState() {
    const url = new URL(window.location.href);
    url.searchParams.set('tab', state.tab);
    window.history.replaceState(null, '', url.pathname + url.search + url.hash);
  }

  function messageRow(text, colSpan) {
    const row = el('tr');
    const cell = el('td', 'adm-table-empty', text);
    cell.colSpan = colSpan || 5;
    row.appendChild(cell);
    return row;
  }

  function showTableMessage(text) {
    portal.clear(dom.mahasiswaTbody);
    dom.mahasiswaTbody.appendChild(messageRow(text));
  }

  function showKelasMessage(title, desc) {
    portal.clear(dom.kelasList);
    const box = el('div', 'adm-empty-state');
    box.appendChild(el('h3', 'adm-empty-state-title', title));
    if (desc) box.appendChild(el('p', 'adm-empty-state-desc', desc));
    dom.kelasList.appendChild(box);
  }

  function toggleClear(button, input) {
    button.classList.toggle('hidden', input.value.length === 0);
  }

  // ---------- semester ----------

  async function loadSemesterOptions() {
    const summary = await portal.apiFetch('/api/admin/master-data/ringkasan');
    const aktif = summary.kodeSemesterAktif ? String(summary.kodeSemesterAktif).trim() : '';

    const codes = [];
    [aktif].concat(summary.semesterTersedia || []).forEach(function (raw) {
      const code = String(raw || '').trim();
      if (/^\d{5}$/.test(code) && codes.indexOf(code) < 0) codes.push(code);
    });
    codes.sort().reverse();

    portal.clear(dom.semesterSelect);
    if (codes.length === 0) {
      const kosong = new Option('Belum ada data semester', '');
      kosong.disabled = true;
      dom.semesterSelect.add(kosong);
      state.semester = '';
      return;
    }
    codes.forEach(function (code) {
      dom.semesterSelect.add(new Option(semesterLabel(code), code));
    });
    state.semester = codes.indexOf(aktif) >= 0 ? aktif : codes[0];
    dom.semesterSelect.value = state.semester;
  }

  // ---------- tab Per Mahasiswa ----------

  function buildPageNumbers(current, totalPages) {
    if (totalPages <= 5) {
      const all = [];
      for (let i = 1; i <= totalPages; i++) all.push(i);
      return all;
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

  function goToPage(page) {
    state.mahasiswa.page = page;
    loadMahasiswa();
  }

  function renderPagination(data) {
    const box = dom.mahasiswaPagination;
    portal.clear(box);
    const current = Number(data.halaman || 1);
    const totalPages = Math.max(1, Number(data.totalHalaman || 1));
    if (totalPages <= 1) {
      box.hidden = true;
      return;
    }
    box.hidden = false;

    const controls = el('div', 'adm-pagination-controls');
    const prev = el('button', 'adm-page-btn');
    prev.type = 'button';
    prev.disabled = current <= 1;
    prev.append(portal.icon('chevronLeft'), el('span', null, 'Sebelumnya'));
    prev.addEventListener('click', function () { goToPage(current - 1); });
    controls.appendChild(prev);

    buildPageNumbers(current, totalPages).forEach(function (item) {
      if (item === '...') {
        controls.appendChild(el('span', 'adm-page-ellipsis', '...'));
        return;
      }
      const button = el('button', 'adm-page-num' + (item === current ? ' active' : ''), String(item));
      button.type = 'button';
      if (item === current) {
        button.setAttribute('aria-current', 'page');
        button.disabled = true;
      } else {
        button.addEventListener('click', function () { goToPage(item); });
      }
      controls.appendChild(button);
    });

    const next = el('button', 'adm-page-btn');
    next.type = 'button';
    next.disabled = current >= totalPages;
    next.append(el('span', null, 'Berikutnya'), portal.icon('chevronRight'));
    next.addEventListener('click', function () { goToPage(current + 1); });
    controls.appendChild(next);
    box.appendChild(controls);
  }

  function buildStatusCell(row) {
    const td = el('td');
    if (row.sudahMengisi) {
      td.appendChild(el('span', 'adm-badge adm-badge-success', 'Sudah mengisi'));
      td.appendChild(el('div', 'adm-peserta-meta', row.jumlahKelas + ' kelas · ' + row.jumlahSks + ' SKS'));
    } else {
      td.appendChild(el('span', 'adm-badge adm-badge-neutral', 'Belum mengisi'));
    }
    return td;
  }

  function buildPilihanCell(row) {
    const td = el('td');
    if (!row.pilihan.length) {
      td.appendChild(el('span', 'adm-peserta-meta', '-'));
      return td;
    }
    const list = el('ul', 'adm-peserta-pilihan');
    row.pilihan.forEach(function (pilihan) {
      const item = el('li', 'adm-peserta-pilihan-item');
      item.appendChild(el('span', 'adm-peserta-kode', pilihan.idMatkul));
      item.appendChild(el('span', null, pilihan.namaMatkul + ' · Kelas ' + pilihan.kodeKelas));
      if (pilihan.noKelompok !== null && pilihan.noKelompok !== undefined) {
        item.appendChild(el('span', 'adm-badge adm-badge-primary', 'Kelompok ' + pilihan.noKelompok));
      }
      if (pilihan.presentasiTerjadwal) {
        item.appendChild(el('span', 'adm-badge adm-badge-warning', 'Presentasi terjadwal'));
      }
      list.appendChild(item);
    });
    td.appendChild(list);
    return td;
  }

  function buildActionCell(row) {
    const td = el('td', 'adm-nowrap');
    if (!row.sudahMengisi) {
      td.appendChild(el('span', 'adm-peserta-meta', '-'));
      return td;
    }
    const button = el('button', 'adm-action-btn adm-action-btn-danger');
    button.type = 'button';
    button.append(portal.icon('rotateCcw'), el('span', null, 'Reset'));
    if (row.adaPresentasiTerjadwal) {
      button.disabled = true;
      button.title = 'Kelompok mahasiswa ini sudah punya jadwal presentasi. Hapus jadwal presentasinya lebih dulu.';
    } else {
      button.addEventListener('click', function () { resetPilihan(row, button); });
    }
    td.appendChild(button);
    if (row.adaPresentasiTerjadwal) {
      td.appendChild(el('span', 'adm-peserta-hint', 'Presentasi sudah dijadwalkan'));
    }
    return td;
  }

  function renderMahasiswa(data) {
    portal.clear(dom.mahasiswaTbody);
    dom.mahasiswaSummary.textContent = portal.formatAngka(data.sudahMengisi) + ' dari '
      + portal.formatAngka(data.totalMahasiswa) + ' mahasiswa sudah mengisi mata kuliah pada Semester '
      + semesterLabel(state.semester) + '.';

    if (!data.baris.length) {
      const filtered = state.mahasiswa.q || state.mahasiswa.status !== 'semua';
      dom.mahasiswaTbody.appendChild(messageRow(filtered
        ? 'Tidak ada mahasiswa yang cocok dengan pencarian.'
        : 'Belum ada data mahasiswa. Import data mahasiswa terlebih dahulu.'));
      renderPagination(data);
      return;
    }

    data.baris.forEach(function (row) {
      const tr = el('tr');
      tr.append(
        el('td', 'adm-nowrap', row.npm),
        el('td', null, row.nama),
        buildStatusCell(row),
        buildPilihanCell(row),
        buildActionCell(row)
      );
      dom.mahasiswaTbody.appendChild(tr);
    });
    renderPagination(data);
  }

  async function loadMahasiswa() {
    const slice = state.mahasiswa;
    const token = ++slice.token;
    showTableMessage('Memuat data...');

    const params = new URLSearchParams({
      semester: state.semester,
      halaman: String(slice.page),
      ukuran: String(PAGE_SIZE)
    });
    if (slice.q) params.set('q', slice.q);
    if (slice.status !== 'semua') params.set('status', slice.status);

    let data;
    try {
      data = await portal.apiFetch(ENDPOINT + '/mahasiswa?' + params.toString());
    } catch (err) {
      if (token !== slice.token) return;
      showTableMessage('Data tidak dapat dimuat.');
      portal.showBanner(dom.banner, 'danger', portal.errorMessage(err));
      return;
    }
    if (token !== slice.token) return;

    portal.clearBanner(dom.banner);
    slice.loaded = true;
    // Setelah reset, hasil filter bisa menyusut hingga halaman ini kosong: mundur ke halaman terakhir.
    if (!data.baris.length && slice.page > 1 && data.totalHalaman < slice.page) {
      slice.page = data.totalHalaman;
      loadMahasiswa();
      return;
    }
    renderMahasiswa(data);
  }

  function buildResetBody(row) {
    const body = el('div', 'adm-peserta-reset');
    body.appendChild(el('p', 'adm-modal-text',
      'Pilihan mata kuliah ' + row.nama + ' (' + row.npm + ') pada Semester ' + semesterLabel(state.semester)
      + ' akan dihapus supaya mahasiswa dapat mengisi ulang.'));
    const list = el('ul', 'adm-peserta-reset-list');
    row.pilihan.forEach(function (pilihan) {
      list.appendChild(el('li', null, pilihan.idMatkul + ' ' + pilihan.namaMatkul + ' - Kelas ' + pilihan.kodeKelas));
    });
    body.appendChild(list);
    if (row.jumlahKelompok > 0) {
      body.appendChild(el('p', 'adm-form-note adm-form-note-warning',
        'Mahasiswa ini juga tergabung di ' + row.jumlahKelompok
        + ' kelompok tugas besar. Ia akan dikeluarkan dari kelompok tersebut.'));
    }
    return body;
  }

  async function resetPilihan(row, button) {
    const yakin = await portal.confirmAction({
      title: 'Reset Pilihan Mata Kuliah?',
      message: buildResetBody(row),
      confirmLabel: 'Ya, Reset Pilihan',
      tone: 'danger'
    });
    if (!yakin) return;

    button.disabled = true;
    let hasil;
    try {
      const params = new URLSearchParams({
        semester: state.semester,
        keluarkanDariKelompok: String(row.jumlahKelompok > 0)
      });
      hasil = await portal.apiFetch(
        ENDPOINT + '/mahasiswa/' + encodeURIComponent(row.npm) + '?' + params.toString(),
        { method: 'DELETE' }
      );
    } catch (err) {
      portal.toast('danger', portal.errorMessage(err));
      // Penolakan server berarti tampilan sudah basi (mis. presentasi baru dijadwalkan) -> muat ulang.
      loadMahasiswa();
      return;
    }

    let pesan = 'Pilihan ' + hasil.nama + ' berhasil direset (' + hasil.jumlahKelasDihapus + ' kelas dihapus).';
    if (hasil.jumlahKelompokDikeluarkan > 0) {
      pesan += ' Dikeluarkan dari ' + hasil.jumlahKelompokDikeluarkan + ' kelompok.';
    }
    portal.toast('success', pesan);
    state.kelas.loaded = false;
    loadMahasiswa();
  }

  // ---------- tab Per Kelas ----------

  function groupByMatkul(rows) {
    const groups = [];
    const byId = {};
    rows.forEach(function (kelas) {
      let group = byId[kelas.idMatkul];
      if (!group) {
        group = { idMatkul: kelas.idMatkul, namaMatkul: kelas.namaMatkul, kelas: [] };
        byId[kelas.idMatkul] = group;
        groups.push(group);
      }
      group.kelas.push(kelas);
    });
    return groups;
  }

  function includes(text, q) {
    return String(text || '').toLowerCase().indexOf(q) >= 0;
  }

  // Tanpa kata kunci semua kelas tampil. Bila kata kunci cocok dengan mata kuliah/kelas/pemegang, semua pesertanya
  // ikut tampil; bila hanya cocok dengan peserta, yang tampil hanya peserta itu dan kelasnya dibuka.
  function filterKelas(rows, q) {
    if (!q) return rows.map(function (kelas) { return { kelas: kelas, peserta: kelas.peserta, open: false }; });
    const hasil = [];
    rows.forEach(function (kelas) {
      const kelasCocok = includes(kelas.idMatkul, q) || includes(kelas.namaMatkul, q)
        || includes(kelas.kodeKelas, q) || includes(kelas.namaPemegangKelas, q);
      if (kelasCocok) {
        hasil.push({ kelas: kelas, peserta: kelas.peserta, open: false });
        return;
      }
      const cocok = kelas.peserta.filter(function (p) { return includes(p.npm, q) || includes(p.nama, q); });
      if (cocok.length) hasil.push({ kelas: kelas, peserta: cocok, open: true });
    });
    return hasil;
  }

  function buildKelasDetail(entry) {
    const kelas = entry.kelas;
    const details = el('details', 'adm-peserta-kelas');
    details.open = entry.open;

    const summary = el('summary', 'adm-peserta-kelas-summary');
    summary.appendChild(el('span', 'adm-peserta-kelas-name', 'Kelas ' + kelas.kodeKelas));
    summary.appendChild(el('span',
      'adm-badge ' + (kelas.jumlahPeserta > 0 ? 'adm-badge-primary' : 'adm-badge-neutral'),
      kelas.jumlahPeserta + ' peserta'));
    summary.appendChild(el('span', 'adm-peserta-meta',
      'Pemegang kelas: ' + (kelas.namaPemegangKelas || '-')));
    details.appendChild(summary);

    const body = el('div', 'adm-peserta-kelas-body');
    if (!entry.peserta.length) {
      body.appendChild(el('p', 'adm-peserta-meta', 'Belum ada peserta.'));
    } else {
      const wrap = el('div', 'adm-table-wrap');
      const table = el('table', 'adm-table');
      const head = el('thead');
      const headRow = el('tr');
      ['No', 'NPM', 'Nama'].forEach(function (label) {
        const th = el('th', null, label);
        th.scope = 'col';
        headRow.appendChild(th);
      });
      head.appendChild(headRow);
      const tbody = el('tbody');
      entry.peserta.forEach(function (peserta, index) {
        const row = el('tr');
        row.append(el('td', 'adm-nowrap', String(index + 1)), el('td', 'adm-nowrap', peserta.npm), el('td', null, peserta.nama));
        tbody.appendChild(row);
      });
      table.append(head, tbody);
      wrap.appendChild(table);
      body.appendChild(wrap);
    }
    details.appendChild(body);
    return details;
  }

  function renderKelas() {
    const rows = state.kelas.rows;
    const totalPeserta = rows.reduce(function (sum, kelas) { return sum + kelas.jumlahPeserta; }, 0);
    dom.kelasSummary.textContent = portal.formatAngka(rows.length) + ' kelas pada Semester '
      + semesterLabel(state.semester) + ' · ' + portal.formatAngka(totalPeserta) + ' pilihan kelas.';

    if (!rows.length) {
      showKelasMessage('Belum ada kelas', 'Belum ada mata kuliah yang dibuka pada semester ini.');
      return;
    }

    const q = state.kelas.q.trim().toLowerCase();
    const entries = filterKelas(rows, q);
    if (!entries.length) {
      showKelasMessage('Tidak ada hasil', 'Tidak ada mata kuliah, kelas, atau peserta yang cocok dengan pencarian.');
      return;
    }

    portal.clear(dom.kelasList);
    groupByMatkul(entries.map(function (entry) { return entry.kelas; })).forEach(function (group) {
      const section = el('section', 'adm-peserta-matkul');
      section.appendChild(el('h3', 'adm-peserta-matkul-title', group.idMatkul + ' · ' + group.namaMatkul));
      entries.filter(function (entry) { return entry.kelas.idMatkul === group.idMatkul; })
        .forEach(function (entry) { section.appendChild(buildKelasDetail(entry)); });
      dom.kelasList.appendChild(section);
    });
  }

  async function loadKelas() {
    const slice = state.kelas;
    const token = ++slice.token;
    showKelasMessage('Memuat data...');

    let rows;
    try {
      rows = await portal.apiFetch(ENDPOINT + '/kelas?' + new URLSearchParams({ semester: state.semester }).toString());
    } catch (err) {
      if (token !== slice.token) return;
      showKelasMessage('Data tidak dapat dimuat', portal.errorMessage(err));
      portal.showBanner(dom.banner, 'danger', portal.errorMessage(err));
      return;
    }
    if (token !== slice.token) return;

    portal.clearBanner(dom.banner);
    slice.loaded = true;
    slice.rows = Array.isArray(rows) ? rows : [];
    renderKelas();
  }

  function setAllDetails(open) {
    dom.kelasList.querySelectorAll('details').forEach(function (node) { node.open = open; });
  }

  // ---------- tab & pemuatan ----------

  function renderNoSemester() {
    dom.mahasiswaSummary.textContent = '';
    dom.kelasSummary.textContent = '';
    showTableMessage('Belum ada data semester. Buka mata kuliah pada Data Mata Kuliah & Jadwal terlebih dahulu.');
    showKelasMessage('Belum ada data semester', 'Buka mata kuliah pada Data Mata Kuliah & Jadwal terlebih dahulu.');
  }

  function ensureLoaded() {
    if (!state.semester) {
      renderNoSemester();
      return;
    }
    if (state.tab === 'mahasiswa') {
      if (!state.mahasiswa.loaded) loadMahasiswa();
    } else if (!state.kelas.loaded) {
      loadKelas();
    }
  }

  function applyTab(tab) {
    state.tab = tab === 'kelas' ? 'kelas' : 'mahasiswa';
    dom.tabButtons.forEach(function (button) {
      const active = button.dataset.tab === state.tab;
      button.classList.toggle('active', active);
      button.setAttribute('aria-selected', String(active));
    });
    dom.panelMahasiswa.classList.toggle('hidden', state.tab !== 'mahasiswa');
    dom.panelKelas.classList.toggle('hidden', state.tab !== 'kelas');
    syncUrlState();
  }

  function setTab(tab) {
    applyTab(tab);
    ensureLoaded();
  }

  function wireEvents() {
    dom.tabButtons.forEach(function (button) {
      button.addEventListener('click', function () { setTab(button.dataset.tab); });
    });

    dom.semesterSelect.addEventListener('change', function () {
      state.semester = dom.semesterSelect.value;
      state.mahasiswa.loaded = false;
      state.mahasiswa.page = 1;
      state.kelas.loaded = false;
      ensureLoaded();
    });

    const cariMahasiswa = portal.debounce(function () {
      state.mahasiswa.q = dom.mahasiswaSearch.value.trim();
      state.mahasiswa.page = 1;
      loadMahasiswa();
    });
    dom.mahasiswaSearch.addEventListener('input', function () {
      toggleClear(dom.mahasiswaSearchClear, dom.mahasiswaSearch);
      if (state.semester) cariMahasiswa();
    });
    dom.mahasiswaSearchClear.addEventListener('click', function () {
      dom.mahasiswaSearch.value = '';
      toggleClear(dom.mahasiswaSearchClear, dom.mahasiswaSearch);
      state.mahasiswa.q = '';
      state.mahasiswa.page = 1;
      if (state.semester) loadMahasiswa();
      dom.mahasiswaSearch.focus();
    });
    dom.mahasiswaStatus.addEventListener('change', function () {
      state.mahasiswa.status = dom.mahasiswaStatus.value;
      state.mahasiswa.page = 1;
      if (state.semester) loadMahasiswa();
    });

    const cariKelas = portal.debounce(function () {
      state.kelas.q = dom.kelasSearch.value;
      if (state.kelas.loaded) renderKelas();
    }, 200);
    dom.kelasSearch.addEventListener('input', function () {
      toggleClear(dom.kelasSearchClear, dom.kelasSearch);
      cariKelas();
    });
    dom.kelasSearchClear.addEventListener('click', function () {
      dom.kelasSearch.value = '';
      toggleClear(dom.kelasSearchClear, dom.kelasSearch);
      state.kelas.q = '';
      if (state.kelas.loaded) renderKelas();
      dom.kelasSearch.focus();
    });
    dom.kelasOpenAll.addEventListener('click', function () { setAllDetails(true); });
    dom.kelasCloseAll.addEventListener('click', function () { setAllDetails(false); });
  }

  async function init() {
    wireEvents();
    state.tab = resolveTabFromQuery();
    try {
      await loadSemesterOptions();
    } catch (err) {
      portal.showBanner(dom.banner, 'danger', portal.errorMessage(err));
      showTableMessage('Data tidak dapat dimuat.');
      showKelasMessage('Data tidak dapat dimuat', portal.errorMessage(err));
      applyTab(state.tab);
      return;
    }
    setTab(state.tab);
  }

  init();
})();
