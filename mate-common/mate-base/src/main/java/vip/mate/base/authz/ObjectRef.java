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
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Immutable resource object reference ({@code type:id}), e.g. {@code project:1001}.
 *
 * @author mateaix
 */
public record ObjectRef(String type, String id) implements Serializable {

    static final Pattern TYPE_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{0,63}$");
    static final Pattern ID_PATTERN = Pattern.compile("^[A-Za-z0-9_.:-]{1,128}$");

    public ObjectRef {
        if (type == null || !TYPE_PATTERN.matcher(type).matches()) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(),
                    "Invalid object type: " + type);
        }
        if (id == null || !ID_PATTERN.matcher(id).matches()) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(),
                    "Invalid object id: " + id);
        }
    }

    public static ObjectRef of(String type, String id) {
        return new ObjectRef(type, id);
    }

    public static ObjectRef parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(),
                    "Object reference must not be blank");
        }
        String trimmed = raw.trim();
        int idx = trimmed.indexOf(':');
        if (idx <= 0 || idx >= trimmed.length() - 1) {
            throw new BizException(AuthzErrorCode.INVALID_ARGUMENT.getCode(),
                    "Object reference must be in format 'type:id': " + raw);
        }
        return new ObjectRef(trimmed.substring(0, idx), trimmed.substring(idx + 1));
    }

    public String format() {
        return type + ":" + id;
    }

    @Override
    public String toString() {
        return format();
    }
}
