/*
 * Copyright (c) 2024-2026 Beijing Daotiandi Technology Co., Ltd.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package vip.mate.base.authz;

import vip.mate.base.exception.BizException;

import java.io.Serializable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Immutable Zanzibar relation tuple: {@code <object, relation, subject[, condition]>}.
 *
 * @author mateaix
 */
public record RelationTuple(
        ObjectRef object,
        String relation,
        SubjectRef subject,
        String conditionName,
        Map<String, Object> conditionContext
) implements Serializable {

    public RelationTuple {
        if (object == null) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(), "Tuple object must not be null");
        }
        if (relation == null || !SubjectRef.RELATION_PATTERN.matcher(relation).matches()) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(), "Invalid tuple relation: " + relation);
        }
        if (subject == null) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(), "Tuple subject must not be null");
        }
        conditionName = (conditionName == null || conditionName.isBlank()) ? null : conditionName.trim();
        conditionContext = (conditionContext == null || conditionContext.isEmpty())
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(conditionContext));
    }

    public static RelationTuple of(ObjectRef object, String relation, SubjectRef subject) {
        return new RelationTuple(object, relation, subject, null, Collections.emptyMap());
    }

    public static RelationTuple of(ObjectRef object, String relation, SubjectRef subject,
                                   String conditionName, Map<String, Object> conditionContext) {
        return new RelationTuple(object, relation, subject, conditionName, conditionContext);
    }

    public String format() {
        return object.format() + "#" + relation + "@" + subject.format()
                + (conditionName == null ? "" : " with " + conditionName);
    }
}
