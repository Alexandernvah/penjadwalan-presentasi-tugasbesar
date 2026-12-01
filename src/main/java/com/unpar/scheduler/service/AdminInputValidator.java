package com.unpar.scheduler.service;

import com.unpar.scheduler.exception.AdminException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Validasi dan normalisasi masukan bersama untuk operasi CRUD Admin.
 */
final class AdminInputValidator {

    static final DateTimeFormatter FORMAT_JAM_OUTPUT = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    private static final Pattern POLA_IDENTITAS = Pattern.compile("^[A-Za-z0-9]{1,10}$");
    private static final Pattern POLA_EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern POLA_KODE_MATKUL = Pattern.compile("^[A-Z0-9][A-Z0-9._-]*$");
    private static final Pattern POLA_KODE_KELAS = Pattern.compile("^[A-Z0-9]{1,5}$");
    private static final Pattern POLA_SEMESTER = Pattern.compile("^\\d{5}$");
    private static final Pattern POLA_JAM_TITIK = Pattern.compile("^\\d{1,2}\\.\\d{2}$");
    private static final DateTimeFormatter FORMAT_JAM_PARSE =
        DateTimeFormatter.ofPattern("H:mm[:ss]", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    private static final int MAKS_BYTE_PASSWORD_BCRYPT = 72;

    private AdminInputValidator() {
    }

    static void wajibBody(Object body) {
        if (body == null) {
            throw AdminException.badRequest("Data permintaan tidak boleh kosong.");
        }
    }

    static String trimOrNull(String nilai) {
        if (nilai == null) {
            return null;
        }
        String hasil = nilai.trim();
        return hasil.isEmpty() ? null : hasil;
    }

    static String teksWajib(String nilai, String label, int maksKarakter) {
        String bersih = trimOrNull(nilai);
        if (bersih == null) {
            throw AdminException.badRequest(label + " wajib diisi.");
        }
        if (bersih.length() > maksKarakter) {
            throw AdminException.badRequest(label + " maksimal " + maksKarakter + " karakter.");
        }
        return bersih;
    }

    static String identitasWajib(String nilai, String label) {
        String bersih = trimOrNull(nilai);
        if (bersih == null) {
            throw AdminException.badRequest(label + " wajib diisi.");
        }
        if (!POLA_IDENTITAS.matcher(bersih).matches()) {
            throw AdminException.badRequest(label + " harus 1 sampai 10 karakter huruf atau angka.");
        }
        return bersih;
    }

    static String identitasOpsional(String nilai, String label) {
        String bersih = trimOrNull(nilai);
        if (bersih == null) {
            return null;
        }
        if (!POLA_IDENTITAS.matcher(bersih).matches()) {
            throw AdminException.badRequest(label + " harus 1 sampai 10 karakter huruf atau angka.");
        }
        return bersih;
    }

    static String emailWajib(String nilai) {
        String bersih = trimOrNull(nilai);
        if (bersih == null) {
            throw AdminException.badRequest("Email wajib diisi.");
        }
        String kecil = bersih.toLowerCase(Locale.ROOT);
        if (kecil.length() > 100 || !POLA_EMAIL.matcher(kecil).matches()) {
            throw AdminException.badRequest("Format email '" + bersih + "' tidak valid.");
        }
        return kecil;
    }

    static String passwordAtauDefault(String passwordMentah, String nilaiDefault) {
        String bersih = trimOrNull(passwordMentah);
        String dipilih = bersih != null ? bersih : nilaiDefault;
        validasiPanjangPassword(dipilih);
        return dipilih;
    }

    static String passwordOpsional(String passwordMentah) {
        String bersih = trimOrNull(passwordMentah);
        if (bersih != null) {
            validasiPanjangPassword(bersih);
        }
        return bersih;
    }

    private static void validasiPanjangPassword(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > MAKS_BYTE_PASSWORD_BCRYPT) {
            throw AdminException.badRequest("Password maksimal 72 karakter.");
        }
    }

    static String kodeMatkulWajib(String nilai) {
        String bersih = trimOrNull(nilai);
        if (bersih == null) {
            throw AdminException.badRequest("Kode mata kuliah wajib diisi.");
        }
        String kapital = bersih.toUpperCase(Locale.ROOT);
        if (kapital.length() > 10 || !POLA_KODE_MATKUL.matcher(kapital).matches()) {
            throw AdminException.badRequest(
                "Kode mata kuliah maksimal 10 karakter dan hanya boleh berisi huruf, angka, titik, atau strip."
            );
        }
        return kapital;
    }

