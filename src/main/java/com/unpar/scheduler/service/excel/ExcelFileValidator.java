package com.unpar.scheduler.service.excel;

import com.unpar.scheduler.exception.ImportException;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Pemeriksaan keamanan berkas unggahan sebelum dibuka sebagai workbook (NFR Keamanan):
 * ekstensi, ukuran, tanda tangan (magic bytes) ZIP, struktur dasar OOXML, serta penolakan
 * makro/objek tertanam dan ZIP bomb. Ekstensi saja tidak dipercaya: file .exe yang
 * diganti namanya menjadi .xlsx ditolak karena isinya bukan paket OOXML.
 */
@Component
public class ExcelFileValidator {

    public static final long MAKS_BYTE = 25L * 1024 * 1024;

    private static final long MAKS_TOTAL_TERDEKOMPRESI = 200L * 1024 * 1024;
    private static final int MAKS_ENTRI = 2000;
    private static final byte[] TANDA_TANGAN_ZIP = {0x50, 0x4B, 0x03, 0x04};

    /**
     * Memeriksa berkas dan mengembalikan isinya.
     *
     * @throws ImportException (FORMAT_FILE) bila berkas tidak aman atau bukan .xlsx yang valid
     */
    public byte[] validasi(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ImportException.formatFile("File kosong atau belum dipilih. Pilih file Excel (.xlsx).");
        }

        String nama = file.getOriginalFilename();
        if (nama == null || !nama.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw ImportException.formatFile("Format file tidak didukung. Hanya file .xlsx yang diperbolehkan.");
        }

        if (file.getSize() > MAKS_BYTE) {
            throw ImportException.formatFile("Ukuran file melebihi batas maksimum 25 MB.");
        }

        byte[] isi;
        try {
            isi = file.getBytes();
        } catch (IOException e) {
            throw ImportException.formatFile("File tidak dapat dibaca. Coba unggah ulang.");
        }

        if (!diawaliTandaTanganZip(isi)) {
            throw tidakSesuai();
        }
        periksaPaketOoxml(isi);
        return isi;
    }

    private boolean diawaliTandaTanganZip(byte[] isi) {
        if (isi.length < TANDA_TANGAN_ZIP.length) {
            return false;
        }
        for (int i = 0; i < TANDA_TANGAN_ZIP.length; i++) {
            if (isi[i] != TANDA_TANGAN_ZIP[i]) {
                return false;
            }
        }
        return true;
    }

    private void periksaPaketOoxml(byte[] isi) {
        boolean adaContentTypes = false;
        boolean adaWorkbook = false;
        int jumlahEntri = 0;
        long totalByte = 0;
        byte[] buffer = new byte[8192];

        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(isi))) {
            ZipEntry entri;
            while ((entri = zip.getNextEntry()) != null) {
                jumlahEntri++;
                if (jumlahEntri > MAKS_ENTRI) {
                    throw ImportException.formatFile("File ditolak: struktur berkas tidak wajar (terlalu banyak komponen).");
                }

                String nama = entri.getName();
                if (nama.contains("..") || nama.startsWith("/") || nama.startsWith("\\")) {
                    throw ImportException.formatFile("File ditolak: berisi komponen dengan jalur berbahaya.");
                }
                String kecil = nama.toLowerCase(Locale.ROOT);
                if (kecil.startsWith("xl/vbaproject") || kecil.startsWith("xl/embeddings/")) {
                    throw ImportException.formatFile(
                        "File ditolak: berkas Excel tidak boleh memuat makro atau objek tertanam.");
                }

                if ("[Content_Types].xml".equals(nama)) {
                    adaContentTypes = true;
                } else if ("xl/workbook.xml".equals(nama)) {
                    adaWorkbook = true;
                }

                int terbaca;
                while ((terbaca = zip.read(buffer)) != -1) {
                    totalByte += terbaca;
                    if (totalByte > MAKS_TOTAL_TERDEKOMPRESI) {
                        throw ImportException.formatFile(
                            "File ditolak: ukuran isi setelah dekompresi tidak wajar.");
                    }
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            throw tidakSesuai();
        }

        if (!adaContentTypes || !adaWorkbook) {
            throw tidakSesuai();
        }
    }

    private ImportException tidakSesuai() {
        return ImportException.formatFile(
            "File ditolak: isi file bukan dokumen Excel (.xlsx) yang valid. "
                + "Pastikan file dibuat dari template dan tidak sekadar diganti ekstensinya.");
    }
}
