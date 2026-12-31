/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.parser;

import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.jspecify.annotations.NonNull;
import org.oolang.ast.AstFile;
import org.oolang.parser.generated.OolangLexer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Objects;

public final class OolangParser {
    // un-instantiable
    private OolangParser() {
    }

    public static @NonNull AstFile parse(final @NonNull Path sourceFile) {
        Objects.requireNonNull(sourceFile);

        final CharStream input;
        try {
            input = CharStreams.fromPath(sourceFile);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read Oolang source file " + sourceFile, e);
        }
        final var parser = new org.oolang.parser.generated.OolangParser(new CommonTokenStream(new OolangLexer(input)));
        return new OolangAstVisitor().visitOolangFile(parser.oolangFile());
    }
}