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

/**
 * Opaque, HMAC-signed consistency token representing a tenant-scoped revision watermark.
 *
 * @author mateaix
 */
public record Zookie(long revision, String token) implements Serializable {

    public Zookie {
        if (revision < 0) {
            throw new BizException(AuthzErrorCode.INVALID_ZOOKIE.getCode(), "Zookie revision must be >= 0");
        }
        if (token == null || token.isBlank()) {
            throw new BizException(AuthzErrorCode.INVALID_ZOOKIE.getCode(), "Zookie token must not be blank");
        }
    }
}
