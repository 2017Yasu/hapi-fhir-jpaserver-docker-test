package com.example.fhir.smart;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ca.uhn.fhir.rest.api.RestOperationTypeEnum;
import ca.uhn.fhir.rest.api.server.RequestDetails;

/** 検証済みのアクセストークンから取り出した、患者とスコープ。 */
class SmartToken {
    static final String ALL_TYPES = "*";

    private static final String KEY = SmartToken.class.getName();
    private static final String SYSTEM_SCOPE = "system/*.cruds";
    // SMART v2 の患者スコープ。例: patient/Observation.rs
    private static final Pattern PATIENT_SCOPE = Pattern.compile("patient/(\\*|[A-Z][A-Za-z]*)\\.(c?r?u?d?s?)");
    private static final Pattern PATIENT_ID = Pattern.compile("[A-Za-z0-9.-]{1,64}");

    private final String patientId;
    private final List<String> scopes;

    SmartToken(String patientId, String scope) {
        this.patientId = patientId != null && PATIENT_ID.matcher(patientId).matches() ? patientId : null;
        this.scopes = scope == null ? List.of() : List.of(scope.trim().split("\\s+"));
    }

    static SmartToken of(RequestDetails request) {
        return (SmartToken) request.getUserData().get(KEY);
    }

    void attachTo(RequestDetails request) {
        request.getUserData().put(KEY, this);
    }

    /** データの登録専用のクライアントかどうか。 */
    boolean isSystem() {
        return scopes.contains(SYSTEM_SCOPE);
    }

    String patientReference() {
        return patientId == null ? null : "Patient/" + patientId;
    }

    /** この操作で読み取ってよいリソースの種類。書き込みには対応していないので、常に空になる。 */
    Set<String> readableTypes(RestOperationTypeEnum operation) {
        Set<String> types = new TreeSet<>();
        String permission = permissionFor(operation);
        if (patientId == null || permission == null) {
            return types;
        }
        for (String scope : scopes) {
            Matcher matcher = PATIENT_SCOPE.matcher(scope);
            if (matcher.matches() && matcher.group(2).contains(permission)) {
                types.add(matcher.group(1));
            }
        }
        return types;
    }

    private static String permissionFor(RestOperationTypeEnum operation) {
        if (operation == null) {
            return null;
        }
        switch (operation) {
            case READ:
            case VREAD:
                return "r";
            case SEARCH_TYPE:
            case GET_PAGE:
                return "s";
            default:
                return null;
        }
    }
}
