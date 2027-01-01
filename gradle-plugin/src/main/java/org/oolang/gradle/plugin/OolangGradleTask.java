/*
 * Copyright (c) 2027-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.gradle.plugin;

import org.gradle.api.DefaultTask;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.work.DisableCachingByDefault;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.jspecify.annotations.NonNull;
import org.oolang.compiler.OolangCompiler;

import java.io.File;

@DisableCachingByDefault(because = "Oolang compilation is not yet configured for build caching.")
public abstract class OolangGradleTask extends DefaultTask {
    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract @NonNull ConfigurableFileCollection getSource();

    @OutputDirectory
    public abstract @NonNull DirectoryProperty getDestinationDirectory();

    @TaskAction
    public void compile() {
        final var destinationDirectory = getDestinationDirectory().get().getAsFile();
        getProject().delete(destinationDirectory);
        final var sourceFiles = getSource().getFiles().stream()
                .map(File::toPath)
                .toList();
        OolangCompiler.compileSources(sourceFiles, destinationDirectory.toPath());
    }
}
