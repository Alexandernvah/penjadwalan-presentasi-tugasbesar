// admin-dashboard.js - semester schedule readiness card and system summary metrics.
(function () {
  'use strict';

  const portal = window.AdminPortal;
  const el = portal.el;

  const URL_DATA_JADWAL = '/admin/data-jadwal.html';
  const URL_LIHAT_JADWAL = '/admin/lihat-jadwal.html';
  const BULLET = ' \u2022 ';

  const STATUS = {
    BELUM_DIINPUT: {
      pill: 'Belum Diinput',
      pillClass: 'adm-status-pill-empty',
      panelClass: 'adm-status-panel-empty',
      icon: 'warning'
    },
    SEBAGIAN: {
      pill: 'Sebagian Terinput',
      pillClass: 'adm-status-pill-partial',
      panelClass: 'adm-status-panel-partial',
      icon: 'infoCircle'
    },
    LENGKAP: {
      pill: 'Lengkap',
      pillClass: 'adm-status-pill-complete',
      panelClass: 'adm-status-panel-complete',
      icon: 'checkCircle'
    }
  };

  const banner = document.getElementById('page-banner');
  const statusPill = document.getElementById('admin-status-pill');
  const statusBody = document.getElementById('admin-status-body');

  function ctaLink(label, href, className, withArrow) {
    const link = el('a', 'adm-btn ' + className, label);
    link.href = href;
    if (withArrow) link.appendChild(portal.icon('arrowRight'));
    return link;
  }

  function countPills(summary) {
    const list = el('div', 'adm-count-list');
    [
      ['Kelas Dibuka', summary.kelasSemesterAktif],
      ['Jadwal Kuliah', summary.kuliahSemesterAktif],
      ['Jadwal Ujian', summary.ujianSemesterAktif]
    ].forEach(function (entry) {
      const count = Number(entry[1] || 0);
      const pill = el('span', 'adm-count-pill' + (count === 0 ? ' adm-count-pill-missing' : ''),
        entry[0] + ' (' + portal.formatAngka(count) + ')');
      list.appendChild(pill);
    });
    return list;
  }

  function buildStatusContent(key, summary) {
    if (key === 'SEBAGIAN') {
      return {
        heading: 'Data jadwal semester baru terisi sebagian.',
        detail: countPills(summary),
        cta: ctaLink('Lengkapi Data & Jadwal', URL_DATA_JADWAL, 'adm-btn-cta', false)
      };
    }
    if (key === 'LENGKAP') {
      const breakdown = portal.formatAngka(summary.kelasSemesterAktif) + ' Kelas' + BULLET
        + portal.formatAngka(summary.kuliahSemesterAktif) + ' Sesi Kuliah' + BULLET
        + portal.formatAngka(summary.ujianSemesterAktif) + ' Jadwal Ujian';
      return {
        heading: 'Seluruh komponen jadwal semester aktif telah tersedia.',
        detail: el('p', 'adm-status-text', breakdown),
        cta: ctaLink('Lihat Jadwal Semester', URL_LIHAT_JADWAL, 'adm-btn-outline', true)
      };
    }
    return {
      heading: 'Belum ada jadwal yang diinput untuk semester ini.',
      detail: el('p', 'adm-status-text',
        'Unggah data mata kuliah buka, jadwal kuliah reguler, dan jadwal ujian untuk memulai penjadwalan.'),
      cta: ctaLink('Input Jadwal Mata Kuliah Sekarang', URL_DATA_JADWAL, 'adm-btn-cta', false)
    };
  }

  function renderStatus(summary) {
    const key = STATUS[summary.statusJadwalSemester] ? summary.statusJadwalSemester : 'BELUM_DIINPUT';
    const config = STATUS[key];
    const content = buildStatusContent(key, summary);

    statusPill.className = 'adm-status-pill ' + config.pillClass;
    statusPill.textContent = config.pill;

    const iconHolder = el('span', 'adm-status-icon');
    iconHolder.setAttribute('aria-hidden', 'true');
    iconHolder.appendChild(portal.icon(config.icon));

    const panel = el('div', 'adm-status-panel ' + config.panelClass);
    panel.append(iconHolder, el('h3', 'adm-status-heading', content.heading), content.detail, content.cta);
    portal.clear(statusBody);
    statusBody.appendChild(panel);
  }

  function renderMetrics(summary) {
    document.querySelectorAll('[data-metric]').forEach(function (node) {
      const value = summary ? summary[node.dataset.metric] : null;
      node.textContent = value === null || value === undefined ? '-' : portal.formatAngka(value);
    });
  }

  function renderFailure(err) {
    portal.showSemester(null);
    statusPill.className = 'adm-status-pill';
    statusPill.textContent = 'Tidak tersedia';
    portal.clear(statusBody);
    statusBody.appendChild(el('p', 'adm-loading', 'Status jadwal belum dapat dimuat.'));
    renderMetrics(null);
    portal.showBanner(banner, 'danger', portal.errorMessage(err), { label: 'Coba Lagi', onClick: load });
  }

  async function load() {
    portal.clearBanner(banner);
    try {
      const summary = await portal.apiFetch('/api/admin/master-data/ringkasan');
      const semesterText = summary.kodeSemesterAktif
        ? 'Semester ' + portal.formatSemesterLabel(summary.kodeSemesterAktif)
        : null;
      portal.showSemester(semesterText);
      renderStatus(summary);
      renderMetrics(summary);
    } catch (err) {
      renderFailure(err);
    }
  }

  load();
})();
