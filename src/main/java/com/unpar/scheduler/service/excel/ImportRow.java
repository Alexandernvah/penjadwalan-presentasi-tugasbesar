package com.unpar.scheduler.service.excel;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Satu baris data pada berkas import beserta pembaca bertipe untuk tiap kolom.
 * Setiap pembaca mencatat kesalahan ke {@link ImportErrors} dan mengembalikan
 * {@code null} bila nilainya tidak valid, sehingga validasi dapat terus berjalan
 * dan mengumpulkan seluruh kesalahan dalam satu pass.
 */
public final class ImportRow {

    /** Sel yang tidak dapat dibaca sebagai data biasa (rumus, error Excel, dsb). */
    public record MasalahSel(String pesan) {
    }

    /** Judul kolom jenis semester pada template (isinya 1 = Ganjil, 2 = Genap, 3 = Pendek). */
    public static final String KOLOM_KODE_SEMESTER = "kode ganjil/genap";

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern KODE = Pattern.compile("^[A-Z0-9][A-Z0-9._-]*$");
    private static final Pattern KODE_KELAS = Pattern.compile("^[A-Z0-9]+$");
    private static final Pattern IDENTITAS = Pattern.compile("^[A-Za-z0-9]{10}$");
    private static final Pattern SEMESTER_TAHUN = Pattern.compile("^\\d{4}$");
    private static final Pattern JAM_TITIK = Pattern.compile("^\\d{1,2}\\.\\d{2}$");

    private static final List<DateTimeFormatter> FORMAT_TANGGAL = List.of(
        strict("uuuu-MM-dd"),
        strict("d/M/uuuu"),
        strict("d-M-uuuu")
    );
    private static final DateTimeFormatter FORMAT_JAM = strict("H:mm[:ss]");

    /** Urutan nama hari: indeks 0 = Senin (hari = 1). */
    private static final List<String> NAMA_HARI =
        List.of("senin", "selasa", "rabu", "kamis", "jumat", "sabtu", "minggu");

