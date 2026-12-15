package com.travel_system.backend_app.controller;

import com.travel_system.backend_app.annotations.RateLimited;
import com.travel_system.backend_app.annotations.RequireAccess;
import com.travel_system.backend_app.security.JwtTokenProvider;
import com.travel_system.backend_app.model.dtos.security.*;
import com.travel_system.backend_app.model.enums.AccessCategory;
import com.travel_system.backend_app.model.enums.RateLimitPolicy;
import com.travel_system.backend_app.security.dto.IssuedTokens;
import com.travel_system.backend_app.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/v1/auth")
@RequireAccess(AccessCategory.OWN_ACCOUNT)
public class AuthController {

    private final AuthService authService;
    private final JwtTokenProvider jwtTokenProvider;

    public AuthController(AuthService authService, JwtTokenProvider jwtTokenProvider) {
        this.authService = authService;
        this.jwtTokenProvider = jwtTokenProvider;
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
        var token = authService.refreshToken(refreshToken);

        return ResponseEntity.ok().body(token);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestHeader("X-Refresh-Token") String refreshToken) {
        authService.logout(refreshToken);

        return ResponseEntity.noContent().build();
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
    public ResponseEntity<Void> passwordRecoveryReset(@Valid @RequestBody PasswordRecoveryResetDTO dto) {
        authService.passwordRecoveryReset(dto);

        return ResponseEntity.noContent().build();
    }
}
