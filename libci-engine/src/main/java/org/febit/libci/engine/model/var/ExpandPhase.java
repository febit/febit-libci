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
package org.febit.libci.engine.model.var;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ExpandPhase {

    NONE("Handled by custom logic."),
    NESTED("Expands nested variables."),

    PARSE("Expanded by the document parser."),
    PLAN("Expanded by the pipeline planner."),
    RUN("Expanded by the pipeline runner."),
    COMMAND("Expanded by the command/script executor."),
    ;

    private final String description;

    public boolean covers(ExpandPhase phase) {
        return this == phase
                || phase == ExpandPhase.NESTED;
    }
}
