package com.example.fhir.smart;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.time.Instant;
import java.util.Date;

import org.junit.BeforeClass;
import org.junit.Test;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;

public class SmartTokenVerifierTest {
    private static final String ISSUER = "http://localhost:8180/realms/fhir";
    private static final String AUDIENCE = "http://localhost:8080/fhir";

    private static RSAKey key;
    private static RSAKey otherKey;
    private static SmartTokenVerifier verifier;

    @BeforeClass
    public static void setUp() throws Exception {
        key = new RSAKeyGenerator(2048).keyID("key").generate();
        otherKey = new RSAKeyGenerator(2048).keyID("key").generate();
        verifier = new SmartTokenVerifier(new ImmutableJWKSet<>(new JWKSet(key.toPublicJWK())), ISSUER, AUDIENCE);
    }

    private static JWTClaimsSet.Builder claims() {
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                .claim("scope", "launch/patient patient/Patient.rs")
                .claim("patient", "patient-taro");
    }

    private static String sign(JWTClaimsSet.Builder claims, RSAKey signingKey) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("key").build(), claims.build());
        jwt.sign(new RSASSASigner(signingKey));
        return jwt.serialize();
    }

    private static void assertRejected(String jwt) {
        assertThrows(BadJOSEException.class, () -> verifier.verify(jwt));
    }

    @Test
    public void acceptsValidToken() throws Exception {
        assertEquals("Patient/patient-taro", verifier.verify(sign(claims(), key)).patientReference());
    }

    @Test
    public void rejectsOtherKey() throws Exception {
        assertRejected(sign(claims(), otherKey));
    }

    @Test
    public void rejectsTamperedPayload() throws Exception {
        String[] original = sign(claims(), key).split("\\.");
        String[] changed = sign(claims().claim("patient", "patient-sakura"), key).split("\\.");
        assertRejected(original[0] + "." + changed[1] + "." + original[2]);
    }

    @Test
    public void rejectsUnsignedToken() {
        assertRejected(new PlainJWT(claims().build()).serialize());
    }

    @Test
    public void rejectsHmacSignedWithPublicKey() throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).keyID("key").build(), claims().build());
        jwt.sign(new MACSigner(key.toRSAPublicKey().getEncoded()));
        assertRejected(jwt.serialize());
    }

    @Test
    public void rejectsExpiredToken() throws Exception {
        assertRejected(sign(claims().expirationTime(Date.from(Instant.now().minusSeconds(120))), key));
        assertRejected(sign(claims().expirationTime(null), key));
    }

    @Test
    public void rejectsWrongIssuerAndAudience() throws Exception {
        assertRejected(sign(claims().issuer("http://localhost:8180/realms/master"), key));
        assertRejected(sign(claims().audience("http://localhost:9999/fhir"), key));
        assertRejected(sign(claims().audience((String) null), key));
    }
}
