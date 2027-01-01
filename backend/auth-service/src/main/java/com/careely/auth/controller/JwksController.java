package com.careely.auth.controller;

import java.util.List;

import com.careely.auth.config.AuthSecurityConfiguration;
import com.careely.auth.controller.docs.JwksApi;
import com.careely.auth.dto.response.JwkResponse;
import com.careely.auth.dto.response.JwksResponse;
import com.careely.auth.token.JwtKeyRing;
import com.nimbusds.jose.jwk.RSAKey;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * JWT 검증용 공개키를 HTTP로 제공한다.
 */
@RestController
public class JwksController implements JwksApi {

    private final JwtKeyRing keyRing;

    public JwksController(JwtKeyRing keyRing) {
        this.keyRing = keyRing;
    }

    @Override
    @GetMapping(AuthSecurityConfiguration.JWKS_PATH)
    public ResponseEntity<JwksResponse> getJwks() {
        List<JwkResponse> keys = keyRing.publicKeys().stream()
                .map(this::toResponse)
                .toList();
        return ResponseEntity.ok(new JwksResponse(keys));
    }

    private JwkResponse toResponse(RSAKey rsaKey) {
        return new JwkResponse(
                rsaKey.getKeyType().getValue(), rsaKey.getKeyID(),
                rsaKey.getKeyUse() == null ? "sig" : rsaKey.getKeyUse().getValue(),
                rsaKey.getAlgorithm().getName(), rsaKey.getModulus().toString(),
                rsaKey.getPublicExponent().toString());
    }
}
