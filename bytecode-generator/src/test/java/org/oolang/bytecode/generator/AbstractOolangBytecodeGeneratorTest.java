/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.bytecode.generator;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.jspecify.annotations.NonNull;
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
import java.lang.classfile.Attributes;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.fail;
import static org.oolang.OolangUtils.OOLANG_COMPILER_METADATA;

@ExtendWith(KlassesCacheInterceptor.class)
public abstract class AbstractOolangBytecodeGeneratorTest {
    @TempDir
    public Path tempDir;

    protected @NonNull ClassModel compileAst(AstFile ast) {
        assertThat(ast.rootElements).hasSize(1);
        var classPath = OolangBytecodeGenerator.writeClass(ast.packageHeader, ast.imports, ast.rootElements.getFirst(), tempDir);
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

    protected static AstFile astForCode(String code) {
        var parser = new OolangParser(new CommonTokenStream(new OolangLexer(CharStreams.fromString(code))));
        var oolangFile = parser.oolangFile();
        var visitor = new OolangAstVisitor();
        var astFile = visitor.visitOolangFile(oolangFile);
        new OolangSemanticAnalyzer(astFile).semanticAnalysis();
        return astFile;
    }
}
