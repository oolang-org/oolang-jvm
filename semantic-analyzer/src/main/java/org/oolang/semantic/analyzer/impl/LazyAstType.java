/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.semantic.analyzer.impl;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.oolang.ast.Annotation;
import org.oolang.ast.AstInfo;
import org.oolang.ast.AstType;
import org.oolang.symbol.table.ActualType;
import org.oolang.symbol.table.Type;

import java.util.List;

@SuppressWarnings("preview")
public final class LazyAstType implements AstType {
    final @NonNull Type type;
    private final @NonNull LazyConstant<@NonNull ActualType> lazyActualType;

    public LazyAstType(final @NonNull Type type) {
        assert type != null;

        this.type = type;
        this.lazyActualType = LazyConstant.of(() -> TypeResolver.getActualTypeFromType(type));
    }

    @NonNull ActualType lazyActualType() {
        return lazyActualType.get();
    }

    @Override
    public @NonNull String descriptorString() {
        return TypeResolver.getKlassFromType(lazyActualType.get()).descriptorString();
    }

    @Override
    public @Nullable List<? extends @NonNull AstType> parameters() {
        if (lazyActualType.get() instanceof ActualType.GenericType genericType) {
            return genericType.parameters().stream()
                    .map(LazyAstType::new)
                    .toList();
        }
        return null;
    }

    @Override
    public @Nullable List<@NonNull Annotation> annotations() {
        throw new UnsupportedOperationException("todo");
    }

    @Override
    public @NonNull String rawName() {
        return descriptorString(); // todo add parameters and nullable ?
    }

    @Override
    public @Nullable AstInfo info() {
        return null;
    }

    @Override
    public void setInfo(final @NonNull AstInfo info) {
        throw new UnsupportedOperationException(); // not needed
    }
}
