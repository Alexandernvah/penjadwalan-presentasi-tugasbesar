package com.unpar.scheduler.service.importer;

import com.unpar.scheduler.model.entity.Akun;
import com.unpar.scheduler.model.entity.Dosen;
import com.unpar.scheduler.model.entity.Role;
import com.unpar.scheduler.repository.AkunRepository;
import com.unpar.scheduler.repository.DosenRepository;
import com.unpar.scheduler.service.excel.ImportJenis;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Import Data Dosen: tabel {@code dosen} + akun ber-role DOSEN.
 */
@Component
public class DosenImportHandler extends AbstractAccountImportHandler {

    private final DosenRepository dosenRepository;

    public DosenImportHandler(AkunRepository akunRepository, EntityManager em, DosenRepository dosenRepository) {
        super(akunRepository, em);
        this.dosenRepository = dosenRepository;
    }

    @Override
    public ImportJenis jenis() {
        return ImportJenis.DOSEN;
    }

    @Override
    protected Role role() {
        return Role.DOSEN;
    }

    @Override
    protected String kolomIdentitas() {
        return "nomorIndukDosen";
    }

    @Override
    protected String labelIdentitas() {
        return "Nomor induk dosen";
    }

    @Override
    protected Map<String, Profil> muatYangAda(Collection<String> id) {
        Map<String, Profil> hasil = new HashMap<>();
        for (Dosen d : dosenRepository.findAllWithAkunByNomorIndukDosenIn(id)) {
            hasil.put(d.getNomorIndukDosen().trim(), new Profil() {
                @Override
                public String nama() {
                    return d.getNama();
                }

                @Override
                public void ubahNama(String nama) {
                    d.setNama(nama);
                }

                @Override
                public Akun akun() {
                    return d.getAkun();
                }
            });
        }
        return hasil;
    }

    @Override
    protected Object buatProfil(String id, String nama, Akun akun) {
        return new Dosen(id, nama, akun);
    }
}
