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
  const END_MINUTE = 19 * 60;
  const SLOT_MINUTES = 30;
  const TOTAL_SLOTS = (END_MINUTE - START_MINUTE) / SLOT_MINUTES;
  const HOUR_COUNT = (END_MINUTE - START_MINUTE) / 60;
  const MAX_LANES = 8;
  const EXAM_PAGE_SIZE = 4;

  const EVENT_TYPE_CLASS = {
    KULIAH: 'adm-cal-event-kuliah',
    RESPONSI: 'adm-cal-event-responsi',
    PRAKTIKUM: 'adm-cal-event-praktikum'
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
    kuliahHeader: document.getElementById('kuliah-header'),
    roomTitle: document.getElementById('room-header-title'),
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

  function formatHourLabel(hourIndex) {
    return String(7 + hourIndex).padStart(2, '0') + ':00';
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

  function toCalendarEntry(row) {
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

    return {
      row: row,
      dayNum: dayNum,
      startSlot: startSlot,
      endSlot: startSlot + spanSlots,
      spanSlots: spanSlots,
      lane: 1
    };
  }

  function buildDayClusters(entries) {
    const sorted = entries.slice().sort(function (a, b) {
      if (a.startSlot !== b.startSlot) return a.startSlot - b.startSlot;
      if (a.endSlot !== b.endSlot) return a.endSlot - b.endSlot;
      return naturalRoomSort(String(a.row.ruangan || ''), String(b.row.ruangan || ''));
    });

    const clusters = [];
    let current = null;
    sorted.forEach(function (entry) {
      if (!current || entry.startSlot >= current.endSlot) {
        current = { startSlot: entry.startSlot, endSlot: entry.endSlot, items: [entry], cols: 1 };
        clusters.push(current);
      } else {
        current.items.push(entry);
        if (entry.endSlot > current.endSlot) current.endSlot = entry.endSlot;
      }
    });

    clusters.forEach(function (cluster) {
      const laneEnds = [];
      cluster.items.forEach(function (entry) {
        let laneIndex = -1;
        for (let i = 0; i < laneEnds.length; i++) {
          if (laneEnds[i] <= entry.startSlot) {
            laneIndex = i;
            break;
          }
        }
        if (laneIndex === -1) {
          if (laneEnds.length < MAX_LANES) {
            laneIndex = laneEnds.length;
            laneEnds.push(entry.endSlot);
          } else {
            laneIndex = MAX_LANES - 1;
            laneEnds[laneIndex] = Math.max(laneEnds[laneIndex], entry.endSlot);
          }
        } else {
          laneEnds[laneIndex] = entry.endSlot;
        }
        entry.lane = laneIndex + 1;
      });
      cluster.cols = Math.max(1, laneEnds.length);
    });

    return clusters;
  }

  // Blok di kalender hanya memuat nama mata kuliah dan kelas; warna menunjukkan tipe pertemuan (lihat legenda).
  // Waktu, ruangan, tipe pertemuan, dan dosen pengajar ada di pop-up "Lihat detail".
  function buildEventBlock(entry, clusterStartSlot) {
    const row = entry.row;
    const typeKey = String(row.tipePertemuan || '').trim().toUpperCase();
    const typeClass = EVENT_TYPE_CLASS[typeKey] || 'adm-cal-event-other';
    const judul = courseTitle(row);
    const kelasText = 'Kelas ' + (row.kodeKelas || '-');

    const block = el('div', 'adm-cal-event ' + typeClass);
    block.dataset.lane = String(entry.lane);
    block.dataset.relStart = String(entry.startSlot - clusterStartSlot + 1);
    block.dataset.span = String(entry.spanSlots);
    block.title = judul + ' - ' + kelasText;

    const link = el('button', 'adm-cal-event-link', 'Lihat detail');
    link.type = 'button';
    link.setAttribute('aria-label', 'Lihat detail ' + judul + ', ' + kelasText);
    link.addEventListener('click', function () {
      openSessionModal(row);
    });

    // Kata "Kelas" dibungkus sendiri agar bisa disembunyikan pada blok 30 menit yang sangat sempit (tersisa huruf kelasnya).
    const kelas = el('div', 'adm-cal-event-kelas');
    kelas.append(el('span', 'adm-cal-event-kelas-label', 'Kelas '), document.createTextNode(row.kodeKelas || '-'));

    block.append(
      el('div', 'adm-cal-event-title', judul),
      kelas,
      link
    );
    return block;
  }

  function renderKuliahView() {
    dom.roomTitle.textContent = 'Jadwal Kuliah Mingguan';

    const entries = state.kuliahRows.map(toCalendarEntry).filter(Boolean);
    if (!entries.length) {
      renderEmptyState(
        'Belum Ada Jadwal Kuliah Reguler',
        'Jadwal kuliah untuk semester ini belum tersedia. Tambahkan melalui menu Data Mata Kuliah & Jadwal.'
      );
      return;
    }

    const wrap = el('div', 'adm-cal-wrap');
    const grid = el('div', 'adm-cal-grid');

    // Sesi yang jamnya bertumpuk ditaruh berdampingan; kolom hari dilebarkan sesuai jumlah sesi berdampingan terbanyak
    // pada hari itu, jadi blok tidak terjepit (kalender bisa digeser ke samping).
    const clustersByDay = {};
    DAYS.forEach(function (day) {
      const dayEntries = entries.filter(function (entry) { return entry.dayNum === day.num; });
      const clusters = buildDayClusters(dayEntries);
      clustersByDay[day.num] = clusters;
      const lanes = clusters.reduce(function (max, cluster) { return Math.max(max, cluster.cols); }, 1);
      grid.style.setProperty('--lanes-' + day.num, String(lanes));
    });

    grid.appendChild(el('div', 'adm-cal-corner', 'Jam'));

    DAYS.forEach(function (day) {
      // Label dibungkus agar bisa menempel di area yang terlihat saat kolom hari yang lebar digeser.
      const head = el('div', 'adm-cal-day-head');
      head.appendChild(el('span', 'adm-cal-day-label', day.label));
      head.dataset.day = String(day.num);
      grid.appendChild(head);

      const guide = el('div', 'adm-cal-col-guide');
      guide.dataset.day = String(day.num);
      grid.appendChild(guide);
    });

    for (let h = 0; h < HOUR_COUNT; h++) {
      const timeCell = el('div', 'adm-cal-time', formatHourLabel(h));
      timeCell.dataset.hour = String(h);
      grid.appendChild(timeCell);
    }

    DAYS.forEach(function (day) {
      clustersByDay[day.num].forEach(function (cluster) {
        const clusterSpan = cluster.endSlot - cluster.startSlot;
        const clusterEl = el('div', 'adm-cal-cluster');
        clusterEl.dataset.day = String(day.num);
        clusterEl.dataset.start = String(cluster.startSlot);
        clusterEl.dataset.span = String(clusterSpan);
        clusterEl.dataset.cols = String(cluster.cols);
        clusterEl.dataset.rows = String(clusterSpan);

        cluster.items.forEach(function (entry) {
          clusterEl.appendChild(buildEventBlock(entry, cluster.startSlot));
        });
        grid.appendChild(clusterEl);
      });
    });

    wrap.appendChild(grid);
    dom.ujianTableSection.classList.add('hidden');
    dom.content.classList.remove('hidden');
    portal.clear(dom.content);
    dom.content.appendChild(wrap);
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
    dom.kuliahHeader.classList.toggle('hidden', !isKuliah);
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
    dom.kuliahHeader.classList.toggle('hidden', initialTab !== 'kuliah');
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
