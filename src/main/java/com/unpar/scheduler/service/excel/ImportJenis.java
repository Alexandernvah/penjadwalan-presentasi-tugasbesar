package com.unpar.scheduler.service.excel;

import com.unpar.scheduler.dto.admin.ImportJenisDTO;
import com.unpar.scheduler.dto.admin.ImportKolomDTO;
import com.unpar.scheduler.exception.AdminException;

import java.util.Arrays;
import java.util.List;

/**
 * Jenis data master yang dapat diimport admin (UC-04). Satu jenis = satu berkas Excel
 * dengan satu sheet data. Urutan dan nama kolom di sini adalah satu-satunya sumber
 * kebenaran untuk template, validasi header, dan tampilan daftar data.
 */
public enum ImportJenis {

    DOSEN(
        "dosen",
        "Data Dosen",
        "Daftar dosen. Akun login (role Dosen) dibuat otomatis untuk nomor induk yang baru.",
        "Tidak ada.",
        false,
        List.of(
            Kolom.teks("nomorIndukDosen", "Tepat 10 karakter huruf/angka. Menjadi kunci data dosen.", "1975031501"),
            Kolom.teks("nama", "Nama lengkap dosen (maks. 100 karakter).", "Dr. Budi Santoso"),
            Kolom.teks("email", "Email unik untuk login (maks. 100 karakter).", "budi.santoso@unpar.ac.id")
        )
    ),

    MAHASISWA(
        "mahasiswa",
        "Data Mahasiswa",
        "Daftar mahasiswa. Akun login (role Mahasiswa) dibuat otomatis untuk NPM yang baru.",
        "Tidak ada.",
        false,
        List.of(
            Kolom.teks("npm", "Tepat 10 karakter huruf/angka. Menjadi kunci data mahasiswa.", "6182101033"),
            Kolom.teks("nama", "Nama lengkap mahasiswa (maks. 100 karakter).", "Andrea Puspita Sari"),
            Kolom.teks("email", "Email unik untuk login (maks. 100 karakter).", "6182101033@student.unpar.ac.id")
        )
    ),

    MATA_KULIAH(
        "mata-kuliah",
        "Mata Kuliah",
        "Master mata kuliah (kode, nama, dan SKS).",
        "Tidak ada.",
        false,
        List.of(
            Kolom.teks("idMatkul", "Kode mata kuliah, maks. 10 karakter (huruf/angka/titik/strip).", "AIF233101"),
            Kolom.teks("nama", "Nama mata kuliah (maks. 100 karakter).", "Rekayasa Perangkat Lunak"),
            Kolom.angka("sks", "Bilangan bulat 1 sampai 24.", "3")
        )
    ),

    MATA_KULIAH_BUKA(
        "mata-kuliah-buka",
        "Mata Kuliah & Kelas",
        "Mata kuliah yang dibuka pada suatu semester beserta kelasnya (satu baris per kelas). "
            + "Satu berkas mengisi mata kuliah buka (dengan koordinator) sekaligus kelas (dengan pemegang kelas). "
            + "Semester baru disimpan terpisah; data semester sebelumnya tidak tertimpa.",
        "Data Dosen harus sudah diimport.",
        true,
        List.of(
            Kolom.teks("semesterAkademik", "4 digit tahun ajaran, contoh: 2627 untuk 2026/2027.", "2627"),
            Kolom.teks("semesterSaatIni", "Jenis semester: 1 = Ganjil, 2 = Genap.", "1"),
            Kolom.teks("idMatkul", "Kode mata kuliah (maks. 10 karakter). Didaftarkan otomatis jika belum ada.", "IF2110"),
            Kolom.teksOpsional("namaMatkul", "Nama mata kuliah (wajib jika kode belum terdaftar, maks. 100 karakter).", "Algoritma dan Struktur Data"),
            Kolom.angkaOpsional("sks", "Jumlah SKS 1 sampai 24 (wajib jika kode belum terdaftar).", "4"),
            Kolom.teks("nomorIndukKoordinator", "Nomor induk dosen KOORDINATOR mata kuliah (harus sudah terdaftar). "
                + "Semua baris dengan mata kuliah dan semester yang sama harus berisi koordinator yang sama.", "1975031501"),
            Kolom.teks("kodeKelas", "Kode kelas, maks. 5 karakter huruf/angka.", "A"),
            Kolom.teksOpsional("nomorIndukPemegangKelas", "Nomor induk dosen pemegang kelas (opsional, harus sudah terdaftar). "
                + "Jika dikosongkan, pemegang kelas yang sudah tersimpan tidak diubah.", "1978042002")
        )
    ),

    JADWAL_KULIAH(
        "jadwal-kuliah",
        "Jadwal Kuliah Reguler",
        "Jadwal pertemuan kuliah reguler per kelas pada semester berjalan.",
        "Mata Kuliah & Kelas serta Data Dosen harus sudah diimport.",
        true,
        List.of(
            Kolom.teks("semesterAkademik", "4 digit tahun ajaran, contoh: 2627 untuk 2026/2027.", "2627"),
            Kolom.teks("semesterSaatIni", "Jenis semester: 1 = Ganjil, 2 = Genap, 3 = Pendek.", "1"),
            Kolom.teks("idMatkul", "Kode mata kuliah.", "IF2110"),
            Kolom.teks("kodeKelas", "Kode kelas yang sudah terdaftar pada mata kuliah buka.", "A"),
            Kolom.teks("nomorIndukPengajar", "Nomor induk dosen pengajar sesi ini.", "1975031501"),
            Kolom.pilihan("hari", "1 = Senin sampai 7 = Minggu (nama hari Senin-Minggu juga diterima).", "1",
                List.of("1", "2", "3", "4", "5", "6", "7")),
            Kolom.jam("jamMulai", "Jam mulai, format HH:mm.", "08:00"),
            Kolom.jam("jamSelesai", "Jam selesai (harus setelah jam mulai), format HH:mm.", "09:40"),
            Kolom.teks("ruangan", "Ruangan (maks. 20 karakter).", "9012"),
            Kolom.teks("tipePertemuan", "KULIAH, PRAKTIKUM, RESPONSI, dll. (maks. 20 karakter).", "KULIAH")
        )
    ),

