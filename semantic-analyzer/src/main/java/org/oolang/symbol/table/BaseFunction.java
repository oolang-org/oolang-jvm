/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.symbol.table;

import org.jspecify.annotations.NonNull;

/// An interface representing the most basic function symbol, to allow quick O(log n) range search by name.
public sealed interface BaseFunction extends Comparable<BaseFunction> permits Function, BaseFunction.SimpleFunction {
    @NonNull String name();

    @Override
    default int compareTo(final @NonNull BaseFunction other) {
        assert other != null;

        final var byName = name().compareTo(other.name());
        if (byName != 0) {
            return byName;
        }

        if (this instanceof SimpleFunction left) {
            if (other instanceof SimpleFunction right) {
                return Boolean.compare(left.upperBound(), right.upperBound());
            }
            return left.upperBound() ? 1 : -1;
        }
        if (other instanceof SimpleFunction right) {
            return right.upperBound() ? -1 : 1;
        }

        return ((Function) this).typeDescriptorString()
                .compareTo(((Function) other).typeDescriptorString());
    }

    record SimpleFunction(@NonNull String name, boolean upperBound) implements BaseFunction {
    }
}
