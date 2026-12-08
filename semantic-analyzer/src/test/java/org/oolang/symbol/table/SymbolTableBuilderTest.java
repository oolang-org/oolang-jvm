/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.symbol.table;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.oolang.test.KlassesCacheInterceptor;
import org.oolang.parser.OolangAstVisitor;
import org.oolang.parser.generated.OolangLexer;
import org.oolang.parser.generated.OolangParser;

import java.lang.constant.ConstantDescs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.oolang.semantic.analyzer.OolangSemanticAnalyzerClassTest.buildImports;
import static org.oolang.symbol.table.Visibility.*;

@ExtendWith(KlassesCacheInterceptor.class)
public class SymbolTableBuilderTest {
    @Test
    public void symbolTableOfSimplestClass() {
        var symbolTable = symbolTableForCode("""
                package com.example
                class Example""");
        assertThat(symbolTable.klasses).hasSize(1);
        var rootKlass = symbolTable.klasses.values().iterator().next();
        assertThat(rootKlass.name()).isEqualTo("Example");
    }

    @Test
    public void symbolTableOfClassWithEmptyBody() { // exact same behavior as the simplest above
        var symbolTable = symbolTableForCode("""
                package com.example
                class Example {}""");
        assertThat(symbolTable.klasses).hasSize(1);
        var rootKlass = symbolTable.klasses.values().iterator().next();
        assertThat(rootKlass.name()).isEqualTo("Example");
    }

    @Test
    public void parseInheritedClass() {
        var symbolTable = symbolTableForCode("""
                package com.example
                import java.io.Serializable
                class Example : Serializable""");
        assertThat(symbolTable.klasses).hasSize(1);
        var rootKlass = symbolTable.klasses.values().iterator().next();
        assertThat(rootKlass.name()).isEqualTo("Example");
        assertThat(rootKlass.rawAncestors).hasSize(1);
        var ancestor = rootKlass.rawAncestors.getFirst();
        var ancestorKlass = (Klass) ancestor.type();
        assertThat(ancestorKlass.descriptorString()).isEqualTo("Ljava/io/Serializable;");
    }

    @Test
    public void symbolTableOfInnerClassWithEmptyBody() {
        var symbolTable = symbolTableForCode("""
                package com.example
                class Example {
                class Inner
                }""");
        assertThat(symbolTable.klasses).hasSize(1);
        var rootKlass = symbolTable.klasses.values().iterator().next();
        assertThat(rootKlass.name()).isEqualTo("Example");
        assertThat(rootKlass.klasses).hasSize(1);
        var childKlass = rootKlass.klasses.values().iterator().next();
        assertThat(childKlass.name()).isEqualTo("Inner");
    }

