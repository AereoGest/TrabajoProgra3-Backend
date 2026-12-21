package com.example.aereopuerto.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Cifrado simétrico AES-256-GCM en reposo para API keys administradas desde el panel admin.
 * La clave maestra se deriva del secreto de entorno y nunca se expone al frontend ni a logs.
 */
@Component
public class OpenRouterKeyCryptoService {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;
    private static final int IV_BYTES = 12;

    private final SecretKeySpec secretKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public OpenRouterKeyCryptoService(
            @Value("${openrouter.encryption.secret:}") String encryptionSecret,
            @Value("${jwt.secret:aerogest-fallback-key-change-me}") String jwtSecret) {
        String source = (encryptionSecret != null && !encryptionSecret.isBlank()) ? encryptionSecret : jwtSecret;
        this.secretKey = new SecretKeySpec(sha256(source), "AES");
    }

    public String cifrar(String textoPlano) {
        if (textoPlano == null || textoPlano.isBlank()) {
            throw new IllegalArgumentException("La clave a cifrar es obligatoria.");
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(textoPlano.trim().getBytes(StandardCharsets.UTF_8));
            ByteBuffer bb = ByteBuffer.allocate(iv.length + encrypted.length);
            bb.put(iv);
            bb.put(encrypted);
            return Base64.getEncoder().encodeToString(bb.array());
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo cifrar la clave de acceso.", e);
        }
    }

    public String descifrar(String textoCifrado) {
        if (textoCifrado == null || textoCifrado.isBlank()) {
            return "";
        }
        try {
            byte[] all = Base64.getDecoder().decode(textoCifrado);
            if (all.length <= IV_BYTES) {
                throw new IllegalStateException("Formato de clave cifrada inválido.");
            }
            byte[] iv = new byte[IV_BYTES];
            byte[] ciphertext = new byte[all.length - IV_BYTES];
            System.arraycopy(all, 0, iv, 0, IV_BYTES);
            System.arraycopy(all, IV_BYTES, ciphertext, 0, ciphertext.length);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plain = cipher.doFinal(ciphertext);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo descifrar la clave de acceso.", e);
        }
    }

    public static String enmascarar(String rawKey) {
        if (rawKey == null) return "****";
        String k = rawKey.trim();
        if (k.length() <= 8) {
            return "****" + (k.length() >= 2 ? k.substring(k.length() - 2) : "");
        }
        String prefix = k.startsWith("sk-or-") ? "sk-or-" : k.substring(0, Math.min(4, k.length()));
        String suffix = k.substring(k.length() - 4);
        return prefix + "••••" + suffix;
    }

    private static byte[] sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return md.digest(input.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
