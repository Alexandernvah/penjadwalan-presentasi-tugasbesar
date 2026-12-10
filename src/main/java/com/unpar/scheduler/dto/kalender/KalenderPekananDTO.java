package com.unpar.scheduler.dto.kalender;

import com.unpar.scheduler.dto.penjadwalan.HariMingguanDTO;

import java.util.List;

public record KalenderPekananDTO(
    String semesterKode,
    String semesterLabel,
    String jenisPekan,
    String labelPekan,
    String tanggalMulai,
    String tanggalAkhir,
    String rentangTanggalLabel,
    String prevTanggalMulai,
    String nextTanggalMulai,
    String utsStartDate,
    String uasStartDate,
    List<HariMingguanDTO> hariList,
    List<AgendaPekananItemDTO> agendaList
) {
}
