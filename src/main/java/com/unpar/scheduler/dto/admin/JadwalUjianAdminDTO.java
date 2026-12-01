package com.unpar.scheduler.dto.admin;

import com.unpar.scheduler.dto.jadwalmengawas.DosenRingkasDTO;

import java.util.List;

public record JadwalUjianAdminDTO(
    Integer idUjian,
    Integer idMatkulBuka,
    String semesterAkademik,
    String idMatkul,
    String namaMatkul,
    String jenisUjian,
    String tanggal,
    String jamMulai,
    String jamSelesai,
    String ruangan,
    String pengawas1Nidn,
    String pengawas1Nama,
    String pengawas2Nidn,
    String pengawas2Nama,
    String pengawas3Nidn,
    String pengawas3Nama,
    List<DosenRingkasDTO> daftarPengawas
) {
}
