package com.unpar.scheduler.exception;

import com.unpar.scheduler.dto.admin.ImportErrorDTO;

import java.util.List;

/**
 * Berkas import ditolak. Karena turunan RuntimeException, transaksi import otomatis
 * di-rollback sehingga tidak ada data yang tersimpan sebagian.
 */
public class ImportException extends RuntimeException {

    public enum Kode {
        /** Ekstensi/isi/struktur kolom berkas tidak sesuai template. */
        FORMAT_FILE,
        /** Berkas valid tetapi tidak memuat satu pun baris data. */
        TIDAK_ADA_DATA,
        /** Struktur benar tetapi ada baris yang isinya tidak valid. */
        DATA_TIDAK_VALID
    }

    private final Kode kode;
    private final int totalError;
    private final List<ImportErrorDTO> errors;

    private ImportException(Kode kode, String message, int totalError, List<ImportErrorDTO> errors) {
        super(message);
        this.kode = kode;
        this.totalError = totalError;
        this.errors = errors;
    }

    public static ImportException formatFile(String message) {
        return new ImportException(Kode.FORMAT_FILE, message, 1, List.of());
    }

    public static ImportException tidakAdaData() {
        return new ImportException(
            Kode.TIDAK_ADA_DATA,
            "Tidak ada data untuk diimport. File hanya berisi baris header.",
            0,
            List.of()
        );
    }

    public static ImportException dataTidakValid(int totalError, List<ImportErrorDTO> errors) {
        String message = "File ditolak: ditemukan " + totalError + " kesalahan data. "
            + "Tidak ada data yang disimpan. Perbaiki file lalu unggah ulang.";
        return new ImportException(Kode.DATA_TIDAK_VALID, message, totalError, errors);
    }

    /** Perubahan data lewat form Edit ditolak (bukan import berkas). */
    public static ImportException editTidakValid(int totalError, List<ImportErrorDTO> errors) {
        String message = "Perubahan ditolak: ditemukan " + totalError + " kesalahan pada isian. "
            + "Data belum diubah. Perbaiki isian lalu simpan kembali.";
        return new ImportException(Kode.DATA_TIDAK_VALID, message, totalError, errors);
    }

    public Kode getKode() {
        return kode;
    }

    public int getTotalError() {
        return totalError;
    }

    public List<ImportErrorDTO> getErrors() {
        return errors;
    }
}
