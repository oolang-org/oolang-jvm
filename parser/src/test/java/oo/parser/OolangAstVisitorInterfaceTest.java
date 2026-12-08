/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package oo.parser;

import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import org.oolang.ast.AstFile;
import org.oolang.ast.element.ClassBody;
import org.oolang.ast.element.RealElement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.oolang.ast.element.RealElement.ElementType.CLASS;
import static org.oolang.ast.element.RealElement.ElementType.INTERFACE;

public class OolangAstVisitorInterfaceTest extends AbstractOolangAstVisitorTest {
    @Test
    public void parseSimplestInterface() {
        var astFile = astForCode("""
                package com.example
                interface Example""");
        verifyPackage(astFile);
        var imports = astFile.imports;
        assertThat(imports).isEmpty();
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(INTERFACE);
        assertThat(root.modifiers).isEmpty();
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(interface Example)");
        print(astFile);
    }

    private static @NonNull RealElement verifyUntilInterfaceBody(AstFile astFile) {
        var imports = astFile.imports;
        assertThat(imports).isEmpty();
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.modifiers).isEmpty();
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(interface Example)");
        assertThat(root.children).hasSize(1);
        assertThat(root.children.getFirst()).isInstanceOf(ClassBody.class);
        return root;
    }
}
