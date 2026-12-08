/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.semantic.analyzer;

import org.junit.jupiter.api.Test;
import org.oolang.ast.RealAstType;
import org.oolang.ast.element.ClassBody;
import org.oolang.ast.element.RealElement;

import static org.assertj.core.api.Assertions.assertThat;

public class OolangSemanticAnalyzerInterfaceTest extends AbstractOolangSemanticAnalyzerTest {

    @Test
    public void parseInterfaceThatImplements() {
        var astFile = astForCode("""
                package com.example
                import java.io.Serializable
                interface Example : Serializable""");
        var root = astFile.rootElements.getFirst();
        var interfaceAncestor = (RealAstType) root.children.getFirst();
        assertThat(interfaceAncestor.descriptorString()).isEqualTo("Ljava/io/Serializable;");
        assertThat(interfaceAncestor.content()).isEmpty();
    }

    @Test
    public void parseInterfaceWithProperty() {
        var astFile = astForCode("""
                package com.example
                interface Example {
                val foo: String
                }""");
        var root = astFile.rootElements.getFirst();
        assertThat(root.children).hasSize(1);

        var classBody = (ClassBody) root.children.getLast();
        assertThat(classBody.children).hasSize(1);

        var getter = classBody.children.getFirst();
        assertThat(getter.identifier).isNotNull();
        assertThat(getter.identifier.identifier).isEqualTo("foo");
        assertThat(getter.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(getter.children).isEmpty();
    }

    @Test
    public void parseInheritedInterfaceWithOverriddenProperty() {
        var astFile = astForCode("""
                package com.example
                import java.security.Principal
                interface Example : Principal {
                val name: String
                override fun getName() = "name"
                }""");
        var root = astFile.rootElements.getFirst();

        var interfaceAncestor = (RealAstType) root.children.getFirst();
        assertThat(interfaceAncestor.descriptorString()).isEqualTo("Ljava/security/Principal;");
        assertThat(interfaceAncestor.content()).isEmpty();

        var classBody = (ClassBody) root.children.getLast();
        assertThat(classBody.children).hasSize(2);

        var getter = classBody.children.getFirst();
        assertThat(getter.identifier).isNotNull();
        assertThat(getter.identifier.identifier).isEqualTo("name");
        assertThat(getter.descriptorString()).isEqualTo("Ljava/lang/String;");

        var oldSchoolGetter = classBody.children.getLast();
        assertThat(oldSchoolGetter.identifier).isNotNull();
        assertThat(oldSchoolGetter.identifier.identifier).isEqualTo("getName");
        assertThat(oldSchoolGetter.descriptorString()).isEqualTo("Ljava/lang/String;");
    }

    @Test
    public void parseInterfaceWithMutableProperty() {
        var astFile = astForCode("""
                package com.example
                interface Example {
                var foo: String
                }""");
        var root = astFile.rootElements.getFirst();

        var classBody = (ClassBody) root.children.getLast();
        assertThat(classBody.children).hasSize(2);

        var getter = classBody.children.getFirst();
        assertThat(getter.identifier).isNotNull();
        assertThat(getter.identifier.identifier).isEqualTo("foo");
        assertThat(getter.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(getter.children).isEmpty();

        var setter = classBody.children.getLast();
        assertThat(setter.identifier).isNotNull();
        assertThat(setter.identifier.identifier).isEqualTo("foo");
        assertThat(setter.descriptorString()).isEqualTo("V");
        assertThat(setter.children).hasSize(1);

        var setterParam = (RealElement) setter.children.getFirst();
        assertThat(setterParam.type).isNotNull();
        assertThat(setterParam.type.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(setterParam.description()).isEqualTo("Element(parameter foo:Ljava/lang/String;)");
    }
}
