package com.unpar.scheduler.dto.admin;

import java.util.List;

public record JadwalMatriksAdminDTO(
    String semesterAkademik,
    String jenis,
    Integer hariAktif,
    String tanggalAktif,
    List<String> daftarTanggalUjian,
    List<String> daftarRuangan,
    List<SlotMatriksAdminDTO> daftarSlot
) {
}
