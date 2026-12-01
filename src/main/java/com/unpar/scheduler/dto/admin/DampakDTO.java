package com.unpar.scheduler.dto.admin;

import java.util.List;

/**
 * Ringkasan dampak penghapusan satu data master.
 *
 * @param bisaDihapus false bila data masih dipakai data lain dan penghapusan diblokir
 * @param alasanBlokir penjelasan mengapa diblokir (null bila bisa dihapus)
 * @param terkait data terkait; bila bisa dihapus, data ini IKUT TERHAPUS bersama data utama
 * @param catatan informasi tambahan (boleh null)
 */
public record DampakDTO(
    boolean bisaDihapus,
    String alasanBlokir,
    List<DampakItemDTO> terkait,
    String catatan
) {
}
