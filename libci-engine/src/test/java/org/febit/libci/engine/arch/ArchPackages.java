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

import org.febit.libci.engine.DocumentLoader;
import org.febit.libci.engine.model.Spec;

import lombok.experimental.UtilityClass;

@UtilityClass
final class ArchPackages {

    static final String ENGINE = DocumentLoader.class.getPackageName();
    static final String ENGINE_TREE = ENGINE + "..";
    static final String INTERNAL = ENGINE + ".internal";
    static final String INTERNAL_TREE = INTERNAL + "..";
    static final String MODEL_TREE = Spec.class.getPackageName() + "..";
    static final String EXTERN_JGIT_TREE = ENGINE + ".extern.jgit..";
    static final String EXTERN_SSHD_TREE = ENGINE + ".extern.jgit.sshd..";

    static final String JENKINS_TREE = "jenkins..";
    static final String HUDSON_TREE = "hudson..";
    static final String JENKINSCI_TREE = "org.jenkinsci..";
    static final String JACKSON_V2_DATABIND_TREE = "com.fasterxml.jackson.databind..";
    static final String JACKSON_V2_CORE_TREE = "com.fasterxml.jackson.core..";
    static final String JGIT_TREE = "org.eclipse.jgit..";
    static final String SSHD_TREE = "org.apache.sshd..";
    static final String JUL_TREE = "java.util.logging..";
    static final String LOG4J_TREE = "org.apache.log4j..";
    static final String COMMONS_LOGGING_TREE = "org.apache.commons.logging..";

    static final String[] FOREIGN_NULLABILITY_PACKAGES = {
            "org.springframework.lang",
            "javax.annotation",
            "jakarta.annotation",
            "org.jetbrains.annotations",
            "edu.umd.cs.findbugs.annotations"
    };
}