    private static DateTimeFormatter strict(String pola) {
        return DateTimeFormatter.ofPattern(pola, Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    }

    private final int nomorBaris;
    private final Map<String, Object> nilai;
    private final Set<String> bermasalah = new HashSet<>();

    public ImportRow(int nomorBaris, Map<String, Object> nilai) {
        this.nomorBaris = nomorBaris;
        this.nilai = nilai;
    }

    /** Nomor baris pada Excel (1 = header, data pertama = 2). */
    public int nomorBaris() {
        return nomorBaris;
    }

    // ------------------------------------------------------------------ teks

    public String teksWajib(String kolom, int maks, ImportErrors e) {
        String v = ambilTeks(kolom, e);
        if (v == null) {
            wajibDiisi(kolom, e);
            return null;
        }
        return batasPanjang(kolom, v, maks, e);
    }

    public String teksOpsional(String kolom, int maks, ImportErrors e) {
        String v = ambilTeks(kolom, e);
        return v == null ? null : batasPanjang(kolom, v, maks, e);
    }

    /** Kode huruf besar (mis. kode mata kuliah), disimpan dalam huruf kapital. */
    public String kode(String kolom, int maks, ImportErrors e) {
        String v = ambilTeks(kolom, e);
        if (v == null) {
            wajibDiisi(kolom, e);
            return null;
        }
        v = v.toUpperCase(Locale.ROOT);
        if (v.length() > maks) {
            e.add(nomorBaris, kolom, "Kolom " + kolom + " maksimal " + maks + " karakter.");
            return null;
        }
        if (!KODE.matcher(v).matches()) {
            e.add(nomorBaris, kolom, "Kolom " + kolom + " hanya boleh berisi huruf, angka, titik, atau strip.");
            return null;
        }
        return v;
    }

    public String kodeKelas(String kolom, ImportErrors e) {
        String v = ambilTeks(kolom, e);
        if (v == null) {
            wajibDiisi(kolom, e);
            return null;
        }
        v = v.toUpperCase(Locale.ROOT);
        if (v.length() > 5 || !KODE_KELAS.matcher(v).matches()) {
            e.add(nomorBaris, kolom, "Kolom " + kolom + " harus 1-5 karakter huruf/angka (mis. A, B).");
            return null;
        }
        return v;
    }

    /** Nomor induk dosen / NPM: tepat 10 karakter huruf atau angka (sesuai CHAR(10) pada skema). */
    public String identitas(String kolom, ImportErrors e) {
        String v = ambilTeks(kolom, e);
        if (v == null) {
            wajibDiisi(kolom, e);
            return null;
        }
        return validasiIdentitas(kolom, v, e);
    }

    public String identitasOpsional(String kolom, ImportErrors e) {
        String v = ambilTeks(kolom, e);
        return v == null ? null : validasiIdentitas(kolom, v, e);
    }

    public String email(String kolom, ImportErrors e) {
        String v = ambilTeks(kolom, e);
        if (v == null) {
            wajibDiisi(kolom, e);
            return null;
        }
        v = v.toLowerCase(Locale.ROOT);
        if (v.length() > 100) {
            e.add(nomorBaris, kolom, "Kolom " + kolom + " maksimal 100 karakter.");
            return null;
        }
        if (!EMAIL.matcher(v).matches()) {
            e.add(nomorBaris, kolom, "Format email '" + v + "' tidak valid.");
            return null;
        }
        return v;
    }

    /**
     * Membaca dan menggabungkan kolom tahun ajaran (4 digit, mis. 2627) dan periode
     * (1/Ganjil, 2/Genap, 3/Pendek) menjadi kode semester 5 karakter (mis. 26271).
     */
    public String semesterTerpisah(String kolomTahun, String kolomPeriode, ImportErrors e) {
        String tahun = ambilTeks(kolomTahun, e);
        String tahunValid = null;
        if (tahun == null) {
            wajibDiisi(kolomTahun, e);
        } else if (!tahunAjaranValid(tahun)) {
            e.add(nomorBaris, kolomTahun, "Kolom " + kolomTahun + " '" + tahun
                + "' tidak valid. Gunakan 4 digit tahun ajaran, contoh: 2627 untuk 2026/2027.");
        } else {
            tahunValid = tahun;
        }

        String periode = ambilTeks(kolomPeriode, e);
        String periodeValid = null;
        if (periode == null) {
            wajibDiisi(kolomPeriode, e);
        } else {
            periodeValid = normalisasiPeriodeSemester(periode);
            if (periodeValid == null) {
                e.add(nomorBaris, kolomPeriode, "Kolom " + kolomPeriode + " '" + periode
                    + "' tidak valid. Gunakan 1 (Ganjil), 2 (Genap), atau 3 (Pendek).");
            }
        }

        return (tahunValid != null && periodeValid != null) ? tahunValid + periodeValid : null;
    }

    /** Salah satu dari {@code opsi} (tanpa membedakan huruf besar/kecil); hasil berupa nilai baku. */
    public String pilihan(String kolom, List<String> opsi, ImportErrors e) {
        String v = ambilTeks(kolom, e);
        if (v == null) {
            wajibDiisi(kolom, e);
            return null;
        }
        String baku = v.toUpperCase(Locale.ROOT);
        for (String o : opsi) {
            if (o.equalsIgnoreCase(baku)) {
                return o;
            }
        }
        e.add(nomorBaris, kolom, "Kolom " + kolom + " harus salah satu dari: " + String.join(", ", opsi) + ".");
        return null;
    }

    // ------------------------------------------------------------ bilangan

    public Integer angka(String kolom, int min, int maks, ImportErrors e) {
        String v = ambilTeks(kolom, e);
        if (v == null) {
            wajibDiisi(kolom, e);
            return null;
        }
        return parseAngka(v, kolom, min, maks, e);
    }

    public Integer angkaOpsional(String kolom, int min, int maks, ImportErrors e) {
        String v = ambilTeks(kolom, e);
        return v == null ? null : parseAngka(v, kolom, min, maks, e);
    }

    private Integer parseAngka(String v, String kolom, int min, int maks, ImportErrors e) {
        try {
            int n = Integer.parseInt(v);
            if (n < min || n > maks) {
                e.add(nomorBaris, kolom, "Kolom " + kolom + " harus bilangan bulat " + min + " sampai " + maks + ".");
                return null;
            }
            return n;
        } catch (NumberFormatException ex) {
            e.add(nomorBaris, kolom, "Kolom " + kolom + " harus berupa bilangan bulat (nilai: '" + v + "').");
            return null;
        }
    }

    /** 1 = Senin sampai 7 = Minggu; nama hari juga diterima. */
    public Short hari(String kolom, ImportErrors e) {
        String v = ambilTeks(kolom, e);
        if (v == null) {
            wajibDiisi(kolom, e);
            return null;
        }
        String kecil = v.toLowerCase(Locale.ROOT).replace("'", "");
        for (int i = 0; i < NAMA_HARI.size(); i++) {
            if (NAMA_HARI.get(i).equals(kecil)) {
                return (short) (i + 1);
            }
        }
        try {
            int n = Integer.parseInt(v);
            if (n >= 1 && n <= 7) {
                return (short) n;
            }
        } catch (NumberFormatException ignored) {
            // jatuh ke pesan kesalahan di bawah
        }
        e.add(nomorBaris, kolom, "Kolom " + kolom + " harus 1 (Senin) sampai 7 (Minggu); nilai: '" + v + "'.");
        return null;
    }

    // ----------------------------------------------------------- tanggal/jam

    public LocalDate tanggal(String kolom, ImportErrors e) {
        Object v = nilai.get(kolom);
        if (v instanceof LocalDateTime dt) {
            return dt.toLocalDate();
        }
        String teks = ambilTeks(kolom, e);
        if (teks == null) {
            wajibDiisi(kolom, e);
            return null;
        }
        for (DateTimeFormatter f : FORMAT_TANGGAL) {
            try {
                return LocalDate.parse(teks, f);
            } catch (DateTimeParseException ignored) {
                // coba format berikutnya
            }
        }
        e.add(nomorBaris, kolom, "Tanggal '" + teks + "' tidak valid. Gunakan format yyyy-MM-dd atau dd/MM/yyyy.");
        return null;
    }

    public LocalTime jam(String kolom, ImportErrors e) {
        Object v = nilai.get(kolom);
        if (v instanceof LocalDateTime dt) {
            return dt.toLocalTime().truncatedTo(ChronoUnit.SECONDS);
        }
        String teks = ambilTeks(kolom, e);
        if (teks == null) {
            wajibDiisi(kolom, e);
            return null;
        }
        String normal = JAM_TITIK.matcher(teks).matches() ? teks.replace('.', ':') : teks;
        try {
            return LocalTime.parse(normal, FORMAT_JAM);
        } catch (DateTimeParseException ex) {
            e.add(nomorBaris, kolom, "Jam '" + teks + "' tidak valid. Gunakan format HH:mm (mis. 08:00).");
            return null;
        }
    }

    // -------------------------------------------------------------- internal

    /** Apakah seluruh sel pada baris ini kosong. */
    public boolean kosong() {
        return nilai.values().stream().allMatch(v -> v == null);
    }

    public static boolean tahunAjaranValid(String v) {
        if (v == null || !SEMESTER_TAHUN.matcher(v).matches()) {
            return false;
        }
        int awal = Integer.parseInt(v.substring(0, 2));
        int akhir = Integer.parseInt(v.substring(2, 4));
        return (awal + 1) % 100 == akhir;
    }

    public static String normalisasiPeriodeSemester(String v) {
        if (v == null) {
            return null;
        }
        return switch (v.trim().toLowerCase(Locale.ROOT)) {
            case "1", "ganjil" -> "1";
            case "2", "genap" -> "2";
            case "3", "pendek" -> "3";
            default -> null;
        };
    }

    private String validasiIdentitas(String kolom, String v, ImportErrors e) {
        if (!IDENTITAS.matcher(v).matches()) {
            e.add(nomorBaris, kolom, "Kolom " + kolom + " harus tepat 10 karakter huruf/angka (nilai: '" + v + "').");
            return null;
        }
        return v;
    }

    private String batasPanjang(String kolom, String v, int maks, ImportErrors e) {
        if (v.length() > maks) {
            e.add(nomorBaris, kolom, "Kolom " + kolom + " maksimal " + maks + " karakter.");
            return null;
        }
        return v;
    }

    private void wajibDiisi(String kolom, ImportErrors e) {
        if (!bermasalah.contains(kolom)) {
            e.add(nomorBaris, kolom, "Kolom " + kolom + " wajib diisi (tidak boleh kosong).");
        }
    }

    private String ambilTeks(String kolom, ImportErrors e) {
        Object v = nilai.get(kolom);
        if (v == null) {
            return null;
        }
        if (v instanceof MasalahSel m) {
            catatMasalah(kolom, m.pesan(), e);
            return null;
        }
        if (v instanceof LocalDateTime) {
            catatMasalah(kolom, "Sel berformat tanggal/jam, sedangkan kolom ini harus berisi teks. "
                + "Ubah format sel menjadi Teks.", e);
            return null;
        }
        return v.toString();
    }

    private void catatMasalah(String kolom, String pesan, ImportErrors e) {
        if (bermasalah.add(kolom)) {
            e.add(nomorBaris, kolom, pesan);
        }
    }
}
