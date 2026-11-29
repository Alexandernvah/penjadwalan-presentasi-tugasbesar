package com.unpar.scheduler.dto.admin;

/**
 * Permintaan mengubah status aktif sebuah akun.
 *
 * @param aktif true = aktif, false = nonaktif (data pengguna tetap tersimpan)
 */
public record UpdateStatusAkunRequestDTO(
    Boolean aktif
) {
}
