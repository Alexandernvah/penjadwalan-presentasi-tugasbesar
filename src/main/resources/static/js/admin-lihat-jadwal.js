(function () {
  'use strict';

  const portal = window.AdminPortal;
  const el = portal.el;

  const DAYS = [
    { num: 1, label: 'Senin' },
    { num: 2, label: 'Selasa' },
    { num: 3, label: 'Rabu' },
    { num: 4, label: 'Kamis' },
    { num: 5, label: 'Jumat' },
    { num: 6, label: 'Sabtu' }
  ];
  const EXAM_PAGE_SIZE = 4;

  const SESSION_TYPE_META = {
    KULIAH: { label: 'Kuliah', badgeClass: 'adm-badge adm-badge-primary' },
    RESPONSI: { label: 'Responsi', badgeClass: 'adm-badge adm-badge-warning' },
    PRAKTIKUM: { label: 'Praktikum', badgeClass: 'adm-badge adm-badge-success' }
  };

  const state = {
    tab: 'kuliah',
    semester: '',
    kodeSemesterAktif: '',
    kuliahRows: [],
    ujianRows: [],
    ujianJenis: 'UTS',
    ujianPage: 1,
    loadToken: 0
  };

  const dom = {
    banner: document.getElementById('page-banner'),
    semesterSelect: document.getElementById('filter-semester'),
    tabButtons: document.querySelectorAll('[data-tab]'),
    ujianSubtabs: document.getElementById('ujian-subtabs'),
    subTabButtons: document.querySelectorAll('[data-jenis]'),
    ujianHeader: document.getElementById('ujian-header'),
    ujianTitle: document.getElementById('ujian-header-title'),
    content: document.getElementById('schedule-content'),
    ujianTableSection: document.getElementById('ujian-table-section'),
    ujianTbody: document.getElementById('ujian-tbody'),
    ujianPagination: document.getElementById('ujian-pagination')
  };

  function resolveTabFromQuery() {
    const raw = new URLSearchParams(window.location.search).get('tab');
    return raw === 'ujian' ? 'ujian' : 'kuliah';
  }

  function resolveJenisFromQuery() {
    const raw = String(new URLSearchParams(window.location.search).get('jenis') || '').trim().toUpperCase();
    return raw === 'UAS' ? 'UAS' : 'UTS';
  }

  function syncUrlState() {
    const url = new URL(window.location.href);
    url.searchParams.set('tab', state.tab);
    if (state.tab === 'ujian') url.searchParams.set('jenis', state.ujianJenis.toLowerCase());
    else url.searchParams.delete('jenis');
    window.history.replaceState(null, '', url.pathname + url.search + url.hash);
  }

  function courseTitle(row) {
    const nama = String(row.namaMatkul || '').trim();
    if (nama) return nama;
    const kode = String(row.idMatkul || '').trim();
    return kode || '-';
  }

  function naturalRoomSort(a, b) {
    return a.localeCompare(b, 'id', { numeric: true, sensitivity: 'base' });
  }

  function parseMinutes(hhmm) {
    const match = /^(\d{1,2}):(\d{2})$/.exec(String(hhmm || '').trim());
    if (!match) return null;
    return Number(match[1]) * 60 + Number(match[2]);
  }

  function parseIsoDateParts(isoDate) {
    const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(isoDate || '').trim());
    if (!match) return null;
    return {
      year: Number(match[1]),
      month: Number(match[2]) - 1,
      day: Number(match[3])
    };
  }

  function formatIndonesianDate(isoDate) {
    const parts = parseIsoDateParts(isoDate);
    if (!parts) return String(isoDate || '-');
    return new Intl.DateTimeFormat('id-ID', {
      weekday: 'long',
      day: 'numeric',
      month: 'long',
      year: 'numeric'
    }).format(new Date(parts.year, parts.month, parts.day));
  }

  function formatJamRentang(start, end) {
    const s = String(start || '').trim();
    const e = String(end || '').trim();
    if (!s && !e) return '-';
    return (s || '-') + ' - ' + (e || '-');
  }

  function deduplicateSemesterOptions(codes) {
    const ordered = [];
    const seenCode = {};
    function pushCode(raw) {
      const clean = String(raw || '').trim();
      if (clean && !seenCode[clean]) {
        seenCode[clean] = true;
        ordered.push(clean);
      }
    }

    pushCode(state.kodeSemesterAktif);
    codes.forEach(pushCode);

    const byLabel = {};
    ordered.forEach(function (code) {
      const label = portal.formatSemesterLabel(code);
      if (label && !byLabel[label]) byLabel[label] = code;
    });

    return Object.keys(byLabel)
      .map(function (label) { return { value: byLabel[label], label: label }; })
      .sort(function (a, b) { return b.label.localeCompare(a.label); });
  }

  async function loadSemesterOptions() {
    const summary = await portal.apiFetch('/api/admin/master-data/ringkasan');
    state.kodeSemesterAktif = summary.kodeSemesterAktif ? String(summary.kodeSemesterAktif).trim() : '';

    const rawCodes = [];
    if (state.kodeSemesterAktif) rawCodes.push(state.kodeSemesterAktif);
    (summary.semesterTersedia || []).forEach(function (sem) {
      if (sem) rawCodes.push(String(sem).trim());
    });

    const opts = deduplicateSemesterOptions(rawCodes);
    portal.clear(dom.semesterSelect);
    opts.forEach(function (opt) {
      dom.semesterSelect.add(new Option(opt.label, opt.value));
    });

    const hasActive = opts.some(function (opt) { return opt.value === state.kodeSemesterAktif; });
    state.semester = hasActive ? state.kodeSemesterAktif : (opts[0] ? opts[0].value : '');
    dom.semesterSelect.value = state.semester;
  }

  async function fetchAllBySemester(endpoint, semester) {
    if (!semester) return [];
    const rows = [];
    let page = 1;
    let totalPages = 1;
    do {
      const params = new URLSearchParams({
        semester: semester,
        halaman: String(page),
        ukuran: '100'
      });
      const res = await portal.apiFetch('/api/admin/master-data/' + endpoint + '?' + params.toString());
      if (Array.isArray(res.baris)) {
        res.baris.forEach(function (item) { rows.push(item); });
      }
      totalPages = Math.max(1, Number(res.totalHalaman || 1));
      page++;
    } while (page <= totalPages);
    return rows;
  }

  function renderEmptyState(title, desc) {
    dom.ujianTableSection.classList.add('hidden');
    dom.content.classList.remove('hidden');
    portal.clear(dom.content);
    const box = el('div', 'adm-empty-state');
    box.append(
      el('h3', 'adm-empty-state-title', title),
      el('p', 'adm-empty-state-desc', desc)
    );
    dom.content.appendChild(box);
  }

  function compareTimeFields(aTime, bTime) {
    const minA = parseMinutes(aTime);
    const minB = parseMinutes(bTime);
    if (minA !== null && minB !== null && minA !== minB) return minA - minB;
    return String(aTime || '').localeCompare(String(bTime || ''));
  }

  function compareLectureSessions(a, b) {
    const startCmp = compareTimeFields(a.jamMulai, b.jamMulai);
    if (startCmp !== 0) return startCmp;
    const endCmp = compareTimeFields(a.jamSelesai, b.jamSelesai);
    if (endCmp !== 0) return endCmp;
    const courseCmp = courseTitle(a).localeCompare(courseTitle(b), 'id');
    if (courseCmp !== 0) return courseCmp;
    return String(a.kodeKelas || '').localeCompare(String(b.kodeKelas || ''), 'id');
  }

  function groupSessionsByDay(rows) {
    const byDay = {};
    rows.forEach(function (row) {
      const dayNum = Number(row.hari);
      if (dayNum < 1 || dayNum > 6) return;
      if (!byDay[dayNum]) byDay[dayNum] = [];
      byDay[dayNum].push(row);
    });

    return DAYS
      .filter(function (day) { return byDay[day.num] && byDay[day.num].length > 0; })
      .map(function (day) {
        return {
          num: day.num,
          label: day.label,
          sessions: byDay[day.num].slice().sort(compareLectureSessions)
        };
      });
  }

  function formatSessionType(rawType) {
    const key = String(rawType || '').trim().toUpperCase();
    return SESSION_TYPE_META[key] || {
      label: String(rawType || '').trim() || '-',
      badgeClass: 'adm-badge adm-badge-neutral'
    };
  }

  function buildCourseCell(row) {
    const td = el('td');
    td.appendChild(el('div', 'adm-schedule-course', courseTitle(row)));
    const kelasCode = String(row.kodeKelas || '').trim();
    if (kelasCode) {
      td.appendChild(el('div', 'adm-schedule-kelas', 'Kelas ' + kelasCode));
    }
    return td;
  }

  function buildSessionRow(row) {
    const tr = el('tr');
    const typeMeta = formatSessionType(row.tipePertemuan);
    const typeTd = el('td');
    typeTd.appendChild(el('span', typeMeta.badgeClass, typeMeta.label));

    const lecturer = String(row.namaPengajar || row.nomorIndukPengajar || '').trim() || '-';
    const room = String(row.ruangan || '').trim() || '-';

    tr.append(
      el('td', 'adm-schedule-time', formatJamRentang(row.jamMulai, row.jamSelesai)),
      buildCourseCell(row),
      typeTd,
      el('td', 'adm-schedule-lecturer', lecturer),
      el('td', 'adm-nowrap', room)
    );
    return tr;
  }

  function buildDaySection(dayGroup) {
    const section = el('section', 'adm-day-group');
    const headingId = 'adm-day-heading-' + dayGroup.num;
    section.setAttribute('aria-labelledby', headingId);

    const header = el('div', 'adm-day-group-header');
    const title = el('h2', 'adm-day-group-title', dayGroup.label);
    title.id = headingId;
    header.appendChild(title);

    const tableWrap = el('div', 'adm-table-wrap');
    const table = el('table', 'adm-table adm-schedule-table');
    const colgroup = el('colgroup');
    ['adm-col-waktu', 'adm-col-matkul', 'adm-col-jenis', 'adm-col-dosen', 'adm-col-ruangan'].forEach(function (colClass) {
      colgroup.appendChild(el('col', colClass));
    });

    const thead = el('thead');
    const headRow = el('tr');
    ['Waktu', 'Mata Kuliah & Kelas', 'Jenis Kuliah', 'Dosen Pengajar', 'Ruangan'].forEach(function (label) {
      const th = el('th', null, label);
      th.scope = 'col';
      headRow.appendChild(th);
    });
    thead.appendChild(headRow);

    const tbody = el('tbody');
    dayGroup.sessions.forEach(function (session) {
      tbody.appendChild(buildSessionRow(session));
    });

    table.append(colgroup, thead, tbody);
    tableWrap.appendChild(table);
    section.append(header, tableWrap);
    return section;
  }

  function renderKuliahView() {
    const dayGroups = groupSessionsByDay(state.kuliahRows);
    if (!dayGroups.length) {
      renderEmptyState(
        'Belum Ada Jadwal Kuliah Reguler',
        'Jadwal kuliah untuk semester ini belum tersedia. Tambahkan melalui menu Data Mata Kuliah & Jadwal.'
      );
      return;
    }

    const list = el('div', 'adm-day-list');
    dayGroups.forEach(function (group) {
      list.appendChild(buildDaySection(group));
    });

    dom.ujianTableSection.classList.add('hidden');
    dom.content.classList.remove('hidden');
    portal.clear(dom.content);
    dom.content.appendChild(list);
  }

  function filteredExamRows() {
    return state.ujianRows
      .filter(function (row) {
        return String(row.jenisUjian || '').trim().toUpperCase() === state.ujianJenis;
      })
      .slice()
      .sort(function (a, b) {
        const dateCmp = String(a.tanggal || '').trim().localeCompare(String(b.tanggal || '').trim());
        if (dateCmp !== 0) return dateCmp;

        const minA = parseMinutes(a.jamMulai);
        const minB = parseMinutes(b.jamMulai);
        if (minA !== null && minB !== null && minA !== minB) return minA - minB;
        const timeCmp = String(a.jamMulai || '').localeCompare(String(b.jamMulai || ''));
        if (timeCmp !== 0) return timeCmp;

        const roomCmp = naturalRoomSort(String(a.ruangan || ''), String(b.ruangan || ''));
        if (roomCmp !== 0) return roomCmp;
        return courseTitle(a).localeCompare(courseTitle(b), 'id');
      });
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

  function renderExamPagination(current, totalPages) {
    portal.clear(dom.ujianPagination);
    if (totalPages <= 1) {
      dom.ujianPagination.hidden = true;
      return;
    }
    dom.ujianPagination.hidden = false;

    const controls = el('div', 'adm-pagination-controls');

    const prevBtn = el('button', 'adm-page-btn');
    prevBtn.type = 'button';
    prevBtn.disabled = current <= 1;
    prevBtn.append(portal.icon('chevronLeft'), el('span', null, 'Sebelumnya'));
    prevBtn.addEventListener('click', function () {
      state.ujianPage = current - 1;
      renderUjianView();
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
          state.ujianPage = item;
          renderUjianView();
        });
      }
      controls.appendChild(pageBtn);
    });

    const nextBtn = el('button', 'adm-page-btn');
    nextBtn.type = 'button';
    nextBtn.disabled = current >= totalPages;
    nextBtn.append(el('span', null, 'Berikutnya'), portal.icon('chevronRight'));
    nextBtn.addEventListener('click', function () {
      state.ujianPage = current + 1;
      renderUjianView();
    });
    controls.appendChild(nextBtn);

    dom.ujianPagination.appendChild(controls);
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

  function renderUjianView() {
    dom.ujianTitle.textContent = 'Jadwal ' + state.ujianJenis;

    const rows = filteredExamRows();
    if (!rows.length) {
      portal.clear(dom.ujianTbody);
      portal.clear(dom.ujianPagination);
      renderEmptyState(
        'Belum Ada Jadwal ' + state.ujianJenis,
        'Jadwal ' + state.ujianJenis + ' untuk semester ini belum tersedia. Tambahkan melalui menu Data Mata Kuliah & Jadwal.'
      );
      return;
    }

    const totalPages = Math.max(1, Math.ceil(rows.length / EXAM_PAGE_SIZE));
    if (state.ujianPage > totalPages) state.ujianPage = totalPages;
    if (state.ujianPage < 1) state.ujianPage = 1;

    const startIdx = (state.ujianPage - 1) * EXAM_PAGE_SIZE;
    const pageRows = rows.slice(startIdx, startIdx + EXAM_PAGE_SIZE);

    portal.clear(dom.ujianTbody);
    pageRows.forEach(function (row) {
      const tr = el('tr');
      tr.append(
        el('td', 'adm-nowrap', formatIndonesianDate(row.tanggal)),
        el('td', 'adm-nowrap', formatJamRentang(row.jamMulai, row.jamSelesai)),
        el('td', null, courseTitle(row)),
        el('td', null, String(row.ruangan || '').trim() || '-'),
        buildProctorCell(row)
      );
      dom.ujianTbody.appendChild(tr);
    });

    renderExamPagination(state.ujianPage, totalPages);
    dom.content.classList.add('hidden');
    dom.ujianTableSection.classList.remove('hidden');
  }

  function renderActiveTab() {
    const isKuliah = state.tab === 'kuliah';
    dom.ujianHeader.classList.toggle('hidden', isKuliah);
    dom.ujianSubtabs.classList.toggle('hidden', isKuliah);
    if (isKuliah) renderKuliahView();
    else renderUjianView();
  }

  async function loadSchedules() {
    const token = ++state.loadToken;
    portal.clearBanner(dom.banner);
    dom.ujianTableSection.classList.add('hidden');
    dom.content.classList.remove('hidden');
    portal.clear(dom.content);
    dom.content.appendChild(el('p', 'adm-loading', 'Memuat jadwal...'));

    try {
      const results = await Promise.all([
        fetchAllBySemester('jadwal-kuliah', state.semester),
        fetchAllBySemester('jadwal-ujian', state.semester)
      ]);
      if (token !== state.loadToken) return;

      state.kuliahRows = results[0];
      state.ujianRows = results[1];
      state.ujianPage = 1;
      renderActiveTab();
    } catch (err) {
      if (token !== state.loadToken) return;
      renderEmptyState('Gagal Memuat Jadwal', portal.errorMessage(err));
      portal.showBanner(dom.banner, 'danger', portal.errorMessage(err), { label: 'Coba Lagi', onClick: loadSchedules });
    }
  }

  function updateSubTabButtons() {
    dom.subTabButtons.forEach(function (btn) {
      const active = btn.dataset.jenis === state.ujianJenis;
      btn.classList.toggle('active', active);
      btn.setAttribute('aria-selected', String(active));
    });
  }

  function switchUjianJenis(jenis, skipHistory) {
    if (jenis !== 'UTS' && jenis !== 'UAS') return;
    state.ujianJenis = jenis;
    state.ujianPage = 1;
    updateSubTabButtons();
    if (!skipHistory) syncUrlState();
    if (state.tab === 'ujian') renderUjianView();
  }

  function switchTab(tabKey, skipHistory) {
    if (tabKey !== 'kuliah' && tabKey !== 'ujian') return;
    state.tab = tabKey;
    dom.tabButtons.forEach(function (btn) {
      const active = btn.dataset.tab === tabKey;
      btn.classList.toggle('active', active);
      btn.setAttribute('aria-selected', String(active));
    });
    if (tabKey === 'ujian') state.ujianPage = 1;
    if (!skipHistory) syncUrlState();
    renderActiveTab();
  }

  function wireEvents() {
    dom.tabButtons.forEach(function (btn) {
      btn.addEventListener('click', function () {
        switchTab(btn.dataset.tab, false);
      });
    });

    dom.subTabButtons.forEach(function (btn) {
      btn.addEventListener('click', function () {
        switchUjianJenis(btn.dataset.jenis, false);
      });
    });

    dom.semesterSelect.addEventListener('change', function () {
      state.semester = dom.semesterSelect.value;
      loadSchedules();
    });
  }

  async function init() {
    wireEvents();
    const initialTab = resolveTabFromQuery();
    state.tab = initialTab;
    state.ujianJenis = resolveJenisFromQuery();

    dom.tabButtons.forEach(function (btn) {
      const active = btn.dataset.tab === initialTab;
      btn.classList.toggle('active', active);
      btn.setAttribute('aria-selected', String(active));
    });
    updateSubTabButtons();
    dom.ujianHeader.classList.toggle('hidden', initialTab === 'kuliah');
    dom.ujianSubtabs.classList.toggle('hidden', initialTab === 'kuliah');

    portal.clearBanner(dom.banner);
    try {
      await loadSemesterOptions();
      await loadSchedules();
    } catch (err) {
      renderEmptyState('Gagal Memuat Halaman', portal.errorMessage(err));
      portal.showBanner(dom.banner, 'danger', portal.errorMessage(err), { label: 'Coba Lagi', onClick: init });
    }
  }

  init();
})();
