package com.foodnova.qr;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Ed25519 signing of pickup QR codes, via java.security only.
 *
 * Payload text:  FN1.<base64url(json)>.<base64url(signature)>
 * json:          {"o":orderId,"t":"A-047","c":canteenId,"s":slotId}
 * No name, register number, phone or amount is in the QR. Counter devices hold
 * only the PUBLIC key and can verify offline.
 *
 * Key pair is generated on first boot and kept in foodnova.keys-dir (a Docker
 * volume), so QR codes stay valid across restarts.
 */
@Service
public class QrSigner {
    private static final Logger log = LoggerFactory.getLogger(QrSigner.class);
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64D = Base64.getUrlDecoder();

    public record Claims(long orderId, String tokenNo, long canteenId, long slotId) {}

    private final KeyPair keys;
    private final ObjectMapper mapper;

    @org.springframework.beans.factory.annotation.Autowired
    public QrSigner(@Value("${foodnova.keys-dir:keys}") String dir, ObjectMapper mapper) {
        this.mapper = mapper;
        this.keys = loadOrCreate(Path.of(dir));
    }

    QrSigner(KeyPair keys, ObjectMapper mapper) {
        this.keys = keys;
        this.mapper = mapper;
    }

    public static KeyPair generate() {
        try {
            return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static KeyPair loadOrCreate(Path dir) {
        Path priv = dir.resolve("qr-ed25519.key");
        Path pub = dir.resolve("qr-ed25519.pub");
        try {
            KeyFactory kf = KeyFactory.getInstance("Ed25519");
            if (Files.exists(priv) && Files.exists(pub)) {
                PrivateKey pk = kf.generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(priv)));
                PublicKey pu = kf.generatePublic(new X509EncodedKeySpec(Files.readAllBytes(pub)));
                log.info("QR signing key loaded from {}", dir.toAbsolutePath());
                return new KeyPair(pu, pk);
            }
            KeyPair kp = generate();
            Files.createDirectories(dir);
            Files.write(priv, kp.getPrivate().getEncoded());
            Files.write(pub, kp.getPublic().getEncoded());
            log.info("QR signing key generated in {}", dir.toAbsolutePath());
            return kp;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public String sign(Claims c) {
        try {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("o", c.orderId());
            m.put("t", c.tokenNo());
            m.put("c", c.canteenId());
            m.put("s", c.slotId());
            String body = B64.encodeToString(mapper.writeValueAsBytes(m));
            String signed = "FN1." + body;
            Signature s = Signature.getInstance("Ed25519");
            s.initSign(keys.getPrivate());
            s.update(signed.getBytes(StandardCharsets.US_ASCII));
            return signed + "." + B64.encodeToString(s.sign());
        } catch (Exception e) {
            throw new IllegalStateException("QR signing failed", e);
        }
    }

    /** Signature portion of a payload (stored on the order). */
    public static String signatureOf(String payload) {
        return payload.substring(payload.lastIndexOf('.') + 1);
    }

    /** Verifies a payload; empty if malformed or forged. */
    public Optional<Claims> verify(String payload) {
        try {
            String[] parts = payload.trim().split("\\.");
            if (parts.length != 3 || !"FN1".equals(parts[0])) return Optional.empty();
            Signature s = Signature.getInstance("Ed25519");
            s.initVerify(keys.getPublic());
            s.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            if (!s.verify(B64D.decode(parts[2]))) return Optional.empty();
            Map<?, ?> m = mapper.readValue(B64D.decode(parts[1]), Map.class);
            return Optional.of(new Claims(((Number) m.get("o")).longValue(), (String) m.get("t"),
                    ((Number) m.get("c")).longValue(), ((Number) m.get("s")).longValue()));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /** Raw 32-byte public key, base64url — what counter devices need to verify offline. */
    public String publicKeyRaw() {
        byte[] x509 = keys.getPublic().getEncoded();       // 12-byte header + 32-byte key
        byte[] raw = new byte[32];
        System.arraycopy(x509, x509.length - 32, raw, 0, 32);
        return B64.encodeToString(raw);
    }

    public String publicKeySpki() {
        return Base64.getEncoder().encodeToString(keys.getPublic().getEncoded());
    }
}
