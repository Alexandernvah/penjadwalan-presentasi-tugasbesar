package com.unpar.scheduler.service.importer;

import com.unpar.scheduler.model.entity.Akun;
import com.unpar.scheduler.model.entity.Mahasiswa;
import com.unpar.scheduler.model.entity.Role;
import com.unpar.scheduler.repository.AkunRepository;
import com.unpar.scheduler.repository.MahasiswaRepository;
import com.unpar.scheduler.service.excel.ImportJenis;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Import Data Mahasiswa: tabel {@code mahasiswa} + akun ber-role MAHASISWA.
 */
@Component
public class MahasiswaImportHandler extends AbstractAccountImportHandler {

    private final MahasiswaRepository mahasiswaRepository;

    public MahasiswaImportHandler(AkunRepository akunRepository, EntityManager em,
                                  MahasiswaRepository mahasiswaRepository) {
        super(akunRepository, em);
        this.mahasiswaRepository = mahasiswaRepository;
    }

    @Override
    public ImportJenis jenis() {
        return ImportJenis.MAHASISWA;
    }

    @Override
    protected Role role() {
        return Role.MAHASISWA;
    }

    @Override
    protected String kolomIdentitas() {
        return "npm";
    }

    @Override
    protected String labelIdentitas() {
        return "NPM";
    }

    @Override
    protected Map<String, Profil> muatYangAda(Collection<String> id) {
        Map<String, Profil> hasil = new HashMap<>();
        for (Mahasiswa m : mahasiswaRepository.findAllWithAkunByNpmIn(id)) {
            hasil.put(m.getNpm().trim(), new Profil() {
                @Override
                public String nama() {
                    return m.getNama();
                }

                @Override
                public void ubahNama(String nama) {
                    m.setNama(nama);
                }

                @Override
                public Akun akun() {
                    return m.getAkun();
                }
            });
        }
        return hasil;
    }

    @Override
    protected Object buatProfil(String id, String nama, Akun akun) {
        return new Mahasiswa(id, nama, akun);
    }
}
