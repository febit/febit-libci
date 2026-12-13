/*
 * Copyright 2025-present febit.org (support@febit.org)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.febit.libci.engine.util;

/**
 * A resource loader's disposition for a request: whether it claims the resource type and,
 * if so, what it produced. The produced value type is carried by {@link Ready}.
 */
public sealed interface Resolution<T>
        permits Resolution.Unsupported, Resolution.Missing, Resolution.Ready {

    static <T> Resolution<T> unsupported() {
        return new Unsupported<>();
    }

    static <T> Resolution<T> missing() {
        return new Missing<>();
    }

    static <T> Resolution<T> of(T value) {
        return new Ready<>(value);
    }

    record Unsupported<T>() implements Resolution<T> {
    }

    record Missing<T>() implements Resolution<T> {
    }

    record Ready<T>(@lombok.NonNull T value) implements Resolution<T> {
    }
}
