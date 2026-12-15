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
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import org.febit.libci.engine.exception.LibciException;
import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.model.Spec;

import lombok.experimental.UtilityClass;
import org.jspecify.annotations.NullMarked;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static org.febit.libci.engine.arch.ArchPackages.ENGINE_TREE;
import static org.febit.libci.engine.arch.ArchPackages.MODEL_TREE;

@SuppressWarnings("unused")
@UtilityClass
public class EngineStructureRules {

    public static final ArchRule specTypesMustRemainInPublicModel = classes()
            .that().implement(Spec.class)
            .should().resideInAPackage(MODEL_TREE)
            .because("Spec implementations are public model contract (spec-libci-arch \"model\")")
            .allowEmptyShould(false);

    public static final ArchRule packagesMustBeNullMarked = classes()
            .that().resideInAPackage(ENGINE_TREE)
            .should(resideInNullMarkedPackage())
            .because("every engine package must declare JSpecify nullness semantics (coding-java \"空安全\")")
            .allowEmptyShould(false);

    public static final ArchRule engineExceptionsMustExtendLibciException = classes()
            .that().resideInAPackage(ENGINE_TREE)
            .and().haveSimpleNameEndingWith("Exception")
            .and().doNotHaveFullyQualifiedName(LibciException.class.getName())
            .and().doNotHaveFullyQualifiedName(ProvisionalException.class.getName())
            .should().beAssignableTo(LibciException.class)
            .because("engine exceptions share one unchecked base (spec-libci-arch \"exception\")")
            .allowEmptyShould(false);

    private static ArchCondition<JavaClass> resideInNullMarkedPackage() {
        return new ArchCondition<>("reside in a @NullMarked package") {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                if (!item.getPackage().isAnnotatedWith(NullMarked.class)) {
                    events.add(SimpleConditionEvent.violated(
                            item,
                            item.getFullName() + " resides in unmarked package " + item.getPackageName()
                    ));
                }
            }
        };
    }
}
