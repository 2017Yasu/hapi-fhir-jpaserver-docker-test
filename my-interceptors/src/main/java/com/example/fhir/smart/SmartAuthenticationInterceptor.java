package com.example.fhir.smart;

import java.io.IOException;
import java.text.ParseException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.KeySourceException;
import com.nimbusds.jose.proc.BadJOSEException;

import ca.uhn.fhir.interceptor.api.Hook;
import ca.uhn.fhir.interceptor.api.Interceptor;
import ca.uhn.fhir.interceptor.api.Pointcut;
import ca.uhn.fhir.rest.api.RestOperationTypeEnum;
import ca.uhn.fhir.rest.api.server.RequestDetails;
import ca.uhn.fhir.rest.server.exceptions.AuthenticationException;
import ca.uhn.fhir.rest.server.exceptions.InternalErrorException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** 認可サーバーの場所を公開し、アクセストークンを検証する。 */
@Interceptor
public class SmartAuthenticationInterceptor {
    private static final Logger log = LoggerFactory.getLogger(SmartAuthenticationInterceptor.class);
    private static final String BEARER = "Bearer ";
    // 他のインターセプタがトークンの内容を使えるように、最初に実行する
    private static final int FIRST = -100;

    private final SmartTokenVerifier verifier;
    private final String smartConfiguration;

    public SmartAuthenticationInterceptor() {
        this(SmartTokenVerifier.fromUrl(env("SMART_JWKS_URL"), env("SMART_ISSUER"), env("SMART_AUDIENCE")),
                env("SMART_ISSUER"));
    }

    SmartAuthenticationInterceptor(SmartTokenVerifier verifier, String issuer) {
        this.verifier = verifier;
        this.smartConfiguration = smartConfiguration(issuer);
    }

    /** アプリは最初にここを見て、ログイン画面とトークンの取得先を知る。 */
    @Hook(Pointcut.SERVER_INCOMING_REQUEST_PRE_PROCESSED)
    public boolean serveSmartConfiguration(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        if (!"GET".equals(request.getMethod())
                || !"/.well-known/smart-configuration".equals(request.getPathInfo())) {
            return true;
        }
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(smartConfiguration);
        return false;
    }

    @Hook(value = Pointcut.SERVER_INCOMING_REQUEST_POST_PROCESSED, order = FIRST)
    public void authenticate(RequestDetails request, HttpServletResponse response) {
        if (request.getRestOperationType() == RestOperationTypeEnum.METADATA) {
            return;
        }
        // 患者のデータをブラウザのキャッシュに残さない
        response.setHeader("Cache-Control", "no-store");
        String header = request.getHeader("Authorization");
        if (header == null || !header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            throw unauthorized("Bearer", "Access token is required");
        }
        try {
            verifier.verify(header.substring(BEARER.length()).trim()).attachTo(request);
        } catch (KeySourceException e) {
            // トークンではなく、公開鍵の取得に問題がある
            log.error("Failed to get the public keys", e);
            throw new InternalErrorException("Failed to verify the access token");
        } catch (ParseException | BadJOSEException | JOSEException e) {
            log.info("Rejected access token: {}", e.getMessage());
            throw unauthorized("Bearer error=\"invalid_token\"", "Access token is invalid");
        }
    }

    private static AuthenticationException unauthorized(String challenge, String message) {
        AuthenticationException exception = new AuthenticationException(message);
        exception.addResponseHeader("WWW-Authenticate", challenge);
        return exception;
    }

    private static String smartConfiguration(String issuer) {
        String endpoint = issuer + "/protocol/openid-connect";
        return String.join("\n",
                "{",
                "  \"issuer\": \"" + issuer + "\",",
                "  \"jwks_uri\": \"" + endpoint + "/certs\",",
                "  \"authorization_endpoint\": \"" + endpoint + "/auth\",",
                "  \"token_endpoint\": \"" + endpoint + "/token\",",
                "  \"grant_types_supported\": [\"authorization_code\"],",
                "  \"response_types_supported\": [\"code\"],",
                "  \"code_challenge_methods_supported\": [\"S256\"],",
                "  \"scopes_supported\": [\"openid\", \"fhirUser\", \"launch/patient\","
                        + " \"patient/Patient.rs\", \"patient/Observation.rs\"],",
                "  \"capabilities\": [\"launch-standalone\", \"client-public\", \"sso-openid-connect\","
                        + " \"context-standalone-patient\", \"permission-patient\", \"permission-v2\"]",
                "}",
                "");
    }

    private static String env(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " is not set");
        }
        return value;
    }
}
