package com.example.fhir.smart;

import java.util.List;
import java.util.Map;

import org.hl7.fhir.instance.model.api.IIdType;

import ca.uhn.fhir.rest.api.server.RequestDetails;
import ca.uhn.fhir.rest.server.interceptor.auth.AuthorizationFlagsEnum;
import ca.uhn.fhir.rest.server.interceptor.auth.AuthorizationInterceptor;
import ca.uhn.fhir.rest.server.interceptor.auth.IAuthRule;
import ca.uhn.fhir.rest.server.interceptor.auth.IAuthRuleBuilder;
import ca.uhn.fhir.rest.server.interceptor.auth.PolicyEnum;
import ca.uhn.fhir.rest.server.interceptor.auth.RuleBuilder;

/** スコープで許可された種類の、ログインした患者のデータだけを読み取れるようにする。 */
public class SmartAuthorizationInterceptor extends AuthorizationInterceptor {
    public SmartAuthorizationInterceptor() {
        super(PolicyEnum.DENY);
        // 許可されていない種類のデータの有無を、_has を使った検索で推測できないようにする
        setFlags(AuthorizationFlagsEnum.ENFORCE_REVERSE_CHAINED_AUTHORIZATION);
    }

    @Override
    public List<IAuthRule> buildRuleList(RequestDetails request) {
        SmartToken token = SmartToken.of(request);
        if (token == null) {
            return new RuleBuilder().allow().metadata().andThen().denyAll().build();
        }
        if (token.isSystem()) {
            return new RuleBuilder().allowAll().build();
        }
        if (searchesOtherResources(request.getParameters())) {
            return new RuleBuilder().denyAll().build();
        }

        // IdDt を使うと、型が違うために自分の Patient の読み取りまで拒否される
        IIdType patient = request.getFhirContext().getVersion().newIdType(token.patientReference());
        IAuthRuleBuilder rules = new RuleBuilder().allow().metadata().andThen();
        for (String type : token.readableTypes(request.getRestOperationType())) {
            if (SmartToken.ALL_TYPES.equals(type)) {
                rules = rules.allow().read().allResources().inCompartment("Patient", patient).andThen();
            } else {
                rules = rules.allow().read().resourcesOfType(type).inCompartment("Patient", patient).andThen();
            }
        }
        return rules.denyAll().build();
    }

    /**
     * チェーン検索 (patient.name など) と _filter を使っているかどうか。
     * 上のフラグではチェーンの先までは確認されないので、まとめて拒否する。
     */
    static boolean searchesOtherResources(Map<String, String[]> parameters) {
        return parameters.entrySet().stream().anyMatch(parameter -> {
            String name = parameter.getKey();
            return name.contains(".")
                    || name.startsWith("_filter")
                    || name.startsWith("_sort") && String.join(",", parameter.getValue()).contains(".");
        });
    }
}
