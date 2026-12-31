/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.compiler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class OolangCompilerTest {
    @TempDir
    private Path tempDir;

    @Test
    void compileSourcesCompilesEverySourceFile() throws IOException {
        final var firstSource = tempDir.resolve("First.oolang");
        final var secondSource = tempDir.resolve("Second.oolang");
        Files.writeString(firstSource, "package com.example\nclass First");
        Files.writeString(secondSource, "package com.example\nclass Second");
        final var outputDirectory = tempDir.resolve("classes");

        OolangCompiler.compileSources(List.of(firstSource, secondSource), outputDirectory);

        assertThat(outputDirectory.resolve("com/example/First.class")).exists();
        assertThat(outputDirectory.resolve("com/example/Second.class")).exists();
    }
}