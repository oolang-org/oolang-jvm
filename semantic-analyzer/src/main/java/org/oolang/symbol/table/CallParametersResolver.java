/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.symbol.table;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

public record CallParametersResolver(@NonNull List<@NonNull ActualType> callParameterTypes,
                                     @Nullable Map<@NonNull String, @NonNull Integer> namedCallParameterIndexes) {

    public static final @NonNull CallParametersResolver EMPTY = new CallParametersResolver(List.of(), null);
}
