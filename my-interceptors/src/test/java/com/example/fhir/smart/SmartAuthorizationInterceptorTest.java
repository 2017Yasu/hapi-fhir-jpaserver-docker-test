package com.example.fhir.smart;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Map;

import org.junit.Test;

public class SmartAuthorizationInterceptorTest {
    private static boolean rejected(String name, String value) {
        return SmartAuthorizationInterceptor.searchesOtherResources(Map.of(name, new String[] {value}));
    }

    @Test
    public void rejectsChainedSearches() {
        assertTrue(rejected("subject:Patient.name", "x"));
        assertTrue(rejected("patient._has:Condition:patient:_id", "x"));
        assertTrue(rejected("_has:Observation:patient:encounter.status", "x"));
        assertTrue(rejected("_filter", "patient.name eq x"));
        assertTrue(rejected("_sort", "-date,patient.name"));
    }

    @Test
    public void acceptsPlainSearches() {
        assertFalse(rejected("patient", "patient-taro"));
        assertFalse(rejected("code", "urn:oid:1.2.392.200119.4.504|3H015000002326101"));
        assertFalse(rejected("_sort", "-date"));
        assertFalse(SmartAuthorizationInterceptor.searchesOtherResources(Map.of()));
    }
}
