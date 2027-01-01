/*
 * Copyright (c) 2027-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.gradle.plugin;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.jspecify.annotations.NonNull;

import java.util.Objects;

public final class OolangGradlePlugin implements Plugin<@NonNull Project> {
    @Override
    public void apply(final @NonNull Project project) {
        Objects.requireNonNull(project);

        project.getTasks().register("oolangCompile", OolangGradleTask.class, task -> {
            task.getSource().from(project.fileTree("src/main/oolang", fileTree ->
                    fileTree.include("**/*.oolang")));
            task.getDestinationDirectory().set(project.getLayout().getBuildDirectory()
                    .dir("classes/oolang/main"));
        });
    }
}