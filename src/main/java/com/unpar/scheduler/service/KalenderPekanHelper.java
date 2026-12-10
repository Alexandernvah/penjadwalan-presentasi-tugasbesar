package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.penjadwalan.HariMingguanDTO;

import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Klasifikasi otomatis pekan perkuliahan vs pekan ujian (UTS/UAS multi-minggu) dari data tabel ujian.
 */
public final class KalenderPekanHelper {

    public static final String PEKAN_PERKULIAHAN = "PERKULIAHAN";
    public static final String PEKAN_UTS = "UTS";
    public static final String PEKAN_UAS = "UAS";
    public static final int JUMLAH_HARI_KERJA = 5;

    private static final String[] NAMA_HARI = {
        "", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu"
    };
    private static final String[] BULAN_SINGKAT = {
        "", "Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    };
    private static final String[] BULAN_PENUH = {
        "", "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    };

    private KalenderPekanHelper() {
    }

    public record InfoPekan(
        String jenisPekan,
        String labelPekan,
        int mingguKe
    ) {
        public boolean isPekanUjian() {
            return PEKAN_UTS.equals(jenisPekan) || PEKAN_UAS.equals(jenisPekan);
        }
    }

    public record RentangUjianSemester(
        LocalDate utsFirstMonday,
        LocalDate utsLastFriday,
        LocalDate uasFirstMonday,
        LocalDate uasLastFriday
    ) {
        public static final RentangUjianSemester KOSONG = new RentangUjianSemester(null, null, null, null);

        public InfoPekan klasifikasiPekan(LocalDate tanggal) {
            LocalDate monday = toMonday(tanggal);
            if (isWithin(monday, utsFirstMonday, utsLastFriday)) {
                int minggu = (int) ChronoUnit.WEEKS.between(utsFirstMonday, monday) + 1;
                return new InfoPekan(PEKAN_UTS, "Pekan UTS \u00B7 Minggu " + minggu, minggu);
            }
            if (isWithin(monday, uasFirstMonday, uasLastFriday)) {
                int minggu = (int) ChronoUnit.WEEKS.between(uasFirstMonday, monday) + 1;
                return new InfoPekan(PEKAN_UAS, "Pekan UAS \u00B7 Minggu " + minggu, minggu);
            }
            return new InfoPekan(PEKAN_PERKULIAHAN, "Pekan Perkuliahan", 0);
        }

        public String utsStartDateStr() {
            return utsFirstMonday != null ? utsFirstMonday.toString() : null;
        }

        public String uasStartDateStr() {
            return uasFirstMonday != null ? uasFirstMonday.toString() : null;
        }

        public Optional<LocalDate> tanggalUjianTerawal() {
            LocalDate earliest = earliestDate(utsFirstMonday, uasFirstMonday);
            return Optional.ofNullable(earliest);
        }

        public LocalDate nearestPerkuliahanMonday(LocalDate anchorMonday) {
            LocalDate base = toMonday(anchorMonday);
            if (!klasifikasiPekan(base).isPekanUjian()) {
                return base;
            }
            for (int offset = 1; offset <= 26; offset++) {
                LocalDate before = base.minusWeeks(offset);
                if (!klasifikasiPekan(before).isPekanUjian()) {
                    return before;
                }
                LocalDate after = base.plusWeeks(offset);
                if (!klasifikasiPekan(after).isPekanUjian()) {
                    return after;
                }
            }
            return base;
        }

        private static boolean isWithin(LocalDate date, LocalDate start, LocalDate end) {
            return start != null && end != null && !date.isBefore(start) && !date.isAfter(end);
        }
    }

    public static RentangUjianSemester bangunRentangUjian(List<Object[]> rows) {
        if (rows == null || rows.isEmpty()) {
            return RentangUjianSemester.KOSONG;
        }
        LocalDate utsMin = null;
        LocalDate utsMax = null;
        LocalDate uasMin = null;
        LocalDate uasMax = null;

        for (Object[] row : rows) {
            if (row == null || row.length < 3 || row[0] == null) {
                continue;
            }
            String jenis = String.valueOf(row[0]).trim().toUpperCase(Locale.ROOT);
            LocalDate minDate = toLocalDate(row[1]);
            LocalDate maxDate = toLocalDate(row[2]);
            if (minDate == null || maxDate == null) {
                continue;
            }
            if (PEKAN_UTS.equals(jenis)) {
                utsMin = earliestDate(utsMin, minDate);
                utsMax = latestDate(utsMax, maxDate);
            } else if (PEKAN_UAS.equals(jenis)) {
                uasMin = earliestDate(uasMin, minDate);
                uasMax = latestDate(uasMax, maxDate);
            }
        }

        return new RentangUjianSemester(
            utsMin != null ? toMonday(utsMin) : null,
            utsMax != null ? toFriday(utsMax) : null,
            uasMin != null ? toMonday(uasMin) : null,
            uasMax != null ? toFriday(uasMax) : null
        );
    }

    public static LocalDate tentukanSeninPekan(
        LocalDate requestedDate,
        boolean isLatestSemester,
        LocalDate earliestSemesterEvent,
        LocalDate hariIni
    ) {
        LocalDate anchor;
        if (requestedDate != null) {
            anchor = requestedDate;
        } else if (isLatestSemester || earliestSemesterEvent == null) {
            anchor = hariIni != null ? hariIni : LocalDate.now();
        } else {
            anchor = earliestSemesterEvent;
        }
        return toMonday(anchor);
    }

    public static LocalDate toMonday(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public static LocalDate toFriday(LocalDate date) {
        return toMonday(date).plusDays(JUMLAH_HARI_KERJA - 1);
    }

    public static LocalDate earliestDate(LocalDate a, LocalDate b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.isBefore(b) ? a : b;
    }

    public static LocalDate latestDate(LocalDate a, LocalDate b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.isAfter(b) ? a : b;
    }

    public static List<HariMingguanDTO> buatDaftarHari(LocalDate monday) {
        List<HariMingguanDTO> list = new ArrayList<>(JUMLAH_HARI_KERJA);
        for (int i = 0; i < JUMLAH_HARI_KERJA; i++) {
            LocalDate d = monday.plusDays(i);
            String namaHari = namaHari(i + 1);
            String labelSingkat = formatHariBulanSingkat(d);
            list.add(new HariMingguanDTO(
                i + 1,
                namaHari,
                d.toString(),
                labelSingkat,
                namaHari + ", " + labelSingkat
            ));
        }
        return list;
    }

    public static String formatRentangLabel(LocalDate monday, LocalDate friday) {
        return formatTanggalPenuh(monday) + " - " + formatTanggalPenuh(friday);
    }

    public static String namaHari(int dayOfWeek) {
        return dayOfWeek >= 1 && dayOfWeek <= 7 ? NAMA_HARI[dayOfWeek] : "Senin";
    }

    public static String formatHariBulanSingkat(LocalDate date) {
        return String.format("%02d %s", date.getDayOfMonth(), BULAN_SINGKAT[date.getMonthValue()]);
    }

    public static String formatTanggalPenuh(LocalDate date) {
        return String.format("%02d %s %d", date.getDayOfMonth(), BULAN_PENUH[date.getMonthValue()], date.getYear());
    }

    private static LocalDate toLocalDate(Object value) {
        if (value instanceof LocalDate ld) {
            return ld;
        }
        if (value instanceof Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        return null;
    }
}
