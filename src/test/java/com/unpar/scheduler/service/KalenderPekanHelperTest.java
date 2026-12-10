package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.kalender.SemesterOptionDTO;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KalenderPekanHelperTest {

    @Test
    void semesterDropdownFormattingAndDescendingOrderingMatchAdminConvention() {
        assertEquals("2026/2027 - Ganjil", SemesterAkademikResolver.formatSemesterDropdownLabel("26271"));
        assertEquals("2026/2027 - Ganjil", SemesterAkademikResolver.formatSemesterDropdownLabel("20261"));
        assertEquals("2025/2026 - Genap", SemesterAkademikResolver.formatSemesterDropdownLabel("25262"));
        assertEquals("2025/2026 - Pendek", SemesterAkademikResolver.formatSemesterDropdownLabel("25263"));

        List<SemesterOptionDTO> options = SemesterAkademikResolver.toSemesterOptions(
            List.of("25261", "26272 ", "26271", "25261")
        );
        assertEquals(List.of("26272", "26271", "25261"), options.stream().map(SemesterOptionDTO::kode).toList());
        assertEquals("2026/2027 - Genap", options.get(0).label());
        assertEquals("2026/2027 - Ganjil", options.get(1).label());
        assertEquals("2025/2026 - Ganjil", options.get(2).label());
    }

    @Test
    void multiWeekUtsAndUasWindowsClassifyWeek1Week2AndNormalWeeks() {
        List<Object[]> rows = List.of(
            new Object[]{"UTS", LocalDate.of(2026, 10, 20), LocalDate.of(2026, 10, 29)},
            new Object[]{"UAS", LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 17)}
        );
        KalenderPekanHelper.RentangUjianSemester rentang = KalenderPekanHelper.bangunRentangUjian(rows);

        assertEquals("2026-10-19", rentang.utsStartDateStr());
        assertEquals("2026-12-07", rentang.uasStartDateStr());

        KalenderPekanHelper.InfoPekan normal = rentang.klasifikasiPekan(LocalDate.of(2026, 10, 14));
        assertEquals("PERKULIAHAN", normal.jenisPekan());
        assertEquals("Pekan Perkuliahan", normal.labelPekan());
        assertFalse(normal.isPekanUjian());

        KalenderPekanHelper.InfoPekan utsW1 = rentang.klasifikasiPekan(LocalDate.of(2026, 10, 19));
        assertEquals("UTS", utsW1.jenisPekan());
        assertEquals("Pekan UTS \u00B7 Minggu 1", utsW1.labelPekan());
        assertTrue(utsW1.isPekanUjian());

        KalenderPekanHelper.InfoPekan utsW2 = rentang.klasifikasiPekan(LocalDate.of(2026, 10, 26));
        assertEquals("UTS", utsW2.jenisPekan());
        assertEquals("Pekan UTS \u00B7 Minggu 2", utsW2.labelPekan());
        assertTrue(utsW2.isPekanUjian());

        KalenderPekanHelper.InfoPekan uasW1 = rentang.klasifikasiPekan(LocalDate.of(2026, 12, 9));
        assertEquals("UAS", uasW1.jenisPekan());
        assertEquals("Pekan UAS \u00B7 Minggu 1", uasW1.labelPekan());

        KalenderPekanHelper.InfoPekan uasW2 = rentang.klasifikasiPekan(LocalDate.of(2026, 12, 16));
        assertEquals("UAS", uasW2.jenisPekan());
        assertEquals("Pekan UAS \u00B7 Minggu 2", uasW2.labelPekan());

        assertNull(KalenderPekanHelper.RentangUjianSemester.KOSONG.utsStartDateStr());
        assertNull(KalenderPekanHelper.RentangUjianSemester.KOSONG.uasStartDateStr());

        // Jika tanggal jatuh di dalam rentang 2 minggu UTS/UAS, nearestPerkuliahanMonday memilih Senin di luar pekan ujian.
        assertEquals(LocalDate.of(2026, 10, 12), rentang.nearestPerkuliahanMonday(LocalDate.of(2026, 10, 14)));
        assertEquals(LocalDate.of(2026, 10, 12), rentang.nearestPerkuliahanMonday(LocalDate.of(2026, 10, 20)));
        assertEquals(LocalDate.of(2026, 11, 2), rentang.nearestPerkuliahanMonday(LocalDate.of(2026, 10, 28)));
        assertEquals(LocalDate.of(2026, 11, 30), rentang.nearestPerkuliahanMonday(LocalDate.of(2026, 12, 10)));
    }
}