    static short sksWajib(Integer sks) {
        if (sks == null) {
            throw AdminException.badRequest("Jumlah SKS wajib diisi.");
        }
        if (sks <= 0 || sks > 24) {
            throw AdminException.badRequest("Jumlah SKS harus antara 1 sampai 24.");
        }
        return sks.shortValue();
    }

    static String semesterWajib(String nilai) {
        String bersih = trimOrNull(nilai);
        if (bersih == null) {
            throw AdminException.badRequest("Semester akademik wajib diisi.");
        }
        if (!POLA_SEMESTER.matcher(bersih).matches()) {
            throw AdminException.badRequest("Format semester akademik tidak valid. Gunakan 5 digit, contoh 26271.");
        }
        return bersih;
    }

    static String kodeKelasWajib(String nilai) {
        String bersih = trimOrNull(nilai);
        if (bersih == null) {
            throw AdminException.badRequest("Kode kelas wajib diisi.");
        }
        String kapital = bersih.toUpperCase(Locale.ROOT);
        if (!POLA_KODE_KELAS.matcher(kapital).matches()) {
            throw AdminException.badRequest("Kode kelas harus 1 sampai 5 karakter huruf atau angka.");
        }
        return kapital;
    }

    static short hariWajib(Integer hari) {
        if (hari == null || hari < 1 || hari > 7) {
            throw AdminException.badRequest("Hari kuliah harus bernilai 1 (Senin) sampai 7 (Minggu).");
        }
        return hari.shortValue();
    }

    static String jenisUjianWajib(String nilai) {
        String bersih = trimOrNull(nilai);
        if (bersih == null) {
            throw AdminException.badRequest("Jenis ujian wajib diisi.");
        }
        String kapital = bersih.toUpperCase(Locale.ROOT);
        if (!"UTS".equals(kapital) && !"UAS".equals(kapital)) {
            throw AdminException.badRequest("Jenis ujian harus bernilai UTS atau UAS.");
        }
        return kapital;
    }

    static LocalDate tanggalWajib(String nilai, String label) {
        String bersih = trimOrNull(nilai);
        if (bersih == null) {
            throw AdminException.badRequest(label + " wajib diisi.");
        }
        try {
            return LocalDate.parse(bersih);
        } catch (DateTimeParseException ex) {
            throw AdminException.badRequest(label + " '" + bersih + "' tidak valid. Gunakan format yyyy-MM-dd.");
        }
    }

    static LocalTime jamWajib(String nilai, String label) {
        String bersih = trimOrNull(nilai);
        if (bersih == null) {
            throw AdminException.badRequest(label + " wajib diisi.");
        }
        String normal = POLA_JAM_TITIK.matcher(bersih).matches() ? bersih.replace('.', ':') : bersih;
        try {
            return LocalTime.parse(normal, FORMAT_JAM_PARSE);
        } catch (DateTimeParseException ex) {
            throw AdminException.badRequest(label + " '" + bersih + "' tidak valid. Gunakan format HH:mm.");
        }
    }

    static void pastikanRentangJamValid(LocalTime jamMulai, LocalTime jamSelesai) {
        if (!jamSelesai.isAfter(jamMulai)) {
            throw AdminException.badRequest("Jam selesai harus setelah jam mulai.");
        }
    }

    static boolean jamTumpangTindih(LocalTime mulaiA, LocalTime selesaiA, LocalTime mulaiB, LocalTime selesaiB) {
        return mulaiA.isBefore(selesaiB) && selesaiA.isAfter(mulaiB);
    }

    static String formatJam(LocalTime jam) {
        return jam == null ? null : jam.format(FORMAT_JAM_OUTPUT);
    }

    static String namaHari(short hari) {
        return switch (hari) {
            case 1 -> "Senin";
            case 2 -> "Selasa";
            case 3 -> "Rabu";
            case 4 -> "Kamis";
            case 5 -> "Jumat";
            case 6 -> "Sabtu";
            case 7 -> "Minggu";
            default -> "Hari " + hari;
        };
    }
}
