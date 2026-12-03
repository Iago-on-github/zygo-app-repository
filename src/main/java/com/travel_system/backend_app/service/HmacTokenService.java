package com.travel_system.backend_app.service;

import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import static org.locationtech.jts.io.WKBWriter.bytesToHex;

@Service
public class HmacTokenService {

    private static final SecureRandom secureRandom = new SecureRandom();

    // calcula o hashtoken a partir do token puro gerado e da secret key
    public static String calculateTokenHMAC(String secretKey, String pureToken) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");

            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hmacBytes = mac.doFinal(pureToken.getBytes(StandardCharsets.UTF_8));

            return bytesToHex(hmacBytes);
        } catch (Exception e) {
            throw new RuntimeException("Falha ao calcular HMAC", e);
        }
    }

    // gera um token simples sem secret-key
    public static String calculateSimpleHash(String pureToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(pureToken.getBytes(StandardCharsets.UTF_8));
            return bytesToHex(hashBytes);
        } catch (Exception e) {
            throw new RuntimeException("Falha ao calcular hash", e);
        }
    }

    // gera um token puro com SecureRandom
    public static String generateRandomPureToken() {
        SecureRandom secureRandom = new SecureRandom();

        // tamanho, em bytes, do token
        int byteLength = 32;
        byte[] tokenBytes = new byte[byteLength];

        secureRandom.nextBytes(tokenBytes);

        // converte para str hex
        return bytesToHex(tokenBytes);
    }

    // gera código token de redefinição codificado com base 64
    public static String generateRandomSecurityToken() {
        int byteLength = 32;
        byte[] bytes = new byte[byteLength];

        secureRandom.nextBytes(bytes);

        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    // converte bytes para string hexadecimal
    private static String bytesToHex(byte[] bytes) {
        StringBuilder strBuilder = new StringBuilder();

        for (byte b : bytes) {
            strBuilder.append(String.format("%02x", b));
        }

        return strBuilder.toString();
    }
}
