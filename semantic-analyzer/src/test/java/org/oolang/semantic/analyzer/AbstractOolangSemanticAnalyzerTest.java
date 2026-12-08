/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.semantic.analyzer;

import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.junit.jupiter.api.extension.ExtendWith;
import org.oolang.ast.AstFile;
import org.oolang.ast.AstFileWriter;
import org.oolang.ast.Import;
import org.oolang.parser.OolangAstVisitor;
import org.oolang.parser.generated.OolangLexer;
import org.oolang.parser.generated.OolangParser;
import org.oolang.test.KlassesCacheInterceptor;

import java.util.List;
import java.util.Map;

@ExtendWith(KlassesCacheInterceptor.class)
public abstract class AbstractOolangSemanticAnalyzerTest {

    /// @return the ast file for the last provided code block.
    protected static AstFile astForCodes(String... codes) {
        AstFile astFile = null;
        for (var code : codes) {
            var parser = new OolangParser(new CommonTokenStream(new OolangLexer(CharStreams.fromString(code))));
            var oolangFile = parser.oolangFile();
            var visitor = new OolangAstVisitor();
            astFile = visitor.visitOolangFile(oolangFile);
            new OolangSemanticAnalyzer(astFile).semanticAnalysis();
        }
        return astFile;
    }

    protected static AstFile astForCode(String code) {
        var parser = new OolangParser(new CommonTokenStream(new OolangLexer(CharStreams.fromString(code))));
        var oolangFile = parser.oolangFile();
        var visitor = new OolangAstVisitor();
        var astFile = visitor.visitOolangFile(oolangFile);
        new OolangSemanticAnalyzer(astFile).semanticAnalysis();
        return astFile;
    }

    /// Expose this package-protected function to other tests
    public static Map<String, String> buildImports(final List<Import> astImports) {
        return OolangSemanticAnalyzer.buildImports(astImports);
    }

    protected static void print(AstFile astFile) {
        System.out.println("AstFile:");
        new AstFileWriter(astFile).write(System.out, true);
        System.out.println();
    }
}
