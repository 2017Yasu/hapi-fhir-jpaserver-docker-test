package com.example.keycloak;

import java.util.List;

import org.keycloak.models.ClientSessionContext;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.ProtocolMapperModel;
import org.keycloak.models.UserSessionModel;
import org.keycloak.protocol.oidc.mappers.AbstractOIDCProtocolMapper;
import org.keycloak.protocol.oidc.mappers.OIDCAccessTokenResponseMapper;
import org.keycloak.provider.ProviderConfigProperty;
import org.keycloak.representations.AccessTokenResponse;

/**
 * ユーザー属性 patient_id を、トークンレスポンスの patient として返す。
 * 標準のユーザー属性マッパーは JWT の中にしか書き込めないので、その代わりに使う。
 */
public class PatientResponseMapper extends AbstractOIDCProtocolMapper implements OIDCAccessTokenResponseMapper {
    @Override
    public AccessTokenResponse transformAccessTokenResponse(AccessTokenResponse response, ProtocolMapperModel mapper,
            KeycloakSession session, UserSessionModel userSession, ClientSessionContext clientSession) {
        String patientId = userSession.getUser().getFirstAttribute("patient_id");
        if (patientId != null) {
            response.setOtherClaims("patient", patientId);
        }
        return response;
    }

    @Override
    public String getId() {
        return "smart-patient-response-mapper";
    }

    @Override
    public String getDisplayType() {
        return "SMART patient (token response)";
    }

    @Override
    public String getDisplayCategory() {
        return TOKEN_MAPPER_CATEGORY;
    }

    @Override
    public String getHelpText() {
        return "Adds the user's patient_id attribute to the token response as patient.";
    }

    @Override
    public List<ProviderConfigProperty> getConfigProperties() {
        return List.of();
    }
}
