package com.demo.cicd.common.crypto;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM 加解密：密文与 IV 分离存储，支持密钥版本轮换。
 */
public class AesGcmCipher {

    private static final int IV_LEN = 12;
    private static final int TAG_LEN = 128;

    private final byte[] keyBytes;
    private final int version;
    private final SecureRandom random = new SecureRandom();

    public AesGcmCipher(String base64Key, int version) {
        this.keyBytes = Base64.getDecoder().decode(base64Key);
        if (keyBytes.length != 32) {
            throw new IllegalArgumentException("AES-256 密钥长度必须为 32 字节");
        }
        this.version = version;
    }

    public int getVersion() {
        return version;
    }

    public EncryptedBlob encrypt(String plaintext) {
        try {
            byte[] iv = new byte[IV_LEN];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keyBytes, "AES"),
                    new GCMParameterSpec(TAG_LEN, iv));
            byte[] ct = cipher.doFinal(plaintext.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return new EncryptedBlob(ct, iv, version);
        } catch (Exception e) {
            throw new IllegalStateException("加密失败", e);
        }
    }

    public String decrypt(byte[] cipherBytes, byte[] iv) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyBytes, "AES"),
                    new GCMParameterSpec(TAG_LEN, iv));
            byte[] pt = cipher.doFinal(cipherBytes);
            return new String(pt, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("解密失败", e);
        }
    }

    public record EncryptedBlob(byte[] cipher, byte[] iv, int version) {
    }
}
