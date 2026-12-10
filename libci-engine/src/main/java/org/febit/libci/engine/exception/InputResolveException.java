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
package org.febit.libci.engine.exception;

import org.jspecify.annotations.Nullable;

/**
 * Thrown when a YAML input cannot be resolved in contexts that cannot propagate
 * checked exceptions, such as YAML construction callbacks.
 */
public final class InputResolveException extends RuntimeException {

    public InputResolveException(String message) {
        super(message);
    }

    public InputResolveException(String message, @Nullable Throwable cause) {
        super(message, cause);
    }

    public static InputResolveException inputRequired(String name) {
        return new InputResolveException("Input required: '" + name + "'.");
    }

    public static InputResolveException invalidInputOption(String name, Object options) {
        return new InputResolveException(
                "Invalid option for input '" + name + "': expected one of " + options + ".");
    }

    public static InputResolveException invalidInputRegexPattern(String name, String regex, Throwable cause) {
        return new InputResolveException(
                "Invalid regex for input '" + name + "': " + regex, cause);
    }

    public static InputResolveException inputRegexMismatch(String name, String regex) {
        return new InputResolveException(
                "Input '" + name + "' does not match regex: " + regex + '.');
    }

    public static InputResolveException invalidInputFormat(
            String name, String expected, @Nullable Throwable cause
    ) {
        var message = "Invalid format for input '" + name + "': expected " + expected + ".";
        return cause == null
                ? new InputResolveException(message)
                : new InputResolveException(message, cause);
    }

    public static InputResolveException unsupportedFunction(String function) {
        return new InputResolveException("Unsupported function: " + function);
    }

    public static InputResolveException invalidTruncateFunction(String function) {
        return new InputResolveException("Invalid truncate function: " + function);
    }

    public static InputResolveException invalidTruncateFunction(String function, Throwable cause) {
        return new InputResolveException("Invalid truncate function: " + function, cause);
    }
}
