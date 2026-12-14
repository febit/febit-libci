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
package org.febit.libci.engine.model.spec;

import org.snakeyaml.engine.v2.exceptions.Mark;

import org.febit.libci.engine.model.Spec;

public record DocPosition(
        int line,
        int column
) implements Spec {
    public static final DocPosition NONE = new DocPosition(-1, -1);

    public static DocPosition of(int line, int column) {
        return new DocPosition(line, column);
    }

    public static DocPosition from(Mark mark) {
        return new DocPosition(mark.getLine(), mark.getColumn());
    }
}
