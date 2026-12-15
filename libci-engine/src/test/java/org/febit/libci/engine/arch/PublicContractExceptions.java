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
package org.febit.libci.engine.arch;

import com.tngtech.archunit.core.domain.JavaClass;
import tools.jackson.databind.annotation.JsonValueInstantiator;

import org.febit.libci.engine.internal.assemble.jackson.VariableValueInstantiator;
import org.febit.libci.engine.model.var.GenericVariable;
import org.febit.libci.engine.model.var.JobRuleVariable;
import org.febit.libci.engine.model.var.JobVariable;
import org.febit.libci.engine.model.var.WorkflowRuleVariable;

import lombok.experimental.UtilityClass;

import java.util.Set;

@UtilityClass
final class PublicContractExceptions {

    static final Set<String> VARIABLE_BUILDERS = Set.of(
            GenericVariable.Builder.class.getName(),
            JobVariable.Builder.class.getName(),
            JobRuleVariable.Builder.class.getName(),
            WorkflowRuleVariable.Builder.class.getName()
    );
    private static final String INTERNAL_INSTANTIATOR = VariableValueInstantiator.class.getName();
    private static final String JSON_VALUE_INSTANTIATOR = "@" + JsonValueInstantiator.class.getName() + " value";

    static String internalInstantiator() {
        return INTERNAL_INSTANTIATOR;
    }

    static String jsonValueInstantiatorLocation() {
        return JSON_VALUE_INSTANTIATOR;
    }

    static boolean isKnownInternalExposure(JavaClass owner, JavaClass exposed, String location) {
        return VARIABLE_BUILDERS.contains(owner.getFullName())
                && INTERNAL_INSTANTIATOR.equals(exposed.getFullName())
                && JSON_VALUE_INSTANTIATOR.equals(location);
    }
}
