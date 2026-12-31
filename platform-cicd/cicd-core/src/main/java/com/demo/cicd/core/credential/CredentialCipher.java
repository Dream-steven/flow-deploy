package com.demo.cicd.core.credential;

import com.demo.cicd.common.crypto.AesGcmCipher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 凭证加密封装：基于 common.crypto.AesGcmCipher。
 */
@Component
public class CredentialCipher {

    private final AesGcmCipher cipher;

    public CredentialCipher(@Value("${cicd.crypto.master-key:MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=}") String masterKey) {
        this.cipher = new AesGcmCipher(masterKey, 1);
    }

    public AesGcmCipher.EncryptedBlob encrypt(String plaintext) {
        return cipher.encrypt(plaintext);
    }

    public String decrypt(byte[] cipherBytes, byte[] iv) {
        return cipher.decrypt(cipherBytes, iv);
    }
}
