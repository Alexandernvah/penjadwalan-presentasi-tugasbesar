package com.unpar.scheduler.exception;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Menerjemahkan pelanggaran aturan basis data (UNIQUE / FOREIGN KEY) menjadi pesan yang dipahami admin.
 * Aturan "satu mata kuliah hanya dibuka satu kali per semester" dijaga oleh constraint
 * {@code uq_matkul_semester}; di sini pelanggarannya diubah menjadi pesan yang jelas.
 */
public final class PenerjemahKonflikData {

    private static final Pattern TABEL_FK = Pattern.compile("on table \"([a-z_]+)\"");

    private static final Map<String, String> PESAN_CONSTRAINT = Map.of(
        "uq_matkul_semester", "Mata kuliah tersebut sudah dibuka pada semester itu. Satu mata kuliah hanya dibuka "
            + "satu kali per semester (satu pembukaan boleh memiliki banyak kelas).",
        "uq_kelas_per_buka", "Kode kelas tersebut sudah dipakai pada mata kuliah dan semester yang sama.",
        "akun_email_key", "Email tersebut sudah dipakai akun lain. Email harus unik."
    );

    private static final Map<String, String> LABEL_TABEL = Map.ofEntries(
        Map.entry("mata_kuliah_buka", "mata kuliah buka"),
        Map.entry("kelas", "kelas"),
        Map.entry("kuliah", "jadwal kuliah"),
        Map.entry("ujian", "jadwal ujian"),
        Map.entry("pengawas_ujian", "pengawas ujian"),
        Map.entry("peserta_kelas", "peserta kelas"),
        Map.entry("kelompok", "kelompok"),
        Map.entry("anggota_kelompok", "anggota kelompok"),
        Map.entry("presentasi", "jadwal presentasi")
    );

    private PenerjemahKonflikData() {
    }

    public static AdminException terjemahkan(Throwable e) {
        String pesan = pesanTerdalam(e).toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> c : PESAN_CONSTRAINT.entrySet()) {
            if (pesan.contains(c.getKey())) {
                return AdminException.conflict(c.getValue());
            }
        }
        if (pesan.contains("foreign key")) {
            Matcher m = TABEL_FK.matcher(pesan);
            if (m.find()) {
                String tabel = LABEL_TABEL.getOrDefault(m.group(1), m.group(1));
                return AdminException.conflict("Data masih dipakai oleh data lain (" + tabel + "), "
                    + "sehingga tidak dapat dihapus/diubah. Hapus atau ubah keterkaitan tersebut terlebih dahulu.");
            }
        }
        return AdminException.conflict("Penyimpanan gagal karena konflik data (mis. aksi bersamaan atau data "
            + "melanggar aturan basis data). Tidak ada data yang berubah; silakan ulangi.");
    }

    private static String pesanTerdalam(Throwable e) {
        Throwable t = e;
        String terakhir = String.valueOf(e.getMessage());
        while (t != null) {
            if (t.getMessage() != null) {
                terakhir = t.getMessage();
            }
            t = t.getCause() == t ? null : t.getCause();
        }
        return terakhir;
    }
}
