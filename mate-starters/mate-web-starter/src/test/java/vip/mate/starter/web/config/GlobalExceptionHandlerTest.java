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
package vip.mate.starter.web.config;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import vip.mate.base.response.ResponseCode;
import vip.mate.base.result.Result;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handleNoHandlerFound_returnsNotFoundResultAnd404Status() throws Exception {
        NoHandlerFoundException ex = new NoHandlerFoundException(
                HttpMethod.GET.name(), "/api/v1/auth/captcha", HttpHeaders.EMPTY);

        Result<Void> result = handler.handleNoHandlerFound(ex);

        assertThat(result.getSuccess()).isFalse();
        assertThat(result.getCode()).isEqualTo(ResponseCode.NOT_FOUND.getCode());
        assertThat(result.getMsg()).isEqualTo(ResponseCode.NOT_FOUND.getMessage());

        Method method = GlobalExceptionHandler.class.getMethod(
                "handleNoHandlerFound", NoHandlerFoundException.class);
        ResponseStatus status = method.getAnnotation(ResponseStatus.class);
        assertThat(status).isNotNull();
        assertThat(status.value()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void handleNoResourceFound_returnsNotFoundResultAnd404Status() throws Exception {
        NoResourceFoundException ex = new NoResourceFoundException(
                HttpMethod.GET, "/api/v1/missing", "api/v1/missing");

        Result<Void> result = handler.handleNoResourceFound(ex);

        assertThat(result.getSuccess()).isFalse();
        assertThat(result.getCode()).isEqualTo(ResponseCode.NOT_FOUND.getCode());
        assertThat(result.getMsg()).isEqualTo(ResponseCode.NOT_FOUND.getMessage());

        Method method = GlobalExceptionHandler.class.getMethod(
                "handleNoResourceFound", NoResourceFoundException.class);
        ResponseStatus status = method.getAnnotation(ResponseStatus.class);
        assertThat(status).isNotNull();
        assertThat(status.value()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
