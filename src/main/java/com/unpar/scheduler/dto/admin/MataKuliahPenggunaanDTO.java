package com.unpar.scheduler.dto.admin;

import java.util.List;

/** Semester (kode 5 digit, terbaru di atas) tempat sebuah mata kuliah master pernah dibuka. */
public record MataKuliahPenggunaanDTO(String idMatkul, List<String> semester) {
}
