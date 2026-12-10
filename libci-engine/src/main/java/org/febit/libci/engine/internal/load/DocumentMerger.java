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
package org.febit.libci.engine.internal.load;

import org.febit.libci.engine.Document;
import org.febit.libci.engine.resource.Resource;

import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

@RequiredArgsConstructor(staticName = "create")
public class DocumentMerger {

    private final Resource entry;

    @Nullable
    private Document trunk;

    public void add(Document doc) {
        if (this.trunk == null) {
            this.trunk = doc;
            return;
        }
        this.trunk.inherit(doc);
    }

    public boolean isPresent() {
        return this.trunk != null;
    }

    public Document get() {
        return trunk != null ? trunk
                : Document.ofEmpty(entry);
    }
}