    JADWAL_UJIAN(
        "jadwal-ujian",
        "Jadwal Ujian (UTS/UAS)",
        "Jadwal ujian per mata kuliah buka beserta dosen pengawas (opsional).",
        "Mata Kuliah & Kelas serta Data Dosen (jika mengisi pengawas) harus sudah diimport.",
        true,
        List.of(
            Kolom.teks("semesterAkademik", "4 digit tahun ajaran, contoh: 2627 untuk 2026/2027.", "2627"),
            Kolom.teks("semesterSaatIni", "Jenis semester: 1 = Ganjil, 2 = Genap, 3 = Pendek.", "1"),
            Kolom.teks("idMatkul", "Kode mata kuliah.", "IF2110"),
            Kolom.pilihan("jenisUjian", "UTS atau UAS.", "UTS", List.of("UTS", "UAS")),
            Kolom.tanggal("tanggal", "Tanggal ujian, format yyyy-MM-dd (dd/MM/yyyy juga diterima).", "2026-10-19"),
            Kolom.jam("jamMulai", "Jam mulai, format HH:mm.", "09:00"),
            Kolom.jam("jamSelesai", "Jam selesai (harus setelah jam mulai), format HH:mm.", "10:40"),
            Kolom.teks("ruangan", "Ruangan ujian (maks. 20 karakter).", "9012"),
            Kolom.teksOpsional("pengawas1", "Nomor induk dosen pengawas 1 (opsional, tepat 10 karakter).", "1975031501"),
            Kolom.teksOpsional("pengawas2", "Nomor induk dosen pengawas 2 (opsional, tepat 10 karakter).", "1978042002"),
            Kolom.teksOpsional("pengawas3", "Nomor induk dosen pengawas 3 (opsional, tepat 10 karakter).", "1982061003")
        )
    );

    public enum Tipe { TEKS, ANGKA, TANGGAL, JAM, PILIHAN }

    /** Definisi satu kolom pada template. */
    public record Kolom(String nama, Tipe tipe, boolean wajib, String keterangan, String contoh, List<String> pilihan) {

        static Kolom teks(String nama, String keterangan, String contoh) {
            return new Kolom(nama, Tipe.TEKS, true, keterangan, contoh, List.of());
        }

        static Kolom teksOpsional(String nama, String keterangan, String contoh) {
            return new Kolom(nama, Tipe.TEKS, false, keterangan, contoh, List.of());
        }

        static Kolom angka(String nama, String keterangan, String contoh) {
            return new Kolom(nama, Tipe.ANGKA, true, keterangan, contoh, List.of());
        }

        static Kolom angkaOpsional(String nama, String keterangan, String contoh) {
            return new Kolom(nama, Tipe.ANGKA, false, keterangan, contoh, List.of());
        }

        static Kolom tanggal(String nama, String keterangan, String contoh) {
            return new Kolom(nama, Tipe.TANGGAL, true, keterangan, contoh, List.of());
        }

        static Kolom jam(String nama, String keterangan, String contoh) {
            return new Kolom(nama, Tipe.JAM, true, keterangan, contoh, List.of());
        }

        static Kolom pilihan(String nama, String keterangan, String contoh, List<String> pilihan) {
            return new Kolom(nama, Tipe.PILIHAN, true, keterangan, contoh, pilihan);
        }
    }

    private final String kode;
    private final String label;
    private final String deskripsi;
    private final String prasyarat;
    private final boolean memakaiSemester;
    private final List<Kolom> kolom;

    ImportJenis(String kode, String label, String deskripsi, String prasyarat,
                boolean memakaiSemester, List<Kolom> kolom) {
        this.kode = kode;
        this.label = label;
        this.deskripsi = deskripsi;
        this.prasyarat = prasyarat;
        this.memakaiSemester = memakaiSemester;
        this.kolom = kolom;
    }

    public String getKode() {
        return kode;
    }

    public String getLabel() {
        return label;
    }

    public String getDeskripsi() {
        return deskripsi;
    }

    public String getPrasyarat() {
        return prasyarat;
    }

    public boolean isMemakaiSemester() {
        return memakaiSemester;
    }

    public List<Kolom> getKolom() {
        return kolom;
    }

    /** Nama kolom sesuai urutan header template. */
    public List<String> namaKolom() {
        return kolom.stream().map(Kolom::nama).toList();
    }

    public static ImportJenis fromKode(String kode) {
        return Arrays.stream(values())
            .filter(j -> j.kode.equalsIgnoreCase(kode))
            .findFirst()
            .orElseThrow(() -> AdminException.notFound("Jenis data '" + kode + "' tidak dikenal."));
    }

    public ImportJenisDTO toDto() {
        List<ImportKolomDTO> kolomDto = kolom.stream()
            .map(k -> new ImportKolomDTO(k.nama(), k.tipe().name(), k.wajib(), k.keterangan(), k.contoh(), k.pilihan()))
            .toList();
        return new ImportJenisDTO(kode, label, deskripsi, prasyarat, memakaiSemester, kolomDto);
    }
}
