/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.semantic.analyzer.impl;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.oolang.symbol.table.Function;

import java.util.List;

public record MatchingFunction(@NonNull Function function, @Nullable List<@NonNull Integer> usedIndexes) {
}
