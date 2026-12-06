/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.compiler;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.oolang.OolangPropCustomAttribute;
import org.oolang.ast.AstFile;
import org.oolang.parser.OolangAstVisitor;
import org.oolang.parser.generated.OolangLexer;
import org.oolang.parser.generated.OolangParser;
import org.oolang.semantic.analyzer.OolangSemanticAnalyzer;
import org.oolang.test.KlassesCacheInterceptor;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.attribute.MethodParametersAttribute;
import java.lang.classfile.attribute.RuntimeVisibleAnnotationsAttribute;
import java.lang.classfile.instruction.*;
import java.lang.constant.ConstantDescs;
import java.lang.reflect.AccessFlag;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.fail;
import static org.oolang.OolangUtils.OOLANG_COMPILER_METADATA;
import static org.oolang.compiler.OolangCompiler.OVERRIDE_ANNOTATION;

@SuppressWarnings("OptionalGetWithoutIsPresent")
@ExtendWith(KlassesCacheInterceptor.class)
public class OolangCompilerTest {
    @TempDir
    public Path tempDir;

    @Test
    public void compileSimplestClass() {
        var astFile = astForCode("""
                package com.example
                class Example""");
        var classModel = compileAst(astFile);
        assertThat(classModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.FINAL
        );
        assertThat(classModel.thisClass().asInternalName()).isEqualTo("com/example/Example");
        assertThat(classModel.superclass()).hasValueSatisfying(superClass ->
                assertThat(superClass.asInternalName()).isEqualTo("java/lang/Object"));
        assertThat(classModel.interfaces()).isEmpty();
        assertThat(classModel.fields()).isEmpty();
        assertThat(classModel.methods()).isEmpty();
    }

    @Test
    public void compileInheritedClass() {
        var astFile = astForCode("""
                package com.example
                import java.io.Serializable
                class Example : Serializable""");
        var classModel = compileAst(astFile);
        assertThat(classModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.FINAL
        );
        assertThat(classModel.thisClass().asInternalName()).isEqualTo("com/example/Example");
        assertThat(classModel.superclass()).hasValueSatisfying(superClass ->
                assertThat(superClass.asInternalName()).isEqualTo("java/lang/Object"));

        assertThat(classModel.interfaces()).hasSize(1);
        var superInterface = classModel.interfaces().getFirst();
        assertThat(superInterface.asInternalName()).isEqualTo("java/io/Serializable");
        assertThat(classModel.fields()).isEmpty();
        assertThat(classModel.methods()).isEmpty();
    }

