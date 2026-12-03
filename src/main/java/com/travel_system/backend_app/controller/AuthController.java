package com.travel_system.backend_app.controller;

import com.travel_system.backend_app.annotations.RateLimited;
import com.travel_system.backend_app.annotations.RequireAccess;
import com.travel_system.backend_app.config.TokenConfig;
import com.travel_system.backend_app.model.dtos.security.*;
import com.travel_system.backend_app.model.enums.AccessCategory;
import com.travel_system.backend_app.model.enums.RateLimitPolicy;
import com.travel_system.backend_app.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import java.util.UUID;

import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.isPlatformAdmin;

@RestController
@RequestMapping("/v1/auth")
@RequireAccess(AccessCategory.OWN_ACCOUNT)
public class AuthController {

    private final AuthService authService;
    private final TokenConfig tokenConfig;

    public AuthController(AuthService authService, TokenConfig tokenConfig) {
        this.authService = authService;
        this.tokenConfig = tokenConfig;
    }

    @RateLimited(RateLimitPolicy.REGISTER)
    @PostMapping("/register")
    public ResponseEntity<Void> registerAccount(@Valid @RequestBody UserAccountRegisterDTO userAccountRegisterDTO) {
        authService.registerAccount(userAccountRegisterDTO);
        return ResponseEntity.noContent().build();
    }

    @RateLimited(RateLimitPolicy.VERIFY_EMAIL)
    @PostMapping("/verify-email")
    public ResponseEntity<Void> verifyEmail(@RequestParam("token") String token) {
        authService.verifyEmail(token);
        return ResponseEntity.noContent().build();
    }

    @RateLimited(RateLimitPolicy.RESEND_VERIFICATION)
    @PostMapping("/verify-email/resend")
    public ResponseEntity<Void> resendVerificationEmail() {
        authService.resendVerificationEmail();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/signing")
    public ResponseEntity<LoginResponseDTO> signing(@Valid @RequestBody LoginRequestDTO data) {
        var token = authService.signing(data);

        return ResponseEntity.ok().body(token);
    }

    @PostMapping("/refresh")
    public ResponseEntity<RefreshTokenResponseDTO> refreshToken(@RequestHeader("X-Refresh-Token") String refreshToken) {
        boolean isPlatformAdmin = isPlatformAdmin();

        UUID customerId = null;
        if (!isPlatformAdmin) {
            customerId = tokenConfig.getCustomerIdFromToken(refreshToken);
        }

        var token = authService.refreshToken(refreshToken, customerId);

        return ResponseEntity.ok().body(token);
    }

    @RateLimited(RateLimitPolicy.PASSWORD_RECOVERY)
    @PostMapping("/forget/recovery")
    public ResponseEntity<String> passwordRecovery(@Valid @RequestBody PasswordRecoveryRequestDTO dto) {
        return ResponseEntity.ok().body(authService.passwordRecoveryRequest(dto));
    }

    @RateLimited(RateLimitPolicy.PASSWORD_RECOVERY)
    @PostMapping("/forget/verify")
    public ResponseEntity<PasswordRecoveryResponseDTO> passwordRecoveryVerify(@Valid @RequestBody PasswordRecoveryVerifyDTO dto) {
        return ResponseEntity.ok().body(authService.passwordRecoveryVerify(dto));
    }

    @RateLimited(RateLimitPolicy.PASSWORD_RECOVERY)
    @PostMapping("/forget/reset")
    public ResponseEntity<AuthTokens> passwordRecoveryReset(@Valid @RequestBody PasswordRecoveryResetDTO dto) {
        return ResponseEntity.ok().body(authService.passwordRecoveryReset(dto));
    }
}
