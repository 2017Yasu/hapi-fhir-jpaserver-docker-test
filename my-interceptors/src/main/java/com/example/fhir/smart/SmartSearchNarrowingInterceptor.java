package com.example.fhir.smart;

import ca.uhn.fhir.rest.api.server.RequestDetails;
import ca.uhn.fhir.rest.server.interceptor.auth.AuthorizedList;
import ca.uhn.fhir.rest.server.interceptor.auth.SearchNarrowingInterceptor;

/** 検索の対象を、ログインした患者のデータだけに絞り込む。 */
public class SmartSearchNarrowingInterceptor extends SearchNarrowingInterceptor {
    @Override
    protected AuthorizedList buildAuthorizedList(RequestDetails request) {
        SmartToken token = SmartToken.of(request);
        if (token == null || token.isSystem() || token.patientReference() == null) {
            // 絞り込まない。許可するかどうかは SmartAuthorizationInterceptor が判断する
            return null;
        }
        return new AuthorizedList().addCompartment(token.patientReference());
    }
}
