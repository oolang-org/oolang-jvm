/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.bytecode.generator;

import org.junit.jupiter.api.Test;

import java.lang.classfile.Opcode;
import java.lang.classfile.TypeKind;
import java.lang.classfile.attribute.RuntimeVisibleAnnotationsAttribute;
import java.lang.classfile.instruction.ConstantInstruction;
import java.lang.classfile.instruction.ReturnInstruction;
import java.lang.reflect.AccessFlag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.oolang.bytecode.generator.OolangBytecodeGenerator.OVERRIDE_ANNOTATION;

public class OolangBytecodeGeneratorInterfaceTest extends AbstractOolangBytecodeGeneratorTest {

    @Test
    public void parseInterfaceThatImplements() {
        var astFile = astForCode("""
                package com.example
                import java.io.Serializable
                interface Example : Serializable""");
        var classModel = compileAst(astFile);
        assertThat(classModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.INTERFACE,
                AccessFlag.ABSTRACT
        );
        assertThat(classModel.thisClass().asInternalName()).isEqualTo("com/example/Example");
        assertThat(classModel.superclass()).hasValueSatisfying(superClass ->
                assertThat(superClass.asInternalName()).isEqualTo("java/lang/Object"));
        var superInterface = classModel.interfaces().getFirst();
        assertThat(superInterface.asInternalName()).isEqualTo("java/io/Serializable");
        assertThat(classModel.fields()).isEmpty();
        assertThat(classModel.methods()).isEmpty();
    }

    @Test
    public void parseInterfaceWithProperty() {
        var astFile = astForCode("""
                package com.example
                interface Example {
                val foo: String
                }""");
        var classModel = compileAst(astFile);

        assertThat(classModel.fields()).isEmpty();
        assertThat(classModel.methods()).hasSize(1);
        var methodModel = classModel.methods().getFirst();
        assertThat(methodModel.code()).isEmpty();
        assertThat(methodModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.ABSTRACT
        );
        assertThat(methodModel.methodName().stringValue()).isEqualTo("foo");
        assertThat(methodModel.methodTypeSymbol().descriptorString()).isEqualTo("()Ljava/lang/String;");
    }

    @Test
    public void parseInterfaceWithIntProperty() {
        var astFile = astForCode("""
                package com.example
                interface OolangInterface {
                  val answer: Int
                }""");
        compileAst(astFile); // just to generate the .class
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
        var classModel = compileAst(astFile);

        assertThat(classModel.fields()).isEmpty();
        assertThat(classModel.methods()).hasSize(2);

        var getterModel = classModel.methods().getFirst();
        assertThat(getterModel.code()).isEmpty();
        assertThat(getterModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.ABSTRACT
        );
        assertThat(getterModel.methodName().stringValue()).isEqualTo("name");
        assertThat(getterModel.methodTypeSymbol().descriptorString()).isEqualTo("()Ljava/lang/String;");

        var oldSchoolGetterModel = classModel.methods().getLast();
        assertThat(oldSchoolGetterModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.FINAL
        );
        assertThat(oldSchoolGetterModel.methodName().stringValue()).isEqualTo("getName");
        assertThat(oldSchoolGetterModel.methodTypeSymbol().descriptorString())
                .isEqualTo("()Ljava/lang/String;");
        assertThat(oldSchoolGetterModel.attributes()).hasSize(2);
        var runtimeAnnotationsAttr = (RuntimeVisibleAnnotationsAttribute) oldSchoolGetterModel.attributes().getFirst();
        assertThat(runtimeAnnotationsAttr.annotations()).containsOnly(OVERRIDE_ANNOTATION);
        var oldSchoolGetterMethodCode = oldSchoolGetterModel.code().get();
        var oldSchoolGetterCodeElements = oldSchoolGetterMethodCode.elementList();
        assertThat(oldSchoolGetterCodeElements).hasSize(2);

        var oldSchoolGetterExpression1 = (ConstantInstruction.LoadConstantInstruction)
                oldSchoolGetterCodeElements.getFirst();
        assertThat(oldSchoolGetterExpression1.opcode()).isEqualTo(Opcode.LDC);
        assertThat(oldSchoolGetterExpression1.typeKind()).isEqualTo(TypeKind.REFERENCE);
        assertThat(oldSchoolGetterExpression1.constantValue()).isEqualTo("name");

        var oldSchoolGetterExpression2 = (ReturnInstruction) oldSchoolGetterCodeElements.getLast();
        assertThat(oldSchoolGetterExpression2.opcode()).isEqualTo(Opcode.ARETURN);
        assertThat(oldSchoolGetterExpression2.typeKind()).isEqualTo(TypeKind.REFERENCE);
    }

    @Test
    public void parseInterfaceWithMutableProperty() {
        var astFile = astForCode("""
                package com.example
                interface Example {
                var foo: String
                }""");
        var classModel = compileAst(astFile);

        assertThat(classModel.fields()).isEmpty();
        assertThat(classModel.methods()).hasSize(2);

        var getterModel = classModel.methods().getFirst();
        assertThat(getterModel.code()).isEmpty();
        assertThat(getterModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.ABSTRACT
        );
        assertThat(getterModel.methodName().stringValue()).isEqualTo("foo");
        assertThat(getterModel.methodTypeSymbol().descriptorString()).isEqualTo("()Ljava/lang/String;");

        var setterModel = classModel.methods().getLast();
        assertThat(setterModel.code()).isEmpty();
        assertThat(setterModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.ABSTRACT
        );
        assertThat(setterModel.methodName().stringValue()).isEqualTo("foo");
        assertThat(setterModel.methodTypeSymbol().descriptorString()).isEqualTo("(Ljava/lang/String;)V");
    }
}
