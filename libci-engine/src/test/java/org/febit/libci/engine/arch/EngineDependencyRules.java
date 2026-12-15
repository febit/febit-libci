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

import com.tngtech.archunit.lang.ArchRule;
import tools.jackson.databind.ObjectMapper;

import lombok.experimental.UtilityClass;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.febit.libci.engine.arch.ArchPackages.ENGINE_TREE;
import static org.febit.libci.engine.arch.ArchPackages.EXTERN_JGIT_TREE;
import static org.febit.libci.engine.arch.ArchPackages.EXTERN_SSHD_TREE;
import static org.febit.libci.engine.arch.ArchPackages.HUDSON_TREE;
import static org.febit.libci.engine.arch.ArchPackages.JACKSON_V2_CORE_TREE;
import static org.febit.libci.engine.arch.ArchPackages.JACKSON_V2_DATABIND_TREE;
import static org.febit.libci.engine.arch.ArchPackages.JENKINSCI_TREE;
import static org.febit.libci.engine.arch.ArchPackages.JENKINS_TREE;
import static org.febit.libci.engine.arch.ArchPackages.JGIT_TREE;
import static org.febit.libci.engine.arch.ArchPackages.SSHD_TREE;

@SuppressWarnings("unused")
@UtilityClass
public class EngineDependencyRules {

    public static final ArchRule engineMustNotUseJenkins = noClasses()
            .that().resideInAPackage(ENGINE_TREE)
            .should().accessClassesThat().resideInAnyPackage(
                    JENKINS_TREE, HUDSON_TREE, JENKINSCI_TREE
            )
            .because("engine is a library and must stay independent of Jenkins (spec-libci-arch \"模块结构\")")
            .allowEmptyShould(false);

    public static final ArchRule jacksonV2MustNotEnterEngine = noClasses()
            .should().accessClassesThat().resideInAnyPackage(
                    JACKSON_V2_DATABIND_TREE, JACKSON_V2_CORE_TREE
            )
            .because("Jackson V2 runtime packages must not enter engine (coding-java \"禁令\")")
            .allowEmptyShould(false);

    public static final ArchRule objectMapperMustNotBeConstructed = noClasses()
            .should().callConstructor(ObjectMapper.class)
            .because("serialization must go through the configured mapper facade (coding-java \"禁令\")")
            .allowEmptyShould(false);

    public static final ArchRule jgitMustNotEscapeExtern = noClasses()
            .that().resideOutsideOfPackage(EXTERN_JGIT_TREE)
            .should().accessClassesThat().resideInAPackage(JGIT_TREE)
            .because("JGit access must stay behind the extern.jgit boundary (spec-libci-arch \"extern\")")
            .allowEmptyShould(false);

    public static final ArchRule sshdMustNotEscapeExtern = noClasses()
            .that().resideOutsideOfPackage(EXTERN_SSHD_TREE)
            .should().accessClassesThat().resideInAPackage(SSHD_TREE)
            .because("SSHD access must stay behind the extern.jgit.sshd boundary (spec-libci-arch \"extern\")")
            .allowEmptyShould(false);
}
