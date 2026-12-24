package com.company.portal.service;

import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.HexFormat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Signs the emails handed to scripts/gmail-sender.gs. The private key never leaves the portal's database;
 * the script only holds the public key, which can check a signature but not make one.
 */
@Component
public class MailScriptKey {

    private static final Logger LOGGER = LoggerFactory.getLogger(MailScriptKey.class);
    private static final int KEY_BITS = 2048;

    private final JdbcTemplate jdbcTemplate;
    private final boolean needed;
    private volatile PrivateKey privateKey;

    public MailScriptKey(JdbcTemplate jdbcTemplate, @Value("${portal.mail.script-url:}") String scriptAddress) {
        this.jdbcTemplate = jdbcTemplate;
        this.needed = !scriptAddress.isBlank();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void showPublicKey() throws GeneralSecurityException {
        if (needed) {
            LOGGER.info("PORTAL_PUBLIC_KEY for scripts/gmail-sender.gs: {}", publicKey(load()));
        }
    }

    /** Returns the RSA signature as hexadecimal digits. */
    public String sign(byte[] content) throws GeneralSecurityException {
        return sign(load(), content);
    }

    static String sign(PrivateKey key, byte[] content) throws GeneralSecurityException {
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(key);
        signature.update(content);
        return HexFormat.of().formatHex(signature.sign());
    }

    /** The script uses the standard exponent, 65537, so the modulus is the whole public key. */
    static String publicKey(PrivateKey key) {
        BigInteger modulus = ((RSAPrivateKey) key).getModulus();
        return modulus.toString(16);
    }

    private PrivateKey load() throws GeneralSecurityException {
        PrivateKey key = privateKey;
        if (key == null) {
            if (jdbcTemplate.queryForObject("select count(*) from mail_script_key", Integer.class) == 0) {
                KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(KEY_BITS);
                // Another copy of the portal may have just created one; the first is kept.
                jdbcTemplate.update(
                        "insert into mail_script_key (id, private_key) values (1, ?) on conflict do nothing",
                        generator.generateKeyPair().getPrivate().getEncoded());
            }
            byte[] encoded = jdbcTemplate.queryForObject("select private_key from mail_script_key", byte[].class);
            key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(encoded));
            privateKey = key;
        }
        return key;
    }
}
