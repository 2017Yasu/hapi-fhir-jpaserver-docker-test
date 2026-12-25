package com.example.fhir.smart;

import java.net.MalformedURLException;
import java.net.URI;
import java.text.ParseException;
import java.util.Set;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.proc.DefaultJWTClaimsVerifier;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;

/** アクセストークンの署名、iss、aud、exp を検証する。 */
class SmartTokenVerifier {
    // デフォルトの 0.5 秒では、しばらく使われていなかった Keycloak の応答が間に合わないことがある
    private static final int TIMEOUT_MS = 5000;

    private final DefaultJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>();

    SmartTokenVerifier(JWKSource<SecurityContext> keys, String issuer, String audience) {
        // 署名の方式を RS256 に固定し、トークンのヘッダーに書かれた方式を信用しない
        processor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, keys));
        processor.setJWTClaimsSetVerifier(new DefaultJWTClaimsVerifier<>(
                audience,
                new JWTClaimsSet.Builder().issuer(issuer).build(),
                Set.of("exp", "scope")));
    }

    /** 公開鍵を認可サーバーから取得する。取得した鍵はキャッシュされる。 */
    static SmartTokenVerifier fromUrl(String jwksUrl, String issuer, String audience) {
        try {
            DefaultResourceRetriever retriever = new DefaultResourceRetriever(
                    TIMEOUT_MS, TIMEOUT_MS, JWKSourceBuilder.DEFAULT_HTTP_SIZE_LIMIT);
            return new SmartTokenVerifier(
                    JWKSourceBuilder.create(URI.create(jwksUrl).toURL(), retriever).build(), issuer, audience);
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException("Invalid JWKS URL: " + jwksUrl, e);
        }
    }

    SmartToken verify(String jwt) throws ParseException, BadJOSEException, JOSEException {
        JWTClaimsSet claims = processor.process(jwt, null);
        return new SmartToken(claims.getStringClaim("patient"), claims.getStringClaim("scope"));
    }
}
