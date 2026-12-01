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
        "Mata Kuliah Buka & Kelas",
        "Mata kuliah yang dibuka pada suatu semester beserta kelasnya (satu baris per kelas). "
            + "Semester baru disimpan terpisah; data semester sebelumnya tidak tertimpa.",
        "Data Dosen dan Mata Kuliah harus sudah diimport.",
        true,
        List.of(
            Kolom.teks("semesterAkademik",
                "5 digit: 2 digit tahun awal + 2 digit tahun akhir + 1 digit jenis (1 = Ganjil, 2 = Genap). "
                    + "Contoh 25261 = Ganjil 2025/2026.", "25261"),
            Kolom.teks("idMatkul", "Kode mata kuliah yang sudah terdaftar.", "AIF233101"),
            Kolom.teks("nomorIndukKoordinator", "Nomor induk dosen koordinator yang sudah terdaftar.", "1975031501"),
            Kolom.teks("kodeKelas", "Kode kelas, maks. 5 karakter huruf/angka.", "A"),
            Kolom.teksOpsional("nomorIndukPenanggungJawab",
                "Dosen penanggung jawab kelas. Kosong = mengikuti koordinator.", "1975031501")
        )
    ),

    JADWAL_KULIAH(
        "jadwal-kuliah",
        "Jadwal Kuliah Reguler",
        "Jadwal pertemuan kuliah reguler per kelas pada semester berjalan.",
        "Mata Kuliah Buka & Kelas serta Data Dosen harus sudah diimport.",
        true,
        List.of(
            Kolom.teks("semesterAkademik", "Semester kelas (format 5 digit, mis. 25261).", "25261"),
            Kolom.teks("idMatkul", "Kode mata kuliah.", "AIF233101"),
            Kolom.teks("kodeKelas", "Kode kelas yang sudah terdaftar pada mata kuliah buka.", "A"),
            Kolom.teks("nomorIndukPengajar", "Nomor induk dosen pengajar sesi ini.", "1975031501"),
            Kolom.pilihan("hari", "1 = Senin sampai 7 = Minggu (nama hari Senin-Minggu juga diterima).", "1",
                List.of("1", "2", "3", "4", "5", "6", "7")),
            Kolom.jam("jamMulai", "Jam mulai, format HH:mm.", "08:00"),
            Kolom.jam("jamSelesai", "Jam selesai (harus setelah jam mulai), format HH:mm.", "09:40"),
            Kolom.teks("ruangan", "Ruangan (maks. 20 karakter).", "9012"),
            Kolom.teks("tipePertemuan", "Teori, Praktikum, Responsi, dll. (maks. 20 karakter).", "Teori")
        )
    ),

    JADWAL_UJIAN(
        "jadwal-ujian",
        "Jadwal Ujian (UTS/UAS)",
        "Jadwal ujian per mata kuliah buka. Dosen memilih ujian yang diawasi dari data ini.",
        "Mata Kuliah Buka & Kelas harus sudah diimport.",
        true,
        List.of(
            Kolom.teks("semesterAkademik", "Semester mata kuliah buka (format 5 digit, mis. 25261).", "25261"),
            Kolom.teks("idMatkul", "Kode mata kuliah.", "AIF233101"),
            Kolom.pilihan("jenisUjian", "UTS atau UAS.", "UTS", List.of("UTS", "UAS")),
            Kolom.tanggal("tanggal", "Tanggal ujian, format yyyy-MM-dd (dd/MM/yyyy juga diterima).", "2025-10-14"),
            Kolom.jam("jamMulai", "Jam mulai, format HH:mm.", "09:00"),
            Kolom.jam("jamSelesai", "Jam selesai (harus setelah jam mulai), format HH:mm.", "10:40"),
            Kolom.teks("ruangan", "Ruangan ujian (maks. 20 karakter).", "9012")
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
