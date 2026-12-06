/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package oo.parser;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import org.oolang.ast.*;
import org.oolang.ast.element.ClassBody;
import org.oolang.ast.element.RealElement;
import org.oolang.ast.expression.ConstantExpression;
import org.oolang.ast.expression.RealExpression;
import org.oolang.ast.statement.CodeBlock;
import org.oolang.ast.statement.ConstructorCodeBlock;
import org.oolang.ast.statement.RealStatement;
import org.oolang.parser.OolangAstVisitor;
import org.oolang.parser.generated.OolangLexer;
import org.oolang.parser.generated.OolangParser;

import java.lang.constant.ConstantDescs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.oolang.ast.element.RealElement.ElementType.*;
import static org.oolang.ast.expression.RealExpression.ExpressionType.*;

public class OolangAstVisitorTest {
    @Test
    public void parseSimplestClass() {
        var astFile = astForCode("""
                package com.example
                class Example""");
        verifyPackage(astFile);
        var imports = astFile.imports;
        assertThat(imports).isEmpty();
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.modifiers).isEmpty();
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        print(astFile);
    }

    @Test
    public void parseFinalClass() {
        var astFile = astForCode("""
                package com.example
                final class Example""");
        verifyPackage(astFile);
        var imports = astFile.imports;
        assertThat(imports).isEmpty();
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.modifiers).extracting("modifier")
                .containsExactly("final");
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        print(astFile);
    }

    @Test
    public void parseAbstractClass() {
        var astFile = astForCode("""
                package com.example
                abstract class Example""");
        verifyPackage(astFile);
        var imports = astFile.imports;
        assertThat(imports).isEmpty();
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.modifiers).extracting("modifier")
                .containsExactly("abstract");
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        print(astFile);
    }

    @Test
    public void parseOpenClass() {
        var astFile = astForCode("""
                package com.example
                open class Example""");
        verifyPackage(astFile);
        var imports = astFile.imports;
        assertThat(imports).isEmpty();
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.modifiers).extracting("modifier")
                .containsExactly("open");
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        print(astFile);
    }

    @Test
    public void parseClassWithEmptyBody() {
        var astFile = astForCode("""
                package com.example
                class Example {}""");
        verifyPackage(astFile);
        verifyUntilClassBody(astFile);
        print(astFile);
    }

    @Test
    public void parseAnnotatedClassWithImport() {
        var astFile = astForCode("""
                package com.example
                import jakarta.enterprise.inject.Default
                @Default
                class Example""");
        verifyPackage(astFile);
        assertThat(astFile.imports).hasSize(1);
        assertThat(astFile.imports.getFirst().description())
                .isEqualTo("Import(jakarta.enterprise.inject.Default)");
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.annotations).hasSize(1);
        var annotation = root.annotations.getFirst();
        assertThat(annotation.description()).isEqualTo("Annotation(Default)");
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        print(astFile);
    }

    @Test
    public void parseEnumClass() {
        var astFile = astForCode("""
                package com.example
                enum class Example""");
        verifyPackage(astFile);
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.modifiers).extracting("modifier")
                .containsExactly("enum");
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        print(astFile);
    }

    @Test
    public void parsePublicEnumClass() {
        var astFile = astForCode("""
                package com.example
                public enum class Example""");
        verifyPackage(astFile);
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.modifiers).extracting("modifier")
                .containsExactly("public", "enum");
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        print(astFile);
    }

    @Test
    public void parseClassThatImplements() {
        var astFile = astForCode("""
                package com.example
                import java.io.Serializable
                class Example : Serializable""");
        verifyPackage(astFile);
        assertThat(astFile.imports).hasSize(1);
        assertThat(astFile.imports.getFirst().description())
                .isEqualTo("Import(java.io.Serializable)");
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        assertThat(root.children).hasSize(2);
        var ancestor = (RealAstType) root.children.getFirst();
        assertThat(ancestor.identifier).isNotNull();
        assertThat(((Identifier.SimpleIdentifier) ancestor.identifier).identifier).isEqualTo("Serializable");
        assertThat(ancestor.content()).isEmpty();
        assertThat(root.children.getLast()).isInstanceOf(ClassBody.class);
        print(astFile);
    }

    @Test
    public void parseClassThatExtends() {
        var astFile = astForCode("""
                package com.example
                class Example : OolangAbstractClass2(42)""");
        verifyPackage(astFile);
        assertThat(astFile.imports).isEmpty();
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        assertThat(root.children).hasSize(2);
        var supercallChainable = (RealExpression) root.children.getFirst();
        assertThat(supercallChainable.description()).isEqualTo("Expression(chainable)");
        assertThat(supercallChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(supercallChainable.content()).hasSize(1);
        var superCall = (RealExpression) supercallChainable.content().getFirst();
        assertThat(superCall.description()).isEqualTo("Expression(super_or_this <init>)");
        assertThat(superCall.expressionType).isEqualTo(SUPER_OR_THIS);
        assertThat(superCall.content()).hasSize(1);
        var funCallParam = (RealExpression) superCall.content().getFirst();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.description()).isEqualTo("Expression(fun_call_parameter)");
        assertThat(funCallParam.content()).hasSize(1);
        var funCallParamInt = (ConstantExpression) funCallParam.content().getFirst();
        assertThat(funCallParamInt.description()).isEqualTo("ConstantExpression(42)");
        assertThat(root.children.getLast()).isInstanceOf(ClassBody.class);
        print(astFile);
    }

    @Test
    public void parseClassWithPrimaryConstructor() {
        var astFile = astForCode("""
                package com.example
                class Example(val foo: String)""");
        verifyPackage(astFile);
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        assertThat(root.children).hasSize(1);
        var classBody = (ClassBody) root.children.getFirst();
        assertThat(classBody.children).hasSize(1);
        var constructor = classBody.children.getFirst();
        assertThat(constructor.elementType).isEqualTo(PRIMARY_CONSTRUCTOR);
        assertThat(constructor.identifier).isNotNull();
        assertThat(constructor.identifier.identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(constructor.children).hasSize(2);
        var constructorParam = (RealElement) constructor.children.getFirst();
        assertThat(constructorParam.elementType).isEqualTo(VAL);
        assertThat(constructorParam.description()).isEqualTo("Element(val foo:String)");
        assertThat(constructor.children.getLast()).isInstanceOf(ConstructorCodeBlock.class);
        print(astFile);
    }

    @Test
    public void parseClassWithUseSiteAnnotatedConstructor() {
        var astFile = astForCode("""
                package com.example
                class Example(@get:JsonIgnore val foo: String)""");
        verifyPackage(astFile);
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        assertThat(root.children).hasSize(1);
        var classBody = (ClassBody) root.children.getFirst();
        assertThat(classBody.children).hasSize(1);
        var constructor = classBody.children.getFirst();
        assertThat(constructor.children).hasSize(2);
        var constructorParam = (RealElement) constructor.children.getFirst();
        assertThat(constructorParam.annotations).hasSize(1);
        var annotation = constructorParam.annotations.getFirst();
        assertThat(annotation.description()).isEqualTo("Annotation(get:JsonIgnore)");
        assertThat(constructor.children.getLast()).isInstanceOf(ConstructorCodeBlock.class);
        print(astFile);
    }

    @Test
    public void parseUseSiteMultipleAnnotatedClass() {
        var astFile = astForCode("""
                package com.example
                class Example(@set:[Inject VisibleForTesting] var foo: String)""");
        verifyPackage(astFile);
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        assertThat(root.children).hasSize(1);
        var classBody = (ClassBody) root.children.getFirst();
        assertThat(classBody.children).hasSize(1);
        var constructor = classBody.children.getFirst();
        assertThat(constructor.children).hasSize(2);
        var constructorParam = (RealElement) constructor.children.getFirst();
        assertThat(constructorParam.annotations).hasSize(2);
        // Inject
        var annotation = constructorParam.annotations.getFirst();
        assertThat(annotation.description()).isEqualTo("Annotation(set:Inject)");
        // VisibleForTesting
        annotation = constructorParam.annotations.getLast();
        assertThat(annotation.description()).isEqualTo("Annotation(set:VisibleForTesting)");
        print(astFile);
    }

    @Test
    public void parseInnerClassWithEmptyBody() {
        var astFile = astForCode("""
                package com.example
                class Example {
                class Inner
                }""");
        verifyPackage(astFile);
        var root = verifyUntilClassBody(astFile);
        var classBody = (ClassBody) root.children.getFirst();
        assertThat(classBody.content()).hasSize(1);
        var innerClass = (RealElement) classBody.content().getFirst();
        assertThat(innerClass.elementType).isEqualTo(CLASS);
        assertThat(innerClass.modifiers).isEmpty();
        assertThat(innerClass.identifier).isNotNull();
        assertThat(innerClass.identifier.identifier).isEqualTo("Inner");
        assertThat(innerClass.type).isNull();
        assertThat(innerClass.children).hasSize(1);
        assertThat(innerClass.children.getLast()).isInstanceOf(ClassBody.class);
        print(astFile);
    }

    @Test
    public void parseClassWithValProperty() {
        var astFile = astForCode("""
                package com.example
                class Example {
                val foo: String
                }""");
        verifyPackage(astFile);
        var root = verifyUntilClassBody(astFile);
        var classBody = (ClassBody) root.children.getFirst();
        assertThat(classBody.content()).hasSize(1);
        var property = (RealElement) classBody.content().getFirst();
        assertThat(property.elementType).isEqualTo(VAL);
        assertThat(property.modifiers).isEmpty();
        assertThat(property.identifier).isNotNull();
        assertThat(property.identifier.identifier).isEqualTo("foo");
        assertThat(property.type).isNotNull();
        assertThat(property.type.description()).isEqualTo("Type(String)");
        assertThat(property.children).isEmpty();
        print(astFile);
    }

    @Test
    public void parseClassWithVarProperty() {
        var astFile = astForCode("""
                package com.example
                class Example {
                var foo: String
                }""");
        verifyPackage(astFile);
        var root = verifyUntilClassBody(astFile);
        var classBody = (ClassBody) root.children.getFirst();
        assertThat(classBody.content()).hasSize(1);
        var property = (RealElement) classBody.content().getFirst();
        assertThat(property.elementType).isEqualTo(VAR);
        assertThat(property.modifiers).isEmpty();
        assertThat(property.identifier).isNotNull();
        assertThat(property.identifier.identifier).isEqualTo("foo");
        assertThat(property.type).isNotNull();
        assertThat(property.type.description()).isEqualTo("Type(String)");
        assertThat(property.children).isEmpty();
        print(astFile);
    }

    @Test
    public void parseInheritedClassWithOverriddenProperty() {
        var astFile = astForCode("""
                package com.example
                import java.security.Principal
                class Example : Principal {
                val name: String
                override fun getName() = "name"
                }""");
        verifyPackage(astFile);
        assertThat(astFile.imports).hasSize(1);
        assertThat(astFile.imports.getFirst().description()).isEqualTo("Import(java.security.Principal)");
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.modifiers).isEmpty();
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        assertThat(root.children).hasSize(2);
        var ancestor = (RealAstType) root.children.getFirst();
        assertThat(ancestor.identifier).isNotNull();
        assertThat(((Identifier.SimpleIdentifier) ancestor.identifier).identifier).isEqualTo("Principal");
        assertThat(ancestor.content()).isEmpty();
        var classBody = (ClassBody) root.children.getLast();

        assertThat(classBody.content()).hasSize(2);

        var property = (RealElement) classBody.content().getFirst();
        assertThat(property.elementType).isEqualTo(VAL);
        assertThat(property.identifier).isNotNull();
        assertThat(property.identifier.identifier).isEqualTo("name");
        assertThat(property.type).isNotNull();
        assertThat(property.type.description()).isEqualTo("Type(String)");
        assertThat(property.children).isEmpty();

        var funDeclaration = (RealElement) classBody.content().getLast();
        assertThat(funDeclaration.elementType).isEqualTo(FUN);
        assertThat(funDeclaration.identifier).isNotNull();
        assertThat(funDeclaration.identifier.identifier).isEqualTo("getName");
        assertThat(funDeclaration.modifiers).hasSize(1);
        assertThat(funDeclaration.modifiers).extracting("modifier")
                .containsExactly("override");
        assertThat(funDeclaration.type).isNull();
        assertThat(funDeclaration.children).hasSize(1);
        assertThat(funDeclaration.children.getFirst()).isInstanceOf(ConstantExpression.class);

        print(astFile);
    }

    @Test
    public void parseClassWithSimplestFunction() {
        var astFile = astForCode("""
                package com.example
                class Example {
                fun foo() {}
                }""");
        verifyPackage(astFile);
        var root = verifyUntilClassBody(astFile);
        var classBody = (ClassBody) root.children.getFirst();
        assertThat(classBody.content()).hasSize(1);
        var funDeclaration = (RealElement) classBody.content().getFirst();
        assertThat(funDeclaration.elementType).isEqualTo(FUN);
        assertThat(funDeclaration.identifier).isNotNull();
        assertThat(funDeclaration.identifier.identifier).isEqualTo("foo");
        assertThat(funDeclaration.type).isNull();
        assertThat(funDeclaration.children).hasSize(1);
        assertThat(funDeclaration.children.getFirst()).isInstanceOf(CodeBlock.class);
        print(astFile);
    }

    @Test
    public void parseClassWithAnnotatedFunction() {
        var astFile = astForCode("""
                package com.example
                class Example {
                @Test
                fun foo() {}
                }""");
        verifyPackage(astFile);
        var root = verifyUntilClassBody(astFile);
        var classBody = (ClassBody) root.children.getFirst();
        assertThat(classBody.content()).hasSize(1);
        var funDeclaration = (RealElement) classBody.content().getFirst();
        assertThat(funDeclaration.elementType).isEqualTo(FUN);
        assertThat(funDeclaration.identifier).isNotNull();
        assertThat(funDeclaration.identifier.identifier).isEqualTo("foo");
        assertThat(funDeclaration.type).isNull();
        assertThat(funDeclaration.annotations).hasSize(1);
        var annotation = funDeclaration.annotations.getFirst();
        assertThat(annotation.description()).isEqualTo("Annotation(Test)");
        assertThat(funDeclaration.children.getFirst()).isInstanceOf(CodeBlock.class);
        print(astFile);
    }

    @Test
    public void parseClassWithFunctionWithParameter() {
        var astFile = astForCode("""
                package com.example
                class Example {
                fun foo(bar: String) {}
                }""");
        verifyPackage(astFile);
        var root = verifyUntilClassBody(astFile);
        var classBody = (ClassBody) root.children.getFirst();
        assertThat(classBody.content()).hasSize(1);
        var funDeclaration = (RealElement) classBody.content().getFirst();
        assertThat(funDeclaration.description()).isEqualTo("Element(fun foo)");
        assertThat(funDeclaration.elementType).isEqualTo(FUN);
        assertThat(funDeclaration.identifier).isNotNull();
        assertThat(funDeclaration.identifier.identifier).isEqualTo("foo");
        assertThat(funDeclaration.type).isNull();
        assertThat(funDeclaration.children).hasSize(2);
        var funParam = (RealElement) funDeclaration.children.getFirst();
        assertThat(funParam.elementType).isEqualTo(PARAMETER);
        assertThat(funParam.description()).isEqualTo("Element(parameter bar:String)");
        assertThat(funDeclaration.children.getLast()).isInstanceOf(CodeBlock.class);
        print(astFile);
    }

    @Test
    public void parseClassWithMainFunction() {
        var astFile = astForCode("""
                package com.example
                class Example {
                static fun main(args: Array<String>) {
                System.out.println("Hello, World!")
                }
                }""");
        var mainCodeBlock = verifyMainUntilCodeBlock(astFile);
        assertThat(mainCodeBlock.statements).hasSize(1);

        var statement = mainCodeBlock.statements.getFirst();
        assertThat(statement.description()).isEqualTo("Statement(expression)");
        assertThat(statement.content()).hasSize(1);
        var chainable = (RealExpression) statement.children.getFirst();
        assertThat(chainable.description()).isEqualTo("Expression(chainable)");
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.content()).hasSize(1);
        var funCall = (RealExpression) chainable.content().getFirst();
        assertThat(funCall.description()).isEqualTo("Expression(fun_call System.out.println)");
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.parent).isEqualTo(chainable);
        assertThat(funCall.content()).hasSize(1);
        var funCallParam = (RealExpression) funCall.content().getFirst();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.description()).isEqualTo("Expression(fun_call_parameter)");
        assertThat(funCallParam.content()).hasSize(1);
        var funCallParamString = (ConstantExpression) funCallParam.content().getFirst();
        assertThat(funCallParamString.description()).isEqualTo("ConstantExpression(\"Hello, World!\")");
        print(astFile);
    }

    private @NonNull CodeBlock verifyMainUntilCodeBlock(AstFile astFile) {
        verifyPackage(astFile);
        var root = verifyUntilClassBody(astFile);
        var classBody = (ClassBody) root.children.getLast();
        var funDeclaration = (RealElement) classBody.content().getLast();
        assertThat(funDeclaration.description()).isEqualTo("Element(fun main)");
        assertThat(funDeclaration.elementType).isEqualTo(FUN);
        assertThat(funDeclaration.identifier).isNotNull();
        assertThat(funDeclaration.identifier.identifier).isEqualTo("main");
        assertThat(funDeclaration.type).isNull();
        assertThat(funDeclaration.modifiers).extracting("modifier")
                .containsExactly("static");
        assertThat(funDeclaration.children).hasSize(2);
        var funParam = (RealElement) funDeclaration.children.getFirst();
        assertThat(funParam.elementType).isEqualTo(PARAMETER);
        assertThat(funParam.description()).isEqualTo("Element(parameter args:Array<String>)");
        assertThat(funDeclaration.children.getLast()).isInstanceOf(CodeBlock.class);
        return (CodeBlock) funDeclaration.children.getLast();
    }

    @Test
    public void parseClassWithMainFunctionAndLocalVariable() {
        var astFile = astForCode("""
                package com.example
                class Example {
                static fun main(args: Array<String>) {
                val name = "World!"
                System.out.println("Hello, " + name)
                }
                }""");
        var mainCodeBlock = verifyMainUntilCodeBlock(astFile);
        assertThat(mainCodeBlock.statements).hasSize(2);

        var variableDeclarationStatement = mainCodeBlock.statements.getFirst();
        assertThat(variableDeclarationStatement.description()).isEqualTo("Statement(declaration)");
        assertThat(variableDeclarationStatement.content()).hasSize(1);

        var variable = (RealElement) variableDeclarationStatement.content().getFirst();
        assertThat(variable.elementType).isEqualTo(VAL);
        assertThat(variable.modifiers).isEmpty();
        assertThat(variable.identifier).isNotNull();
        assertThat(variable.identifier.identifier).isEqualTo("name");
        assertThat(variable.type).isNull();
        assertThat(variable.children).hasSize(1);
        var propertyInit = (RealElement) variable.children.getFirst();
        assertThat(propertyInit.elementType).isEqualTo(PROPERTY_INITIALIZER);
        var propertyExpression = (ConstantExpression) propertyInit.children.getFirst();
        assertThat(propertyExpression.description()).isEqualTo("ConstantExpression(\"World!\")");

        var statement = mainCodeBlock.statements.getLast();
        assertThat(statement.description()).isEqualTo("Statement(expression)");
        assertThat(statement.content()).hasSize(1);
        var chainable = (RealExpression) statement.children.getFirst();
        assertThat(chainable.description()).isEqualTo("Expression(chainable)");
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.content()).hasSize(1);
        var funCall = (RealExpression) chainable.content().getFirst();
        assertThat(funCall.description()).isEqualTo("Expression(fun_call System.out.println)");
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.parent).isEqualTo(chainable);
        assertThat(funCall.content()).hasSize(1);
        var funCallParam = (RealExpression) funCall.content().getFirst();
        assertThat(funCallParam.description()).isEqualTo("Expression(fun_call_parameter)");
        assertThat(funCallParam.content()).hasSize(1);
        var funCallParamAdd = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamAdd.description()).isEqualTo("Expression(add)");
        assertThat(funCallParamAdd.expressionType).isEqualTo(ADD);
        assertThat(funCallParamAdd.content()).hasSize(2);

        var funCallParamConstant1 = (ConstantExpression) funCallParamAdd.content().getFirst();
        assertThat(funCallParamConstant1.description()).isEqualTo("ConstantExpression(\"Hello, \")");

        var funCallParamChainable1 = (RealExpression) funCallParamAdd.content().getLast();
        assertThat(funCallParamChainable1.description()).isEqualTo("Expression(chainable)");
        assertThat(funCallParamChainable1.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable1.content()).hasSize(1);
        var funCallParamArray1 = (RealExpression) funCallParamChainable1.content().getFirst();
        assertThat(funCallParamArray1.description()).isEqualTo("Expression(variable_or_prop_access name)");
        assertThat(funCallParamArray1.expressionType).isEqualTo(VARIABLE_OR_PROP_ACCESS);
        assertThat(funCallParamArray1.parent).isEqualTo(funCallParamChainable1);
        assertThat(funCallParamArray1.content()).isEmpty();

        print(astFile);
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
        var mainCodeBlock = verifyMainUntilCodeBlock(astFile);
        assertThat(mainCodeBlock.statements).hasSize(1);

        var statement = mainCodeBlock.statements.getFirst();
        assertThat(statement.description()).isEqualTo("Statement(expression)");
        assertThat(statement.content()).hasSize(1);
        var chainable = (RealExpression) statement.children.getFirst();
        assertThat(chainable.description()).isEqualTo("Expression(chainable)");
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.content()).hasSize(1);
        var funCall = (RealExpression) chainable.content().getFirst();
        assertThat(funCall.description()).isEqualTo("Expression(fun_call System.out.println)");
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.parent).isEqualTo(chainable);
        assertThat(funCall.content()).hasSize(1);
        var funCallParam = (RealExpression) funCall.content().getFirst();
        assertThat(funCallParam.description()).isEqualTo("Expression(fun_call_parameter)");
        assertThat(funCallParam.content()).hasSize(1);
        var funCallParamAdd = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamAdd.description()).isEqualTo("Expression(add)");
        assertThat(funCallParamAdd.expressionType).isEqualTo(ADD);
        assertThat(funCallParamAdd.content()).hasSize(4);

        var funCallParamConstant1 = (ConstantExpression) funCallParamAdd.content().get(0);
        assertThat(funCallParamConstant1.description()).isEqualTo("ConstantExpression(\"Hello, \")");

        var funCallParamChainable1 = (RealExpression) funCallParamAdd.content().get(1);
        assertThat(funCallParamChainable1.description()).isEqualTo("Expression(chainable)");
        assertThat(funCallParamChainable1.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable1.content()).hasSize(1);
        var funCallParamArray1 = (RealExpression) funCallParamChainable1.content().getFirst();
        assertThat(funCallParamArray1.description()).isEqualTo("Expression(indexing args)");
        assertThat(funCallParamArray1.expressionType).isEqualTo(INDEXING);
        assertThat(funCallParamArray1.parent).isEqualTo(funCallParamChainable1);
        assertThat(funCallParamArray1.content()).hasSize(1);
        var funCallParamArrayIndex1 = (ConstantExpression) funCallParamArray1.content().getFirst();
        assertThat(funCallParamArrayIndex1.description()).isEqualTo("ConstantExpression(0)");

        var funCallParamConstant2 = (ConstantExpression) funCallParamAdd.content().get(2);
        assertThat(funCallParamConstant2.description()).isEqualTo("ConstantExpression(\" and \")");

        var funCallParamChainable2 = (RealExpression) funCallParamAdd.content().get(3);
        assertThat(funCallParamChainable2.description()).isEqualTo("Expression(chainable)");
        assertThat(funCallParamChainable2.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable2.content()).hasSize(1);
        var funCallParamArray2 = (RealExpression) funCallParamChainable2.content().getFirst();
        assertThat(funCallParamArray2.description()).isEqualTo("Expression(indexing args)");
        assertThat(funCallParamArray2.expressionType).isEqualTo(INDEXING);
        assertThat(funCallParamArray2.parent).isEqualTo(funCallParamChainable2);
        assertThat(funCallParamArray2.content()).hasSize(1);
        var funCallParamArrayIndex2 = (ConstantExpression) funCallParamArray2.content().getFirst();
        assertThat(funCallParamArrayIndex2.description()).isEqualTo("ConstantExpression(1)");

        print(astFile);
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
        verifyPackage(astFile);
        var root = verifyUntilClassBody(astFile);
        var classBody = (ClassBody) root.children.getFirst();
        assertThat(classBody.content()).hasSize(2);

        var property = (RealElement) classBody.content().getFirst();
        assertThat(property.elementType).isEqualTo(VAL);
        assertThat(property.modifiers).extracting("modifier")
                .containsExactly("static");
        assertThat(property.identifier).isNotNull();
        assertThat(property.identifier.identifier).isEqualTo("PROP");
        assertThat(property.type).isNull();
        assertThat(property.children).hasSize(1);
        var propertyInit = (RealElement) property.children.getFirst();
        assertThat(propertyInit.elementType).isEqualTo(PROPERTY_INITIALIZER);
        var propertyExpression = (ConstantExpression) propertyInit.children.getFirst();
        assertThat(propertyExpression.description()).isEqualTo("ConstantExpression(\"Hello, World!\")");

        var funDeclaration = (RealElement) classBody.content().getLast();
        var codeBlock = (CodeBlock) funDeclaration.children.getLast();
        var statement = (RealStatement) codeBlock.content().getFirst();
        var chainable = (RealExpression) statement.children.getFirst();
        assertThat(chainable.description()).isEqualTo("Expression(chainable)");
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.content()).hasSize(1);
        var funCall = (RealExpression) chainable.content().getFirst();
        assertThat(funCall.description()).isEqualTo("Expression(fun_call System.out.println)");
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.parent).isEqualTo(chainable);
        assertThat(funCall.content()).hasSize(1);
        var funCallParam = (RealExpression) funCall.content().getFirst();
        assertThat(funCallParam.description()).isEqualTo("Expression(fun_call_parameter)");
        assertThat(funCallParam.content()).hasSize(1);
        var funCallParamChainable = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamChainable.description()).isEqualTo("Expression(chainable)");
        assertThat(funCallParamChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable.content()).hasSize(1);
        var funCallParamPropAccess = (RealExpression) funCallParamChainable.content().getFirst();
        assertThat(funCallParamPropAccess.description()).isEqualTo("Expression(variable_or_prop_access PROP)");

        print(astFile);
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
        verifyPackage(astFile);
        var root = verifyUntilClassBody(astFile);
        var classBody = (ClassBody) root.children.getFirst();
        assertThat(classBody.content()).hasSize(2);

        var property = (RealElement) classBody.content().getFirst();
        assertThat(property.elementType).isEqualTo(VAL);
        assertThat(property.modifiers).isEmpty();
        assertThat(property.identifier).isNotNull();
        assertThat(property.identifier.identifier).isEqualTo("prop");
        assertThat(property.type).isNull();
        assertThat(property.children).hasSize(1);
        var propertyInit = (RealElement) property.children.getFirst();
        assertThat(propertyInit.elementType).isEqualTo(PROPERTY_INITIALIZER);
        var propertyExpression = (ConstantExpression) propertyInit.children.getFirst();
        assertThat(propertyExpression.description()).isEqualTo("ConstantExpression(\"Hello, World!\")");

        var funDeclaration = (RealElement) classBody.content().getLast();
        var codeBlock = (CodeBlock) funDeclaration.children.getLast();
        var statement = (RealStatement) codeBlock.content().getFirst();
        var chainable = (RealExpression) statement.children.getFirst();
        assertThat(chainable.description()).isEqualTo("Expression(chainable)");
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.content()).hasSize(1);
        var funCall = (RealExpression) chainable.content().getFirst();
        assertThat(funCall.description()).isEqualTo("Expression(fun_call System.out.println)");
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.parent).isEqualTo(chainable);
        assertThat(funCall.content()).hasSize(1);
        var funCallParam = (RealExpression) funCall.content().getFirst();
        assertThat(funCallParam.description()).isEqualTo("Expression(fun_call_parameter)");
        assertThat(funCallParam.content()).hasSize(1);
        var funCallParamChainable = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamChainable.description()).isEqualTo("Expression(chainable)");
        assertThat(funCallParamChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable.content()).hasSize(2);
        var funCallParamClassInstantiation = (RealExpression) funCallParamChainable.content().getFirst();
        assertThat(funCallParamClassInstantiation.description()).isEqualTo("Expression(fun_call <init>)");
        assertThat(funCallParamClassInstantiation.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamClassInstantiation.parent).isEqualTo(funCallParamChainable);
        assertThat(funCallParamClassInstantiation.type).isNotNull();
        assertThat(funCallParamClassInstantiation.type.description()).isEqualTo("Type(Example)");
        assertThat(funCallParamClassInstantiation.content()).isEmpty();
        var funCallParamVarOrPropAccess = (RealExpression) funCallParamChainable.content().getLast();
        assertThat(funCallParamVarOrPropAccess.description()).isEqualTo("Expression(variable_or_prop_access prop)");
        assertThat(funCallParamVarOrPropAccess.expressionType).isEqualTo(VARIABLE_OR_PROP_ACCESS);
        assertThat(funCallParamVarOrPropAccess.parent).isEqualTo(funCallParamChainable);
        assertThat(funCallParamVarOrPropAccess.content()).isEmpty();

        print(astFile);
    }

    @Test
    public void parseClassWithMainFunctionAndNamedConstructorAndInstancePropertyUsage() {
        var astFile = astForCode("""
                package com.example
                class Example(private val world: String, private val hello: String) {
                static fun main(args: Array<String>) {
                val oolangInstance = new Example(hello = "Hello, ", world = "World!")
                System.out.println(oolangInstance.hello + oolangInstance.world)
                }
                }""");
        verifyPackage(astFile);
        var root = verifyUntilClassBody(astFile);
        var classBody = (ClassBody) root.children.getFirst();
        assertThat(classBody.children).hasSize(2);

        var constructor = classBody.children.getFirst();
        assertThat(constructor.elementType).isEqualTo(PRIMARY_CONSTRUCTOR);
        assertThat(constructor.identifier).isNotNull();
        assertThat(constructor.identifier.identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(constructor.children).hasSize(3);
        var constructorParam1 = (RealElement) constructor.children.get(0);
        assertThat(constructorParam1.elementType).isEqualTo(VAL);
        assertThat(constructorParam1.description()).isEqualTo("Element(val world:String)");
        var constructorParam2 = (RealElement) constructor.children.get(1);
        assertThat(constructorParam2.elementType).isEqualTo(VAL);
        assertThat(constructorParam2.description()).isEqualTo("Element(val hello:String)");
        assertThat(constructor.children.get(2)).isInstanceOf(ConstructorCodeBlock.class);

        var mainCodeBlock = verifyMainUntilCodeBlock(astFile);
        assertThat(mainCodeBlock.statements).hasSize(2);

        var variableDeclarationStatement = mainCodeBlock.statements.getFirst();
        assertThat(variableDeclarationStatement.description()).isEqualTo("Statement(declaration)");
        assertThat(variableDeclarationStatement.content()).hasSize(1);

        var variable = (RealElement) variableDeclarationStatement.content().getFirst();
        assertThat(variable.elementType).isEqualTo(VAL);
        assertThat(variable.modifiers).isEmpty();
        assertThat(variable.identifier).isNotNull();
        assertThat(variable.identifier.identifier).isEqualTo("oolangInstance");
        assertThat(variable.type).isNull();
        assertThat(variable.children).hasSize(1);
        var propertyInit = (RealElement) variable.children.getFirst();
        assertThat(propertyInit.elementType).isEqualTo(PROPERTY_INITIALIZER);

        var propertyExpression = (RealExpression) propertyInit.children.getFirst();
        assertThat(propertyExpression.expressionType).isEqualTo(CHAINABLE);
        assertThat(propertyExpression.content()).hasSize(1);

        var propertyValueExpression = (RealExpression) propertyExpression.content().getFirst();
        assertThat(propertyValueExpression.expressionType).isEqualTo(FUN_CALL);
        assertThat(propertyValueExpression.content()).hasSize(2);

        var constructorCallParam1Expression = (RealExpression) propertyValueExpression.content().getFirst();
        assertThat(constructorCallParam1Expression.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(constructorCallParam1Expression.identifiers).hasSize(1);
        assertThat(constructorCallParam1Expression.identifiers.getFirst().identifier).isEqualTo("hello");
        assertThat(constructorCallParam1Expression.content()).hasSize(1);

        var constructorCallParam1Expression2 = (ConstantExpression) constructorCallParam1Expression.content().getFirst();
        assertThat(constructorCallParam1Expression2.description()).isEqualTo("ConstantExpression(\"Hello, \")");

        var constructorCallParam2Expression = (RealExpression) propertyValueExpression.content().getLast();
        assertThat(constructorCallParam2Expression.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(constructorCallParam2Expression.identifiers).hasSize(1);
        assertThat(constructorCallParam2Expression.identifiers.getFirst().identifier).isEqualTo("world");
        assertThat(constructorCallParam2Expression.content()).hasSize(1);

        var constructorCallParam2Expression2 = (ConstantExpression) constructorCallParam2Expression.content().getFirst();
        assertThat(constructorCallParam2Expression2.description()).isEqualTo("ConstantExpression(\"World!\")");

        var statement = mainCodeBlock.statements.getLast();
        assertThat(statement.description()).isEqualTo("Statement(expression)");
        assertThat(statement.content()).hasSize(1);
        var chainable = (RealExpression) statement.children.getFirst();
        assertThat(chainable.description()).isEqualTo("Expression(chainable)");
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.content()).hasSize(1);
        var funCall = (RealExpression) chainable.content().getFirst();
        assertThat(funCall.description()).isEqualTo("Expression(fun_call System.out.println)");
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.parent).isEqualTo(chainable);
        assertThat(funCall.content()).hasSize(1);
        var funCallParam = (RealExpression) funCall.content().getFirst();
        assertThat(funCallParam.description()).isEqualTo("Expression(fun_call_parameter)");
        assertThat(funCallParam.content()).hasSize(1);
        var funCallParamAdd = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamAdd.description()).isEqualTo("Expression(add)");
        assertThat(funCallParamAdd.expressionType).isEqualTo(ADD);
        assertThat(funCallParamAdd.content()).hasSize(2);

        var funCallParamChainable1 = (RealExpression) funCallParamAdd.content().getFirst();
        assertThat(funCallParamChainable1.description()).isEqualTo("Expression(chainable)");
        assertThat(funCallParamChainable1.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable1.content()).hasSize(1);
        var funCallParamProperty1 = (RealExpression) funCallParamChainable1.content().getFirst();
        assertThat(funCallParamProperty1.description())
                .isEqualTo("Expression(variable_or_prop_access oolangInstance.hello)");
        assertThat(funCallParamProperty1.expressionType).isEqualTo(VARIABLE_OR_PROP_ACCESS);
        assertThat(funCallParamProperty1.parent).isEqualTo(funCallParamChainable1);
        assertThat(funCallParamProperty1.content()).isEmpty();

        var funCallParamChainable2 = (RealExpression) funCallParamAdd.content().getLast();
        assertThat(funCallParamChainable2.description()).isEqualTo("Expression(chainable)");
        assertThat(funCallParamChainable2.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable2.content()).hasSize(1);
        var funCallParamProperty2 = (RealExpression) funCallParamChainable2.content().getFirst();
        assertThat(funCallParamProperty2.description())
                .isEqualTo("Expression(variable_or_prop_access oolangInstance.world)");
        assertThat(funCallParamProperty2.expressionType).isEqualTo(VARIABLE_OR_PROP_ACCESS);
        assertThat(funCallParamProperty2.parent).isEqualTo(funCallParamChainable2);
        assertThat(funCallParamProperty2.content()).isEmpty();

        print(astFile);
    }

    private static @NonNull RealElement verifyUntilClassBody(AstFile astFile) {
        var imports = astFile.imports;
        assertThat(imports).isEmpty();
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.modifiers).isEmpty();
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        assertThat(root.children).hasSize(1);
        assertThat(root.children.getFirst()).isInstanceOf(ClassBody.class);
        return root;
    }

    private static AstFile astForCode(String code) {
        var parser = new OolangParser(new CommonTokenStream(new OolangLexer(CharStreams.fromString(code))));
        var oolangFile = parser.oolangFile();
        var visitor = new OolangAstVisitor();
        return visitor.visitOolangFile(oolangFile);
    }

    private static void verifyPackage(AstFile astFile) {
        assertThat(astFile.packageHeader.description()).isEqualTo("PackageHeader(com.example)");
    }

    private static void print(AstFile astFile) {
        System.out.println("AstFile:");
        new AstFileWriter(astFile).write(System.out, true);
        System.out.println();
    }
}
