/*
 * Copyright (c) 2027-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.gradle.plugin;

import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

public class OolangGradlePluginTest {

    @TempDir
    private Path projectDir;

    @Test
    void pluginCompilesOolangSource() throws IOException {
        Files.writeString(projectDir.resolve("settings.gradle"), "rootProject.name = 'sample'\n");
        Files.writeString(projectDir.resolve("build.gradle"), "plugins { id 'oolang' }\n");
        // We need the `enable-preview` flag for now.
        Files.writeString(projectDir.resolve("gradle.properties"), "org.gradle.jvmargs=--enable-preview\n");
        var source = projectDir.resolve("src/main/oolang/Hello.oolang");
        Files.createDirectories(source.getParent());
        Files.writeString(source, "package com.example\nclass Hello");

        var gradleBuildResult = GradleRunner.create()
                .withProjectDir(projectDir.toFile())
                .withArguments("oolangCompile", "--stacktrace")
                .withPluginClasspath()
                .build();

        var oolangCompileGradleTask = gradleBuildResult.task(":oolangCompile");
        assertThat(oolangCompileGradleTask).isNotNull();
        assertThat(oolangCompileGradleTask.getOutcome()).isEqualTo(TaskOutcome.SUCCESS);
        assertThat(projectDir.resolve("build/classes/oolang/main/com/example/Hello.class")).exists();
    }
}
