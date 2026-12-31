/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.bytecode.generator.impl;

import org.jspecify.annotations.NonNull;

public final class Descriptors {
    // un-instantiable
    private Descriptors() {
    }

    // primitive types
    public static final @NonNull String INTEGER = "I";
    public static final @NonNull String LONG = "J";
    public static final @NonNull String FLOAT = "F";
    public static final @NonNull String DOUBLE = "D";
    public static final @NonNull String BOOLEAN = "Z";
    public static final @NonNull String VOID = "V";


    public static final @NonNull String STRING = "Ljava/lang/String;";
}
