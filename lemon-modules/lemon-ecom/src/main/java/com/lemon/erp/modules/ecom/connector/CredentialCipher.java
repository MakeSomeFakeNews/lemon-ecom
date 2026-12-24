package com.lemon.erp.modules.ecom.connector;

import com.lemon.erp.framework.config.JwtProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.stream.Stream;

/**
 * 店铺渠道授权信息的加密存储：AES-256-GCM，库中保存 {@code enc:} + Base64（12 字节 IV + 密文）。
 * 密钥取 {@code lemon.ecom.credential.key}（环境变量 LEMON_CREDENTIAL_KEY），没有配置时取登录令牌的签名密钥 {@code lemon.jwt.secret}，经 SHA-256 得到。
 * 解密依次尝试当前密钥、登录令牌的签名密钥、{@code lemon.ecom.credential.old-keys}（逗号分隔）：更换密钥时把原来的密钥填在 old-keys 中，
 * 已保存的授权仍能使用，下次保存（修改店铺、刷新令牌）时改用当前密钥加密
 */
@Slf4j
@Component
public class CredentialCipher {

    static final String PREFIX = "enc:";
    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec key;
    private final List<SecretKeySpec> decryptKeys;
    private final SecureRandom random = new SecureRandom();

    public CredentialCipher(JwtProperties jwt, @Value("${lemon.ecom.credential.key:}") String credentialKey,
                            @Value("${lemon.ecom.credential.old-keys:}") List<String> oldKeys) {
        List<String> secrets = Stream.concat(Stream.of(credentialKey, jwt.secret() == null ? "" : jwt.secret()), oldKeys.stream())
                .filter(StringUtils::hasText).map(String::trim).distinct().toList();
        if (secrets.isEmpty()) {
            throw new IllegalStateException("lemon.ecom.credential.key or lemon.jwt.secret is required to encrypt store credentials");
        }
        this.decryptKeys = secrets.stream().map(CredentialCipher::keyOf).toList();
        this.key = decryptKeys.get(0);
    }

    private static SecretKeySpec keyOf(String secret) {
        try {
            return new SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8)), "AES");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public String encrypt(String plain) {
        if (!StringUtils.hasText(plain)) {
            return null;
        }
        if (plain.startsWith(PREFIX)) {
            return plain;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(encrypted, 0, out, iv.length, encrypted.length);
            return PREFIX + Base64.getEncoder().encodeToString(out);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 对字符串签名（HMAC-SHA256，Base64URL），用于 OAuth 授权的 state 参数防篡改 */
    public String sign(String data) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getEncoded(), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 解密；无法解密（密钥已更换）时返回 null，视为未配置 */
    public String decrypt(String stored) {
        if (!StringUtils.hasText(stored)) {
            return null;
        }
        if (!stored.startsWith(PREFIX)) {
            return stored;
        }
        byte[] data;
        try {
            data = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
        } catch (IllegalArgumentException e) {
            log.warn("Store credentials are corrupted; please enter them again");
            return null;
        }
        for (SecretKeySpec k : decryptKeys) {
            try {
                Cipher cipher = Cipher.getInstance(ALGORITHM);
                cipher.init(Cipher.DECRYPT_MODE, k, new GCMParameterSpec(TAG_BITS, data, 0, IV_LENGTH));
                return new String(cipher.doFinal(data, IV_LENGTH, data.length - IV_LENGTH), StandardCharsets.UTF_8);
            } catch (GeneralSecurityException | IllegalArgumentException e) {
                // 不是用这个密钥加密的，尝试下一个
            }
        }
        log.warn("Store credentials cannot be decrypted (the encryption secret may have changed); add the previous secret to "
                + "lemon.ecom.credential.old-keys or enter them again");
        return null;
    }
}
