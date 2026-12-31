/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

module oolang.compiler {
    requires oolang.bytecode.generator;
    requires oolang.parser;
    requires oolang.semantic.analyzer;

    requires static org.jspecify;

    exports org.oolang.compiler;
}