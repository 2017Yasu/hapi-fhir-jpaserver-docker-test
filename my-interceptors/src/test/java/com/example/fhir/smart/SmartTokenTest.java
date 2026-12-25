package com.example.fhir.smart;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Set;

import org.junit.Test;

import ca.uhn.fhir.rest.api.RestOperationTypeEnum;

public class SmartTokenTest {
    private static Set<String> readable(String scope, RestOperationTypeEnum operation) {
        return new SmartToken("patient-taro", scope).readableTypes(operation);
    }

    @Test
    public void allowsOnlyTypesInScope() {
        String scope = "openid patient/Patient.rs patient/Observation.rs";
        assertEquals(Set.of("Patient", "Observation"), readable(scope, RestOperationTypeEnum.READ));
        assertEquals(Set.of("Patient", "Observation"), readable(scope, RestOperationTypeEnum.SEARCH_TYPE));
    }

    @Test
    public void distinguishesReadFromSearch() {
        assertEquals(Set.of("Patient"), readable("patient/Patient.r", RestOperationTypeEnum.READ));
        assertEquals(Set.of(), readable("patient/Patient.r", RestOperationTypeEnum.SEARCH_TYPE));
        assertEquals(Set.of(), readable("patient/Patient.s", RestOperationTypeEnum.READ));
    }

    @Test
    public void neverAllowsWritesOrOtherOperations() {
        for (RestOperationTypeEnum operation : RestOperationTypeEnum.values()) {
            boolean read = Set.of(RestOperationTypeEnum.READ, RestOperationTypeEnum.VREAD,
                    RestOperationTypeEnum.SEARCH_TYPE, RestOperationTypeEnum.GET_PAGE).contains(operation);
            assertEquals(operation.name(), read, !readable("patient/*.cruds", operation).isEmpty());
        }
        assertEquals(Set.of(), readable("patient/*.cruds", null));
    }

    @Test
    public void ignoresUnsupportedScopes() {
        String scope = "patient/Patient.read user/Patient.rs patient/Observation.rs?category=laboratory patient/Patient.sr";
        assertEquals(Set.of(), readable(scope, RestOperationTypeEnum.READ));
    }

    @Test
    public void requiresValidPatient() {
        for (String patient : new String[] {null, "", "a/b", "a,b"}) {
            SmartToken token = new SmartToken(patient, "patient/*.rs");
            assertNull(token.patientReference());
            assertEquals(Set.of(), token.readableTypes(RestOperationTypeEnum.READ));
        }
    }

    @Test
    public void recognizesOnlyExactSystemScope() {
        assertTrue(new SmartToken(null, "system/*.cruds").isSystem());
        assertFalse(new SmartToken(null, "system/*.rs").isSystem());
        assertFalse(new SmartToken(null, null).isSystem());
    }
}
