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
package org.febit.libci.engine.internal.load.yaml;

import org.snakeyaml.engine.v2.api.Dump;
import org.snakeyaml.engine.v2.api.DumpSettings;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.common.FlowStyle;
import org.snakeyaml.engine.v2.composer.Composer;
import org.snakeyaml.engine.v2.parser.ParserImpl;
import org.snakeyaml.engine.v2.scanner.StreamReader;

import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.internal.var.InputSuppliers;
import org.febit.libci.engine.model.header.HeaderSpec;
import org.febit.libci.engine.resource.Resource;
import org.febit.libci.engine.util.SpecMapper;
import org.febit.libci.engine.var.VarSupplier;

import lombok.experimental.Tolerate;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.io.Reader;
import java.io.StringReader;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@UtilityClass
public class YamlUtils {

    private static final LoadSettings LOAD_SETTINGS = LoadSettings.builder().build();

    private static final DumpSettings DUMP_SETTINGS = DumpSettings.builder()
            .setDefaultFlowStyle(FlowStyle.BLOCK)
            .setIndent(2)
            .setIndentWithIndicator(true)
            .setIndicatorIndent(2)
            .setWidth(120)
            .build();

    public static String dump(@Nullable Object data) {
        var dump = new Dump(DUMP_SETTINGS);
        return dump.dumpToString(data);
    }

    public static class Loader {

        @Tolerate
        public Loader source(String text) {
            return source(new StringReader(text));
        }
    }

    @lombok.Builder(
            builderClassName = "Loader",
            builderMethodName = "loader",
            buildMethodName = "load"
    )
    private static LinkedHashMap<String, Object> load0(
            @lombok.NonNull Reader source,
            @Nullable Resource resource,
            @Nullable VarSupplier vars,
            @Nullable LoadSettings settings,
            @lombok.Singular Map<String, Object> inputs
    ) throws ProvisionalException {
        if (vars == null) {
            vars = name -> null;
        }
        var context = ParserContext.builder()
                .resource(resource)
                .vars(vars)
                .build();
        if (settings == null) {
            settings = LOAD_SETTINGS;
        }

        var composer = new Composer(settings,
                new ParserImpl(settings,
                        new StreamReader(settings, source))
        );
        var constructor = CiSpecConstructor.of(settings, context);

        if (!composer.hasNext()) {
            return new LinkedHashMap<>();
        }

        var doc1 = constructor.expectDoc(composer.next());

        if (!composer.hasNext()) {
            return doc1;
        }

        var header = SpecMapper.toBean(doc1, HeaderSpec.class);
        var inputSupplier = InputSuppliers.ofMap(header, inputs);
        context.setInputs(inputSupplier);

        var doc2 = constructor.expectDoc(composer.next());

        if (composer.hasNext()) {
            throw ProvisionalException.typeMismatch("Expected at most two documents (header and main), but got more.",
                    "at most 2 documents", "more", null);
        }
        return doc2;
    }

}
