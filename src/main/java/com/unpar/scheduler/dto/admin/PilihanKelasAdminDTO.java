package com.unpar.scheduler.dto.admin;

/**
 * Satu kelas yang dipilih mahasiswa pada semester tertentu.
 *
 * @param noKelompok          nomor kelompok tugas besar mahasiswa di kelas ini; null bila belum bergabung
 * @param presentasiTerjadwal true bila kelompok tersebut sudah punya jadwal presentasi
 */
public record PilihanKelasAdminDTO(
    Integer idKelas,
    String idMatkul,
    String namaMatkul,
    int sks,
    String kodeKelas,
    Integer noKelompok,
    boolean presentasiTerjadwal
) {
}
