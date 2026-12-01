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
  const DAY_NAME_BY_NUM = {
    1: 'Senin',
    2: 'Selasa',
    3: 'Rabu',
    4: 'Kamis',
    5: 'Jumat',
    6: 'Sabtu',
    7: 'Minggu'
  };
  const START_MINUTE = 7 * 60;
  const END_MINUTE = 18 * 60;
  const SLOT_MINUTES = 30;
  const TOTAL_SLOTS = (END_MINUTE - START_MINUTE) / SLOT_MINUTES;
  const HOUR_COUNT = (END_MINUTE - START_MINUTE) / 60;

  const EVENT_TYPE_CLASS = {
    KULIAH: 'adm-cal-event-kuliah',
    RESPONSI: 'adm-cal-event-responsi',
    PRAKTIKUM: 'adm-cal-event-praktikum'
  };

  const state = {
    tab: 'kuliah',
    semester: '',
    kodeSemesterAktif: '',
    roomPage: 1,
    kuliahRows: [],
    ujianRows: [],
    ujianJenis: '',
    ujianRuangan: '',
    ujianQuery: '',
    loadToken: 0
  };

  const dom = {
    banner: document.getElementById('page-banner'),
    semesterSelect: document.getElementById('filter-semester'),
    tabButtons: document.querySelectorAll('.adm-tab-btn'),
    kuliahHeader: document.getElementById('kuliah-header'),
    roomTitle: document.getElementById('room-header-title'),
    roomSub: document.getElementById('room-header-sub'),
    ujianToolbar: document.getElementById('ujian-toolbar'),
    ujianSearchInput: document.getElementById('ujian-search-input'),
    btnClearUjianSearch: document.getElementById('btn-clear-ujian-search'),
    ujianFilterJenis: document.getElementById('ujian-filter-jenis'),
    ujianFilterRuangan: document.getElementById('ujian-filter-ruangan'),
    content: document.getElementById('schedule-content'),
    pagination: document.getElementById('schedule-pagination')
  };

  function resolveTabFromQuery() {
    const raw = new URLSearchParams(window.location.search).get('tab');
    return raw === 'ujian' ? 'ujian' : 'kuliah';
  }

  function syncTabUrl(tabKey) {
    const url = new URL(window.location.href);
    url.searchParams.set('tab', tabKey);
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

  function distinctRooms(rows) {
    const seen = {};
    rows.forEach(function (row) {
      const room = String(row.ruangan || '').trim();
      if (!room) return;
      const key = room.toLowerCase();
      if (!seen[key]) seen[key] = room;
    });
    return Object.keys(seen).map(function (k) { return seen[k]; }).sort(naturalRoomSort);
  }

  function parseMinutes(hhmm) {
    const match = /^(\d{1,2}):(\d{2})$/.exec(String(hhmm || '').trim());
    if (!match) return null;
    return Number(match[1]) * 60 + Number(match[2]);
  }

  function formatHourLabel(hourIndex) {
    return String(7 + hourIndex).padStart(2, '0') + ':00';
  }

  function formatIndonesianDate(isoDate) {
    const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(isoDate || '').trim());
    if (!match) return String(isoDate || '-');
    const date = new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]));
    return new Intl.DateTimeFormat('id-ID', {
      weekday: 'long',
      day: 'numeric',
      month: 'long',
      year: 'numeric'
    }).format(date);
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
    portal.clear(dom.content);
    const box = el('div', 'adm-empty-state');
    box.append(
      el('h3', 'adm-empty-state-title', title),
      el('p', 'adm-empty-state-desc', desc)
    );
    dom.content.appendChild(box);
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

  function renderRoomPagination(current, totalPages) {
    portal.clear(dom.pagination);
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
      state.roomPage = current - 1;
      renderKuliahView();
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
          state.roomPage = item;
          renderKuliahView();
        });
      }
      controls.appendChild(pageBtn);
    });

    const nextBtn = el('button', 'adm-page-btn');
    nextBtn.type = 'button';
    nextBtn.disabled = current >= totalPages;
    nextBtn.append(el('span', null, 'Berikutnya'), portal.icon('chevronRight'));
    nextBtn.addEventListener('click', function () {
      state.roomPage = current + 1;
      renderKuliahView();
    });
    controls.appendChild(nextBtn);

    dom.pagination.appendChild(controls);
  }

  function openSessionModal(row) {
    const list = el('dl', 'adm-detail-dl');
    const details = [
      ['Mata Kuliah', courseTitle(row)],
      ['Kelas', row.kodeKelas || '-'],
      ['Semester', portal.formatSemesterLabel(row.semesterAkademik) || '-'],
      ['Hari', DAY_NAME_BY_NUM[Number(row.hari)] || '-'],
      ['Waktu', (row.jamMulai || '-') + ' - ' + (row.jamSelesai || '-')],
      ['Ruangan', row.ruangan || '-'],
      ['Tipe Pertemuan', row.tipePertemuan || '-'],
      ['Dosen Pengajar', row.namaPengajar || row.nomorIndukPengajar || '-']
    ];
    details.forEach(function (pair) {
      list.append(el('dt', null, pair[0]), el('dd', null, String(pair[1])));
    });

    portal.openModal({
      title: 'Detail Jadwal Kuliah',
      body: list,
      actions: [{ label: 'Tutup', tone: 'neutral' }]
    });
  }

  function buildEventBlock(row) {
    const dayNum = Number(row.hari);
    const rawStart = parseMinutes(row.jamMulai);
    const rawEnd = parseMinutes(row.jamSelesai);
    if (dayNum < 1 || dayNum > 6 || rawStart === null || rawEnd === null || rawEnd <= rawStart) {
      return null;
    }

    const clampedStart = Math.max(START_MINUTE, Math.min(END_MINUTE - SLOT_MINUTES, rawStart));
    const clampedEnd = Math.max(clampedStart + SLOT_MINUTES, Math.min(END_MINUTE, rawEnd));
    const startSlot = Math.floor((clampedStart - START_MINUTE) / SLOT_MINUTES) + 1;
    const endSlot = Math.ceil((clampedEnd - START_MINUTE) / SLOT_MINUTES) + 1;
    const spanSlots = Math.max(1, Math.min(TOTAL_SLOTS - startSlot + 1, endSlot - startSlot));

    const typeKey = String(row.tipePertemuan || '').trim().toUpperCase();
    const typeClass = EVENT_TYPE_CLASS[typeKey] || 'adm-cal-event-other';

    const btn = el('button', 'adm-cal-event ' + typeClass);
    btn.type = 'button';
    btn.dataset.day = String(dayNum);
    btn.dataset.start = String(startSlot);
    btn.dataset.span = String(spanSlots);

    const meta = el('div', 'adm-cal-event-meta');
    meta.append(
      el('span', null, typeKey || 'KULIAH'),
      el('span', null, 'Kelas ' + (row.kodeKelas || '-'))
    );

    const title = el('div', 'adm-cal-event-title', courseTitle(row));
    const timeText = (row.jamMulai || '-') + ' - ' + (row.jamSelesai || '-');
    const lecturer = String(row.namaPengajar || '').trim();

    btn.append(meta, title, el('div', 'adm-cal-event-sub', timeText));
    if (lecturer) btn.appendChild(el('div', 'adm-cal-event-sub', lecturer));

    btn.addEventListener('click', function () {
      openSessionModal(row);
    });
    return btn;
  }

  function renderKuliahView() {
    const rooms = distinctRooms(state.kuliahRows);
    if (!rooms.length) {
      dom.roomTitle.textContent = 'Jadwal Kuliah Reguler';
      dom.roomSub.textContent = '';
      renderRoomPagination(1, 1);
      renderEmptyState(
        'Belum Ada Jadwal Kuliah Reguler',
        'Jadwal kuliah untuk semester ini belum tersedia. Tambahkan melalui menu Data Mata Kuliah & Jadwal.'
      );
      return;
    }

    const totalRooms = rooms.length;
    if (state.roomPage > totalRooms) state.roomPage = totalRooms;
    if (state.roomPage < 1) state.roomPage = 1;

    const activeRoom = rooms[state.roomPage - 1];
    const roomRows = state.kuliahRows.filter(function (row) {
      return String(row.ruangan || '').trim().toLowerCase() === activeRoom.toLowerCase();
    });

    dom.roomTitle.textContent = 'Ruangan: ' + activeRoom;
    dom.roomSub.textContent = portal.formatAngka(roomRows.length) + ' sesi terjadwal';

    const wrap = el('div', 'adm-cal-wrap');
    const grid = el('div', 'adm-cal-grid');
    grid.appendChild(el('div', 'adm-cal-corner', 'Jam'));

    DAYS.forEach(function (day) {
      const head = el('div', 'adm-cal-day-head', day.label);
      head.dataset.day = String(day.num);
      grid.appendChild(head);
    });

    for (let h = 0; h < HOUR_COUNT; h++) {
      const timeCell = el('div', 'adm-cal-time');
      timeCell.dataset.hour = String(h);
      timeCell.appendChild(el('span', null, formatHourLabel(h)));
      if (h === HOUR_COUNT - 1) {
        timeCell.appendChild(el('span', null, '18:00'));
      }
      grid.appendChild(timeCell);

      DAYS.forEach(function (day) {
        const bgCell = el('div', 'adm-cal-cell');
        bgCell.dataset.day = String(day.num);
        bgCell.dataset.hour = String(h);
        grid.appendChild(bgCell);
      });
    }

    roomRows.forEach(function (row) {
      const block = buildEventBlock(row);
      if (block) grid.appendChild(block);
    });

    wrap.appendChild(grid);
    portal.clear(dom.content);
    dom.content.appendChild(wrap);
    renderRoomPagination(state.roomPage, totalRooms);
  }

  function populateUjianRoomFilter() {
    const rooms = distinctRooms(state.ujianRows);
    const current = state.ujianRuangan;
    portal.clear(dom.ujianFilterRuangan);
    dom.ujianFilterRuangan.add(new Option('Semua Ruangan', ''));
    rooms.forEach(function (room) {
      dom.ujianFilterRuangan.add(new Option(room, room));
    });
    const stillExists = rooms.some(function (r) { return r === current; });
    state.ujianRuangan = stillExists ? current : '';
    dom.ujianFilterRuangan.value = state.ujianRuangan;
  }

  function buildExamCard(row) {
    const card = el('article', 'adm-exam-card');
    const jenis = String(row.jenisUjian || '').trim().toUpperCase();
    const isUas = jenis === 'UAS';

    const top = el('div', 'adm-exam-card-top');
    const badge = el('span', 'adm-badge ' + (isUas ? 'adm-badge-warning' : 'adm-badge-primary'), jenis || 'UJIAN');
    const timeWrap = el('span', 'adm-exam-time');
    timeWrap.append(portal.icon('clock'), el('span', null, (row.jamMulai || '-') + ' - ' + (row.jamSelesai || '-')));
    top.append(badge, timeWrap);

    const title = el('h4', 'adm-exam-title', courseTitle(row));

    const roomWrap = el('div', 'adm-exam-room');
    roomWrap.append(portal.icon('mapPin'), el('span', null, row.ruangan || '-'));

    card.append(top, title, roomWrap);
    return card;
  }

  function renderUjianView() {
    portal.clear(dom.pagination);
    dom.pagination.hidden = true;

    const q = state.ujianQuery.trim().toLowerCase();
    const filtered = state.ujianRows.filter(function (row) {
      if (state.ujianJenis && String(row.jenisUjian || '').trim().toUpperCase() !== state.ujianJenis) {
        return false;
      }
      if (state.ujianRuangan && String(row.ruangan || '').trim().toLowerCase() !== state.ujianRuangan.toLowerCase()) {
        return false;
      }
      if (q) {
        const hay = (courseTitle(row) + ' ' + (row.ruangan || '') + ' ' + (row.jenisUjian || '')).toLowerCase();
        if (hay.indexOf(q) === -1) return false;
      }
      return true;
    });

    if (!filtered.length) {
      const emptyMsg = state.ujianRows.length
        ? 'Tidak ada jadwal ujian yang sesuai dengan filter saat ini.'
        : 'Jadwal ujian untuk semester ini belum tersedia. Tambahkan melalui menu Data Mata Kuliah & Jadwal.';
      renderEmptyState('Jadwal Ujian Tidak Ditemukan', emptyMsg);
      return;
    }

    const sorted = filtered.slice().sort(function (a, b) {
      const dateCmp = String(a.tanggal || '').localeCompare(String(b.tanggal || ''));
      if (dateCmp !== 0) return dateCmp;
      const timeCmp = String(a.jamMulai || '').localeCompare(String(b.jamMulai || ''));
      if (timeCmp !== 0) return timeCmp;
      return naturalRoomSort(String(a.ruangan || ''), String(b.ruangan || ''));
    });

    const groups = [];
    const byDate = {};
    sorted.forEach(function (row) {
      const key = String(row.tanggal || '-');
      if (!byDate[key]) {
        byDate[key] = { date: key, rows: [] };
        groups.push(byDate[key]);
      }
      byDate[key].rows.push(row);
    });

    const container = el('div', 'adm-exam-groups');
    groups.forEach(function (group) {
      const section = el('section', 'adm-exam-day-group');
      section.appendChild(el('h3', 'adm-exam-day-title', formatIndonesianDate(group.date)));
      const grid = el('div', 'adm-exam-grid');
      group.rows.forEach(function (row) {
        grid.appendChild(buildExamCard(row));
      });
      section.appendChild(grid);
      container.appendChild(section);
    });

    portal.clear(dom.content);
    dom.content.appendChild(container);
  }

  function renderActiveTab() {
    const isKuliah = state.tab === 'kuliah';
    dom.kuliahHeader.classList.toggle('hidden', !isKuliah);
    dom.ujianToolbar.classList.toggle('hidden', isKuliah);
    if (isKuliah) renderKuliahView();
    else renderUjianView();
  }

  async function loadSchedules() {
    const token = ++state.loadToken;
    portal.clearBanner(dom.banner);
    portal.clear(dom.pagination);
    dom.pagination.hidden = true;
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
      populateUjianRoomFilter();
      renderActiveTab();
    } catch (err) {
      if (token !== state.loadToken) return;
      renderEmptyState('Gagal Memuat Jadwal', portal.errorMessage(err));
      portal.showBanner(dom.banner, 'danger', portal.errorMessage(err), { label: 'Coba Lagi', onClick: loadSchedules });
    }
  }

  function switchTab(tabKey, skipHistory) {
    if (tabKey !== 'kuliah' && tabKey !== 'ujian') return;
    state.tab = tabKey;
    dom.tabButtons.forEach(function (btn) {
      const active = btn.dataset.tab === tabKey;
      btn.classList.toggle('active', active);
      btn.setAttribute('aria-selected', String(active));
    });
    if (!skipHistory) syncTabUrl(tabKey);
    renderActiveTab();
  }

  function syncUjianSearchClearVisibility() {
    dom.btnClearUjianSearch.classList.toggle('hidden', !dom.ujianSearchInput.value);
  }

  function wireEvents() {
    dom.tabButtons.forEach(function (btn) {
      btn.addEventListener('click', function () {
        switchTab(btn.dataset.tab, false);
      });
    });

    dom.semesterSelect.addEventListener('change', function () {
      state.semester = dom.semesterSelect.value;
      state.roomPage = 1;
      loadSchedules();
    });

    const debouncedSearch = portal.debounce(function () {
      state.ujianQuery = dom.ujianSearchInput.value;
      renderUjianView();
    }, 250);
    dom.ujianSearchInput.addEventListener('input', function () {
      syncUjianSearchClearVisibility();
      debouncedSearch();
    });
    dom.btnClearUjianSearch.addEventListener('click', function () {
      dom.ujianSearchInput.value = '';
      syncUjianSearchClearVisibility();
      state.ujianQuery = '';
      dom.ujianSearchInput.focus();
      renderUjianView();
    });

    dom.ujianFilterJenis.addEventListener('change', function () {
      state.ujianJenis = dom.ujianFilterJenis.value;
      renderUjianView();
    });
    dom.ujianFilterRuangan.addEventListener('change', function () {
      state.ujianRuangan = dom.ujianFilterRuangan.value;
      renderUjianView();
    });
  }

  async function init() {
    wireEvents();
    const initialTab = resolveTabFromQuery();
    state.tab = initialTab;
    dom.tabButtons.forEach(function (btn) {
      const active = btn.dataset.tab === initialTab;
      btn.classList.toggle('active', active);
      btn.setAttribute('aria-selected', String(active));
    });
    dom.kuliahHeader.classList.toggle('hidden', initialTab !== 'kuliah');
    dom.ujianToolbar.classList.toggle('hidden', initialTab === 'kuliah');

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
