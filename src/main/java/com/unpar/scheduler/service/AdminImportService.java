package com.unpar.scheduler.service;

import com.unpar.scheduler.dto.admin.ImportJenisDTO;
import com.unpar.scheduler.dto.admin.ImportResultDTO;
import com.unpar.scheduler.exception.AdminException;
import com.unpar.scheduler.exception.ImportException;
import com.unpar.scheduler.service.excel.ExcelFileValidator;
import com.unpar.scheduler.service.excel.ExcelSheetReader;
import com.unpar.scheduler.service.excel.ExcelTemplateGenerator;
import com.unpar.scheduler.service.excel.ImportJenis;
import com.unpar.scheduler.service.excel.ImportRow;
import com.unpar.scheduler.service.importer.ImportHandler;
import jakarta.persistence.PersistenceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * UC-04 Import Data Master Perkuliahan.
 * Alur: validasi berkas (ekstensi, isi, keamanan) -> baca & cek header -> tolak bila tanpa data ->
 * validasi seluruh baris dan simpan dalam SATU transaksi (semua tersimpan atau tidak sama sekali).
 */
@Service
public class AdminImportService {

    private static final Logger log = LoggerFactory.getLogger(AdminImportService.class);

    private final ExcelFileValidator validator;
    private final ExcelSheetReader pembaca;
    private final ExcelTemplateGenerator pembuatTemplate;
    private final Map<ImportJenis, ImportHandler> handler = new EnumMap<>(ImportJenis.class);
    private final TransactionTemplate transaksi;

    public AdminImportService(ExcelFileValidator validator,
                              ExcelSheetReader pembaca,
                              ExcelTemplateGenerator pembuatTemplate,
                              List<ImportHandler> daftarHandler,
                              PlatformTransactionManager transactionManager) {
        this.validator = validator;
        this.pembaca = pembaca;
        this.pembuatTemplate = pembuatTemplate;
        this.transaksi = new TransactionTemplate(transactionManager);
        for (ImportHandler h : daftarHandler) {
            handler.put(h.jenis(), h);
        }
        for (ImportJenis jenis : ImportJenis.values()) {
            if (!handler.containsKey(jenis)) {
                throw new IllegalStateException("Handler import untuk jenis " + jenis + " belum terdaftar");
            }
        }
    }

    public List<ImportJenisDTO> daftarJenis() {
        return Arrays.stream(ImportJenis.values()).map(ImportJenis::toDto).toList();
    }

    public byte[] buatTemplate(String kodeJenis) {
        return pembuatTemplate.buat(ImportJenis.fromKode(kodeJenis));
    }

    public ImportResultDTO importData(String kodeJenis, MultipartFile file) {
        ImportJenis jenis = ImportJenis.fromKode(kodeJenis);

        byte[] isi = validator.validasi(file);
        List<ImportRow> baris = pembaca.baca(isi, jenis);
        if (baris.isEmpty()) {
            throw ImportException.tidakAdaData();
        }

        try {
            ImportResultDTO hasil = transaksi.execute(status -> handler.get(jenis).proses(baris));
            log.info("Import {} berhasil: {} baris (dibuat={}, diperbarui={}, tidakBerubah={})",
                jenis.getKode(), hasil.totalBaris(), hasil.dibuat(), hasil.diperbarui(), hasil.tidakBerubah());
            return hasil;
        } catch (PersistenceException | DataAccessException e) {
            log.warn("Import {} gagal pada penyimpanan: {}", jenis.getKode(), e.getMessage());
            throw AdminException.conflict("Penyimpanan gagal karena konflik data (mis. import bersamaan atau "
                + "data melanggar aturan basis data). Tidak ada data yang tersimpan; silakan ulangi.");
        }
    }
}
