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

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaMember;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import lombok.experimental.UtilityClass;

import java.util.Arrays;
import java.util.Collection;
import java.util.stream.Stream;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static org.febit.libci.engine.arch.ArchPackages.ENGINE_TREE;
import static org.febit.libci.engine.arch.ArchPackages.INTERNAL;
import static org.febit.libci.engine.arch.ArchPackages.INTERNAL_TREE;

@SuppressWarnings("unused")
@UtilityClass
public class PublicContractRules {

    private static final DescribedPredicate<JavaClass> PUBLICLY_REACHABLE =
            DescribedPredicate.describe("are publicly reachable", PublicContractRules::isPubliclyReachable);
    private static final DescribedPredicate<JavaClass> EXTENSION_POINT = DescribedPredicate.or(
            hasSimpleNameEndingWith("Source"),
            hasSimpleNameEndingWith("Resource"),
            hasSimpleNameEndingWith("Loader")
    );

    public static final ArchRule extensionPointsMustBePublic = classes()
            .that().resideInAPackage(ENGINE_TREE)
            .and().resideOutsideOfPackage(INTERNAL_TREE)
            .and(EXTENSION_POINT)
            .should().bePublic()
            .because("Source/Resource/Loader types are public extension points (spec-libci-arch \"公开面\")")
            .allowEmptyShould(false);

    public static final ArchRule publicSignaturesMustNotExposeInternal = classes()
            .that().resideInAPackage(ENGINE_TREE)
            .and().resideOutsideOfPackage(INTERNAL_TREE)
            .and(PUBLICLY_REACHABLE)
            .should(notLeakInternal())
            .because("public API signatures must not expose implementation types (spec-libci-arch \"包边界\")")
            .allowEmptyShould(false);

    private static ArchCondition<JavaClass> notLeakInternal() {
        return new ArchCondition<>("not expose internal types in public signatures") {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                item.getAllRawSuperclasses().forEach(type ->
                        checkTypes(item, type.getAllInvolvedRawTypes(), "superclass", events));
                item.getInterfaces().forEach(type ->
                        checkTypes(item, type.getAllInvolvedRawTypes(), "interface", events));
                item.getTypeParameters().forEach(type ->
                        checkTypes(item, type.getAllInvolvedRawTypes(), "type parameter", events));
                item.getAnnotations().forEach(annotation -> checkAnnotation(item, annotation, events));

                item.getFields().stream()
                        .filter(PublicContractRules::isExposed)
                        .forEach(field -> checkTypes(
                                item, field.getAllInvolvedRawTypes(), "field", events
                        ));
                item.getMethods().stream()
                        .filter(PublicContractRules::isExposed)
                        .forEach(method -> checkCodeUnit(item, method, "method", events));
                item.getConstructors().stream()
                        .filter(PublicContractRules::isExposed)
                        .forEach(constructor -> checkCodeUnit(item, constructor, "constructor", events));
            }
        };
    }

    private static void checkCodeUnit(
            JavaClass owner,
            JavaCodeUnit unit,
            String location,
            ConditionEvents events
    ) {
        checkTypes(owner, unit.getAllInvolvedRawTypes(), location, events);
        unit.getAnnotations().forEach(annotation -> checkAnnotation(owner, annotation, events));
        unit.getTypeParameters().forEach(type ->
                checkTypes(owner, type.getAllInvolvedRawTypes(), location + " type parameter", events));
    }

    private static void checkAnnotation(
            JavaClass owner,
            JavaAnnotation<?> annotation,
            ConditionEvents events
    ) {
        var location = "@" + annotation.getRawType().getFullName() + " value";
        checkTypes(owner, annotation.getRawType().getAllInvolvedRawTypes(), location, events);
        annotation.getProperties().values().stream()
                .flatMap(PublicContractRules::annotationTypes)
                .forEach(exposed -> checkExposedType(owner, exposed, location, events));
    }

    private static Stream<JavaClass> annotationTypes(Object value) {
        if (value instanceof JavaClass type) {
            return Stream.of(type);
        }
        if (value instanceof Collection<?> values) {
            return values.stream().flatMap(PublicContractRules::annotationTypes);
        }
        if (value instanceof Object[] values) {
            return Arrays.stream(values).flatMap(PublicContractRules::annotationTypes);
        }
        return Stream.empty();
    }

    private static void checkTypes(
            JavaClass owner,
            Collection<JavaClass> types,
            String location,
            ConditionEvents events
    ) {
        types.forEach(type -> checkExposedType(owner, type, location, events));
    }

    private static void checkExposedType(
            JavaClass owner,
            JavaClass exposed,
            String location,
            ConditionEvents events
    ) {
        if (!exposed.getPackageName().startsWith(INTERNAL)) {
            return;
        }
        if (PublicContractExceptions.isKnownInternalExposure(owner, exposed, location)) {
            return;
        }
        events.add(SimpleConditionEvent.violated(
                owner,
                owner.getFullName() + " exposes " + exposed.getFullName() + " at " + location
        ));
    }

    private static DescribedPredicate<JavaClass> hasSimpleNameEndingWith(String suffix) {
        return DescribedPredicate.describe(
                "have simple name ending with " + suffix,
                type -> type.getSimpleName().endsWith(suffix)
        );
    }

    private static boolean isPubliclyReachable(JavaClass type) {
        var current = type;
        while (true) {
            if (!current.getModifiers().contains(JavaModifier.PUBLIC)) {
                return false;
            }
            var enclosing = current.getEnclosingClass();
            if (enclosing.isEmpty()) {
                return true;
            }
            current = enclosing.get();
        }
    }

    private static boolean isExposed(JavaMember member) {
        return member.getModifiers().contains(JavaModifier.PUBLIC)
                || member.getModifiers().contains(JavaModifier.PROTECTED);
    }
}
