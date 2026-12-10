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
package org.febit.libci.engine.internal.var;

import org.febit.lang.util.CharUtils;
import org.febit.lang.util.StringWalker;

import org.febit.libci.engine.exception.InputResolveException;
import org.febit.libci.engine.var.VarSupplier;

import lombok.experimental.UtilityClass;
import org.jspecify.annotations.Nullable;

@UtilityClass
public class VarPatterns {

    private static final char F_DOLLAR = '$';
    private static final char F_OPEN = '{';
    private static final char F_CLOSE = '}';

    private static boolean notInterpolationChar(char c) {
        return !(CharUtils.isAlpha(c)
                || CharUtils.isDigit(c)
                || c == '_');
    }

    @Nullable
    public static String expand(@Nullable String pattern, VarSupplier vars) {
        if (pattern == null || pattern.isEmpty()) {
            return pattern;
        }
        if (pattern.indexOf(F_DOLLAR) < 0) {
            return pattern;
        }

        var buf = new StringBuilder(pattern.length());
        var walker = new StringWalker(pattern);

        while (!walker.isEnd()) {
            buf.append(walker.readUntil(F_DOLLAR));
            if (walker.isEnd()) {
                break;
            }

            walker.jump(1);
            if (walker.isEnd()) {
                throw new InputResolveException(
                        "Unexpected EOF; escape '$' as '$$' when not an interpolation");
            }

            var next = walker.peek();
            if (next == F_DOLLAR) {
                walker.jump(1);
                buf.append(F_DOLLAR);
                continue;
            }

            String interpolation;
            if (next == F_OPEN) {
                walker.jump(1);
                interpolation = walker.readUntil(F_CLOSE);
                if (walker.isEnd()) {
                    throw new InputResolveException(
                            "Unexpected EOF; interpolation must be closed with '}'");
                }
                walker.jump(1);
            } else {
                interpolation = walker.readUntil(VarPatterns::notInterpolationChar);
            }

            interpolation = interpolation.trim();
            if (interpolation.isEmpty()) {
                throw new InputResolveException("Empty interpolation is not allowed at "
                        + "pos: " + walker.pos());
            }

            var value = vars.get(interpolation);
            if (value != null) {
                buf.append(value);
            }
        }
        return buf.toString();
    }

    public static String expandOrEmpty(@Nullable String pattern, VarSupplier vars) {
        var expanded = expand(pattern, vars);
        return expanded == null ? "" : expanded;
    }
}
