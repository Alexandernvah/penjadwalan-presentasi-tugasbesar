package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.admin.ImportErrorDTO;
import com.unpar.scheduler.dto.admin.ImportResultDTO;
import com.unpar.scheduler.exception.ImportException;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Kelas;
import com.unpar.scheduler.model.entity.Kuliah;
import com.unpar.scheduler.model.entity.MataKuliah;
import com.unpar.scheduler.model.entity.MataKuliahBuka;
import com.unpar.scheduler.model.entity.PengawasUjian;
import com.unpar.scheduler.model.entity.Ujian;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.repository.KelasRepository;
import com.unpar.scheduler.repository.KuliahRepository;
import com.unpar.scheduler.repository.MataKuliahBukaRepository;
import com.unpar.scheduler.repository.MataKuliahRepository;
import com.unpar.scheduler.repository.PengawasUjianRepository;
import com.unpar.scheduler.repository.UjianRepository;
import com.unpar.scheduler.service.excel.ExcelSheetReader;
import com.unpar.scheduler.service.excel.ExcelTemplateGenerator;
import com.unpar.scheduler.service.excel.ImportErrors;
import com.unpar.scheduler.service.excel.ImportJenis;
import com.unpar.scheduler.service.excel.ImportRow;
import com.unpar.scheduler.service.importer.JadwalKuliahImportHandler;
import com.unpar.scheduler.service.importer.JadwalUjianImportHandler;
import com.unpar.scheduler.service.importer.MataKuliahBukaImportHandler;
import jakarta.persistence.EntityManager;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminImportAndTemplateTest {

    @Mock
    private MataKuliahRepository mataKuliahRepository;
    @Mock
    private DosenRepository dosenRepository;
    @Mock
    private MataKuliahBukaRepository mataKuliahBukaRepository;
    @Mock
    private KelasRepository kelasRepository;
    @Mock
    private KuliahRepository kuliahRepository;
    @Mock
    private UjianRepository ujianRepository;
    @Mock
    private PengawasUjianRepository pengawasUjianRepository;
    @Mock
    private EntityManager entityManager;

    private final ExcelTemplateGenerator templateGenerator = new ExcelTemplateGenerator();
    private final ExcelSheetReader sheetReader = new ExcelSheetReader();

    @Test
    void generatedTemplatesAndReaderMatchUpdatedHeadersAndSamples() throws Exception {
        assertEquals("Data Dosen harus sudah diimport.", ImportJenis.MATA_KULIAH_BUKA.getPrasyarat());
        assertTemplateHeadersAndRoundTrip(
            ImportJenis.MATA_KULIAH_BUKA,
            List.of(
                "semesterAkademik", "semesterSaatIni", "idMatkul", "namaMatkul", "sks",
                "nomorIndukKoordinator", "kodeKelas", "nomorIndukPemegangKelas"
            ),
            Map.of(
                "semesterAkademik", "2627",
                "semesterSaatIni", "1",
                "idMatkul", "IF2110",
                "namaMatkul", "Algoritma dan Struktur Data",
                "sks", "4",
                "nomorIndukKoordinator", "1975031501",
                "kodeKelas", "A",
                "nomorIndukPemegangKelas", "1978042002"
            )
        );

        assertTemplateHeadersAndRoundTrip(
            ImportJenis.JADWAL_KULIAH,
            List.of(
                "semesterAkademik", "semesterSaatIni", "idMatkul", "kodeKelas",
                "nomorIndukPengajar", "hari", "jamMulai", "jamSelesai", "ruangan", "tipePertemuan"
            ),
            Map.of(
                "semesterAkademik", "2627",
                "semesterSaatIni", "1",
                "idMatkul", "IF2110",
                "kodeKelas", "A",
                "nomorIndukPengajar", "1975031501",
                "hari", "1",
                "jamMulai", "08:00",
                "jamSelesai", "09:40",
                "ruangan", "9012",
                "tipePertemuan", "KULIAH"
            )
        );

        assertTemplateHeadersAndRoundTrip(
            ImportJenis.JADWAL_UJIAN,
            List.of(
                "semesterAkademik", "semesterSaatIni", "idMatkul",
                "jenisUjian", "tanggal", "jamMulai", "jamSelesai", "ruangan",
                "pengawas1", "pengawas2", "pengawas3"
            ),
            Map.ofEntries(
                Map.entry("semesterAkademik", "2627"),
                Map.entry("semesterSaatIni", "1"),
                Map.entry("idMatkul", "IF2110"),
                Map.entry("jenisUjian", "UTS"),
                Map.entry("tanggal", "2026-10-19"),
                Map.entry("jamMulai", "09:00"),
                Map.entry("jamSelesai", "10:40"),
                Map.entry("ruangan", "9012"),
                Map.entry("pengawas1", "1975031501"),
                Map.entry("pengawas2", "1978042002"),
                Map.entry("pengawas3", "1982061003")
            )
        );
    }

    @Test
    void mataKuliahBukaImportSetsKoordinatorAndPemegangKelasAndKeepsPemegangKelasWhenBlank() {
        MataKuliahBukaImportHandler handler = new MataKuliahBukaImportHandler(
            mataKuliahRepository, dosenRepository, mataKuliahBukaRepository, kelasRepository, entityManager
        );

        MataKuliah mk = new MataKuliah("IF2110", "Algoritma dan Pemrograman", (short) 4);
        Dosen dosenBudi = new Dosen("1975031501", "Dr. Budi Santoso", null);
        Dosen dosenWidodo = new Dosen("1978042002", "Ir. Widodo", null);

        MataKuliahBuka existingMkb = new MataKuliahBuka(11, mk, "26272", dosenBudi);
        Kelas kelasDipertahankan = new Kelas(21, existingMkb, "B", dosenWidodo);
        Kelas kelasDiganti = new Kelas(22, existingMkb, "C", dosenBudi);

        when(mataKuliahRepository.findAllById(any())).thenReturn(List.of(mk));
        when(dosenRepository.findAllById(any())).thenReturn(List.of(dosenBudi, dosenWidodo));
        when(mataKuliahBukaRepository.findAllBySemesterIn(any())).thenReturn(List.of(existingMkb));
        when(kelasRepository.findAllWithMatkulBySemesterIn(any())).thenReturn(List.of(kelasDipertahankan, kelasDiganti));

        List<Object> persisted = new ArrayList<>();
        doAnswer(inv -> {
            Object entity = inv.getArgument(0);
            persisted.add(entity);
            return null;
        }).when(entityManager).persist(any());

        // Kelas baru di semester baru (Ganjil 2026/2027), lengkap dengan pemegang kelas.
        ImportRow rowCreate = new ImportRow(2, Map.of(
            "semesterAkademik", "2627",
            "semesterSaatIni", "1",
            "idMatkul", "IF2110",
            "nomorIndukKoordinator", "1975031501",
            "kodeKelas", "A",
            "nomorIndukPemegangKelas", "1978042002"
        ));
        // Kelas lama, kolom pemegang kelas kosong: pemegang kelas yang sudah ada tidak boleh hilang.
        ImportRow rowKeep = new ImportRow(3, Map.of(
            "semesterAkademik", "2627",
            "semesterSaatIni", "Genap",
            "idMatkul", "IF2110",
            "nomorIndukKoordinator", "1975031501",
            "kodeKelas", "B"
        ));
        // Kelas lama, kolom pemegang kelas terisi dosen lain: pemegang kelas diganti.
        ImportRow rowChange = new ImportRow(4, Map.of(
            "semesterAkademik", "2627",
            "semesterSaatIni", "Genap",
            "idMatkul", "IF2110",
            "nomorIndukKoordinator", "1975031501",
            "kodeKelas", "C",
            "nomorIndukPemegangKelas", "1978042002"
        ));

        ImportResultDTO result = handler.proses(List.of(rowCreate, rowKeep, rowChange));

        assertEquals(3, result.totalBaris());
        assertEquals(1, result.dibuat());
        assertEquals(1, result.diperbarui());
        assertEquals(1, result.tidakBerubah());
        assertEquals("1978042002", kelasDipertahankan.getPenanggungJawab().getNomorIndukDosen());
        assertEquals("1978042002", kelasDiganti.getPenanggungJawab().getNomorIndukDosen());

        MataKuliahBuka createdMkb = persisted.stream()
            .filter(MataKuliahBuka.class::isInstance)
            .map(MataKuliahBuka.class::cast)
            .findFirst()
            .orElseThrow();
        assertEquals("26271", createdMkb.getSemesterAkademik());
        assertEquals("1975031501", createdMkb.getKoordinator().getNomorIndukDosen());

        Kelas createdKelas = persisted.stream()
            .filter(Kelas.class::isInstance)
            .map(Kelas.class::cast)
            .findFirst()
            .orElseThrow();
        assertEquals("A", createdKelas.getKodeKelas());
        assertEquals("1978042002", createdKelas.getPenanggungJawab().getNomorIndukDosen());
    }

    @Test
    void mataKuliahBukaImportRejectsUnknownPemegangKelas() {
        MataKuliahBukaImportHandler handler = new MataKuliahBukaImportHandler(
            mataKuliahRepository, dosenRepository, mataKuliahBukaRepository, kelasRepository, entityManager
        );

        MataKuliah mk = new MataKuliah("IF2110", "Algoritma dan Pemrograman", (short) 4);
        Dosen dosenBudi = new Dosen("1975031501", "Dr. Budi Santoso", null);
        when(mataKuliahRepository.findAllById(any())).thenReturn(List.of(mk));
        when(dosenRepository.findAllById(any())).thenReturn(List.of(dosenBudi));

        ImportException ex = assertThrows(
            ImportException.class,
            () -> handler.proses(List.of(new ImportRow(2, Map.of(
                "semesterAkademik", "2627",
                "semesterSaatIni", "1",
                "idMatkul", "IF2110",
                "nomorIndukKoordinator", "1975031501",
                "kodeKelas", "A",
                "nomorIndukPemegangKelas", "1999999999"
            ))))
        );
        assertEquals(ImportException.Kode.DATA_TIDAK_VALID, ex.getKode());
        assertEquals(List.of("nomorIndukPemegangKelas"), ex.getErrors().stream().map(ImportErrorDTO::kolom).toList());
    }

    @Test
    void mataKuliahBukaReaderAcceptsLegacyHeaderWithoutPemegangKelasButStillRequiresOtherColumns() throws Exception {
        List<String> legacy = List.of(
            "semesterAkademik", "semesterSaatIni", "idMatkul", "namaMatkul", "sks", "nomorIndukKoordinator", "kodeKelas"
        );
        List<String> legacyValues = List.of("2627", "1", "IF2110", "Algoritma dan Struktur Data", "4", "1975031501", "A");

        List<ImportRow> parsed = sheetReader.baca(buatWorkbook(legacy, legacyValues), ImportJenis.MATA_KULIAH_BUKA);
        assertEquals(1, parsed.size());
        ImportErrors errors = new ImportErrors();
        assertNull(parsed.get(0).identitasOpsional("nomorIndukPemegangKelas", errors));
        errors.throwIfAny();

        // Kolom wajib (kodeKelas) hilang: tetap ditolak walaupun kolom yang tersisa berurutan benar.
        ImportException ex = assertThrows(
            ImportException.class,
            () -> sheetReader.baca(
                buatWorkbook(legacy.subList(0, 6), legacyValues.subList(0, 6)),
                ImportJenis.MATA_KULIAH_BUKA
            )
        );
        assertEquals(ImportException.Kode.FORMAT_FILE, ex.getKode());
    }

    @Test
    void mataKuliahBukaImportAutoRegistersNewCourseAndRequiresFieldsWhenMissing() {
        MataKuliahBukaImportHandler handler = new MataKuliahBukaImportHandler(
            mataKuliahRepository, dosenRepository, mataKuliahBukaRepository, kelasRepository, entityManager
        );

        Dosen dosenBudi = new Dosen("1975031501", "Dr. Budi Santoso", null);
        when(mataKuliahRepository.findAllById(any())).thenReturn(List.of());
        when(dosenRepository.findAllById(any())).thenReturn(List.of(dosenBudi));

        ImportException missingCourseInfo = assertThrows(
            ImportException.class,
            () -> handler.proses(List.of(new ImportRow(2, Map.of(
                "semesterAkademik", "2627",
                "semesterSaatIni", "1",
                "idMatkul", "IF9901",
                "nomorIndukKoordinator", "1975031501",
                "kodeKelas", "A"
            ))))
        );
        assertEquals(ImportException.Kode.DATA_TIDAK_VALID, missingCourseInfo.getKode());
        assertEquals(List.of("namaMatkul", "sks"), missingCourseInfo.getErrors().stream().map(ImportErrorDTO::kolom).toList());

        when(mataKuliahBukaRepository.findAllBySemesterIn(any())).thenReturn(List.of());
        when(kelasRepository.findAllWithMatkulBySemesterIn(any())).thenReturn(List.of());

        List<Object> persisted = new ArrayList<>();
        doAnswer(inv -> {
            persisted.add(inv.getArgument(0));
            return null;
        }).when(entityManager).persist(any());

        ImportResultDTO imported = handler.proses(List.of(new ImportRow(2, Map.of(
            "semesterAkademik", "2627",
            "semesterSaatIni", "1",
            "idMatkul", "IF9901",
            "namaMatkul", "Kecerdasan Buatan",
            "sks", "3",
            "nomorIndukKoordinator", "1975031501",
            "kodeKelas", "A"
        ))));
        assertEquals(1, imported.dibuat());

        MataKuliah createdMk = persisted.stream()
            .filter(MataKuliah.class::isInstance)
            .map(MataKuliah.class::cast)
            .findFirst()
            .orElseThrow();
        assertEquals("IF9901", createdMk.getIdMatkul());
        assertEquals("Kecerdasan Buatan", createdMk.getNama());
        assertEquals((short) 3, createdMk.getSks());
        assertTrue(persisted.indexOf(createdMk) < persisted.indexOf(
            persisted.stream().filter(MataKuliahBuka.class::isInstance).findFirst().orElseThrow()
        ));
    }

    @Test
    void jadwalKuliahAndUjianHandlersResolveSplitSemesterPeriods() {
        JadwalKuliahImportHandler kuliahHandler = new JadwalKuliahImportHandler(
            kelasRepository, kuliahRepository, dosenRepository, entityManager
        );
        JadwalUjianImportHandler ujianHandler = new JadwalUjianImportHandler(
            mataKuliahBukaRepository, ujianRepository, dosenRepository, pengawasUjianRepository, entityManager
        );

        MataKuliah mk = new MataKuliah("IF2110", "Algoritma", (short) 4);
        Dosen dosenBudi = new Dosen("1975031501", "Dr. Budi Santoso", null);
        MataKuliahBuka mkbGanjil = new MataKuliahBuka(10, mk, "26271", dosenBudi);
        MataKuliahBuka mkbPendek = new MataKuliahBuka(12, mk, "26273", dosenBudi);
        Kelas kelasA = new Kelas(101, mkbGanjil, "A", null);

        when(kelasRepository.findAllWithMatkulBySemesterIn(any())).thenReturn(List.of(kelasA));
        when(dosenRepository.findAllById(any())).thenReturn(List.of(dosenBudi));
        when(kuliahRepository.findAllByIdKelasIn(any())).thenReturn(List.of());

        ImportResultDTO kuliahResult = kuliahHandler.proses(List.of(new ImportRow(2, Map.of(
            "semesterAkademik", "2627",
            "semesterSaatIni", "Ganjil",
            "idMatkul", "IF2110",
            "kodeKelas", "A",
            "nomorIndukPengajar", "1975031501",
            "hari", 2,
            "jamMulai", "08:00",
            "jamSelesai", "10:00",
            "ruangan", "Ruang 9012",
            "tipePertemuan", "KULIAH"
        ))));
        assertEquals(1, kuliahResult.dibuat());

        ArgumentCaptor<Kuliah> kuliahCaptor = ArgumentCaptor.forClass(Kuliah.class);
        verify(entityManager, atLeastOnce()).persist(kuliahCaptor.capture());
        assertEquals(kelasA, kuliahCaptor.getValue().getKelas());
        assertEquals(LocalTime.of(8, 0), kuliahCaptor.getValue().getJamMulai());

        when(mataKuliahBukaRepository.findAllBySemesterIn(any())).thenReturn(List.of(mkbPendek));
        when(ujianRepository.findAllByIdMatkulBukaIn(any())).thenReturn(List.of());

        ImportResultDTO ujianResult = ujianHandler.proses(List.of(new ImportRow(2, Map.of(
            "semesterAkademik", "2627",
            "semesterSaatIni", "Pendek",
            "idMatkul", "IF2110",
            "jenisUjian", "UAS",
            "tanggal", "2027-07-12",
            "jamMulai", "09:00",
            "jamSelesai", "11:00",
            "ruangan", "Ruang 9015"
        ))));
        assertEquals(1, ujianResult.dibuat());

        ArgumentCaptor<Ujian> ujianCaptor = ArgumentCaptor.forClass(Ujian.class);
        verify(entityManager, atLeastOnce()).persist(ujianCaptor.capture());
        assertEquals(mkbPendek, ujianCaptor.getValue().getMataKuliahBuka());
        assertEquals(LocalDate.of(2027, 7, 12), ujianCaptor.getValue().getTanggal());
    }

    @Test
    void invalidSplitSemesterFieldsThrowImportExceptionWithExactColumnNames() {
        MataKuliahBukaImportHandler mkbHandler = new MataKuliahBukaImportHandler(
            mataKuliahRepository, dosenRepository, mataKuliahBukaRepository, kelasRepository, entityManager
        );
        JadwalKuliahImportHandler kuliahHandler = new JadwalKuliahImportHandler(
            kelasRepository, kuliahRepository, dosenRepository, entityManager
        );
        JadwalUjianImportHandler ujianHandler = new JadwalUjianImportHandler(
            mataKuliahBukaRepository, ujianRepository, dosenRepository, pengawasUjianRepository, entityManager
        );

        ImportException invalidPeriode = assertThrows(
            ImportException.class,
            () -> mkbHandler.proses(List.of(new ImportRow(2, Map.of(
                "semesterAkademik", "2627",
                "semesterSaatIni", "4",
                "idMatkul", "IF2110",
                "nomorIndukKoordinator", "1975031501",
                "kodeKelas", "A"
            ))))
        );
        assertEquals(ImportException.Kode.DATA_TIDAK_VALID, invalidPeriode.getKode());
        assertTrue(invalidPeriode.getErrors().stream().anyMatch(e -> "semesterSaatIni".equals(e.kolom())));

        ImportException invalidTahun = assertThrows(
            ImportException.class,
            () -> kuliahHandler.proses(List.of(new ImportRow(2, Map.of(
                "semesterAkademik", "26271",
                "semesterSaatIni", "1",
                "idMatkul", "IF2110",
                "kodeKelas", "A",
                "nomorIndukPengajar", "1975031501",
                "hari", 2,
                "jamMulai", "08:00",
                "jamSelesai", "10:00",
                "ruangan", "Ruang 9012",
                "tipePertemuan", "KULIAH"
            ))))
        );
        assertEquals(ImportException.Kode.DATA_TIDAK_VALID, invalidTahun.getKode());
        assertTrue(invalidTahun.getErrors().stream().anyMatch(e -> "semesterAkademik".equals(e.kolom())));

        ImportException invalidSummer = assertThrows(
            ImportException.class,
            () -> ujianHandler.proses(List.of(new ImportRow(2, Map.of(
                "semesterAkademik", "2627",
                "semesterSaatIni", "Summer",
                "idMatkul", "IF2110",
                "jenisUjian", "UTS",
                "tanggal", "2026-10-19",
                "jamMulai", "08:00",
                "jamSelesai", "10:00",
                "ruangan", "Ruang 9012"
            ))))
        );
        assertEquals(ImportException.Kode.DATA_TIDAK_VALID, invalidSummer.getKode());
        assertEquals(List.of("semesterSaatIni"), invalidSummer.getErrors().stream().map(ImportErrorDTO::kolom).toList());
    }

    @Test
    void jadwalUjianImportSavesUpdatesAndValidatesProctors() {
        JadwalUjianImportHandler handler = new JadwalUjianImportHandler(
            mataKuliahBukaRepository, ujianRepository, dosenRepository, pengawasUjianRepository, entityManager
        );

        MataKuliah mk = new MataKuliah("IF2110", "Algoritma", (short) 4);
        Dosen p1 = new Dosen("1975031501", "Dr. Budi Santoso", null);
        Dosen p2 = new Dosen("1978042002", "Ir. Widodo", null);
        Dosen p3 = new Dosen("1982061003", "Dr. Rina Kusuma", null);
        MataKuliahBuka mkb = new MataKuliahBuka(10, mk, "26271", p1);

        ImportException duplicateProctor = assertThrows(
            ImportException.class,
            () -> handler.proses(List.of(new ImportRow(2, Map.of(
                "semesterAkademik", "2627",
                "semesterSaatIni", "1",
                "idMatkul", "IF2110",
                "jenisUjian", "UTS",
                "tanggal", "2026-10-19",
                "jamMulai", "09:00",
                "jamSelesai", "11:00",
                "ruangan", "9012",
                "pengawas1", "1975031501",
                "pengawas2", "1975031501"
            ))))
        );
        assertEquals(List.of("pengawas2"), duplicateProctor.getErrors().stream().map(ImportErrorDTO::kolom).toList());

        when(mataKuliahBukaRepository.findAllBySemesterIn(any())).thenReturn(List.of(mkb));
        when(dosenRepository.findAllById(any())).thenReturn(List.of(p1));
        ImportException unknownProctor = assertThrows(
            ImportException.class,
            () -> handler.proses(List.of(new ImportRow(2, Map.of(
                "semesterAkademik", "2627",
                "semesterSaatIni", "1",
                "idMatkul", "IF2110",
                "jenisUjian", "UTS",
                "tanggal", "2026-10-19",
                "jamMulai", "09:00",
                "jamSelesai", "11:00",
                "ruangan", "9012",
                "pengawas1", "1975031501",
                "pengawas3", "9999999999"
            ))))
        );
        assertEquals(List.of("pengawas3"), unknownProctor.getErrors().stream().map(ImportErrorDTO::kolom).toList());

        when(dosenRepository.findAllById(any())).thenReturn(List.of(p1, p2, p3));
        when(ujianRepository.findAllByIdMatkulBukaIn(any())).thenReturn(List.of());
        List<Object> persisted = new ArrayList<>();
        doAnswer(inv -> {
            persisted.add(inv.getArgument(0));
            return null;
        }).when(entityManager).persist(any());

        ImportResultDTO created = handler.proses(List.of(new ImportRow(2, Map.ofEntries(
            Map.entry("semesterAkademik", "2627"),
            Map.entry("semesterSaatIni", "1"),
            Map.entry("idMatkul", "IF2110"),
            Map.entry("jenisUjian", "UTS"),
            Map.entry("tanggal", "2026-10-19"),
            Map.entry("jamMulai", "09:00"),
            Map.entry("jamSelesai", "11:00"),
            Map.entry("ruangan", "9012"),
            Map.entry("pengawas1", "1975031501"),
            Map.entry("pengawas2", "1978042002"),
            Map.entry("pengawas3", "1982061003")
        ))));
        assertEquals(1, created.dibuat());
        assertEquals(3, persisted.stream().filter(PengawasUjian.class::isInstance).count());

        persisted.clear();
        Ujian existingUjian = new Ujian(55, mkb, "UTS", LocalDate.of(2026, 10, 19),
            LocalTime.of(9, 0), LocalTime.of(11, 0), "9012");
        PengawasUjian oldPu = new PengawasUjian(existingUjian, p1);
        when(ujianRepository.findAllByIdMatkulBukaIn(any())).thenReturn(List.of(existingUjian));
        when(pengawasUjianRepository.findByUjianIdsWithDosen(any())).thenReturn(List.of(oldPu));

        ImportResultDTO updated = handler.proses(List.of(new ImportRow(2, Map.of(
            "semesterAkademik", "2627",
            "semesterSaatIni", "1",
            "idMatkul", "IF2110",
            "jenisUjian", "UTS",
            "tanggal", "2026-10-19",
            "jamMulai", "09:00",
            "jamSelesai", "11:00",
            "ruangan", "9012",
            "pengawas1", "1978042002"
        ))));
        assertEquals(1, updated.diperbarui());
        verify(entityManager).remove(oldPu);
        assertEquals(1, persisted.stream().filter(PengawasUjian.class::isInstance).count());
    }

    private static byte[] buatWorkbook(List<String> header, List<String> nilai) throws Exception {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Data");
            Row headerRow = sheet.createRow(0);
            Row dataRow = sheet.createRow(1);
            for (int c = 0; c < header.size(); c++) {
                headerRow.createCell(c).setCellValue(header.get(c));
                dataRow.createCell(c).setCellValue(nilai.get(c));
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    private void assertTemplateHeadersAndRoundTrip(
        ImportJenis jenis,
        List<String> expectedHeaders,
        Map<String, String> sampleValues
    ) throws Exception {
        assertEquals(expectedHeaders, jenis.namaKolom());

        byte[] xlsxBytes = templateGenerator.buat(jenis);
        assertTrue(sheetReader.baca(xlsxBytes, jenis).isEmpty());

        byte[] populatedBytes;
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsxBytes))) {
            Sheet dataSheet = wb.getSheet("Data");
            Row headerRow = dataSheet.getRow(0);
            List<String> actualHeaders = new ArrayList<>();
            for (int c = 0; c < expectedHeaders.size(); c++) {
                actualHeaders.add(headerRow.getCell(c).getStringCellValue());
            }
            assertEquals(expectedHeaders, actualHeaders);

            Sheet guideSheet = wb.getSheet("Petunjuk");
            Map<String, String> guideExamples = new LinkedHashMap<>();
            for (int r = 6; r <= guideSheet.getLastRowNum(); r++) {
                Row guideRow = guideSheet.getRow(r);
                if (guideRow != null && guideRow.getCell(0) != null) {
                    guideExamples.put(
                        guideRow.getCell(0).getStringCellValue(),
                        guideRow.getCell(3).getStringCellValue()
                    );
                }
            }
            assertEquals(sampleValues, guideExamples);

            Row sampleDataRow = dataSheet.createRow(1);
            for (int c = 0; c < expectedHeaders.size(); c++) {
                sampleDataRow.createCell(c).setCellValue(sampleValues.get(expectedHeaders.get(c)));
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            populatedBytes = out.toByteArray();
        }

        List<ImportRow> parsed = sheetReader.baca(populatedBytes, jenis);
        assertEquals(1, parsed.size());
        ImportErrors errors = new ImportErrors();
        assertEquals("26271", parsed.get(0).semesterTerpisah("semesterAkademik", "semesterSaatIni", errors));
        errors.throwIfAny();
    }
}
