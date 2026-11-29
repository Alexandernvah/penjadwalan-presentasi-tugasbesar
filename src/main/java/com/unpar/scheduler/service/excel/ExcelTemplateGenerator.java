package com.unpar.scheduler.service.excel;

import com.unpar.scheduler.exception.AdminException;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/**
 * Membuat template .xlsx per jenis data. Sheet "Data" hanya berisi baris header (tanpa
 * contoh isian) supaya template yang diunggah tanpa diisi tidak menyimpan data palsu;
 * penjelasan kolom dan contoh ada pada sheet "Petunjuk" yang diabaikan saat import.
 */
@Component
public class ExcelTemplateGenerator {

    private static final int BARIS_VALIDASI_AKHIR = 5000;

    public byte[] buat(ImportJenis jenis) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            buatSheetData(wb, jenis);
            buatSheetPetunjuk(wb, jenis);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw AdminException.badRequest("Template tidak dapat dibuat. Coba lagi.");
        }
    }

    private void buatSheetData(XSSFWorkbook wb, ImportJenis jenis) {
        Sheet sheet = wb.createSheet("Data");
        List<ImportJenis.Kolom> kolom = jenis.getKolom();

        CellStyle header = gayaHeader(wb);
        DataFormat format = wb.createDataFormat();

        CellStyle teks = wb.createCellStyle();
        teks.setDataFormat(format.getFormat("@"));
        CellStyle tanggal = wb.createCellStyle();
        tanggal.setDataFormat(format.getFormat("yyyy-mm-dd"));
        CellStyle jam = wb.createCellStyle();
        jam.setDataFormat(format.getFormat("hh:mm"));

        Row baris = sheet.createRow(0);
        DataValidationHelper helper = sheet.getDataValidationHelper();

        for (int i = 0; i < kolom.size(); i++) {
            ImportJenis.Kolom k = kolom.get(i);
            var sel = baris.createCell(i);
            sel.setCellValue(k.nama());
            sel.setCellStyle(header);
            sheet.setColumnWidth(i, Math.max(16, k.nama().length() + 6) * 256);

            switch (k.tipe()) {
                case TANGGAL -> sheet.setDefaultColumnStyle(i, tanggal);
                case JAM -> sheet.setDefaultColumnStyle(i, jam);
                case ANGKA -> { /* format umum */ }
                default -> sheet.setDefaultColumnStyle(i, teks);
            }

            if (k.tipe() == ImportJenis.Tipe.PILIHAN && !k.pilihan().isEmpty()) {
                DataValidationConstraint batas = helper.createExplicitListConstraint(k.pilihan().toArray(String[]::new));
                CellRangeAddressList area = new CellRangeAddressList(1, BARIS_VALIDASI_AKHIR, i, i);
                DataValidation validasi = helper.createValidation(batas, area);
                validasi.setShowErrorBox(true);
                validasi.createErrorBox("Nilai tidak valid", "Pilih salah satu: " + String.join(", ", k.pilihan()));
                sheet.addValidationData(validasi);
            }
        }
        sheet.createFreezePane(0, 1);
    }

    private void buatSheetPetunjuk(XSSFWorkbook wb, ImportJenis jenis) {
        Sheet sheet = wb.createSheet("Petunjuk");
        CellStyle header = gayaHeader(wb);
        CellStyle tebal = wb.createCellStyle();
        Font fontTebal = wb.createFont();
        fontTebal.setBold(true);
        fontTebal.setFontHeightInPoints((short) 13);
        tebal.setFont(fontTebal);

        int r = 0;
        sheet.createRow(r++).createCell(0).setCellValue("Template: " + jenis.getLabel());
        sheet.getRow(0).getCell(0).setCellStyle(tebal);
        sheet.createRow(r++).createCell(0).setCellValue(jenis.getDeskripsi());
        sheet.createRow(r++).createCell(0).setCellValue("Prasyarat: " + jenis.getPrasyarat());
        sheet.createRow(r++).createCell(0).setCellValue(
            "Isi data pada sheet \"Data\" mulai baris ke-2. Jangan mengubah nama atau urutan kolom, "
                + "dan jangan memakai rumus. Sheet ini hanya petunjuk dan tidak ikut diimport.");
        r++;

        Row judul = sheet.createRow(r++);
        String[] kepala = {"Kolom", "Wajib", "Keterangan", "Contoh"};
        for (int i = 0; i < kepala.length; i++) {
            var sel = judul.createCell(i);
            sel.setCellValue(kepala[i]);
            sel.setCellStyle(header);
        }

        for (ImportJenis.Kolom k : jenis.getKolom()) {
            Row baris = sheet.createRow(r++);
            baris.createCell(0).setCellValue(k.nama());
            baris.createCell(1).setCellValue(k.wajib() ? "Ya" : "Tidak");
            baris.createCell(2).setCellValue(k.keterangan());
            baris.createCell(3).setCellValue(k.contoh());
        }

        sheet.setColumnWidth(0, 30 * 256);
        sheet.setColumnWidth(1, 10 * 256);
        sheet.setColumnWidth(2, 90 * 256);
        sheet.setColumnWidth(3, 28 * 256);
    }

    private CellStyle gayaHeader(XSSFWorkbook wb) {
        CellStyle gaya = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        gaya.setFont(font);
        gaya.setFillForegroundColor(IndexedColors.PALE_BLUE.getIndex());
        gaya.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        gaya.setBorderBottom(BorderStyle.THIN);
        gaya.setBorderTop(BorderStyle.THIN);
        gaya.setBorderLeft(BorderStyle.THIN);
        gaya.setBorderRight(BorderStyle.THIN);
        return gaya;
    }
}