    @Test
    public void symbolTableOfClassWithProperty() {
        var symbolTable = symbolTableForCode("""
                package com.example
                class Example {
                val foo: String
                }""");
        assertThat(symbolTable.klasses).hasSize(1);
        var rootKlass = symbolTable.klasses.values().iterator().next();
        assertThat(rootKlass.name()).isEqualTo("Example");
        assertThat(rootKlass.rawProperties).hasSize(1);
        var childProperty = rootKlass.rawProperties.values().iterator().next();
        assertThat(childProperty.name()).isEqualTo("foo");
        assertThat(childProperty.visibility()).isEqualTo(PRIVATE);
        assertThat(childProperty.isStatic()).isFalse();
        assertThat(childProperty.isAbstract()).isFalse();
        assertThat(childProperty.isFinal()).isTrue();
        var klass = (Klass) childProperty.type();
        assertThat(klass.descriptorString()).isEqualTo("Ljava/lang/String;");

        assertThat(rootKlass.rawFunctions).hasSize(2);

        verifyDefaultConstructor(rootKlass);

        var propertyGetter = rootKlass.rawFunctions.getLast();
        assertThat(propertyGetter.name()).isEqualTo("foo");
        assertThat(propertyGetter.visibility()).isEqualTo(PUBLIC);
        assertThat(propertyGetter.isStatic()).isFalse();
        assertThat(propertyGetter.isAbstract()).isFalse();
        assertThat(propertyGetter.isFinal()).isTrue();
        klass = (Klass) propertyGetter.type();
        assertThat(klass.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(propertyGetter.parameters).isEmpty();
        assertThat(childProperty.getter).isEqualTo(propertyGetter);
    }

    @Test
    public void symbolTableOfInheritedClassWithOverriddenProperty() {
        var symbolTable = symbolTableForCode("""
                package com.example
                import java.security.Principal
                class Example : Principal {
                val name: String
                override fun getName() = "name"
                }""");

        assertThat(symbolTable.klasses).hasSize(1);
        var rootKlass = symbolTable.klasses.values().iterator().next();
        assertThat(rootKlass.name()).isEqualTo("Example");
        assertThat(rootKlass.rawProperties).hasSize(1);
        var childProperty = rootKlass.rawProperties.values().iterator().next();
        assertThat(childProperty.name()).isEqualTo("name");
        assertThat(childProperty.visibility()).isEqualTo(PRIVATE);
        assertThat(childProperty.isStatic()).isFalse();
        assertThat(childProperty.isAbstract()).isFalse();
        assertThat(childProperty.isFinal()).isTrue();
        var klass = (Klass) childProperty.type();
        assertThat(klass.descriptorString()).isEqualTo("Ljava/lang/String;");

        assertThat(rootKlass.rawFunctions).hasSize(3);

        verifyDefaultConstructor(rootKlass);

        var propertyGetter = rootKlass.rawFunctions.get(1);
        assertThat(propertyGetter.name()).isEqualTo("name");
        assertThat(propertyGetter.visibility()).isEqualTo(PUBLIC);
        assertThat(propertyGetter.isStatic()).isFalse();
        assertThat(propertyGetter.isAbstract()).isFalse();
        assertThat(propertyGetter.isFinal()).isTrue();
        klass = (Klass) propertyGetter.type();
        assertThat(klass.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(propertyGetter.parameters).isEmpty();
        assertThat(childProperty.getter).isEqualTo(propertyGetter);

        var oldSchoolPropertyGetter = rootKlass.rawFunctions.get(2);
        assertThat(oldSchoolPropertyGetter.name()).isEqualTo("getName");
        assertThat(oldSchoolPropertyGetter.visibility()).isEqualTo(PUBLIC);
        assertThat(oldSchoolPropertyGetter.isStatic()).isFalse();
        assertThat(oldSchoolPropertyGetter.isAbstract()).isFalse();
        assertThat(oldSchoolPropertyGetter.isFinal()).isTrue();
        klass = (Klass) oldSchoolPropertyGetter.type();
        assertThat(klass.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(oldSchoolPropertyGetter.parameters).isEmpty();
    }

    @Test
    public void symbolTableOfClassWithMutableProperty() {
        var symbolTable = symbolTableForCode("""
                package com.example
                class Example {
                var foo: String
                }""");
        assertThat(symbolTable.klasses).hasSize(1);
        var rootKlass = symbolTable.klasses.values().iterator().next();
        assertThat(rootKlass.name()).isEqualTo("Example");
        assertThat(rootKlass.rawProperties).hasSize(1);
        var childProperty = rootKlass.rawProperties.values().iterator().next();
        assertThat(childProperty.name()).isEqualTo("foo");
        assertThat(childProperty.visibility()).isEqualTo(PRIVATE);
        assertThat(childProperty.isStatic()).isFalse();
        assertThat(childProperty.isAbstract()).isFalse();
        assertThat(childProperty.isFinal()).isFalse();
        var klass = (Klass) childProperty.type();
        assertThat(klass.descriptorString()).isEqualTo("Ljava/lang/String;");

        assertThat(rootKlass.rawFunctions).hasSize(3);

        verifyDefaultConstructor(rootKlass);

        var propertyGetter = rootKlass.rawFunctions.get(1);
        assertThat(propertyGetter.name()).isEqualTo("foo");
        assertThat(propertyGetter.visibility()).isEqualTo(PUBLIC);
        assertThat(propertyGetter.isStatic()).isFalse();
        assertThat(propertyGetter.isAbstract()).isFalse();
        assertThat(propertyGetter.isFinal()).isTrue();
        klass = (Klass) propertyGetter.type();
        assertThat(klass.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(propertyGetter.parameters).isEmpty();
        assertThat(childProperty.getter).isEqualTo(propertyGetter);

        var propertySetter = rootKlass.rawFunctions.get(2);
        assertThat(propertySetter.name()).isEqualTo("foo");
        assertThat(propertySetter.visibility()).isEqualTo(PUBLIC);
        assertThat(propertySetter.isStatic()).isFalse();
        assertThat(propertySetter.isAbstract()).isFalse();
        assertThat(propertySetter.isFinal()).isTrue();
        klass = (Klass) propertySetter.type();
        assertThat(klass.descriptorString()).isEqualTo("V");
        assertThat(propertySetter.parameters).hasSize(1);
        var parameter = propertySetter.parameters.getFirst();
        assertThat(parameter.name).isEqualTo("foo");
        klass = (Klass) parameter.type();
        assertThat(klass.descriptorString()).isEqualTo("Ljava/lang/String;");
    }

    @Test
    public void symbolTableOfClassWithProperties() {
        var symbolTable = symbolTableForCode("""
                package com.example
                class Example {
                static val HELLO = "Hello"
                val foo = HELLO + ", World!"
                }""");
        assertThat(symbolTable.klasses).hasSize(1);
        var rootKlass = symbolTable.klasses.values().iterator().next();
        assertThat(rootKlass.name()).isEqualTo("Example");
        assertThat(rootKlass.rawProperties).hasSize(2);
        var propertiesIterator = rootKlass.rawProperties.values().iterator();

        var childProperty1 = propertiesIterator.next();
        assertThat(childProperty1.name()).isEqualTo("HELLO");
        assertThat(childProperty1.visibility()).isEqualTo(PUBLIC);
        assertThat(childProperty1.isStatic()).isTrue();
        assertThat(childProperty1.isAbstract()).isFalse();
        assertThat(childProperty1.isFinal()).isTrue();
        var klass = (Klass) childProperty1.type();
        assertThat(klass.descriptorString()).isEqualTo("Ljava/lang/String;");

        var childProperty2 = propertiesIterator.next();
        assertThat(childProperty2.name()).isEqualTo("foo");
        assertThat(childProperty2.visibility()).isEqualTo(PRIVATE);
        assertThat(childProperty2.isStatic()).isFalse();
        assertThat(childProperty2.isAbstract()).isFalse();
        assertThat(childProperty2.isFinal()).isTrue();
        assertThat(childProperty2.lateinitTypeOrNull()).isNotNull();

        assertThat(rootKlass.rawFunctions).hasSize(2);

        verifyDefaultConstructor(rootKlass);

        var propertyGetter = rootKlass.rawFunctions.getLast();
        assertThat(propertyGetter.name()).isEqualTo("foo");
        assertThat(propertyGetter.visibility()).isEqualTo(PUBLIC);
        assertThat(propertyGetter.isStatic()).isFalse();
        assertThat(propertyGetter.isAbstract()).isFalse();
        assertThat(propertyGetter.isFinal()).isTrue();
        assertThat(propertyGetter.parameters).isEmpty();
        assertThat(childProperty2.getter).isEqualTo(propertyGetter);
    }

    @Test
    public void symbolTableOfClassWithStaticProperty() {
        var symbolTable = symbolTableForCode("""
                package com.example
                import java.math.BigInteger
                class Example {
                protected static var FOO: BigInteger
                }""");
        assertThat(symbolTable.klasses).hasSize(1);
        var rootKlass = symbolTable.klasses.values().iterator().next();
        assertThat(rootKlass.name()).isEqualTo("Example");
        assertThat(rootKlass.rawProperties).hasSize(1);
        var childProperty = rootKlass.rawProperties.values().iterator().next();
        assertThat(childProperty.name()).isEqualTo("FOO");
        assertThat(childProperty.visibility()).isEqualTo(OOLANG_PROTECTED);
        assertThat(childProperty.isStatic()).isTrue();
        assertThat(childProperty.isAbstract()).isFalse();
        assertThat(childProperty.isFinal()).isFalse();
        var klass = (Klass) childProperty.type();
        assertThat(klass.descriptorString()).isEqualTo("Ljava/math/BigInteger;");

        assertThat(rootKlass.rawFunctions).isEmpty();
    }

    @Test
    public void symbolTableOfClassWithSimplestFunction() {
        var symbolTable = symbolTableForCode("""
                package com.example
                class Example {
                private fun foo() {}
                }""");
        assertThat(symbolTable.klasses).hasSize(1);
        var rootKlass = symbolTable.klasses.values().iterator().next();
        assertThat(rootKlass.name()).isEqualTo("Example");
        assertThat(rootKlass.rawFunctions).hasSize(2);

        verifyDefaultConstructor(rootKlass);

        var childFunction = rootKlass.rawFunctions.getLast();
        assertThat(childFunction.name()).isEqualTo("foo");
        assertThat(childFunction.visibility()).isEqualTo(PRIVATE);
        assertThat(childFunction.isStatic()).isFalse();
        assertThat(childFunction.isAbstract()).isFalse();
        assertThat(childFunction.isFinal()).isTrue();
        var klass = (Klass) childFunction.type();
        assertThat(klass.descriptorString()).isEqualTo("V");
        assertThat(childFunction.parameters).isEmpty();
    }

    @Test
    public void symbolTableOfClassWithSimpleFunctionAndReturnType() {
        var symbolTable = symbolTableForCode("""
                package com.example
                class Example {
                private fun foo(): Void {}
                }""");
        assertThat(symbolTable.klasses).hasSize(1);
        var rootKlass = symbolTable.klasses.values().iterator().next();
        assertThat(rootKlass.name()).isEqualTo("Example");
        assertThat(rootKlass.rawFunctions).hasSize(2);

        verifyDefaultConstructor(rootKlass);

        var childFunction = rootKlass.rawFunctions.getLast();
        assertThat(childFunction.name()).isEqualTo("foo");
        assertThat(childFunction.visibility()).isEqualTo(PRIVATE);
        assertThat(childFunction.isStatic()).isFalse();
        assertThat(childFunction.isAbstract()).isFalse();
        assertThat(childFunction.isFinal()).isTrue();
        var klass = (Klass) childFunction.type();
        assertThat(klass.descriptorString()).isEqualTo("V");
        assertThat(childFunction.parameters).isEmpty();
    }

    @Test
    public void symbolTableOfClassWithFunctionWithParameter() {
        var symbolTable = symbolTableForCode("""
                package com.example
                class Example {
                fun foo(bar: Int): String {}
                }""");
        assertThat(symbolTable.klasses).hasSize(1);
        var rootKlass = symbolTable.klasses.values().iterator().next();
        assertThat(rootKlass.name()).isEqualTo("Example");
        assertThat(rootKlass.rawFunctions).hasSize(2);

        verifyDefaultConstructor(rootKlass);

        var childFunction = rootKlass.rawFunctions.getLast();
        assertThat(childFunction.name()).isEqualTo("foo");
        assertThat(childFunction.visibility()).isEqualTo(PUBLIC);
        assertThat(childFunction.isStatic()).isFalse();
        assertThat(childFunction.isAbstract()).isFalse();
        assertThat(childFunction.isFinal()).isTrue();
        var klass = (Klass) childFunction.type();
        assertThat(klass.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(childFunction.parameters).hasSize(1);
        var parameter = childFunction.parameters.getFirst();
        assertThat(parameter.name).isEqualTo("bar");
        klass = (Klass) parameter.type();
        assertThat(klass.descriptorString()).isEqualTo("I");
    }

    @Test
    public void parseClassWithMainFunction() {
        var symbolTable = symbolTableForCode("""
                package com.example
                class Example {
                static fun main(args: Array<String>) {}
                }""");
        assertThat(symbolTable.klasses).hasSize(1);
        var rootKlass = symbolTable.klasses.values().iterator().next();
        assertThat(rootKlass.name()).isEqualTo("Example");
        assertThat(rootKlass.rawFunctions).hasSize(1);
        var childFunction = rootKlass.rawFunctions.getFirst();
        assertThat(childFunction.name()).isEqualTo("main");
        assertThat(childFunction.visibility()).isEqualTo(PUBLIC);
        assertThat(childFunction.isStatic()).isTrue();
        assertThat(childFunction.isAbstract()).isFalse();
        assertThat(childFunction.isFinal()).isTrue();
        var klass = (Klass) childFunction.type();
        assertThat(klass.descriptorString()).isEqualTo("V");
        assertThat(childFunction.parameters).hasSize(1);
        var parameter = childFunction.parameters.getFirst();
        assertThat(parameter.name).isEqualTo("args");
        klass = (Klass) parameter.type();
        assertThat(klass.descriptorString()).isEqualTo("[Ljava/lang/String;"); // = an array '[' for strings
    }

    private void verifyDefaultConstructor(OolangKlass rootKlass) {
        var defaultConstructor = rootKlass.rawFunctions.getFirst();
        assertThat(defaultConstructor.name()).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(defaultConstructor.visibility()).isEqualTo(PUBLIC);
        assertThat(defaultConstructor.isStatic()).isFalse();
        assertThat(defaultConstructor.isAbstract()).isFalse();
        assertThat(defaultConstructor.isFinal()).isTrue();
        var constructorReturnType = (Klass) defaultConstructor.type();
        assertThat(constructorReturnType.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(defaultConstructor.parameters).isEmpty();
    }

    private static OolangKlass symbolTableForCode(String code) {
        var parser = new OolangParser(new CommonTokenStream(new OolangLexer(CharStreams.fromString(code))));
        var oolangFile = parser.oolangFile();
        var visitor = new OolangAstVisitor();
        var astFile = visitor.visitOolangFile(oolangFile);
        return SymbolTableBuilder.build(astFile, buildImports(astFile.imports));
    }
}
