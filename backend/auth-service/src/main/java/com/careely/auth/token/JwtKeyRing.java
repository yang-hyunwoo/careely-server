package com.careely.auth.token;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import java.util.List;

import com.careely.auth.config.JwtProperties;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;

/**
 * 활성 서명키와 검증용 공개키를 로딩하고 검증한다.
 */
public final class JwtKeyRing {

    private final String activeKid;
    private final PrivateKey privateKey;
    private final List<RSAKey> publicRsaKeys;

    private JwtKeyRing(String activeKid, PrivateKey privateKey, JWKSet publicKeys) {
        if (activeKid == null || !activeKid.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")) {
            throw new IllegalArgumentException("Invalid active JWT key ID");
        }
        if (publicKeys.getKeys().isEmpty() || publicKeys.getKeys().stream().anyMatch(JWK::isPrivate)) {
            throw new IllegalArgumentException("JWT JWKS must contain public keys only");
        }
        this.publicRsaKeys = publicKeys.getKeys().stream().map(JwtKeyRing::requireValidPublicKey).toList();
        long distinctKeyCount = publicRsaKeys.stream().map(RSAKey::getKeyID).distinct().count();
        if (distinctKeyCount != publicRsaKeys.size()) {
            throw new IllegalArgumentException("JWT public key IDs must be unique");
        }
        RSAKey activePublicKey = publicRsaKeys.stream()
                .filter(key -> activeKid.equals(key.getKeyID()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Active JWT key is absent from JWKS"));
        verifyKeyPair(privateKey, activePublicKey);

        this.activeKid = activeKid;
        this.privateKey = privateKey;
    }

    public static JwtKeyRing fromProperties(JwtProperties properties) {
        try {
            String encodedKey = properties.privateKeyFile() == null || properties.privateKeyFile().isBlank()
                    ? properties.privateKeyBase64()
                    : Files.readString(Path.of(properties.privateKeyFile()), StandardCharsets.US_ASCII).trim();
            byte[] keyBytes = Base64.getDecoder().decode(encodedKey);
            PrivateKey privateKey = KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
            JWKSet publicKeys = JWKSet.parse(properties.publicJwksJson());
            return new JwtKeyRing(properties.activeKid(), privateKey, publicKeys);
        } catch (Exception exception) {
            throw new IllegalArgumentException("Invalid JWT signing key configuration");
        }
    }

    private static RSAKey requireValidPublicKey(JWK key) {
        if (!(key instanceof RSAKey rsaKey)
                || rsaKey.getKeyID() == null
                || !rsaKey.getKeyID().matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")
                || !JWSAlgorithm.RS256.equals(rsaKey.getAlgorithm())
                || (rsaKey.getKeyUse() != null && !KeyUse.SIGNATURE.equals(rsaKey.getKeyUse()))
                || rsaKey.getModulus().decodeToBigInteger().bitLength() < 2048) {
            throw new IllegalArgumentException("Invalid JWT verification key");
        }
        return rsaKey;
    }

    private static void verifyKeyPair(PrivateKey privateKey, RSAKey activePublicKey) {
        try {
            byte[] probe = "careely-jwt-key-check".getBytes(StandardCharsets.US_ASCII);
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(privateKey);
            signature.update(probe);
            byte[] signed = signature.sign();
            RSAPublicKey publicKey = activePublicKey.toRSAPublicKey();
            signature.initVerify(publicKey);
            signature.update(probe);
            if (!signature.verify(signed)) {
                throw new IllegalArgumentException("Active JWT key pair does not match");
            }
        } catch (Exception exception) {
            throw new IllegalArgumentException("Invalid active JWT key pair", exception);
        }
    }

    public String activeKid() {
        return activeKid;
    }

    public PrivateKey signingKey() {
        return privateKey;
    }

    public List<RSAKey> publicKeys() {
        return publicRsaKeys;
    }

    public JWKSet publicJwkSet() {
        return new JWKSet(List.copyOf(publicRsaKeys));
    }
}
