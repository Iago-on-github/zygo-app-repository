package com.travel_system.backend_app.resolvers;

import com.travel_system.backend_app.utils.CustomUserDetails;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;


@Component
public class AuthenticatedUserResolver {

    // lê a autenticação da requisição atual (ThreadLocal)
    private static Authentication currentAuth() {
        return SecurityContextHolder.getContext().getAuthentication();
    }

    // verifica se o adm logado é o adm da plataforma
    public static boolean isPlatformAdmin() {
        Authentication auth = currentAuth();
        return auth != null && auth.getAuthorities().stream().anyMatch(p -> p.getAuthority().equals("ROLE_PLATFORM_ADMIN"));
    }

    // verifica se é um usuário sem permissão
    public static boolean isUnassignedUser() {
        Authentication auth = currentAuth();
        return auth != null && auth.getAuthorities().stream().anyMatch(p -> p.getAuthority().equals("ROLE_UNASSIGNED"));
    }

    // pega o email do user autenticado
    public static String getAuthenticatedUserEmail() {
        Authentication auth = currentAuth();

        if (auth == null || !auth.isAuthenticated() || auth.getPrincipal().equals("anonymousUser")) {
            throw new AccessDeniedException("Usuário não autenticado");
        }
        return auth.getName();
    }

    public static Optional<UUID> getAuthenticatedUserUUID() {
        Authentication auth = currentAuth();

        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }

        if (auth.getPrincipal() instanceof CustomUserDetails userDetails) {
            return Optional.of(userDetails.getId());
        }

        return Optional.empty();
    }

}
