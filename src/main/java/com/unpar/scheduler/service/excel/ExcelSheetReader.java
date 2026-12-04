package com.unpar.scheduler.service.excel;

import com.unpar.scheduler.exception.ImportException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Membaca sheet pertama berkas .xlsx menjadi daftar {@link ImportRow}.
 * Header harus persis sama dengan template (nama dan urutan kolom); baris kosong dilewati.
 */
@Component
public class ExcelSheetReader {

    public static final int MAKS_BARIS_DATA = 10_000;

    public List<ImportRow> baca(byte[] isi, ImportJenis jenis) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(isi))) {
            if (workbook.getNumberOfSheets() == 0) {
                throw ImportException.formatFile("File ditolak: workbook tidak memiliki sheet.");
            }
            Sheet sheet = workbook.getSheetAt(0);
            periksaHeader(sheet, jenis);
            return bacaBaris(sheet, jenis);
        } catch (ImportException e) {
            throw e;
        } catch (Exception e) {
            throw ImportException.formatFile(
                "File ditolak: berkas tidak dapat dibaca sebagai Excel (.xlsx) yang valid.");
        }
    }

    private void periksaHeader(Sheet sheet, ImportJenis jenis) {
        List<String> diharapkan = jenis.namaKolom();
        Row baris = sheet.getRow(sheet.getFirstRowNum());
        if (baris == null || sheet.getPhysicalNumberOfRows() == 0) {
            throw ImportException.formatFile("Format file tidak sesuai template: baris header tidak ditemukan.");
        }

        List<String> ditemukan = new ArrayList<>();
        int terakhir = Math.max(baris.getLastCellNum(), 0);
        for (int i = 0; i < terakhir; i++) {
            Object v = nilaiSel(baris.getCell(i));
            ditemukan.add(v instanceof String s ? s : "");
        }
        while (!ditemukan.isEmpty() && ditemukan.get(ditemukan.size() - 1).isEmpty()) {
            ditemukan.remove(ditemukan.size() - 1);
        }

        if (!ditemukan.equals(diharapkan) && !cocokTanpaKolomOpsionalAkhir(ditemukan, jenis)) {
            throw ImportException.formatFile(
                "Format kolom tidak sesuai template (nama atau urutan kolom berubah). "
                    + "Kolom yang diharapkan: " + String.join(", ", diharapkan)
                    + ". Kolom yang ditemukan: " + (ditemukan.isEmpty() ? "(kosong)" : String.join(", ", ditemukan)) + ".");
        }
    }

    /**
     * Berkas dari template lama tetap diterima bila hanya kehilangan kolom opsional di bagian paling akhir
     * (mis. berkas Mata Kuliah &amp; Kelas lama tanpa kolom nomorIndukPemegangKelas). Nama dan urutan kolom
     * yang ada harus tetap persis sama dengan template.
     */
    private static boolean cocokTanpaKolomOpsionalAkhir(List<String> ditemukan, ImportJenis jenis) {
        List<ImportJenis.Kolom> kolom = jenis.getKolom();
        if (ditemukan.isEmpty() || ditemukan.size() >= kolom.size()) {
            return false;
        }
        for (int i = 0; i < ditemukan.size(); i++) {
            if (!kolom.get(i).nama().equals(ditemukan.get(i))) {
                return false;
            }
        }
        for (int i = ditemukan.size(); i < kolom.size(); i++) {
            if (kolom.get(i).wajib()) {
                return false;
            }
        }
        return true;
    }

    private List<ImportRow> bacaBaris(Sheet sheet, ImportJenis jenis) {
        List<String> kolom = jenis.namaKolom();
        List<ImportRow> hasil = new ArrayList<>();
        int barisHeader = sheet.getFirstRowNum();

        for (int r = barisHeader + 1; r <= sheet.getLastRowNum(); r++) {
            Row baris = sheet.getRow(r);
            if (baris == null) {
                continue;
            }
            Map<String, Object> nilai = new LinkedHashMap<>();
            for (int c = 0; c < kolom.size(); c++) {
                nilai.put(kolom.get(c), nilaiSel(baris.getCell(c)));
            }
            ImportRow row = new ImportRow(r + 1, nilai);
            if (row.kosong()) {
                continue;
            }
            if (hasil.size() >= MAKS_BARIS_DATA) {
                throw ImportException.formatFile(
                    "Jumlah baris data melebihi batas " + MAKS_BARIS_DATA + " baris per file. Pecah menjadi beberapa file.");
            }
            hasil.add(row);
        }
        return hasil;
    }

    /**
     * Mengubah sel menjadi String (teks/angka), LocalDateTime (sel bertanggal/berjam),
     * {@link ImportRow.MasalahSel} (rumus/error), atau null (kosong).
     */
    private Object nilaiSel(Cell sel) {
        if (sel == null) {
            return null;
        }
        switch (sel.getCellType()) {
            case STRING: {
                String s = sel.getStringCellValue().trim();
                return s.isEmpty() ? null : s;
            }
            case NUMERIC: {
                if (DateUtil.isCellDateFormatted(sel)) {
                    LocalDateTime t = sel.getLocalDateTimeCellValue();
                    return t != null ? t : new ImportRow.MasalahSel("Sel bertanggal/berjam tidak dapat dibaca.");
                }
                try {
                    return BigDecimal.valueOf(sel.getNumericCellValue()).stripTrailingZeros().toPlainString();
                } catch (NumberFormatException e) {
                    return new ImportRow.MasalahSel("Sel berisi angka yang tidak valid.");
                }
            }
            case BOOLEAN:
                return sel.getBooleanCellValue() ? "TRUE" : "FALSE";
            case FORMULA:
                return new ImportRow.MasalahSel(
                    "Sel berisi rumus, yang tidak diperbolehkan pada berkas import. Isi dengan nilai langsung.");
            case ERROR:
                return new ImportRow.MasalahSel("Sel berisi nilai error Excel.");
            default:
                return null;
        }
    }
}