    @Test
    public void compileInheritedClassWithOverriddenProperty() {
        var astFile = astForCode("""
                package com.example
                import java.security.Principal
                class OolangFunctionProperty : Principal {
                static fun createPrincipal(): Principal = new OolangFunctionProperty()
                val name = "Oolang"
                override fun getName() = name
                }""");
        var classModel = compileAst(astFile);
        assertThat(classModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.FINAL
        );
        assertThat(classModel.thisClass().asInternalName()).isEqualTo("com/example/OolangFunctionProperty");
        assertThat(classModel.superclass()).hasValueSatisfying(superClass ->
                assertThat(superClass.asInternalName()).isEqualTo("java/lang/Object"));
        assertThat(classModel.interfaces()).hasSize(1);
        var superInterface = classModel.interfaces().getFirst();
        assertThat(superInterface.asInternalName()).isEqualTo("java/security/Principal");
        assertThat(classModel.fields()).hasSize(1);
        assertThat(classModel.methods()).hasSize(4);

        var fieldModel = classModel.fields().getFirst();
        assertThat(fieldModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PRIVATE,
                AccessFlag.FINAL
        );
        assertThat(fieldModel.fieldName().stringValue()).isEqualTo("name");
        assertThat(fieldModel.fieldTypeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        var constructorMethodModel = classModel.methods().get(0);
        assertThat(constructorMethodModel.flags().flags()).containsExactly(
                AccessFlag.PUBLIC
        );
        assertThat(constructorMethodModel.methodName().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        var constructorMethodCode = constructorMethodModel.code().get();
        var constructorCodeElements = constructorMethodCode.elementList();
        assertThat(constructorCodeElements).hasSize(6);

        var constructorExpression1 = (LoadInstruction) constructorCodeElements.get(0);
        assertThat(constructorExpression1.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(constructorExpression1.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var constructorExpression2 = (ConstantInstruction.LoadConstantInstruction) constructorCodeElements.get(1);
        assertThat(constructorExpression2.opcode()).isEqualTo(Opcode.LDC);
        assertThat(constructorExpression2.typeKind()).isEqualTo(TypeKind.REFERENCE);
        assertThat(constructorExpression2.constantValue()).isEqualTo("Oolang");

        var constructorExpression3 = (FieldInstruction) constructorCodeElements.get(2);
        assertThat(constructorExpression3.opcode()).isEqualTo(Opcode.PUTFIELD);
        assertThat(constructorExpression3.name().stringValue()).isEqualTo("name");
        assertThat(constructorExpression3.owner().asInternalName())
                .isEqualTo("com/example/OolangFunctionProperty");
        assertThat(constructorExpression3.typeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        var constructorExpression4 = (LoadInstruction) constructorCodeElements.get(3);
        assertThat(constructorExpression4.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(constructorExpression4.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var constructorExpression5 = (InvokeInstruction) constructorCodeElements.get(4);
        assertThat(constructorExpression5.opcode()).isEqualTo(Opcode.INVOKESPECIAL);
        assertThat(constructorExpression5.name().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(constructorExpression5.owner().asInternalName()).isEqualTo("java/lang/Object");
        assertThat(constructorExpression5.typeSymbol().descriptorString()).isEqualTo("()V");

        var constructorExpression6 = (ReturnInstruction) constructorCodeElements.get(5);
        assertThat(constructorExpression6.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(constructorExpression6.typeKind()).isEqualTo(TypeKind.VOID);

        var createModel = classModel.methods().get(1);
        assertThat(createModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.STATIC,
                AccessFlag.FINAL
        );
        assertThat(createModel.methodName().stringValue()).isEqualTo("createPrincipal");
        assertThat(createModel.methodTypeSymbol().descriptorString()).isEqualTo("()Ljava/security/Principal;");
        var createMethodCode = createModel.code().get();
        var createCodeElements = createMethodCode.elementList();
        assertThat(createCodeElements).hasSize(4);

        var createExpression1 = (NewObjectInstruction) createCodeElements.get(0);
        assertThat(createExpression1.opcode()).isEqualTo(Opcode.NEW);
        assertThat(createExpression1.className().asInternalName())
                .isEqualTo("com/example/OolangFunctionProperty");

        var createExpression2 = (StackInstruction) createCodeElements.get(1);
        assertThat(createExpression2.opcode()).isEqualTo(Opcode.DUP);

        var createExpression3 = (InvokeInstruction) createCodeElements.get(2);
        assertThat(createExpression3.opcode()).isEqualTo(Opcode.INVOKESPECIAL);
        assertThat(createExpression3.name().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(createExpression3.owner().asInternalName()).isEqualTo("com/example/OolangFunctionProperty");
        assertThat(createExpression3.typeSymbol().descriptorString()).isEqualTo("()V");

        var createExpression4 = (ReturnInstruction) createCodeElements.get(3);
        assertThat(createExpression4.opcode()).isEqualTo(Opcode.ARETURN);
        assertThat(createExpression4.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var getterModel = classModel.methods().get(2);
        assertThat(getterModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.FINAL
        );
        assertThat(getterModel.methodName().stringValue()).isEqualTo("name");
        assertThat(getterModel.methodTypeSymbol().descriptorString()).isEqualTo("()Ljava/lang/String;");
        var getterMethodCode = getterModel.code().get();
        var getterCodeElements = getterMethodCode.elementList();
        assertThat(getterCodeElements).hasSize(3);

        var getterExpression1 = (LoadInstruction) getterCodeElements.get(0);
        assertThat(getterExpression1.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(getterExpression1.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var getterExpression2 = (FieldInstruction) getterCodeElements.get(1);
        assertThat(getterExpression2.opcode()).isEqualTo(Opcode.GETFIELD);
        assertThat(getterExpression2.name().stringValue()).isEqualTo("name");
        assertThat(getterExpression2.owner().asInternalName()).isEqualTo("com/example/OolangFunctionProperty");
        assertThat(getterExpression2.typeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        var getterExpression3 = (ReturnInstruction) getterCodeElements.get(2);
        assertThat(getterExpression3.opcode()).isEqualTo(Opcode.ARETURN);
        assertThat(getterExpression3.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var oldSchoolGetterModel = classModel.methods().get(3);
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
        assertThat(oldSchoolGetterCodeElements).hasSize(3);

        var oldSchoolGetterExpression1 = (LoadInstruction) oldSchoolGetterCodeElements.get(0);
        assertThat(oldSchoolGetterExpression1.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(oldSchoolGetterExpression1.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var oldSchoolGetterExpression2 = (FieldInstruction) oldSchoolGetterCodeElements.get(1);
        assertThat(oldSchoolGetterExpression2.opcode()).isEqualTo(Opcode.GETFIELD);
        assertThat(oldSchoolGetterExpression2.name().stringValue()).isEqualTo("name");
        assertThat(oldSchoolGetterExpression2.owner().asInternalName())
                .isEqualTo("com/example/OolangFunctionProperty");
        assertThat(oldSchoolGetterExpression2.typeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        var oldSchoolGetterExpression3 = (ReturnInstruction) oldSchoolGetterCodeElements.get(2);
        assertThat(oldSchoolGetterExpression3.opcode()).isEqualTo(Opcode.ARETURN);
        assertThat(oldSchoolGetterExpression3.typeKind()).isEqualTo(TypeKind.REFERENCE);
    }

    @Test
    public void compileClassWithMutableProperty() {
        var astFile = astForCode("""
                package com.example
                class OolangMutableFunctionProperty {
                var name: String
                fun getName() = name
                fun setName(name: String) {
                    this.name = name
                }
                }""");
        var classModel = compileAst(astFile);
        assertThat(classModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.FINAL
        );
        assertThat(classModel.thisClass().asInternalName())
                .isEqualTo("com/example/OolangMutableFunctionProperty");
        assertThat(classModel.superclass()).hasValueSatisfying(superClass ->
                assertThat(superClass.asInternalName()).isEqualTo("java/lang/Object"));
        assertThat(classModel.interfaces()).isEmpty();
        assertThat(classModel.fields()).hasSize(1);
        assertThat(classModel.methods()).hasSize(5);

        var fieldModel = classModel.fields().getFirst();
        assertThat(fieldModel.flags().flags()).containsExactly(AccessFlag.PRIVATE);
        assertThat(fieldModel.fieldName().stringValue()).isEqualTo("name");
        assertThat(fieldModel.fieldTypeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        var constructorMethodModel = classModel.methods().get(0);
        assertThat(constructorMethodModel.flags().flags()).containsExactly(
                AccessFlag.PUBLIC
        );
        assertThat(constructorMethodModel.methodName().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        var constructorMethodCode = constructorMethodModel.code().get();
        var constructorCodeElements = constructorMethodCode.elementList();
        assertThat(constructorCodeElements).hasSize(3);

        var constructorExpression1 = (LoadInstruction) constructorCodeElements.get(0);
        assertThat(constructorExpression1.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(constructorExpression1.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var constructorExpression2 = (InvokeInstruction) constructorCodeElements.get(1);
        assertThat(constructorExpression2.opcode()).isEqualTo(Opcode.INVOKESPECIAL);
        assertThat(constructorExpression2.name().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(constructorExpression2.owner().asInternalName()).isEqualTo("java/lang/Object");
        assertThat(constructorExpression2.typeSymbol().descriptorString()).isEqualTo("()V");

        var constructorExpression3 = (ReturnInstruction) constructorCodeElements.get(2);
        assertThat(constructorExpression3.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(constructorExpression3.typeKind()).isEqualTo(TypeKind.VOID);

        var getterModel = classModel.methods().get(1);
        assertThat(getterModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.FINAL
        );
        assertThat(getterModel.methodName().stringValue()).isEqualTo("name");
        assertThat(getterModel.methodTypeSymbol().descriptorString()).isEqualTo("()Ljava/lang/String;");
        assertThat(getterModel.attributes()).hasSize(2);
        assertThat(getterModel.attributes().getFirst()).isInstanceOf(OolangPropCustomAttribute.class);
        var getterMethodCode = getterModel.code().get();
        var getterCodeElements = getterMethodCode.elementList();
        assertThat(getterCodeElements).hasSize(3);

        var getterExpression1 = (LoadInstruction) getterCodeElements.get(0);
        assertThat(getterExpression1.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(getterExpression1.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var getterExpression2 = (FieldInstruction) getterCodeElements.get(1);
        assertThat(getterExpression2.opcode()).isEqualTo(Opcode.GETFIELD);
        assertThat(getterExpression2.name().stringValue()).isEqualTo("name");
        assertThat(getterExpression2.owner().asInternalName())
                .isEqualTo("com/example/OolangMutableFunctionProperty");
        assertThat(getterExpression2.typeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        var getterExpression3 = (ReturnInstruction) getterCodeElements.get(2);
        assertThat(getterExpression3.opcode()).isEqualTo(Opcode.ARETURN);
        assertThat(getterExpression3.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var setterModel = classModel.methods().get(2);
        assertThat(setterModel.flags().flags()).containsExactly(
                AccessFlag.PUBLIC,
                AccessFlag.FINAL
        );
        assertThat(setterModel.methodName().stringValue()).isEqualTo("name");
        assertThat(setterModel.methodTypeSymbol().descriptorString())
                .isEqualTo("(Ljava/lang/String;)V");
        assertThat(setterModel.attributes()).hasSize(3);
        assertThat(setterModel.attributes().get(0)).isInstanceOf(OolangPropCustomAttribute.class);
        assertThat(setterModel.attributes().get(1)).isInstanceOf(MethodParametersAttribute.class);
        var setterCode = setterModel.code().get();
        var setterCodeElements = setterCode.elementList();
        assertThat(setterCodeElements).hasSize(4);

        var setterExpression1 = (LoadInstruction) setterCodeElements.get(0);
        assertThat(setterExpression1.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(setterExpression1.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var setterExpression2 = (LoadInstruction) setterCodeElements.get(1);
        assertThat(setterExpression2.opcode()).isEqualTo(Opcode.ALOAD_1);
        assertThat(setterExpression2.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var setterExpression3 = (FieldInstruction) setterCodeElements.get(2);
        assertThat(setterExpression3.opcode()).isEqualTo(Opcode.PUTFIELD);
        assertThat(setterExpression3.name().stringValue()).isEqualTo("name");
        assertThat(setterExpression3.owner().asInternalName())
                .isEqualTo("com/example/OolangMutableFunctionProperty");
        assertThat(setterExpression3.typeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        var setterExpression4 = (ReturnInstruction) setterCodeElements.get(3);
        assertThat(setterExpression4.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(setterExpression4.typeKind()).isEqualTo(TypeKind.VOID);

        var oldSchoolGetterModel = classModel.methods().get(3);
        assertThat(oldSchoolGetterModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.FINAL
        );
        assertThat(oldSchoolGetterModel.methodName().stringValue()).isEqualTo("getName");
        assertThat(oldSchoolGetterModel.methodTypeSymbol().descriptorString())
                .isEqualTo("()Ljava/lang/String;");
        assertThat(oldSchoolGetterModel.attributes()).hasSize(1);
        var oldSchoolGetterCode = oldSchoolGetterModel.code().get();
        var oldSchoolGetterCodeElements = oldSchoolGetterCode.elementList();
        assertThat(oldSchoolGetterCodeElements).hasSize(3);

        var oldSchoolGetterExpression1 = (LoadInstruction) oldSchoolGetterCodeElements.get(0);
        assertThat(oldSchoolGetterExpression1.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(oldSchoolGetterExpression1.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var oldSchoolGetterExpression2 = (FieldInstruction) oldSchoolGetterCodeElements.get(1);
        assertThat(oldSchoolGetterExpression2.opcode()).isEqualTo(Opcode.GETFIELD);
        assertThat(oldSchoolGetterExpression2.name().stringValue()).isEqualTo("name");
        assertThat(oldSchoolGetterExpression2.owner().asInternalName())
                .isEqualTo("com/example/OolangMutableFunctionProperty");
        assertThat(oldSchoolGetterExpression2.typeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        var oldSchoolGetterExpression3 = (ReturnInstruction) oldSchoolGetterCodeElements.get(2);
        assertThat(oldSchoolGetterExpression3.opcode()).isEqualTo(Opcode.ARETURN);
        assertThat(oldSchoolGetterExpression3.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var oldSchoolSetterModel = classModel.methods().get(4);
        assertThat(oldSchoolSetterModel.flags().flags()).containsExactly(
                AccessFlag.PUBLIC,
                AccessFlag.FINAL
        );
        assertThat(oldSchoolSetterModel.methodName().stringValue()).isEqualTo("setName");
        assertThat(oldSchoolSetterModel.methodTypeSymbol().descriptorString())
                .isEqualTo("(Ljava/lang/String;)V");
        assertThat(oldSchoolSetterModel.attributes()).hasSize(2);
        assertThat(oldSchoolSetterModel.attributes().getFirst()).isInstanceOf(MethodParametersAttribute.class);
        var oldSchoolSetterCode = oldSchoolSetterModel.code().get();
        var oldSchoolSetterCodeElements = oldSchoolSetterCode.elementList();
        assertThat(oldSchoolSetterCodeElements).hasSize(4);

        var oldSchoolSetterExpression1 = (LoadInstruction) oldSchoolSetterCodeElements.get(0);
        assertThat(oldSchoolSetterExpression1.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(oldSchoolSetterExpression1.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var oldSchoolSetterExpression2 = (LoadInstruction) oldSchoolSetterCodeElements.get(1);
        assertThat(oldSchoolSetterExpression2.opcode()).isEqualTo(Opcode.ALOAD_1);
        assertThat(oldSchoolSetterExpression2.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var oldSchoolSetterExpression3 = (FieldInstruction) oldSchoolSetterCodeElements.get(2);
        assertThat(oldSchoolSetterExpression3.opcode()).isEqualTo(Opcode.PUTFIELD);
        assertThat(oldSchoolSetterExpression3.name().stringValue()).isEqualTo("name");
        assertThat(oldSchoolSetterExpression3.owner().asInternalName())
                .isEqualTo("com/example/OolangMutableFunctionProperty");
        assertThat(oldSchoolSetterExpression3.typeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        var oldSchoolSetterExpression4 = (ReturnInstruction) oldSchoolSetterCodeElements.get(3);
        assertThat(oldSchoolSetterExpression4.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(oldSchoolSetterExpression4.typeKind()).isEqualTo(TypeKind.VOID);
    }

    @Test
    public void compileSimplestClassWithMainFunctionFullTypes() {
        var astFile = astForCode("""
                package com.example
                class Example {
                static fun main(args: Array<java.lang.String>) {
                java.lang.System.out.println("Hello, World!")
                }
                }""");
        compileSimplestClassWithMainFunction(astFile);
    }

    @Test
    public void compileSimplestClassWithMainFunctionShortTypes() {
        var astFile = astForCode("""
                package com.example
                class Example {
                static fun main(args: Array<java.lang.String>) {
                System.out.println("Hello, World!")
                }
                }""");
        compileSimplestClassWithMainFunction(astFile);
    }

    private void compileSimplestClassWithMainFunction(AstFile astFile) {
        var codeElements = verifyMainUntilStatement(astFile);
        assertThat(codeElements).hasSize(4);

        var expression1 = (FieldInstruction) codeElements.get(0);
        assertThat(expression1.opcode()).isEqualTo(Opcode.GETSTATIC);
        assertThat(expression1.name().stringValue()).isEqualTo("out");
        assertThat(expression1.owner().asInternalName()).isEqualTo("java/lang/System");
        assertThat(expression1.typeSymbol().descriptorString()).isEqualTo("Ljava/io/PrintStream;");

        var expression2 = (ConstantInstruction.LoadConstantInstruction) codeElements.get(1);
        assertThat(expression2.opcode()).isEqualTo(Opcode.LDC);
        assertThat(expression2.typeKind()).isEqualTo(TypeKind.REFERENCE);
        assertThat(expression2.constantValue()).isEqualTo("Hello, World!");

        var expression3 = (InvokeInstruction) codeElements.get(2);
        assertThat(expression3.opcode()).isEqualTo(Opcode.INVOKEVIRTUAL);
        assertThat(expression3.name().stringValue()).isEqualTo("println");
        assertThat(expression3.owner().asInternalName()).isEqualTo("java/io/PrintStream");
        assertThat(expression3.typeSymbol().descriptorString()).isEqualTo("(Ljava/lang/String;)V");

        var expression4 = (ReturnInstruction) codeElements.get(3);
        assertThat(expression4.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(expression4.typeKind()).isEqualTo(TypeKind.VOID);
    }

    @Test
    public void parseClassWithMainFunctionAndParameterUsage() {
        var astFile = astForCode("""
                package com.example
                class Example {
                static fun main(args: Array<String>) {
                System.out.println("Hello, " + args[0] + " and " + args[1])
                }
                }""");
        var codeElements = verifyMainUntilStatement(astFile);
        assertThat(codeElements).hasSize(10);

        var expression1 = (FieldInstruction) codeElements.get(0);
        assertThat(expression1.opcode()).isEqualTo(Opcode.GETSTATIC);
        assertThat(expression1.name().stringValue()).isEqualTo("out");
        assertThat(expression1.owner().asInternalName()).isEqualTo("java/lang/System");
        assertThat(expression1.typeSymbol().descriptorString()).isEqualTo("Ljava/io/PrintStream;");

        var expression2 = (LoadInstruction) codeElements.get(1);
        assertThat(expression2.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(expression2.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var expression3 = (ConstantInstruction.IntrinsicConstantInstruction) codeElements.get(2);
        assertThat(expression3.opcode()).isEqualTo(Opcode.ICONST_0);
        assertThat(expression3.typeKind()).isEqualTo(TypeKind.INT);
        assertThat(expression3.constantValue()).isEqualTo(0);

        var expression4 = (ArrayLoadInstruction) codeElements.get(3);
        assertThat(expression4.opcode()).isEqualTo(Opcode.AALOAD);
        assertThat(expression4.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var expression5 = (LoadInstruction) codeElements.get(4);
        assertThat(expression5.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(expression5.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var expression6 = (ConstantInstruction.IntrinsicConstantInstruction) codeElements.get(5);
        assertThat(expression6.opcode()).isEqualTo(Opcode.ICONST_1);
        assertThat(expression6.typeKind()).isEqualTo(TypeKind.INT);
        assertThat(expression6.constantValue()).isEqualTo(1);

        var expression7 = (ArrayLoadInstruction) codeElements.get(6);
        assertThat(expression7.opcode()).isEqualTo(Opcode.AALOAD);
        assertThat(expression7.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var expression8 = (InvokeDynamicInstruction) codeElements.get(7);
        assertThat(expression8.opcode()).isEqualTo(Opcode.INVOKEDYNAMIC);
        assertThat(expression8.name().stringValue()).isEqualTo("jvmDynamicStringConcat");
        assertThat(expression8.typeSymbol().descriptorString())
                .isEqualTo("(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;");
        var invokeDynamicBootstrapMethod = expression8.bootstrapMethod();
        assertThat(invokeDynamicBootstrapMethod.methodName()).isEqualTo("makeConcatWithConstants");
        assertThat(invokeDynamicBootstrapMethod.owner().descriptorString())
                .isEqualTo("Ljava/lang/invoke/StringConcatFactory;");

        var expression9 = (InvokeInstruction) codeElements.get(8);
        assertThat(expression9.opcode()).isEqualTo(Opcode.INVOKEVIRTUAL);
        assertThat(expression9.name().stringValue()).isEqualTo("println");
        assertThat(expression9.owner().asInternalName()).isEqualTo("java/io/PrintStream");
        assertThat(expression9.typeSymbol().descriptorString())
                .isEqualTo("(Ljava/lang/String;)V");

        var expression10 = (ReturnInstruction) codeElements.get(9);
        assertThat(expression10.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(expression10.typeKind()).isEqualTo(TypeKind.VOID);
    }

    @Test
    public void parseClassWithMainFunctionAndOldSchoolFunctionPropertyAccess1() {
        var astFile = astForCode("""
                package com.example
                import org.oolang.test.OldSchoolFunctionProperty
                class Example {
                static fun main(args: Array<String>) {
                System.out.println(OldSchoolFunctionProperty.createPrincipal().name)
                }
                }""");
        var codeElements = verifyMainUntilStatement(astFile);
        assertThat(codeElements).hasSize(5);

        var expression1 = (FieldInstruction) codeElements.get(0);
        assertThat(expression1.opcode()).isEqualTo(Opcode.GETSTATIC);
        assertThat(expression1.name().stringValue()).isEqualTo("out");
        assertThat(expression1.owner().asInternalName()).isEqualTo("java/lang/System");
        assertThat(expression1.typeSymbol().descriptorString()).isEqualTo("Ljava/io/PrintStream;");

        var expression2 = (InvokeInstruction) codeElements.get(1);
        assertThat(expression2.opcode()).isEqualTo(Opcode.INVOKESTATIC);
        assertThat(expression2.name().stringValue()).isEqualTo("createPrincipal");
        assertThat(expression2.owner().asInternalName())
                .isEqualTo("org/oolang/test/OldSchoolFunctionProperty");
        assertThat(expression2.typeSymbol().descriptorString())
                .isEqualTo("()Ljava/security/Principal;");

        var expression3 = (InvokeInstruction) codeElements.get(2);
        assertThat(expression3.opcode()).isEqualTo(Opcode.INVOKEINTERFACE);
        assertThat(expression3.name().stringValue()).isEqualTo("getName");
        assertThat(expression3.owner().asInternalName()).isEqualTo("java/security/Principal");
        assertThat(expression3.typeSymbol().descriptorString())
                .isEqualTo("()Ljava/lang/String;");

        var expression4 = (InvokeInstruction) codeElements.get(3);
        assertThat(expression4.opcode()).isEqualTo(Opcode.INVOKEVIRTUAL);
        assertThat(expression4.name().stringValue()).isEqualTo("println");
        assertThat(expression4.owner().asInternalName()).isEqualTo("java/io/PrintStream");
        assertThat(expression4.typeSymbol().descriptorString())
                .isEqualTo("(Ljava/lang/String;)V");

        var expression5 = (ReturnInstruction) codeElements.get(4);
        assertThat(expression5.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(expression5.typeKind()).isEqualTo(TypeKind.VOID);
    }

    @Test
    public void parseClassWithMainFunctionAndOldSchoolFunctionPropertyAccess2() {
        var astFile = astForCode("""
                package com.example
                import org.oolang.test.OldSchoolFunctionProperty
                class Example {
                static fun main(args: Array<String>) {
                System.out.println(new OldSchoolFunctionProperty().name)
                }
                }""");
        var codeElements = verifyMainUntilStatement(astFile);
        assertThat(codeElements).hasSize(7);

        var expression1 = (FieldInstruction) codeElements.get(0);
        assertThat(expression1.opcode()).isEqualTo(Opcode.GETSTATIC);
        assertThat(expression1.name().stringValue()).isEqualTo("out");
        assertThat(expression1.owner().asInternalName()).isEqualTo("java/lang/System");
        assertThat(expression1.typeSymbol().descriptorString()).isEqualTo("Ljava/io/PrintStream;");

        var expression2 = (NewObjectInstruction) codeElements.get(1);
        assertThat(expression2.opcode()).isEqualTo(Opcode.NEW);
        assertThat(expression2.className().asInternalName())
                .isEqualTo("org/oolang/test/OldSchoolFunctionProperty");

        var expression3 = (StackInstruction) codeElements.get(2);
        assertThat(expression3.opcode()).isEqualTo(Opcode.DUP);

        var expression4 = (InvokeInstruction) codeElements.get(3);
        assertThat(expression4.opcode()).isEqualTo(Opcode.INVOKESPECIAL);
        assertThat(expression4.name().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(expression4.owner().asInternalName())
                .isEqualTo("org/oolang/test/OldSchoolFunctionProperty");
        assertThat(expression4.typeSymbol().descriptorString()).isEqualTo("()V");

        var expression5 = (InvokeInstruction) codeElements.get(4);
        assertThat(expression5.opcode()).isEqualTo(Opcode.INVOKEVIRTUAL);
        assertThat(expression5.name().stringValue()).isEqualTo("getName");
        assertThat(expression5.owner().asInternalName())
                .isEqualTo("org/oolang/test/OldSchoolFunctionProperty");
        assertThat(expression5.typeSymbol().descriptorString())
                .isEqualTo("()Ljava/lang/String;");

        var expression6 = (InvokeInstruction) codeElements.get(5);
        assertThat(expression6.opcode()).isEqualTo(Opcode.INVOKEVIRTUAL);
        assertThat(expression6.name().stringValue()).isEqualTo("println");
        assertThat(expression6.owner().asInternalName()).isEqualTo("java/io/PrintStream");
        assertThat(expression6.typeSymbol().descriptorString())
                .isEqualTo("(Ljava/lang/String;)V");

        var expression7 = (ReturnInstruction) codeElements.get(6);
        assertThat(expression7.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(expression7.typeKind()).isEqualTo(TypeKind.VOID);
    }

    @Test
    public void parseClassWithMainFunctionAndOolangFunctionPropertyAssignAndAccess() {
        var astFile = astForCode("""
                package com.example
                import org.oolang.test.OldSchoolMutableFunctionProperty
                class Example {
                static fun main(args: Array<String>) {
                val oolangInstance = new OldSchoolMutableFunctionProperty()
                oolangInstance.name = "World!"
                System.out.println("Hello, " + oolangInstance.name)
                }
                }""");
        var codeElements = verifyMainUntilStatement(astFile);
        assertThat(codeElements).hasSize(13);

        var expression1 = (NewObjectInstruction) codeElements.get(0);
        assertThat(expression1.opcode()).isEqualTo(Opcode.NEW);
        assertThat(expression1.className().asInternalName())
                .isEqualTo("org/oolang/test/OldSchoolMutableFunctionProperty");

        var expression2 = (StackInstruction) codeElements.get(1);
        assertThat(expression2.opcode()).isEqualTo(Opcode.DUP);

        var expression3 = (InvokeInstruction) codeElements.get(2);
        assertThat(expression3.opcode()).isEqualTo(Opcode.INVOKESPECIAL);
        assertThat(expression3.name().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(expression3.owner().asInternalName())
                .isEqualTo("org/oolang/test/OldSchoolMutableFunctionProperty");
        assertThat(expression3.typeSymbol().descriptorString()).isEqualTo("()V");

        var expression4 = (StoreInstruction) codeElements.get(3);
        assertThat(expression4.opcode()).isEqualTo(Opcode.ASTORE_0);
        assertThat(expression4.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var expression5 = (LoadInstruction) codeElements.get(4);
        assertThat(expression5.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(expression5.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var expression6 = (ConstantInstruction.LoadConstantInstruction) codeElements.get(5);
        assertThat(expression6.opcode()).isEqualTo(Opcode.LDC);
        assertThat(expression6.typeKind()).isEqualTo(TypeKind.REFERENCE);
        assertThat(expression6.constantValue()).isEqualTo("World!");

        var expression7 = (InvokeInstruction) codeElements.get(6);
        assertThat(expression7.opcode()).isEqualTo(Opcode.INVOKEVIRTUAL);
        assertThat(expression7.name().stringValue()).isEqualTo("setName");
        assertThat(expression7.owner().asInternalName())
                .isEqualTo("org/oolang/test/OldSchoolMutableFunctionProperty");
        assertThat(expression7.typeSymbol().descriptorString())
                .isEqualTo("(Ljava/lang/String;)V");

        var expression8 = (FieldInstruction) codeElements.get(7);
        assertThat(expression8.opcode()).isEqualTo(Opcode.GETSTATIC);
        assertThat(expression8.name().stringValue()).isEqualTo("out");
        assertThat(expression8.owner().asInternalName()).isEqualTo("java/lang/System");
        assertThat(expression8.typeSymbol().descriptorString()).isEqualTo("Ljava/io/PrintStream;");

        var expression9 = (LoadInstruction) codeElements.get(8);
        assertThat(expression9.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(expression9.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var expression10 = (InvokeInstruction) codeElements.get(9);
        assertThat(expression10.opcode()).isEqualTo(Opcode.INVOKEVIRTUAL);
        assertThat(expression10.name().stringValue()).isEqualTo("getName");
        assertThat(expression10.owner().asInternalName())
                .isEqualTo("org/oolang/test/OldSchoolMutableFunctionProperty");
        assertThat(expression10.typeSymbol().descriptorString())
                .isEqualTo("()Ljava/lang/String;");

        var expression11 = (InvokeDynamicInstruction) codeElements.get(10);
        assertThat(expression11.opcode()).isEqualTo(Opcode.INVOKEDYNAMIC);
        assertThat(expression11.name().stringValue()).isEqualTo("jvmDynamicStringConcat");
        assertThat(expression11.typeSymbol().descriptorString())
                .isEqualTo("(Ljava/lang/String;)Ljava/lang/String;");
        var invokeDynamicBootstrapMethod = expression11.bootstrapMethod();
        assertThat(invokeDynamicBootstrapMethod.methodName()).isEqualTo("makeConcatWithConstants");
        assertThat(invokeDynamicBootstrapMethod.owner().descriptorString())
                .isEqualTo("Ljava/lang/invoke/StringConcatFactory;");

        var expression12 = (InvokeInstruction) codeElements.get(11);
        assertThat(expression12.opcode()).isEqualTo(Opcode.INVOKEVIRTUAL);
        assertThat(expression12.name().stringValue()).isEqualTo("println");
        assertThat(expression12.owner().asInternalName()).isEqualTo("java/io/PrintStream");
        assertThat(expression12.typeSymbol().descriptorString())
                .isEqualTo("(Ljava/lang/String;)V");

        var expression13 = (ReturnInstruction) codeElements.get(12);
        assertThat(expression13.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(expression13.typeKind()).isEqualTo(TypeKind.VOID);
    }

    private @NonNull List<@NonNull CodeElement> verifyMainUntilStatement(AstFile astFile) {
        var classModel = compileAst(astFile);
        assertThat(classModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.FINAL
        );
        assertThat(classModel.thisClass().asInternalName()).isEqualTo("com/example/Example");
        assertThat(classModel.superclass()).hasValueSatisfying(superClass ->
                assertThat(superClass.asInternalName()).isEqualTo("java/lang/Object"));
        assertThat(classModel.interfaces()).isEmpty();
        assertThat(classModel.fields()).isEmpty();
        assertThat(classModel.methods()).hasSize(1);
        var methodModel = classModel.methods().getFirst();
        assertThat(methodModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.STATIC,
                AccessFlag.FINAL
        );
        assertThat(methodModel.methodName().stringValue()).isEqualTo("main");
        assertThat(methodModel.methodTypeSymbol().descriptorString()).isEqualTo("([Ljava/lang/String;)V");
        assertThat(methodModel.code()).isPresent();
        var methodCode = methodModel.code().get();
        return methodCode.elementList();
    }

    @Test
    public void parseClassWithMainFunctionAndStaticPropertyUsage() {
        var astFile = astForCode("""
                package com.example
                class Example {
                static val PROP = "Hello, World!"
                static fun main(args: Array<String>) {
                System.out.println(PROP)
                }
                }""");
        var classModel = compileAst(astFile);

        assertThat(classModel.fields()).hasSize(1);
        var fieldModel = classModel.fields().getFirst();
        assertThat(fieldModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.STATIC,
                AccessFlag.FINAL
        );
        assertThat(fieldModel.fieldName().stringValue()).isEqualTo("PROP");
        assertThat(fieldModel.fieldTypeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        assertThat(classModel.methods()).hasSize(1);
        var methodModel = classModel.methods().getFirst();
        var methodCode = methodModel.code().get();
        var codeElements = methodCode.elementList();
        assertThat(codeElements).hasSize(4);

        var expression1 = (FieldInstruction) codeElements.get(0);
        assertThat(expression1.opcode()).isEqualTo(Opcode.GETSTATIC);
        assertThat(expression1.name().stringValue()).isEqualTo("out");
        assertThat(expression1.owner().asInternalName()).isEqualTo("java/lang/System");
        assertThat(expression1.typeSymbol().descriptorString()).isEqualTo("Ljava/io/PrintStream;");

        var expression2 = (FieldInstruction) codeElements.get(1);
        assertThat(expression2.opcode()).isEqualTo(Opcode.GETSTATIC);
        assertThat(expression2.name().stringValue()).isEqualTo("PROP");
        assertThat(expression2.owner().asInternalName()).isEqualTo("com/example/Example");
        assertThat(expression2.typeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        var expression3 = (InvokeInstruction) codeElements.get(2);
        assertThat(expression3.opcode()).isEqualTo(Opcode.INVOKEVIRTUAL);
        assertThat(expression3.name().stringValue()).isEqualTo("println");
        assertThat(expression3.owner().asInternalName()).isEqualTo("java/io/PrintStream");
        assertThat(expression3.typeSymbol().descriptorString()).isEqualTo("(Ljava/lang/String;)V");

        var expression4 = (ReturnInstruction) codeElements.get(3);
        assertThat(expression4.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(expression4.typeKind()).isEqualTo(TypeKind.VOID);
    }

    @Test
    public void parseClassWithMainFunctionAndInstancePropertyUsage() {
        var astFile = astForCode("""
                package com.example
                class Example {
                val prop = "Hello, World!"
                static fun main(args: Array<String>) {
                System.out.println(new Example().prop)
                }
                }""");
        var classModel = compileAst(astFile);

        // default constructor is first
        var constructorMethodModel = classModel.methods().get(0);
        assertThat(constructorMethodModel.flags().flags()).containsExactly(
                AccessFlag.PUBLIC
        );
        assertThat(constructorMethodModel.methodName().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        var constructorMethodCode = constructorMethodModel.code().get();
        var constructorCodeElements = constructorMethodCode.elementList();
        assertThat(constructorCodeElements).hasSize(6);

        var constructorExpression1 = (LoadInstruction) constructorCodeElements.get(0);
        assertThat(constructorExpression1.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(constructorExpression1.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var constructorExpression2 = (ConstantInstruction.LoadConstantInstruction) constructorCodeElements.get(1);
        assertThat(constructorExpression2.opcode()).isEqualTo(Opcode.LDC);
        assertThat(constructorExpression2.typeKind()).isEqualTo(TypeKind.REFERENCE);
        assertThat(constructorExpression2.constantValue()).isEqualTo("Hello, World!");

        var constructorExpression3 = (FieldInstruction) constructorCodeElements.get(2);
        assertThat(constructorExpression3.opcode()).isEqualTo(Opcode.PUTFIELD);
        assertThat(constructorExpression3.name().stringValue()).isEqualTo("prop");
        assertThat(constructorExpression3.owner().asInternalName()).isEqualTo("com/example/Example");
        assertThat(constructorExpression3.typeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        var constructorExpression4 = (LoadInstruction) constructorCodeElements.get(3);
        assertThat(constructorExpression4.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(constructorExpression4.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var constructorExpression5 = (InvokeInstruction) constructorCodeElements.get(4);
        assertThat(constructorExpression5.opcode()).isEqualTo(Opcode.INVOKESPECIAL);
        assertThat(constructorExpression5.name().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(constructorExpression5.owner().asInternalName()).isEqualTo("java/lang/Object");
        assertThat(constructorExpression5.typeSymbol().descriptorString()).isEqualTo("()V");

        var constructorExpression6 = (ReturnInstruction) constructorCodeElements.get(5);
        assertThat(constructorExpression6.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(constructorExpression6.typeKind()).isEqualTo(TypeKind.VOID);

        assertThat(classModel.fields()).hasSize(1);
        var fieldModel = classModel.fields().getFirst();
        assertThat(fieldModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PRIVATE,
                AccessFlag.FINAL
        );
        assertThat(fieldModel.fieldName().stringValue()).isEqualTo("prop");
        assertThat(fieldModel.fieldTypeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        assertThat(classModel.methods()).hasSize(3);

        verifyMainWithPropUsageAndPropGetter(classModel);
    }

    @Test
    public void parseClassWithMainFunctionAndStaticAndInstancePropertiesUsage() {
        var astFile = astForCode("""
                package com.example
                class Example {
                private static val HELLO = "Hello, "
                val prop = HELLO + "World!"
                static fun main(args: Array<String>) {
                System.out.println(new Example().prop)
                }
                }""");
        var classModel = compileAst(astFile);

        assertThat(classModel.fields()).hasSize(2);
        var staticField = classModel.fields().getFirst();
        assertThat(staticField.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PRIVATE,
                AccessFlag.STATIC,
                AccessFlag.FINAL
        );
        assertThat(staticField.fieldName().stringValue()).isEqualTo("HELLO");
        assertThat(staticField.fieldTypeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");
        var instanceField = classModel.fields().getLast();
        assertThat(instanceField.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PRIVATE,
                AccessFlag.FINAL
        );
        assertThat(instanceField.fieldName().stringValue()).isEqualTo("prop");
        assertThat(instanceField.fieldTypeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        assertThat(classModel.methods()).hasSize(3);

        // default constructor is first
        var constructorMethodModel = classModel.methods().get(0);
        assertThat(constructorMethodModel.flags().flags()).containsExactly(
                AccessFlag.PUBLIC
        );
        assertThat(constructorMethodModel.methodName().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        var constructorMethodCode = constructorMethodModel.code().get();
        var constructorCodeElements = constructorMethodCode.elementList();
        assertThat(constructorCodeElements).hasSize(7);

        var constructorExpression1 = (LoadInstruction) constructorCodeElements.get(0);
        assertThat(constructorExpression1.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(constructorExpression1.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var constructorExpression2 = (FieldInstruction) constructorCodeElements.get(1);
        assertThat(constructorExpression2.opcode()).isEqualTo(Opcode.GETSTATIC);
        assertThat(constructorExpression2.name().stringValue()).isEqualTo("HELLO");
        assertThat(constructorExpression2.owner().asInternalName()).isEqualTo("com/example/Example");
        assertThat(constructorExpression2.typeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        var constructorExpression3 = (InvokeDynamicInstruction) constructorCodeElements.get(2);
        assertThat(constructorExpression3.opcode()).isEqualTo(Opcode.INVOKEDYNAMIC);
        assertThat(constructorExpression3.name().stringValue()).isEqualTo("jvmDynamicStringConcat");
        assertThat(constructorExpression3.typeSymbol().descriptorString())
                .isEqualTo("(Ljava/lang/String;)Ljava/lang/String;");
        var invokeDynamicBootstrapMethod = constructorExpression3.bootstrapMethod();
        assertThat(invokeDynamicBootstrapMethod.methodName()).isEqualTo("makeConcatWithConstants");
        assertThat(invokeDynamicBootstrapMethod.owner().descriptorString())
                .isEqualTo("Ljava/lang/invoke/StringConcatFactory;");

        var constructorExpression4 = (FieldInstruction) constructorCodeElements.get(3);
        assertThat(constructorExpression4.opcode()).isEqualTo(Opcode.PUTFIELD);
        assertThat(constructorExpression4.name().stringValue()).isEqualTo("prop");
        assertThat(constructorExpression4.owner().asInternalName()).isEqualTo("com/example/Example");
        assertThat(constructorExpression4.typeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        var constructorExpression5 = (LoadInstruction) constructorCodeElements.get(4);
        assertThat(constructorExpression5.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(constructorExpression5.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var constructorExpression6 = (InvokeInstruction) constructorCodeElements.get(5);
        assertThat(constructorExpression6.opcode()).isEqualTo(Opcode.INVOKESPECIAL);
        assertThat(constructorExpression6.name().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(constructorExpression6.owner().asInternalName()).isEqualTo("java/lang/Object");
        assertThat(constructorExpression6.typeSymbol().descriptorString()).isEqualTo("()V");

        var constructorExpression7 = (ReturnInstruction) constructorCodeElements.get(6);
        assertThat(constructorExpression7.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(constructorExpression7.typeKind()).isEqualTo(TypeKind.VOID);

        verifyMainWithPropUsageAndPropGetter(classModel);
    }

    private void verifyMainWithPropUsageAndPropGetter(ClassModel classModel) {
        verifyMainWithPropUsage(classModel);

        var methodModel = classModel.methods().get(1);
        assertThat(methodModel.attributes()).hasSize(2);
        assertThat(methodModel.attributes().getFirst()).isInstanceOf(OolangPropCustomAttribute.class);
        var methodCode = methodModel.code().get();
        var codeElements = methodCode.elementList();
        assertThat(codeElements).hasSize(3);

        var expression1 = (LoadInstruction) codeElements.get(0);
        assertThat(expression1.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(expression1.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var expression2 = (FieldInstruction) codeElements.get(1);
        assertThat(expression2.opcode()).isEqualTo(Opcode.GETFIELD);
        assertThat(expression2.name().stringValue()).isEqualTo("prop");
        assertThat(expression2.owner().asInternalName()).isEqualTo("com/example/Example");
        assertThat(expression2.typeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        var expression3 = (ReturnInstruction) codeElements.get(2);
        assertThat(expression3.opcode()).isEqualTo(Opcode.ARETURN);
        assertThat(expression3.typeKind()).isEqualTo(TypeKind.REFERENCE);
    }

    private void verifyMainWithPropUsage(ClassModel classModel) {
        var methodModel = classModel.methods().get(2);
        var methodCode = methodModel.code().get();
        var codeElements = methodCode.elementList();
        assertThat(codeElements).hasSize(7);

        var expression1 = (FieldInstruction) codeElements.get(0);
        assertThat(expression1.opcode()).isEqualTo(Opcode.GETSTATIC);
        assertThat(expression1.name().stringValue()).isEqualTo("out");
        assertThat(expression1.owner().asInternalName()).isEqualTo("java/lang/System");
        assertThat(expression1.typeSymbol().descriptorString()).isEqualTo("Ljava/io/PrintStream;");

        var expression2 = (NewObjectInstruction) codeElements.get(1);
        assertThat(expression2.opcode()).isEqualTo(Opcode.NEW);
        assertThat(expression2.className().asInternalName()).isEqualTo("com/example/Example");

        var expression3 = (StackInstruction) codeElements.get(2);
        assertThat(expression3.opcode()).isEqualTo(Opcode.DUP);

        var expression4 = (InvokeInstruction) codeElements.get(3);
        assertThat(expression4.opcode()).isEqualTo(Opcode.INVOKESPECIAL);
        assertThat(expression4.name().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(expression4.owner().asInternalName()).isEqualTo("com/example/Example");
        assertThat(expression4.typeSymbol().descriptorString()).isEqualTo("()V");

        var expression5 = (FieldInstruction) codeElements.get(4);
        assertThat(expression5.opcode()).isEqualTo(Opcode.GETFIELD);
        assertThat(expression5.name().stringValue()).isEqualTo("prop");
        assertThat(expression5.owner().asInternalName()).isEqualTo("com/example/Example");
        assertThat(expression5.typeSymbol().descriptorString()).isEqualTo("Ljava/lang/String;");

        var expression6 = (InvokeInstruction) codeElements.get(5);
        assertThat(expression6.opcode()).isEqualTo(Opcode.INVOKEVIRTUAL);
        assertThat(expression6.name().stringValue()).isEqualTo("println");
        assertThat(expression6.owner().asInternalName()).isEqualTo("java/io/PrintStream");
        assertThat(expression6.typeSymbol().descriptorString()).isEqualTo("(Ljava/lang/String;)V");

        var expression7 = (ReturnInstruction) codeElements.get(6);
        assertThat(expression7.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(expression7.typeKind()).isEqualTo(TypeKind.VOID);
    }

    @Test
    public void parseClassWithPrimaryConstructor() {
        var astFile = astForCode("""
                package com.example
                class OolangPrimaryConstructor(val hello: String, val world: String)""");
        var classModel = compileAst(astFile);

        assertThat(classModel.thisClass().asInternalName()).isEqualTo("com/example/OolangPrimaryConstructor");
        assertThat(classModel.fields()).hasSize(2);
        assertThat(classModel.fields().get(0).fieldName().stringValue()).isEqualTo("hello");
        assertThat(classModel.fields().get(0).fieldTypeSymbol().descriptorString())
                .isEqualTo("Ljava/lang/String;");
        assertThat(classModel.fields().get(1).fieldName().stringValue()).isEqualTo("world");
        assertThat(classModel.fields().get(1).fieldTypeSymbol().descriptorString())
                .isEqualTo("Ljava/lang/String;");
        assertThat(classModel.methods()).hasSize(3);

        var constructorMethodModel = classModel.methods().getFirst();
        assertThat(constructorMethodModel.flags().flags()).containsExactly(AccessFlag.PUBLIC);
        assertThat(constructorMethodModel.methodName().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(constructorMethodModel.methodTypeSymbol().descriptorString())
                .isEqualTo("(Ljava/lang/String;Ljava/lang/String;)V");
        var constructorCodeElements = constructorMethodModel.code().orElseThrow().elementList();
        assertThat(constructorCodeElements).hasSize(9);
        assertThat(((LoadInstruction) constructorCodeElements.get(1)).opcode()).isEqualTo(Opcode.ALOAD_1);
        assertThat(((LoadInstruction) constructorCodeElements.get(4)).opcode()).isEqualTo(Opcode.ALOAD_2);

        var fooGetterModel = classModel.methods().get(1);
        assertThat(fooGetterModel.methodName().stringValue()).isEqualTo("hello");
        assertThat(fooGetterModel.methodTypeSymbol().descriptorString()).isEqualTo("()Ljava/lang/String;");

        var barGetterModel = classModel.methods().get(2);
        assertThat(barGetterModel.methodName().stringValue()).isEqualTo("world");
        assertThat(barGetterModel.methodTypeSymbol().descriptorString()).isEqualTo("()Ljava/lang/String;");
    }

    @Test
    public void parseAbstractClassWithPrimaryConstructor() {
        var astFile = astForCode("""
                package com.example
                abstract class OolangAbstractClass(protected val answer: Int)""");
        var classModel = compileAst(astFile);
        assertThat(classModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.ABSTRACT
        );
        assertThat(classModel.thisClass().asInternalName()).isEqualTo("com/example/OolangAbstractClass");
        assertThat(classModel.fields()).hasSize(1);
        var answerField = classModel.fields().getFirst();
        assertThat(answerField.fieldName().stringValue()).isEqualTo("answer");
        assertThat(answerField.fieldTypeSymbol().descriptorString()).isEqualTo("I");
        assertThat(answerField.flags().has(AccessFlag.PRIVATE)).isTrue();

        assertThat(classModel.methods()).hasSize(2);

        var constructorMethodModel = classModel.methods().getFirst();
        assertThat(constructorMethodModel.flags().flags()).containsExactly(AccessFlag.PUBLIC);
        assertThat(constructorMethodModel.methodName().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(constructorMethodModel.methodTypeSymbol().descriptorString())
                .isEqualTo("(I)V");
        var constructorCodeElements = constructorMethodModel.code().orElseThrow().elementList();
        assertThat(constructorCodeElements).hasSize(6);

        var constructorExpression1 = (LoadInstruction) constructorCodeElements.get(0);
        assertThat(constructorExpression1.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(constructorExpression1.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var constructorExpression2 = (LoadInstruction) constructorCodeElements.get(1);
        assertThat(constructorExpression2.opcode()).isEqualTo(Opcode.ILOAD_1);
        assertThat(constructorExpression2.typeKind()).isEqualTo(TypeKind.INT);

        var constructorExpression3 = (FieldInstruction) constructorCodeElements.get(2);
        assertThat(constructorExpression3.opcode()).isEqualTo(Opcode.PUTFIELD);
        assertThat(constructorExpression3.name().stringValue()).isEqualTo("answer");
        assertThat(constructorExpression3.owner().asInternalName())
                .isEqualTo("com/example/OolangAbstractClass");
        assertThat(constructorExpression3.typeSymbol().descriptorString()).isEqualTo("I");

        var constructorExpression4 = (LoadInstruction) constructorCodeElements.get(3);
        assertThat(constructorExpression4.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(constructorExpression4.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var constructorExpression5 = (InvokeInstruction) constructorCodeElements.get(4);
        assertThat(constructorExpression5.opcode()).isEqualTo(Opcode.INVOKESPECIAL);
        assertThat(constructorExpression5.name().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(constructorExpression5.owner().asInternalName()).isEqualTo("java/lang/Object");
        assertThat(constructorExpression5.typeSymbol().descriptorString()).isEqualTo("()V");

        var constructorExpression6 = (ReturnInstruction) constructorCodeElements.get(5);
        assertThat(constructorExpression6.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(constructorExpression6.typeKind()).isEqualTo(TypeKind.VOID);

        var getterModel = classModel.methods().get(1);
        assertThat(getterModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PROTECTED,
                AccessFlag.FINAL
        );
        assertThat(getterModel.methodName().stringValue()).isEqualTo("answer");
        assertThat(getterModel.methodTypeSymbol().descriptorString()).isEqualTo("()I");
        var getterMethodCode = getterModel.code().get();
        var getterCodeElements = getterMethodCode.elementList();
        assertThat(getterCodeElements).hasSize(3);

        var getterExpression1 = (LoadInstruction) getterCodeElements.get(0);
        assertThat(getterExpression1.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(getterExpression1.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var getterExpression2 = (FieldInstruction) getterCodeElements.get(1);
        assertThat(getterExpression2.opcode()).isEqualTo(Opcode.GETFIELD);
        assertThat(getterExpression2.name().stringValue()).isEqualTo("answer");
        assertThat(getterExpression2.owner().asInternalName()).isEqualTo("com/example/OolangAbstractClass");
        assertThat(getterExpression2.typeSymbol().descriptorString()).isEqualTo("I");

        var getterExpression3 = (ReturnInstruction) getterCodeElements.get(2);
        assertThat(getterExpression3.opcode()).isEqualTo(Opcode.IRETURN);
        assertThat(getterExpression3.typeKind()).isEqualTo(TypeKind.INT);
    }

    @Test
    public void parseClassThatExtends() {
        var astFile = astForCode("""
                package com.example
                class Example : OolangAbstractClass(42) {
                  static fun main(args: Array<String>) {
                    System.out.println(new Example().answer)
                  }
                }""");
        var classModel = compileAst(astFile);
        assertThat(classModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.FINAL
        );
        assertThat(classModel.thisClass().asInternalName()).isEqualTo("com/example/Example");
        assertThat(classModel.superclass()).hasValueSatisfying(superClass ->
                assertThat(superClass.asInternalName()).isEqualTo("com/example/OolangAbstractClass"));
        assertThat(classModel.interfaces()).isEmpty();
        assertThat(classModel.fields()).isEmpty();
        assertThat(classModel.methods()).hasSize(2);

        var constructorMethodModel = classModel.methods().getFirst();
        assertThat(constructorMethodModel.flags().flags()).containsExactly(AccessFlag.PUBLIC);
        assertThat(constructorMethodModel.methodName().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(constructorMethodModel.methodTypeSymbol().descriptorString())
                .isEqualTo("()V");
        var constructorCodeElements = constructorMethodModel.code().orElseThrow().elementList();
        assertThat(constructorCodeElements).hasSize(4);

        var constructorExpression1 = (LoadInstruction) constructorCodeElements.get(0);
        assertThat(constructorExpression1.opcode()).isEqualTo(Opcode.ALOAD_0);
        assertThat(constructorExpression1.typeKind()).isEqualTo(TypeKind.REFERENCE);

        var constructorExpression2 = (ConstantInstruction.ArgumentConstantInstruction) constructorCodeElements.get(1);
        assertThat(constructorExpression2.opcode()).isEqualTo(Opcode.BIPUSH);
        assertThat(constructorExpression2.typeKind()).isEqualTo(TypeKind.INT);
        assertThat(constructorExpression2.constantValue()).isEqualTo(42);

        var constructorExpression5 = (InvokeInstruction) constructorCodeElements.get(2);
        assertThat(constructorExpression5.opcode()).isEqualTo(Opcode.INVOKESPECIAL);
        assertThat(constructorExpression5.name().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(constructorExpression5.owner().asInternalName())
                .isEqualTo("com/example/OolangAbstractClass");
        assertThat(constructorExpression5.typeSymbol().descriptorString()).isEqualTo("(I)V");

        var constructorExpression6 = (ReturnInstruction) constructorCodeElements.get(3);
        assertThat(constructorExpression6.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(constructorExpression6.typeKind()).isEqualTo(TypeKind.VOID);

        var mainMethodModel = classModel.methods().getLast();
        assertThat(mainMethodModel.flags().flags()).containsExactlyInAnyOrder(
                AccessFlag.PUBLIC,
                AccessFlag.STATIC,
                AccessFlag.FINAL
        );
        assertThat(mainMethodModel.methodName().stringValue()).isEqualTo("main");
        assertThat(mainMethodModel.methodTypeSymbol().descriptorString()).isEqualTo("([Ljava/lang/String;)V");
        assertThat(mainMethodModel.code()).isPresent();
        var methodCode = mainMethodModel.code().get();
        var codeElements = methodCode.elementList();
        assertThat(codeElements).hasSize(7);

        var expression1 = (FieldInstruction) codeElements.get(0);
        assertThat(expression1.opcode()).isEqualTo(Opcode.GETSTATIC);
        assertThat(expression1.name().stringValue()).isEqualTo("out");
        assertThat(expression1.owner().asInternalName()).isEqualTo("java/lang/System");
        assertThat(expression1.typeSymbol().descriptorString()).isEqualTo("Ljava/io/PrintStream;");

        var expression2 = (NewObjectInstruction) codeElements.get(1);
        assertThat(expression2.opcode()).isEqualTo(Opcode.NEW);
        assertThat(expression2.className().asInternalName())
                .isEqualTo("com/example/Example");

        var expression3 = (StackInstruction) codeElements.get(2);
        assertThat(expression3.opcode()).isEqualTo(Opcode.DUP);

        var expression4 = (InvokeInstruction) codeElements.get(3);
        assertThat(expression4.opcode()).isEqualTo(Opcode.INVOKESPECIAL);
        assertThat(expression4.name().stringValue()).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(expression4.owner().asInternalName()).isEqualTo("com/example/Example");
        assertThat(expression4.typeSymbol().descriptorString()).isEqualTo("()V");

        var expression5 = (InvokeInstruction) codeElements.get(4);
        assertThat(expression5.opcode()).isEqualTo(Opcode.INVOKESPECIAL);
        assertThat(expression5.name().stringValue()).isEqualTo("answer");
        assertThat(expression5.owner().asInternalName())
                .isEqualTo("com/example/OolangAbstractClass");
        assertThat(expression5.typeSymbol().descriptorString())
                .isEqualTo("()I");

        var expression6 = (InvokeInstruction) codeElements.get(5);
        assertThat(expression6.opcode()).isEqualTo(Opcode.INVOKEVIRTUAL);
        assertThat(expression6.name().stringValue()).isEqualTo("println");
        assertThat(expression6.owner().asInternalName()).isEqualTo("java/io/PrintStream");
        assertThat(expression6.typeSymbol().descriptorString()).isEqualTo("(I)V");

        var expression7 = (ReturnInstruction) codeElements.get(6);
        assertThat(expression7.opcode()).isEqualTo(Opcode.RETURN);
        assertThat(expression7.typeKind()).isEqualTo(TypeKind.VOID);
    }

    @Test // nothing new here, just to verify the generated class works
    public void parseClassWithPrimaryConstructorCall() {
        var astFile = astForCode("""
                package com.example
                class Example {
                static fun main(args: Array<String>) {
                val oolangInstance = new OolangPrimaryConstructor("Hello, ", "World!")
                System.out.println(oolangInstance.hello + oolangInstance.world)
                }
                }""");
        compileAst(astFile);
    }

    private @NonNull ClassModel compileAst(AstFile ast) {
        assertThat(ast.rootElements).hasSize(1);
        var classPath = OolangCompiler.compile(ast.packageHeader, ast.imports, ast.rootElements.getFirst(), tempDir);
        System.out.println("breakpoint here, then execute with");
        System.out.println("java -cp " + classPath.getParent().getParent().getParent() + " com.example.Example");

        var options = ClassFile.AttributeMapperOption.of(utf8Entry ->
                utf8Entry.equalsString(OolangPropCustomAttribute.NAME)
                        ? OolangPropCustomAttribute.MAPPER
                        : null
        );

        var classFile = ClassFile.of(options);
        try {
            final var classModel = classFile.parse(classPath);
            assertThat(classModel.minorVersion()).isEqualTo(0);
            assertThat(classModel.majorVersion()).isEqualTo(71);
            var sourceDebugExtensionAttribute = classModel.findAttribute(Attributes.sourceDebugExtension());
            assertThat(sourceDebugExtensionAttribute).isPresent()
                    .hasValueSatisfying(sdea ->
                            assertThat(sdea.contents()).isEqualTo(OOLANG_COMPILER_METADATA));
            printBytecode(classModel);
            return classModel;
        } catch (IOException e) {
            fail(e);
            return null;
        }
    }

    private void printBytecode(ClassModel model) {
        // 2. Print high-level class metadata
        System.out.println("Class Name: " + model.thisClass().asSymbol().displayName());
        System.out.println("Superclass: " + model.superclass().map(s -> s.asSymbol().displayName()).orElse("None"));

        System.out.println("\n--- Fields ---");
        model.fields().forEach(field ->
                System.out.println(" Field: " + field.fieldName().stringValue() + " (" + field.fieldType().stringValue() + ")")
        );

        System.out.println("\n--- Methods ---");
        model.methods().forEach(method -> {
            System.out.println(" Method: " + method.methodName().stringValue() + method.methodType().stringValue());

            // Look for the Code attribute containing the bytecode
            method.code().ifPresent(codeModel -> {
                // Loop through every single element/instruction in the bytecode block
                for (var element : codeModel) {
                    System.out.println("  " + element);
                }
            });
        });
    }

    private static AstFile astForCode(String code) {
        var parser = new OolangParser(new CommonTokenStream(new OolangLexer(CharStreams.fromString(code))));
        var oolangFile = parser.oolangFile();
        var visitor = new OolangAstVisitor();
        var astFile = visitor.visitOolangFile(oolangFile);
        new OolangSemanticAnalyzer(astFile).semanticAnalysis();
        return astFile;
    }
}
