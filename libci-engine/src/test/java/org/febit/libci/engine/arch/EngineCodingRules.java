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
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.lang.ArchRule;
import org.slf4j.Logger;

import lombok.experimental.UtilityClass;

import java.io.PrintStream;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Set;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.febit.libci.engine.arch.ArchPackages.COMMONS_LOGGING_TREE;
import static org.febit.libci.engine.arch.ArchPackages.FOREIGN_NULLABILITY_PACKAGES;
import static org.febit.libci.engine.arch.ArchPackages.JUL_TREE;
import static org.febit.libci.engine.arch.ArchPackages.LOG4J_TREE;

@SuppressWarnings("unused")
@UtilityClass
public class EngineCodingRules {

    private static final Set<String> NULLABILITY_ANNOTATION_NAMES = Set.of("Nullable", "Nonnull", "NotNull");
    private static final DescribedPredicate<JavaClass> FOREIGN_NULLABILITY = DescribedPredicate.and(
            resideInAnyPackage(FOREIGN_NULLABILITY_PACKAGES),
            DescribedPredicate.describe(
                    "have a nullability annotation name",
                    type -> NULLABILITY_ANNOTATION_NAMES.contains(type.getSimpleName())
            )
    );

    public static final ArchRule staticFieldsMustBeFinal = fields()
            .that().areStatic()
            .should().beFinal()
            .because("mutable static state is shared across evaluations (coding-java \"风格\")")
            .allowEmptyShould(false);

    public static final ArchRule engineMustUseStructuredLogging = noClasses()
            .should().accessField(System.class, "out")
            .orShould().accessField(System.class, "err")
            .orShould().callMethod(Throwable.class, "printStackTrace")
            .orShould().callMethod(Throwable.class, "printStackTrace", PrintStream.class)
            .orShould().callMethod(Throwable.class, "printStackTrace", PrintWriter.class)
            .because("diagnostics must stay inside the configured logging pipeline (reliability \"错误处理\")")
            .allowEmptyShould(false);

    public static final ArchRule engineMustNotUseLegacyDateTime = noClasses()
            .should().dependOnClassesThat().haveFullyQualifiedName(Date.class.getName())
            .orShould().dependOnClassesThat().haveFullyQualifiedName(SimpleDateFormat.class.getName())
            .orShould().dependOnClassesThat().haveFullyQualifiedName(Calendar.class.getName())
            .because("java.time.* is immutable and thread-safe (coding-java \"风格\")")
            .allowEmptyShould(false);

    public static final ArchRule nullableAnnotationsMustComeFromJspecify = noClasses()
            .should().dependOnClassesThat(FOREIGN_NULLABILITY)
            .because("JSpecify owns engine nullability annotations (coding-java \"空安全\")")
            .allowEmptyShould(false);

    @SuppressWarnings("unused")
    public static final ArchRule loggersMustUseSlf4j = fields()
            .that().haveRawType(Logger.class.getName())
            .should().beAnnotatedWith("lombok.Generated")
            .because("loggers must come from @Slf4j (coding-java \"风格\")")
            .allowEmptyShould(false);

    public static final ArchRule engineMustNotUseLegacyLogging = noClasses()
            .should().dependOnClassesThat().resideInAnyPackage(
                    JUL_TREE, LOG4J_TREE, COMMONS_LOGGING_TREE
            )
            .because("engine logging stays on SLF4J (coding-java \"禁令\")")
            .allowEmptyShould(false);
}
