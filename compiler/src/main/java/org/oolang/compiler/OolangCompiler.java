/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.compiler;

import org.jspecify.annotations.NonNull;
import org.oolang.ast.AstFile;
import org.oolang.bytecode.generator.OolangBytecodeGenerator;
import org.oolang.parser.OolangParser;
import org.oolang.semantic.analyzer.KlassCacheRunner;
import org.oolang.semantic.analyzer.OolangSemanticAnalyzer;

import java.nio.file.Path;
import java.util.Collection;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.StructuredTaskScope.Joiner;

public final class OolangCompiler {
    // un-instantiable
    private OolangCompiler() {
    }

    @SuppressWarnings("preview")
    public static void compileSources(final @NonNull Collection<@NonNull Path> sourceFiles,
                                      final @NonNull Path rootPath) {
        Objects.requireNonNull(sourceFiles);
        Objects.requireNonNull(rootPath);

        KlassCacheRunner.run(() -> {
            try {
                final Collection<@NonNull AstFileAndSemanticAnalyzer> astFileAndSemanticAnalyzers;
                try (final var scope = StructuredTaskScope.open(
                        Joiner.<@NonNull AstFileAndSemanticAnalyzer>allSuccessfulOrThrow())) {
                    for (final var sourceFile : sourceFiles) {
                        scope.fork(() -> OolangCompiler.parseAndBuildSymbolTable(sourceFile));
                    }
                    astFileAndSemanticAnalyzers = scope.join();
                }

                try (final var scope = StructuredTaskScope.open()) {
                    for (final var astFileAndSemanticAnalyzer : astFileAndSemanticAnalyzers) {
                        scope.fork(() -> {
                            // enrich the AST by doing Semantic Analysis
                            astFileAndSemanticAnalyzer.semanticAnalyzer.semanticAnalysis();

                            final var astFile = astFileAndSemanticAnalyzer.astFile;
                            for (final var element : astFile.rootElements) {
                                OolangBytecodeGenerator.writeClass(astFile.packageHeader, astFile.imports, element,
                                        rootPath);
                            }
                        });
                    }
                    scope.join();
                }

            } catch (ExecutionException e) {
                throw new RuntimeException(e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(e);
            }
        });
    }

    private static @NonNull AstFileAndSemanticAnalyzer parseAndBuildSymbolTable(final @NonNull Path sourceFile) {
        assert sourceFile != null;

        final var astFile = OolangParser.parse(sourceFile);
        return new AstFileAndSemanticAnalyzer(astFile, new OolangSemanticAnalyzer(astFile));
    }

    private record AstFileAndSemanticAnalyzer(@NonNull AstFile astFile,
                                              @NonNull OolangSemanticAnalyzer semanticAnalyzer) {
    }
}
