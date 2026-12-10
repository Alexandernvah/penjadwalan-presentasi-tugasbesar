(function () {
  'use strict';

  const profileBtn = document.getElementById('btn-lecturer-profile-menu');
  const dropdownPanel = document.getElementById('lecturer-dropdown-panel');
  const logoutBtn = document.getElementById('btn-lecturer-logout');

  if (profileBtn && dropdownPanel) {
    profileBtn.addEventListener('click', function (e) {
      e.stopPropagation();
      const isExpanded = profileBtn.getAttribute('aria-expanded') === 'true';
      profileBtn.setAttribute('aria-expanded', String(!isExpanded));
      dropdownPanel.classList.toggle('show');
    });

    document.addEventListener('click', function () {
      profileBtn.setAttribute('aria-expanded', 'false');
      dropdownPanel.classList.remove('show');
    });
  }

  if (logoutBtn) {
    logoutBtn.addEventListener('click', function () {
      if (typeof API !== 'undefined' && API.logout) {
        API.logout('index.html');
        return;
      }
      if (typeof API !== 'undefined' && API.clearAuth) {
        API.clearAuth();
      }
      window.location.replace('index.html');
    });
  }

  const selectSemester = document.getElementById('select-semester-jm');
  const bannerReadOnly = document.getElementById('banner-semester-readonly');

  const summaryMyCountEl = document.getElementById('summary-my-count');
  const summaryTotalCountEl = document.getElementById('summary-total-count');
  const summaryUnassignedCountEl = document.getElementById('summary-unassigned-count');

  const feedbackBanner = document.getElementById('jm-feedback-banner');
  const feedbackText = document.getElementById('jm-feedback-text');
  const btnCloseBanner = document.getElementById('btn-close-jm-banner');

  const countMengawasSayaEl = document.getElementById('count-mengawas-saya');
  const countUjianSemesterEl = document.getElementById('count-ujian-semester');
  const listMengawasSayaEl = document.getElementById('list-mengawas-saya');
  const listUjianSemesterEl = document.getElementById('list-ujian-semester');

  const filterButtons = document.querySelectorAll('.jm-filter-pills .jp-segmented-btn');
  const pillCountAll = document.getElementById('pill-count-all');
  const pillCountAvailable = document.getElementById('pill-count-available');
  const pillCountMine = document.getElementById('pill-count-mine');
  const pillCountNeed = document.getElementById('pill-count-need');
  const inputCariUjian = document.getElementById('input-cari-ujian');

  const modalBentrok = document.getElementById('modal-peringatan-bentrok-mengawas');
  const btnCloseModalBentrok = document.getElementById('btn-close-modal-bentrok-mengawas');
  const bentrokMessageEl = document.getElementById('bentrok-mengawas-message');
  const listKonflikEl = document.getElementById('list-konflik-mengawas');
  const btnBatalOverride = document.getElementById('btn-batal-override-mengawas');
  const btnKonfirmasiOverride = document.getElementById('btn-konfirmasi-override-mengawas');

  const modalBatalkan = document.getElementById('modal-batalkan-mengawas');
  const btnCloseModalBatalkan = document.getElementById('btn-close-modal-batalkan');
  const batalExamNameEl = document.getElementById('batal-mengawas-exam-name');
  const btnCancelBatal = document.getElementById('btn-cancel-batal-mengawas');
  const btnConfirmBatal = document.getElementById('btn-confirm-batal-mengawas');

  const BULAN_SINGKAT = ['JAN', 'FEB', 'MAR', 'APR', 'MEI', 'JUN', 'JUL', 'AGU', 'SEP', 'OKT', 'NOV', 'DES'];
  const NAMA_HARI = ['Minggu', 'Senin', 'Selasa', 'Rabu', 'Kamis', 'Jumat', 'Sabtu'];
  const DEFAULT_MAX_PROCTORS = 3;

  const ICONS = {
    calendar: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="4" width="18" height="18" rx="2" ry="2"></rect><line x1="16" y1="2" x2="16" y2="6"></line><line x1="8" y1="2" x2="8" y2="6"></line><line x1="3" y1="10" x2="21" y2="10"></line></svg>',
    clock: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="10"></circle><polyline points="12 6 12 12 16 14"></polyline></svg>',
    mapPin: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M21 10c0 7-9 13-9 13s-9-6-9-13a9 9 0 0 1 18 0z"></path><circle cx="12" cy="10" r="3"></circle></svg>',
    users: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2"></path><circle cx="9" cy="7" r="4"></circle><path d="M23 21v-2a4 4 0 0 0-3-3.87"></path><path d="M16 3.13a4 4 0 0 1 0 7.75"></path></svg>',
    check: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polyline points="20 6 9 17 4 12"></polyline></svg>',
    trash: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><line x1="18" y1="6" x2="6" y2="18"></line><line x1="6" y1="6" x2="18" y2="18"></line></svg>',
    warning: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"></path><line x1="12" y1="9" x2="12" y2="13"></line><line x1="12" y1="17" x2="12.01" y2="17"></line></svg>'
  };

  const state = {
    selectedSemester: '',
    isSemesterTerbaru: true,
    myProctoringList: [],
    semesterExams: [],
    activeFilter: 'ALL',
    searchQuery: '',
    pendingCancelExam: null,
    pendingOverrideExamId: null
  };

  function syncReadOnlyUi() {
    if (bannerReadOnly) {
      bannerReadOnly.classList.toggle('hidden', state.isSemesterTerbaru);
    }
  }

  function populateSemesterDropdown(options, selectedKode) {
    if (!selectSemester) return;
    clear(selectSemester);
    const list = Array.isArray(options) ? options : [];
    if (list.length === 0) {
      selectSemester.add(new Option('Semester belum tersedia', ''));
      return;
    }
    list.forEach(function (opt) {
      selectSemester.add(new Option(opt.label, opt.kode));
    });
    selectSemester.value = selectedKode || list[0].kode;
    if (!selectSemester.value) {
      selectSemester.selectedIndex = 0;
    }
  }

  let lastFocusedElement = null;

  function el(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined && text !== null) node.textContent = text;
    return node;
  }

  function icon(name) {
    const holder = document.createElement('template');
    holder.innerHTML = ICONS[name] || '';
    return holder.content.firstElementChild;
  }

  function clear(node) {
    if (!node) return;
    while (node.firstChild) node.removeChild(node.firstChild);
  }

  function parseIsoDate(iso) {
    const parts = String(iso || '').split('-').map(function (p) { return parseInt(p, 10); });
    if (parts.length !== 3 || parts.some(isNaN)) return null;
    return new Date(parts[0], parts[1] - 1, parts[2]);
  }

  function dateParts(iso) {
    const d = parseIsoDate(iso);
    if (!d) return { day: '-', month: '-', year: '-', hari: '-', bulanTitle: '-' };
    const bulan = BULAN_SINGKAT[d.getMonth()];
    return {
      day: String(d.getDate()).padStart(2, '0'),
      month: bulan,
      year: String(d.getFullYear()),
      hari: NAMA_HARI[d.getDay()],
      bulanTitle: bulan.charAt(0) + bulan.slice(1).toLowerCase()
    };
  }

  function formatFullDateLabel(item) {
    const p = dateParts(item.tanggal);
    const hariLabel = item.hari || p.hari;
    return hariLabel + ', ' + p.day + ' ' + p.bulanTitle + ' ' + p.year;
  }

  function formatTimeRange(mulai, selesai) {
    return (mulai || '-') + ' - ' + (selesai || '-') + ' WIB';
  }

  function formatAcademicEyebrow(item) {
    const parts = [];
    if (item.kodeMatkul) parts.push(item.kodeMatkul);
    if (item.jenisUjian) parts.push(item.jenisUjian);
    return parts.join(' \u00b7 ');
  }

  function formatFullCourseIdentifier(item) {
    const parts = [];
    if (item.kodeMatkul) parts.push(item.kodeMatkul);
    if (item.namaMatkul) parts.push(item.namaMatkul);
    if (item.jenisUjian) parts.push(item.jenisUjian);
    return parts.join(' \u00b7 ');
  }

  function getMaxProctors(item) {
    const raw = Number(item && item.maxPengawas);
    return raw > 0 ? raw : DEFAULT_MAX_PROCTORS;
  }

  function isExamFull(item) {
    return Number((item && item.jumlahPengawas) || 0) >= getMaxProctors(item);
  }

  function buildAuthHeaders() {
    const headers = {
      'Accept': 'application/json',
      'Content-Type': 'application/json'
    };
    const token = (typeof API !== 'undefined' && API.getToken) ? API.getToken() : localStorage.getItem('jwt_token');
    if (token) {
      headers['Authorization'] = 'Bearer ' + token;
    }
    return headers;
  }

  function getCurrentLecturerNidn() {
    const authNidn = localStorage.getItem('auth_id');
    if (authNidn) return String(authNidn).trim();
    try {
      const profile = JSON.parse(localStorage.getItem('user_profile') || '{}');
      if (profile.nidn) return String(profile.nidn).trim();
      if (profile.id) return String(profile.id).trim();
    } catch (e) {
      return '';
    }
    return '';
  }

  function showFeedback(message, isError) {
    if (!feedbackBanner || !feedbackText) return;
    feedbackText.textContent = message;
    feedbackBanner.classList.remove('hidden', 'banner-success', 'banner-danger');
    feedbackBanner.classList.add(isError ? 'banner-danger' : 'banner-success');
  }

  function hideFeedback() {
    if (!feedbackBanner) return;
    feedbackBanner.classList.add('hidden');
  }

  if (btnCloseBanner) {
    btnCloseBanner.addEventListener('click', hideFeedback);
  }

  function openModal(modal, focusTarget) {
    if (!modal) return;
    lastFocusedElement = document.activeElement;
    modal.classList.remove('hidden');
    modal.classList.add('active');
    if (focusTarget && typeof focusTarget.focus === 'function') {
      focusTarget.focus();
    }
  }

  function closeModal(modal) {
    if (!modal || !modal.classList.contains('active')) return;
    modal.classList.remove('active');
    if (lastFocusedElement && typeof lastFocusedElement.focus === 'function') {
      lastFocusedElement.focus();
    }
    lastFocusedElement = null;
  }

  function dateBlock(item) {
    const p = dateParts(item.tanggal);
    const hariLabel = (item.hari || p.hari || '-').toUpperCase();
    const block = el('div', 'jp-date-block jm-date-block');
    block.appendChild(el('span', 'jp-date-month', p.month));
    block.appendChild(el('span', 'jp-date-day', p.day));
    block.appendChild(el('span', 'jp-date-year jm-date-weekday', hariLabel));
    return block;
  }

  function inlineMetaItem(iconName, text) {
    const item = el('span', 'jp-meta-inline-item');
    item.appendChild(icon(iconName));
    item.appendChild(el('span', null, text));
    return item;
  }

  function buildMetaDot() {
    const sep = el('span', 'jp-meta-dot');
    sep.setAttribute('aria-hidden', 'true');
    return sep;
  }

  function buildExamMetaLine(item) {
    const meta = el('div', 'jp-meta-inline');
    meta.appendChild(inlineMetaItem('calendar', formatFullDateLabel(item)));
    meta.appendChild(buildMetaDot());
    meta.appendChild(inlineMetaItem('clock', formatTimeRange(item.jamMulai, item.jamSelesai)));
    meta.appendChild(buildMetaDot());
    meta.appendChild(inlineMetaItem('mapPin', item.ruangan || '-'));
    return meta;
  }

  function buildProctorsRow(item, isMySection) {
    const proctors = item.pengawasList || [];
    const maxProctors = getMaxProctors(item);
    const capacityTag = '(' + proctors.length + '/' + maxProctors + ')';
    const currentNidn = getCurrentLecturerNidn();
    const row = el('div', 'jm-proctors-row');
    row.appendChild(icon('users'));

    if (!proctors.length) {
      row.appendChild(el('span', 'jm-proctors-empty-text', 'Belum ada dosen pengawas terdaftar ' + capacityTag));
      return row;
    }

    if (isMySection) {
      const coProctors = proctors.filter(function (p) {
        return currentNidn ? p.nidn !== currentNidn : false;
      });
      if (coProctors.length > 0) {
        row.appendChild(el('span', 'jm-proctors-label', 'Rekan Pengawas ' + capacityTag + ':'));
        row.appendChild(el('span', 'jm-proctors-names', coProctors.map(function (p) { return p.nama; }).join(', ')));
      } else {
        row.appendChild(el('span', 'jm-proctors-label', 'Pengawas ' + capacityTag + ':'));
        row.appendChild(el('span', 'jm-proctors-names', proctors.map(function (p) { return p.nama; }).join(', ')));
      }
      return row;
    }

    row.appendChild(el('span', 'jm-proctors-label', 'Pengawas ' + capacityTag + ':'));
    row.appendChild(el('span', 'jm-proctors-names', proctors.map(function (p) { return p.nama; }).join(', ')));
    return row;
  }

  function buildCardStatusPill(statusType, item) {
    if (statusType === 'CONFLICT') {
      const pill = el('span', 'jm-status-pill jm-status-danger');
      pill.appendChild(icon('warning'));
      pill.appendChild(el('span', null, 'Bentrok'));
      return pill;
    }
    if (statusType === 'SCHEDULED') {
      const pill = el('span', 'jm-status-pill jm-status-success');
      pill.appendChild(icon('check'));
      pill.appendChild(el('span', null, 'Terjadwal'));
      return pill;
    }
    if (statusType === 'FULL') {
      const maxProctors = getMaxProctors(item);
      return el('span', 'jm-status-pill jm-status-neutral', 'Penuh (' + maxProctors + '/' + maxProctors + ')');
    }
    if (statusType === 'NEED_PROCTOR') {
      return el('span', 'jm-status-pill jm-status-warning', 'Butuh Pengawas');
    }
    return null;
  }

  function updateSummaryAndCounts() {
    const myCount = state.myProctoringList.length;
    const allExams = state.semesterExams;
    const totalCount = allExams.length;
    const unassignedCount = allExams.filter(function (e) { return e.jumlahPengawas === 0; }).length;
    const availableCount = allExams.filter(function (e) { return !e.isAssignedToMe && !isExamFull(e); }).length;
    const mineCount = allExams.filter(function (e) { return e.isAssignedToMe; }).length;

    if (summaryMyCountEl) summaryMyCountEl.textContent = myCount + ' Ujian Dipilih';
    if (summaryTotalCountEl) summaryTotalCountEl.textContent = totalCount + ' Jadwal Ujian';
    if (summaryUnassignedCountEl) summaryUnassignedCountEl.textContent = unassignedCount + ' Ujian (0 Pengawas)';

    if (countMengawasSayaEl) countMengawasSayaEl.textContent = myCount + ' Ujian';

    if (pillCountAll) pillCountAll.textContent = '(' + totalCount + ')';
    if (pillCountAvailable) pillCountAvailable.textContent = '(' + availableCount + ')';
    if (pillCountMine) pillCountMine.textContent = '(' + mineCount + ')';
    if (pillCountNeed) pillCountNeed.textContent = '(' + unassignedCount + ')';
  }

  function renderMyProctoringList() {
    clear(listMengawasSayaEl);
    const items = state.myProctoringList;
    if (!items.length) {
      listMengawasSayaEl.appendChild(
        el('div', 'jp-empty jm-empty-state', 'Anda belum memilih jadwal mengawas pada semester ini. Silakan pilih dari daftar ujian di bawah.')
      );
      return;
    }

    items.forEach(function (item) {
      const isUas = item.jenisUjian === 'UAS';
      const card = el('article', 'jp-event-card jm-exam-card ' + (isUas ? 'jp-accent-uas' : 'jp-accent-uts'));
      card.appendChild(dateBlock(item));

      const content = el('div', 'jp-event-content jm-card-content');
      content.appendChild(el('div', 'jm-eyebrow', formatAcademicEyebrow(item)));
      content.appendChild(el('h3', 'jp-card-title jm-card-title', item.namaMatkul));
      content.appendChild(buildExamMetaLine(item));
      content.appendChild(buildProctorsRow(item, true));

      if (item.hasConflict && item.conflictDetails && item.conflictDetails.length > 0) {
        const conflictNote = el('div', 'jm-conflict-note');
        conflictNote.appendChild(icon('warning'));
        conflictNote.appendChild(el('span', null, 'Beririsan dengan: ' + item.conflictDetails.join('; ')));
        content.appendChild(conflictNote);
      }
      card.appendChild(content);

      const rightCol = el('div', 'jm-card-right');
      const statusPill = buildCardStatusPill(item.hasConflict ? 'CONFLICT' : 'SCHEDULED', item);
      if (statusPill) {
        rightCol.appendChild(statusPill);
      }

      const actionZone = el('div', 'jm-action-group');
      const btnCancel = el('button', 'jm-btn-cancel');
      btnCancel.type = 'button';
      btnCancel.disabled = !state.isSemesterTerbaru;
      btnCancel.appendChild(icon('trash'));
      btnCancel.appendChild(el('span', null, 'Batalkan'));
      btnCancel.addEventListener('click', function () {
        if (!state.isSemesterTerbaru) return;
        openBatalkanModal(item);
      });

      actionZone.appendChild(btnCancel);
      rightCol.appendChild(actionZone);
      card.appendChild(rightCol);

      listMengawasSayaEl.appendChild(card);
    });
  }

  function getFilteredSemesterExams() {
    const keyword = (state.searchQuery || '').trim().toLowerCase();
    return state.semesterExams.filter(function (item) {
      if (state.activeFilter === 'AVAILABLE' && (item.isAssignedToMe || isExamFull(item))) return false;
      if (state.activeFilter === 'MINE' && !item.isAssignedToMe) return false;
      if (state.activeFilter === 'NEED_PROCTOR' && item.jumlahPengawas !== 0) return false;

      if (!keyword) return true;
      const haystack = [
        item.kodeMatkul,
        item.namaMatkul,
        item.jenisUjian,
        item.ruangan,
        item.hari,
        item.tanggal
      ].join(' ').toLowerCase();
      return haystack.indexOf(keyword) !== -1;
    });
  }

  function renderSemesterExams() {
    clear(listUjianSemesterEl);
    const filtered = getFilteredSemesterExams();
    if (countUjianSemesterEl) {
      countUjianSemesterEl.textContent = filtered.length + ' Ujian';
    }

    if (!filtered.length) {
      listUjianSemesterEl.appendChild(
        el('div', 'jp-empty jm-empty-state', 'Tidak ada jadwal ujian yang sesuai dengan filter atau kata kunci pencarian.')
      );
      return;
    }

    filtered.forEach(function (item) {
      const isUas = item.jenisUjian === 'UAS';
      const card = el('article', 'jp-event-card jm-exam-card ' + (isUas ? 'jp-accent-uas' : 'jp-accent-uts'));
      card.appendChild(dateBlock(item));

      const content = el('div', 'jp-event-content jm-card-content');
      content.appendChild(el('div', 'jm-eyebrow', formatAcademicEyebrow(item)));
      content.appendChild(el('h3', 'jp-card-title jm-card-title', item.namaMatkul));
      content.appendChild(buildExamMetaLine(item));
      content.appendChild(buildProctorsRow(item, false));

      if (item.hasConflict && item.conflictDetails && item.conflictDetails.length > 0) {
        const conflictNote = el('div', 'jm-conflict-note');
        conflictNote.appendChild(icon('warning'));
        conflictNote.appendChild(el('span', null, 'Beririsan dengan: ' + item.conflictDetails.join('; ')));
        content.appendChild(conflictNote);
      }

      card.appendChild(content);

      const rightCol = el('div', 'jm-card-right');
      const full = isExamFull(item);
      let statusType = null;
      if (item.isAssignedToMe && item.hasConflict) {
        statusType = 'CONFLICT';
      } else if (item.isAssignedToMe) {
        statusType = 'SCHEDULED';
      } else if (full) {
        statusType = 'FULL';
      } else if (item.hasConflict) {
        statusType = 'CONFLICT';
      } else if (item.jumlahPengawas === 0) {
        statusType = 'NEED_PROCTOR';
      }
      const statusPill = statusType ? buildCardStatusPill(statusType, item) : null;
      if (statusPill) {
        rightCol.appendChild(statusPill);
      }

      const actionZone = el('div', 'jm-action-group');
      if (item.isAssignedToMe) {
        const badgeBtn = el('button', 'jm-btn-selected');
        badgeBtn.type = 'button';
        badgeBtn.disabled = true;
        badgeBtn.appendChild(icon('check'));
        badgeBtn.appendChild(el('span', null, 'Sudah Dipilih'));
        actionZone.appendChild(badgeBtn);
      } else if (full) {
        const maxProctors = getMaxProctors(item);
        const fullBtn = el('button', 'jm-btn-full');
        fullBtn.type = 'button';
        fullBtn.disabled = true;
        fullBtn.appendChild(el('span', null, 'Penuh (' + maxProctors + '/' + maxProctors + ')'));
        actionZone.appendChild(fullBtn);
      } else {
        const selectBtn = el('button', 'jm-btn-select');
        selectBtn.type = 'button';
        selectBtn.disabled = !state.isSemesterTerbaru;
        selectBtn.appendChild(icon('check'));
        selectBtn.appendChild(el('span', null, 'Pilih Mengawas'));
        selectBtn.addEventListener('click', function () {
          if (!state.isSemesterTerbaru) return;
          submitPilihMengawas(item.idUjian, false);
        });
        actionZone.appendChild(selectBtn);
      }

      rightCol.appendChild(actionZone);
      card.appendChild(rightCol);
      listUjianSemesterEl.appendChild(card);
    });
  }

  filterButtons.forEach(function (btn) {
    btn.addEventListener('click', function () {
      const filter = btn.getAttribute('data-filter') || 'ALL';
      state.activeFilter = filter;
      filterButtons.forEach(function (b) {
        const active = b.getAttribute('data-filter') === filter;
        b.classList.toggle('active', active);
        b.classList.toggle('is-active', active);
        b.setAttribute('aria-pressed', String(active));
      });
      renderSemesterExams();
    });
  });

  if (inputCariUjian) {
    inputCariUjian.addEventListener('input', function () {
      state.searchQuery = inputCariUjian.value || '';
      renderSemesterExams();
    });
  }

  function openBatalkanModal(exam) {
    state.pendingCancelExam = exam;
    if (batalExamNameEl) {
      batalExamNameEl.textContent = formatFullCourseIdentifier(exam) + ' (' + formatFullDateLabel(exam) + ')';
    }
    openModal(modalBatalkan, btnCancelBatal);
  }

  function openBentrokModal(message, conflicts, idUjian) {
    state.pendingOverrideExamId = idUjian;
    if (bentrokMessageEl) {
      bentrokMessageEl.textContent = message || 'Jadwal mengawas bentrok dengan jadwal Anda.';
    }
    clear(listKonflikEl);
    (conflicts || []).forEach(function (item) {
      listKonflikEl.appendChild(el('li', null, item));
    });
    openModal(modalBentrok, btnBatalOverride);
  }

  async function submitPilihMengawas(idUjian, override) {
    if (!state.isSemesterTerbaru) return;
    try {
      const response = await fetch('/api/dosen/jadwal-mengawas', {
        method: 'POST',
        credentials: 'include',
        headers: buildAuthHeaders(),
        body: JSON.stringify({ idUjian: idUjian, override: Boolean(override) })
      });

      const data = await response.json().catch(function () { return {}; });

      if (response.status === 409 && data && data.conflict) {
        openBentrokModal(data.message, data.conflicts, idUjian);
        return;
      }

      if (!response.ok) {
        showFeedback((data && data.message) || 'Gagal menyimpan jadwal mengawas.', true);
        if (response.status === 409) {
          await loadJadwalMengawas();
        }
        return;
      }

      closeModal(modalBentrok);
      showFeedback((data && data.message) || 'Jadwal Berhasil Disimpan', false);
      await loadJadwalMengawas();
    } catch (err) {
      console.error('Error choosing proctoring schedule:', err);
      showFeedback('Terjadi kesalahan jaringan saat menyimpan jadwal mengawas.', true);
    }
  }

  async function confirmBatalkanMengawas() {
    if (!state.isSemesterTerbaru || !state.pendingCancelExam) return;
    const idUjian = state.pendingCancelExam.idUjian;
    try {
      const response = await fetch('/api/dosen/jadwal-mengawas/' + encodeURIComponent(idUjian), {
        method: 'DELETE',
        credentials: 'include',
        headers: buildAuthHeaders()
      });

      const data = await response.json().catch(function () { return {}; });
      closeModal(modalBatalkan);
      state.pendingCancelExam = null;

      if (!response.ok) {
        showFeedback((data && data.message) || 'Gagal membatalkan jadwal mengawas.', true);
        return;
      }

      showFeedback((data && data.message) || 'Jadwal mengawas berhasil dibatalkan.', false);
      await loadJadwalMengawas();
    } catch (err) {
      console.error('Error canceling proctoring schedule:', err);
      closeModal(modalBatalkan);
      showFeedback('Terjadi kesalahan jaringan saat membatalkan jadwal mengawas.', true);
    }
  }

  if (btnKonfirmasiOverride) {
    btnKonfirmasiOverride.addEventListener('click', function () {
      const idUjian = state.pendingOverrideExamId;
      state.pendingOverrideExamId = null;
      if (idUjian === null || idUjian === undefined) {
        closeModal(modalBentrok);
        return;
      }
      submitPilihMengawas(idUjian, true);
    });
  }

  if (btnConfirmBatal) {
    btnConfirmBatal.addEventListener('click', confirmBatalkanMengawas);
  }

  function wireModalClose(modal, buttons) {
    if (!modal) return;
    buttons.forEach(function (btn) {
      if (btn) {
        btn.addEventListener('click', function () {
          closeModal(modal);
        });
      }
    });
    modal.addEventListener('click', function (e) {
      if (e.target === modal) {
        closeModal(modal);
      }
    });
  }

  wireModalClose(modalBentrok, [btnCloseModalBentrok, btnBatalOverride]);
  wireModalClose(modalBatalkan, [btnCloseModalBatalkan, btnCancelBatal]);

  document.addEventListener('keydown', function (e) {
    if (e.key !== 'Escape') return;
    closeModal(modalBentrok);
    closeModal(modalBatalkan);
  });

  async function loadJadwalMengawas() {
    try {
      const url = state.selectedSemester
        ? '/api/dosen/jadwal-mengawas?semester=' + encodeURIComponent(state.selectedSemester)
        : '/api/dosen/jadwal-mengawas';
      const response = await fetch(url, {
        method: 'GET',
        credentials: 'include',
        cache: 'no-store',
        headers: buildAuthHeaders()
      });

      if (!response.ok) {
        throw new Error('HTTP ' + response.status);
      }

      const data = await response.json();

      state.selectedSemester = data.selectedSemester || data.semesterCode || '';
      state.isSemesterTerbaru = data.isSemesterTerbaru !== false;
      state.myProctoringList = data.myProctoringList || [];
      state.semesterExams = data.semesterExams || [];

      populateSemesterDropdown(data.semesterOptions || [], state.selectedSemester);
      syncReadOnlyUi();
      updateSummaryAndCounts();
      renderMyProctoringList();
      renderSemesterExams();
    } catch (err) {
      console.error('Error loading jadwal mengawas:', err);
      showFeedback('Gagal memuat data jadwal mengawas ujian. Silakan muat ulang halaman.', true);
      clear(listMengawasSayaEl);
      clear(listUjianSemesterEl);
      listMengawasSayaEl.appendChild(el('div', 'jp-empty jm-empty-state', 'Jadwal mengawas tidak dapat ditampilkan.'));
      listUjianSemesterEl.appendChild(el('div', 'jp-empty jm-empty-state', 'Daftar ujian semester tidak dapat ditampilkan.'));
    }
  }

  if (selectSemester) {
    selectSemester.addEventListener('change', function () {
      hideFeedback();
      state.selectedSemester = this.value || '';
      loadJadwalMengawas();
    });
  }

  function resetAndLoad() {
    state.selectedSemester = '';
    if (selectSemester) selectSemester.value = '';
    loadJadwalMengawas();
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', resetAndLoad);
  } else {
    resetAndLoad();
  }
  window.addEventListener('pageshow', function (event) {
    if (event.persisted) {
      resetAndLoad();
    }
  });
})();
