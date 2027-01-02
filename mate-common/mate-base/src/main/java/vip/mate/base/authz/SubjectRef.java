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
import java.util.regex.Pattern;

/**
 * Immutable subject reference supporting direct subjects ({@code user:42}),
 * usersets ({@code dept:10#member}), and type-bound wildcards ({@code user:*}).
 *
 * <p>{@code relation} is normalized to {@code ""} (never {@code null}) so MySQL
 * composite unique indexes enforce tuple deduplication correctly.
 *
 * @author mateaix
 */
public record SubjectRef(String type, String id, String relation) implements Serializable {

    public static final String WILDCARD_ID = "*";
    static final Pattern RELATION_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{0,63}$");

    public SubjectRef {
        if (type == null || !ObjectRef.TYPE_PATTERN.matcher(type).matches()) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(),
                    "Invalid subject type: " + type);
        }
        String normalizedRelation = relation == null ? "" : relation.trim();
        if (WILDCARD_ID.equals(id)) {
            if (!normalizedRelation.isEmpty()) {
                throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(),
                        "Wildcard subject cannot have a userset relation: " + type + ":*#" + normalizedRelation);
            }
        } else {
            if (id == null || !ObjectRef.ID_PATTERN.matcher(id).matches()) {
                throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(),
                        "Invalid subject id: " + id);
            }
            if (!normalizedRelation.isEmpty() && !RELATION_PATTERN.matcher(normalizedRelation).matches()) {
                throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(),
                        "Invalid subject relation: " + normalizedRelation);
            }
        }
        relation = normalizedRelation;
    }

    public static SubjectRef of(String type, String id) {
        return new SubjectRef(type, id, "");
    }

    public static SubjectRef ofUserset(String type, String id, String relation) {
        if (relation == null || relation.isBlank()) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(),
                    "Userset relation must not be blank");
        }
        return new SubjectRef(type, id, relation);
    }

    public static SubjectRef wildcard(String type) {
        return new SubjectRef(type, WILDCARD_ID, "");
    }

    public static SubjectRef parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(),
                    "Subject reference must not be blank");
        }
        String trimmed = raw.trim();
        int colon = trimmed.indexOf(':');
        if (colon <= 0 || colon >= trimmed.length() - 1) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(),
                    "Subject reference must be in format 'type:id[#relation]': " + raw);
        }
        String type = trimmed.substring(0, colon);
        String rest = trimmed.substring(colon + 1);
        int hash = rest.indexOf('#');
        if (hash < 0) {
            return new SubjectRef(type, rest, "");
        }
        if (hash == 0 || hash >= rest.length() - 1) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(),
                    "Invalid userset subject reference: " + raw);
        }
        return new SubjectRef(type, rest.substring(0, hash), rest.substring(hash + 1));
    }

    public boolean isWildcard() {
        return WILDCARD_ID.equals(id);
    }

    public boolean isUserset() {
        return !relation.isEmpty();
    }

    public String format() {
        return relation.isEmpty() ? (type + ":" + id) : (type + ":" + id + "#" + relation);
    }

    @Override
    public String toString() {
        return format();
    }
}
