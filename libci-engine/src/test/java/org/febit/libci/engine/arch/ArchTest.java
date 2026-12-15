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

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption.DoNotIncludeTests;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import tools.jackson.databind.annotation.JsonValueInstantiator;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static org.febit.libci.engine.arch.ArchPackages.ENGINE;
import static org.febit.libci.engine.arch.ArchPackages.ENGINE_TREE;
import static org.febit.libci.engine.arch.ArchPackages.EXTERN_JGIT_TREE;
import static org.febit.libci.engine.arch.ArchPackages.EXTERN_SSHD_TREE;
import static org.febit.libci.engine.arch.ArchPackages.INTERNAL_TREE;
import static org.febit.libci.engine.arch.ArchPackages.MODEL_TREE;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ArchTest {

    private static final List<Class<?>> RULE_SOURCES = List.of(
            EngineCodingRules.class,
            EngineDependencyRules.class,
            EngineStructureRules.class,
            PublicContractRules.class
    );
    private static final List<NamedRule> RULES = RULE_SOURCES.stream()
            .flatMap(ArchTest::rulesOf)
            .toList();
    private static final JavaClasses PRODUCTION_CLASSES = new ClassFileImporter()
            .withImportOption(new DoNotIncludeTests())
            .importPackages(ENGINE);

    @TestFactory
    Stream<DynamicTest> engineRules() {
        return RULES.stream()
                .map(rule -> DynamicTest.dynamicTest(
                        rule.name(),
                        () -> rule.rule().check(PRODUCTION_CLASSES)
                ));
    }

    @Test
    void rulesAreDiscovered() {
        assertFalse(RULES.isEmpty());
        assertNotNull(EngineCodingRules.loggersMustUseSlf4j);
    }

    @Test
    void knownExceptionsRemainExercised() {
        var instantiator = PRODUCTION_CLASSES.get(PublicContractExceptions.internalInstantiator());
        assertNotNull(instantiator);

        PublicContractExceptions.VARIABLE_BUILDERS.forEach(name -> {
            var owner = PRODUCTION_CLASSES.get(name);
            assertNotNull(owner, name);
            assertNotNull(owner.getAnnotationOfType(JsonValueInstantiator.class), name);
            assertTrue(PublicContractExceptions.isKnownInternalExposure(
                    owner, instantiator, PublicContractExceptions.jsonValueInstantiatorLocation()
            ), name);
        });
    }

    @Test
    void emptySelectionFailsClosed() {
        var empty = new ClassFileImporter()
                .withImportOption(new DoNotIncludeTests())
                .importPackages(ArchTest.class.getPackageName() + ".absent");

        List.of(
                PublicContractRules.publicSignaturesMustNotExposeInternal,
                EngineStructureRules.specTypesMustRemainInPublicModel,
                EngineStructureRules.packagesMustBeNullMarked
        ).forEach(rule -> assertThrows(AssertionError.class, () -> rule.check(empty)));
    }

    @Test
    void guardedPackagesRemainPresent() {
        List.of(
                ENGINE_TREE,
                INTERNAL_TREE,
                MODEL_TREE,
                EXTERN_JGIT_TREE,
                EXTERN_SSHD_TREE
        ).forEach(packagePattern -> assertFalse(
                PRODUCTION_CLASSES.that(resideInAPackage(packagePattern)).isEmpty(),
                packagePattern
        ));
    }

    private static Stream<NamedRule> rulesOf(Class<?> source) {
        return Arrays.stream(source.getDeclaredFields())
                .filter(ArchTest::isArchRule)
                .map(ArchTest::toNamedRule);
    }

    private static boolean isArchRule(Field field) {
        return field.getType().equals(ArchRule.class)
                && Modifier.isPublic(field.getModifiers())
                && Modifier.isStatic(field.getModifiers());
    }

    private static NamedRule toNamedRule(Field field) {
        try {
            return new NamedRule(field.getName(), (ArchRule) field.get(null));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private record NamedRule(String name, ArchRule rule) {
    }
}
