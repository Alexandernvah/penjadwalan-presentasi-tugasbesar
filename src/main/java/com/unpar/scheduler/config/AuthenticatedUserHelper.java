package com.unpar.scheduler.config;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class AuthenticatedUserHelper {

    /**
     * NIDN dosen yang sedang login, selalu diambil dari token. Identitas tidak pernah diambil dari
     * parameter request, supaya satu dosen tidak dapat membaca atau mengubah data dosen lain.
     *
     * @return NIDN, atau null bila tidak ada pengguna terautentikasi.
     */
    public static String resolveDosenNidn() {
        AuthenticatedUserPrincipal principal = getCurrentPrincipal();
        if (principal == null) {
            return null;
        }
        if (principal.nidn() != null && !principal.nidn().isBlank()) {
            return principal.nidn().trim();
        }
        if (principal.id() != null && !principal.id().isBlank()) {
            return principal.id().trim();
        }
        return null;
    }

    public static AuthenticatedUserPrincipal getCurrentPrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof AuthenticatedUserPrincipal principal) {
            return principal;
        }
        return null;
    }
}
