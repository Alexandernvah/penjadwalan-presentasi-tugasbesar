(function () {
  'use strict';

  const portal = window.MahasiswaPortal;
  const el = portal.el;

  const banner = document.getElementById('page-banner');
  const contentRoot = document.getElementById('jadwal-content');
  const semesterSelect = document.getElementById('filter-semester-mhs');
  const badgeStatusPekan = document.getElementById('mhs-badge-status-pekan');
  const inputTanggalPekan = document.getElementById('mhs-input-tanggal');
  const btnMingguIni = document.getElementById('mhs-btn-minggu-ini');
  const btnAwalUts = document.getElementById('mhs-btn-awal-uts');
  const btnAwalUas = document.getElementById('mhs-btn-awal-uas');
  const btnPekanSebelumnya = document.getElementById('mhs-btn-pekan-sebelumnya');
  const btnPekanSelanjutnya = document.getElementById('mhs-btn-pekan-selanjutnya');
  const labelRentangPekan = document.getElementById('mhs-label-rentang-pekan');
  const kalenderGrid = document.getElementById('mhs-kalender-grid');

  const drawerOverlay = document.getElementById('drawer-detail-jadwal');
  const drawerPanel = drawerOverlay.querySelector('.mhs-drawer-panel');
  const closeDrawerButton = document.getElementById('btn-tutup-drawer');
  const drawerFields = document.getElementById('drawer-detail-fields');
  const drawerMemberList = document.getElementById('drawer-anggota-list');

  let drawerOpener = null;
  let activeSemester = '';
  let activeTanggalMulai = '';
  let currentKalender = null;
  let currentJadwalList = [];

  function todayIso() {
    const now = new Date();
    const y = now.getFullYear();
    const m = String(now.getMonth() + 1).padStart(2, '0');
    const d = String(now.getDate()).padStart(2, '0');
    return y + '-' + m + '-' + d;
  }

  function pillClassForStatus(statusKode) {
    if (statusKode === 'HARI_INI') return 'mhs-jadwal-pill mhs-jadwal-pill-today';
    if (statusKode === 'AKAN_DATANG') return 'mhs-jadwal-pill mhs-jadwal-pill-upcoming';
    return 'mhs-jadwal-pill mhs-jadwal-pill-done';
  }

  function renderLoading() {
    portal.clear(contentRoot);
    const card = el('section', 'mhs-card');
    card.appendChild(el('p', 'mhs-loading', 'Memuat jadwal presentasi...'));
    contentRoot.appendChild(card);
  }

  function renderEmptySchedule() {
    portal.clear(contentRoot);
    const card = el('section', 'mhs-card mhs-empty-panel');
    const iconHolder = el('span', 'mhs-empty-panel-icon');
    iconHolder.appendChild(portal.icon('calendar'));

    const heading = el('h2', 'mhs-empty-panel-title', 'Belum Ada Jadwal Presentasi');
    const desc = el(
      'p',
      'mhs-empty-panel-desc',
      'Jadwal presentasi tugas besar akan muncul di sini setelah Anda bergabung dalam kelompok dan dosen menetapkan jadwal.'
    );
    const action = el('a', 'dosen-btn-primary', 'Ke Pendaftaran Kelompok');
    action.href = 'pendaftaran-kelompok.html';

    card.append(iconHolder, heading, desc, action);
    contentRoot.appendChild(card);
  }

  function buildMetaRow(iconName, text, isMuted) {
    const row = el('li', 'mhs-jadwal-meta-row');
    row.append(
      portal.icon(iconName),
      el('span', isMuted ? 'mhs-jadwal-meta-muted' : null, text)
    );
    return row;
  }

  function buildScheduleCard(item) {
    const card = el('article', 'mhs-jadwal-card');

    const top = el('div', 'mhs-jadwal-card-top');
    const dateBlock = el('div', 'mhs-jadwal-date-block');
    dateBlock.append(
      el('span', 'mhs-jadwal-day-num', item.tanggalAngka),
      el('span', 'mhs-jadwal-month-year', item.bulanTahunLabel)
    );
    top.append(dateBlock, el('span', pillClassForStatus(item.statusKode), item.statusLabel));

    const body = el('div', 'mhs-jadwal-card-body');
    const tagText = item.kodeMatkul + ' \u00B7 Kelas ' + item.kodeKelas + ' \u00B7 Kelompok ' + item.noKelompok;
    const title = el('h2', 'mhs-jadwal-course-title', item.namaMatkul);

    const meta = el('ul', 'mhs-jadwal-meta');
    const hasRoom = Boolean(item.ruangan && item.ruangan.trim());
    meta.append(
      buildMetaRow('clock', item.rentangWaktuLabel, false),
      buildMetaRow('mapPin', hasRoom ? item.ruangan : 'Ruangan belum ditentukan', !hasRoom)
    );
    body.append(el('div', 'mhs-jadwal-tag', tagText), title, meta);

    const footer = el('div', 'mhs-jadwal-card-footer');
    const detailBtn = el('button', 'mhs-btn-outline mhs-btn-full');
    detailBtn.type = 'button';
    detailBtn.append(portal.icon('eye'), el('span', null, 'Lihat Detail'));
    detailBtn.addEventListener('click', function () {
      openDrawer(item, detailBtn);
    });
    footer.appendChild(detailBtn);

    card.append(top, body, footer);
    return card;
  }

  function renderSchedulePage(data) {
    if (!data.daftarJadwal || data.daftarJadwal.length === 0) {
      renderEmptySchedule();
      return;
    }

    portal.clear(contentRoot);
    const grid = el('section', 'mhs-jadwal-grid');
    grid.setAttribute('aria-label', 'Daftar jadwal presentasi');
    data.daftarJadwal.forEach(function (item) {
      grid.appendChild(buildScheduleCard(item));
    });
    contentRoot.appendChild(grid);
  }

  function appendDrawerField(label, value, isMuted) {
    const wrapper = el('div', 'mhs-drawer-field');
    const dt = el('dt', null, label);
    const dd = el('dd', isMuted ? 'mhs-drawer-field-muted' : null, value);
    wrapper.append(dt, dd);
    drawerFields.appendChild(wrapper);
  }

  function populateDrawer(item) {
    portal.clear(drawerFields);
    const hasTopik = Boolean(item.topik && item.topik.trim());
    const hasRuangan = Boolean(item.ruangan && item.ruangan.trim());

    appendDrawerField(
      'MATA KULIAH',
      item.kodeMatkul + ' - ' + item.namaMatkul + ' (Kelas ' + item.kodeKelas + ')',
      false
    );
    appendDrawerField('DOSEN PENGAMPU', item.namaDosen || '-', false);
    appendDrawerField('KELOMPOK', 'Kelompok ' + item.noKelompok, false);
    appendDrawerField('TOPIK TUGAS BESAR', hasTopik ? item.topik : 'Belum ditentukan', !hasTopik);
    appendDrawerField('RUANGAN', hasRuangan ? item.ruangan : 'Belum ditentukan', !hasRuangan);
    appendDrawerField('WAKTU', item.hariTanggalFormatted + ' (' + item.rentangWaktuLabel + ')', false);

    portal.clear(drawerMemberList);
    (item.daftarAnggota || []).forEach(function (member) {
      const li = el('li', 'mhs-drawer-member-row');
      const left = el('span', 'mhs-drawer-member-left');
      left.appendChild(portal.icon('user'));
      const nameNode = el('span', member.isCurrentUser ? 'mhs-drawer-member-self' : null, member.nama);
      left.appendChild(nameNode);
      if (member.isCurrentUser) {
        left.appendChild(el('span', 'mhs-drawer-self-tag', '(Anda)'));
      }
      li.append(left, el('span', 'mhs-drawer-member-npm', member.npm));
      drawerMemberList.appendChild(li);
    });
  }

  function openDrawer(item, triggerEl) {
    drawerOpener = triggerEl || document.activeElement;
    populateDrawer(item);
    drawerOverlay.classList.add('active');
    drawerOverlay.setAttribute('aria-hidden', 'false');
    document.body.classList.add('mhs-drawer-open');
    closeDrawerButton.focus();
  }

  function closeDrawer() {
    if (!drawerOverlay.classList.contains('active')) return;
    drawerOverlay.classList.remove('active');
    drawerOverlay.setAttribute('aria-hidden', 'true');
    document.body.classList.remove('mhs-drawer-open');
    if (drawerOpener) drawerOpener.focus();
  }

  function trapDrawerFocus(event) {
    const focusable = Array.from(drawerPanel.querySelectorAll('button:not(:disabled), a[href]'));
    if (focusable.length === 0) return;
    const first = focusable[0];
    const last = focusable[focusable.length - 1];
    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    }
  }

  function updateSemesterDropdown(daftarSemester, selectedKode) {
    if (!semesterSelect) return;
    portal.clear(semesterSelect);
    const list = Array.isArray(daftarSemester) ? daftarSemester : [];
    if (!list.length) {
      semesterSelect.add(new Option('Semester belum tersedia', ''));
      return;
    }
    list.forEach(function (opt) {
      semesterSelect.add(new Option(opt.label, opt.kode));
    });
    semesterSelect.value = selectedKode || list[0].kode;
    if (!semesterSelect.value) {
      semesterSelect.selectedIndex = 0;
    }
  }

  function renderKalenderPekanan(kal) {
    currentKalender = kal || null;
    if (!kalenderGrid) return;
    portal.clear(kalenderGrid);

    if (!kal) {
      if (labelRentangPekan) labelRentangPekan.textContent = '-';
      if (btnAwalUts) btnAwalUts.classList.add('hidden');
      if (btnAwalUas) btnAwalUas.classList.add('hidden');
      kalenderGrid.appendChild(el('div', 'cal-week-loading', 'Belum ada data kalender untuk semester ini.'));
      return;
    }

    if (badgeStatusPekan) {
      badgeStatusPekan.textContent = kal.labelPekan || 'Pekan Perkuliahan';
      badgeStatusPekan.classList.remove('status-perkuliahan', 'status-uts', 'status-uas');
      if (kal.jenisPekan === 'UTS') badgeStatusPekan.classList.add('status-uts');
      else if (kal.jenisPekan === 'UAS') badgeStatusPekan.classList.add('status-uas');
      else badgeStatusPekan.classList.add('status-perkuliahan');
    }
    if (labelRentangPekan) labelRentangPekan.textContent = kal.rentangTanggalLabel || '-';
    if (inputTanggalPekan && kal.tanggalMulai) inputTanggalPekan.value = kal.tanggalMulai;
    if (btnAwalUts) btnAwalUts.classList.toggle('hidden', !kal.utsStartDate);
    if (btnAwalUas) btnAwalUas.classList.toggle('hidden', !kal.uasStartDate);

    const byDate = {};
    (kal.agendaList || []).forEach(function (item) {
      if (!byDate[item.tanggal]) byDate[item.tanggal] = [];
      byDate[item.tanggal].push(item);
    });

    (kal.hariList || []).forEach(function (hari) {
      const col = el('div', 'cal-day-column');
      const head = el('div', 'cal-day-head');
      head.append(el('span', 'cal-day-name', hari.namaHari), el('span', 'cal-day-date', hari.labelSingkat));
      col.appendChild(head);

      const body = el('div', 'cal-day-body');
      const items = byDate[hari.tanggal] || [];
      if (!items.length) {
        body.appendChild(el('div', 'cal-day-empty', 'Tidak ada agenda'));
      } else {
        items.forEach(function (ev) {
          const isPresentasi = ev.kategori === 'PRESENTASI';
          const isUjian = ev.kategori === 'UJIAN';
          const isUas = isUjian && String(ev.subKategori || '').toUpperCase() === 'UAS';
          const cardClass = isPresentasi
            ? 'cal-event-card cal-event-presentasi'
            : (isUas ? 'cal-event-card cal-event-ujian-uas' : (isUjian ? 'cal-event-card cal-event-ujian' : 'cal-event-card cal-event-kuliah'));
          const card = el(isPresentasi ? 'button' : 'article', cardClass);
          if (isPresentasi) {
            card.type = 'button';
            card.addEventListener('click', function () {
              const matched = currentJadwalList.find(function (p) {
                return p.idPresentasi === ev.idReferensi;
              });
              if (matched) openDrawer(matched, card);
            });
          }

          const top = el('div', 'cal-event-top');
          const tagLabel = isPresentasi ? 'Presentasi' : (isUjian ? (ev.subKategori || 'Ujian') : (ev.subKategori || 'Kuliah'));
          top.append(el('span', 'cal-event-tag', tagLabel), el('span', 'cal-event-time', ev.jamMulai + ' - ' + ev.jamSelesai));
          card.append(
            top,
            el('div', 'cal-event-title', ev.kodeMatkul + ' - ' + ev.namaMatkul),
            el('div', 'cal-event-meta', (ev.keterangan || '-') + ' | ' + (ev.ruangan || '-'))
          );
          body.appendChild(card);
        });
      }
      col.appendChild(body);
      kalenderGrid.appendChild(col);
    });
  }

  async function load() {
    portal.clearBanner(banner);
    renderLoading();
    if (kalenderGrid) {
      portal.clear(kalenderGrid);
      kalenderGrid.appendChild(el('div', 'cal-week-loading', 'Memuat kalender pekanan...'));
    }
    try {
      const params = new URLSearchParams();
      if (activeSemester) params.set('semester', activeSemester);
      if (activeTanggalMulai) params.set('tanggalMulai', activeTanggalMulai);
      const query = params.toString();
      const url = query ? ('/api/mahasiswa/jadwal?' + query) : '/api/mahasiswa/jadwal';

      const data = await API.get(url);
      if (!data) return;
      if (data.semesterKode) activeSemester = data.semesterKode;
      updateSemesterDropdown(data.daftarSemester, data.semesterKode);
      currentJadwalList = data.daftarJadwal || [];
      portal.showIdentity(data);
      renderKalenderPekanan(data.kalenderPekanan);
      renderSchedulePage(data);
    } catch (err) {
      portal.clear(contentRoot);
      renderKalenderPekanan(null);
      portal.showBanner(banner, 'danger', portal.errorMessage(err), { label: 'Muat Ulang', onClick: load });
    }
  }

  if (semesterSelect) {
    semesterSelect.addEventListener('change', function () {
      activeSemester = this.value || '';
      activeTanggalMulai = '';
      load();
    });
  }
  if (btnPekanSebelumnya) {
    btnPekanSebelumnya.addEventListener('click', function () {
      if (currentKalender && currentKalender.prevTanggalMulai) {
        activeTanggalMulai = currentKalender.prevTanggalMulai;
        load();
      }
    });
  }
  if (btnPekanSelanjutnya) {
    btnPekanSelanjutnya.addEventListener('click', function () {
      if (currentKalender && currentKalender.nextTanggalMulai) {
        activeTanggalMulai = currentKalender.nextTanggalMulai;
        load();
      }
    });
  }
  if (inputTanggalPekan) {
    inputTanggalPekan.addEventListener('change', function () {
      if (this.value) {
        activeTanggalMulai = this.value;
        load();
      }
    });
  }
  if (btnMingguIni) {
    btnMingguIni.addEventListener('click', function () {
      activeTanggalMulai = todayIso();
      load();
    });
  }
  if (btnAwalUts) {
    btnAwalUts.addEventListener('click', function () {
      if (currentKalender && currentKalender.utsStartDate) {
        activeTanggalMulai = currentKalender.utsStartDate;
        load();
      }
    });
  }
  if (btnAwalUas) {
    btnAwalUas.addEventListener('click', function () {
      if (currentKalender && currentKalender.uasStartDate) {
        activeTanggalMulai = currentKalender.uasStartDate;
        load();
      }
    });
  }

  closeDrawerButton.addEventListener('click', closeDrawer);
  drawerOverlay.addEventListener('click', function (event) {
    if (event.target === drawerOverlay) closeDrawer();
  });
  document.addEventListener('keydown', function (event) {
    if (!drawerOverlay.classList.contains('active')) return;
    if (event.key === 'Escape') closeDrawer();
    if (event.key === 'Tab') trapDrawerFocus(event);
  });

  function resetAndLoad() {
    activeSemester = '';
    activeTanggalMulai = '';
    if (semesterSelect) semesterSelect.value = '';
    load();
  }

  resetAndLoad();
  window.addEventListener('pageshow', function (event) {
    if (event.persisted) {
      resetAndLoad();
    }
  });
})();
