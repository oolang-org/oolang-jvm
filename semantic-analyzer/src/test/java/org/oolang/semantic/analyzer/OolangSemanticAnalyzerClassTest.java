/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.semantic.analyzer;

import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import org.oolang.ast.AstFile;
import org.oolang.ast.RealAstType;
import org.oolang.ast.element.ClassBody;
import org.oolang.ast.element.RealElement;
import org.oolang.ast.expression.ConstantExpression;
import org.oolang.ast.expression.RealExpression;
import org.oolang.ast.statement.CodeBlock;
import org.oolang.ast.statement.ConstructorCodeBlock;
import org.oolang.semantic.analyzer.impl.AlreadyVisitedExpression;

import java.lang.constant.ConstantDescs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.oolang.JvmInvocationUtils.*;
import static org.oolang.ast.element.RealElement.ElementType.*;
import static org.oolang.ast.expression.RealExpression.ExpressionType.*;
import static org.oolang.ast.statement.RealStatement.StatementType.RETURN;

public class OolangSemanticAnalyzerClassTest extends AbstractOolangSemanticAnalyzerTest {

    @Test
    public void parseClassThatImplements() {
        var astFile = astForCode("""
                package com.example
                import java.io.Serializable
                class Example : Serializable""");
        var root = astFile.rootElements.getFirst();
        var interfaceAncestor = (RealAstType) root.children.getFirst();
        assertThat(interfaceAncestor.descriptorString()).isEqualTo("Ljava/io/Serializable;");
        assertThat(interfaceAncestor.content()).isEmpty();
    }

    @Test
    public void parseClassThatExtends1() {
        var astFile = astForCode("""
                package com.example
                class Example : OolangAbstractClass(42) {
                  static fun main(args: Array<String>) {
                    System.out.println(new Example().answer)
                  }
                }""");
        parseClassThatExtendsVerifications(astFile, "OolangAbstractClass");
    }

    @Test
    public void parseClassThatExtends2() {
        var astFile = astForCodes("""
                        package com.example
                        abstract class OolangAbstractClass2(protected val answer: Int)"""
                , """
                        package com.example
                        class Example : OolangAbstractClass2(42) {
                          static fun main(args: Array<String>) {
                            System.out.println(new Example().answer)
                          }
                        }""");
        parseClassThatExtendsVerifications(astFile, "OolangAbstractClass2");
    }

    private void parseClassThatExtendsVerifications(AstFile astFile, String abstractClassName) {
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        assertThat(root.children).hasSize(2);

        var superClassChainable = (RealExpression) root.children.getFirst();
        assertThat(superClassChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(superClassChainable.children).hasSize(2);

        var loadExpression = (RealExpression) superClassChainable.children.getFirst();
        assertThat(loadExpression.expressionType).isEqualTo(LOAD);
        assertThat(loadExpression.description()).isEqualTo("Expression(load this)");
        assertThat(loadExpression.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(loadExpression.slot).isEqualTo(0);
        assertThat(loadExpression.content()).isEmpty();

        var superClassCall = (RealExpression) superClassChainable.children.getLast();
        assertThat(superClassCall.expressionType).isEqualTo(SUPER_OR_THIS);
        assertThat(superClassCall.type).isNotNull();
        assertThat(superClassCall.type.description()).isEqualTo("Type(" + abstractClassName + ")");

        var classBody = (ClassBody) root.children.getLast();
        assertThat(classBody.children).hasSize(2);

        var constructor = classBody.children.getFirst();
        assertThat(constructor.elementType).isEqualTo(PRIMARY_CONSTRUCTOR);
        assertThat(constructor.identifier).isNotNull();
        assertThat(constructor.identifier.identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(constructor.children).hasSize(1);

        var constructorCodeBlock = (ConstructorCodeBlock) constructor.children.getFirst();
        assertThat(constructorCodeBlock.initBlock.statements).isEmpty();

        var superCallChainable = constructorCodeBlock.initCall;
        assertThat(superCallChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(superCallChainable.content()).hasSize(2);

        loadExpression = (RealExpression) superCallChainable.content().getFirst();
        assertThat(loadExpression.expressionType).isEqualTo(LOAD);
        assertThat(loadExpression.description()).isEqualTo("Expression(load this)");
        assertThat(loadExpression.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(loadExpression.slot).isEqualTo(0);
        assertThat(loadExpression.content()).isEmpty();

        var superCall = (RealExpression) superCallChainable.content().getLast();
        assertThat(superCall.description()).isEqualTo("Expression(super_or_this <init>)");
        assertThat(superCall.expressionType).isEqualTo(SUPER_OR_THIS);
        assertThat(superCall.parent).isEqualTo(superCallChainable);
        assertThat(superCall.invocation).isEqualTo(INVOKE_SPECIAL);
        assertThat(superCall.ownerDescriptorString)
                .isEqualTo("Lcom/example/" + abstractClassName + ";");
        assertThat(superCall.identifiers).hasSize(1);
        assertThat(superCall.identifiers.getFirst().identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(superCall.typeDescriptorString).isEqualTo("(I)V");
        assertThat(superCall.content()).hasSize(1);

        var superCallParam = (RealExpression) superCall.content().getFirst();
        assertThat(superCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(superCallParam.identifiers).isEmpty();
        assertThat(superCallParam.description()).isEqualTo("Expression(fun_call_parameter)");
        assertThat(superCallParam.content()).hasSize(1);

        var funCallParamInt = (ConstantExpression) superCallParam.content().getFirst();
        assertThat(funCallParamInt.description()).isEqualTo("ConstantExpression(42)");

        var chainable = verifyMainUntilStatementExpression(astFile);
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.children).hasSize(2);
        var propAccess = (RealExpression) chainable.children.getFirst();
        assertThat(propAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propAccess.invocation).isEqualTo(GET_STATIC);
        assertThat(propAccess.ownerDescriptorString).isEqualTo("Ljava/lang/System;");
        assertThat(propAccess.identifiers).hasSize(1);
        assertThat(propAccess.identifiers.getFirst().identifier).isEqualTo("out");
        assertThat(propAccess.descriptorString()).isEqualTo("Ljava/io/PrintStream;");
        assertThat(propAccess.children).isEmpty();

        var funCall = (RealExpression) chainable.children.getLast();
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCall.ownerDescriptorString).isEqualTo("Ljava/io/PrintStream;");
        assertThat(funCall.identifiers).hasSize(1);
        assertThat(funCall.identifiers.getFirst().identifier).isEqualTo("println");
        assertThat(funCall.descriptorString()).isEqualTo("V");
        assertThat(funCall.typeDescriptorString).isEqualTo("(I)V");
        assertThat(funCall.children).hasSize(1);

        var funCallParam = (RealExpression) funCall.children.getFirst();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.ownerDescriptorString).isNull();
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.typeDescriptorString).isNull();
        assertThat(funCallParam.children).hasSize(1);

        var funCallParamChainable = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable.content()).hasSize(3);

        var funCallParamNew = (RealExpression) funCallParamChainable.content().get(0);
        assertThat(funCallParamNew.expressionType).isEqualTo(NEW);
        assertThat(funCallParamNew.parent).isEqualTo(funCallParamChainable);
        assertThat(funCallParamNew.descriptorString()).isEqualTo("Lcom/example/Example;");

        var funCallParamClassInstantiation = (RealExpression) funCallParamChainable.content().get(1);
        assertThat(funCallParamClassInstantiation.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamClassInstantiation.parent).isEqualTo(funCallParamChainable);
        assertThat(funCallParamClassInstantiation.type).isNotNull();
        assertThat(funCallParamClassInstantiation.type.description())
                .isEqualTo("Type(Example)");
        assertThat(funCallParamClassInstantiation.invocation).isEqualTo(INVOKE_SPECIAL);
        assertThat(funCallParamClassInstantiation.ownerDescriptorString)
                .isEqualTo("Lcom/example/Example;");
        assertThat(funCallParamClassInstantiation.identifiers).hasSize(1);
        assertThat(funCallParamClassInstantiation.identifiers.getFirst().identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(funCallParamClassInstantiation.descriptorString())
                .isEqualTo("Lcom/example/Example;");
        assertThat(funCallParamClassInstantiation.typeDescriptorString).isEqualTo("()V");
        assertThat(funCallParamClassInstantiation.content()).isEmpty();

        var funCallParamFunPropAccess = (RealExpression) funCallParamChainable.content().get(2);
        assertThat(funCallParamFunPropAccess.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamFunPropAccess.invocation).isEqualTo(INVOKE_SPECIAL);
        assertThat(funCallParamFunPropAccess.ownerDescriptorString)
                .isEqualTo("Lcom/example/" + abstractClassName + ";");
        assertThat(funCallParamFunPropAccess.identifiers).hasSize(1);
        assertThat(funCallParamFunPropAccess.identifiers.getFirst().identifier).isEqualTo("answer");
        assertThat(funCallParamFunPropAccess.descriptorString()).isEqualTo("I");
        assertThat(funCallParamFunPropAccess.typeDescriptorString).isEqualTo("()I");
        assertThat(funCallParamFunPropAccess.children).isEmpty();
    }

    @Test
    public void parseClassThatImplements1() {
        var astFile = astForCode("""
                        package com.example
                        class Example(override val answer: Int) : OolangInterface {
                          static fun main(args: Array<String>) {
                            val answerAsInterface: OolangInterface = new Example(42)
                            System.out.println(answerAsInterface.answer)
                          }
                        }""");
        parseClassThatImplementsVerifications(astFile, "OolangInterface");
    }

    @Test
    public void parseClassThatImplements2() {
        var astFile = astForCodes("""
                        package com.example
                        interface OolangInterface2 {
                          val answer: Int
                        }"""
                , """
                        package com.example
                        class Example(override val answer: Int) : OolangInterface2 {
                          static fun main(args: Array<String>) {
                            val answerAsInterface: OolangInterface2 = new Example(42)
                            System.out.println(answerAsInterface.answer)
                          }
                        }""");
        parseClassThatImplementsVerifications(astFile, "OolangInterface2");
    }

    private void parseClassThatImplementsVerifications(AstFile astFile, String interfaceName) {
        var root = astFile.rootElements.getFirst();
        assertThat(root).isNotNull();
        assertThat(root.elementType).isEqualTo(CLASS);
        assertThat(root.identifier).isNotNull();
        assertThat(root.identifier.identifier).isEqualTo("Example");
        assertThat(root.description()).isEqualTo("Element(class Example)");
        assertThat(root.children).hasSize(2);

        var interfaceAncestor = (RealAstType) root.children.getFirst();
        assertThat(interfaceAncestor.descriptorString()).isEqualTo("Lcom/example/" + interfaceName + ";");
        assertThat(interfaceAncestor.content()).isEmpty();

        var classBody = (ClassBody) root.children.getLast();
        assertThat(classBody.children).hasSize(3);

        var constructor = classBody.children.getFirst();
        assertThat(constructor.elementType).isEqualTo(PRIMARY_CONSTRUCTOR);
        assertThat(constructor.identifier).isNotNull();
        assertThat(constructor.identifier.identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(constructor.children).hasSize(2);

        var constructorParam = (RealElement) constructor.children.getFirst();
        assertThat(constructorParam.elementType).isEqualTo(VAL);
        assertThat(constructorParam.type).isNotNull();
        assertThat(constructorParam.type.descriptorString()).isEqualTo("I");

        var constructorCodeBlock = (ConstructorCodeBlock) constructor.children.getLast();
        assertThat(constructorCodeBlock.initBlock.statements).hasSize(1);
        var assignmentStatement = constructorCodeBlock.initBlock.statements.getFirst();
        assertThat(assignmentStatement.children).hasSize(1);

        var assignmentChainable = (RealExpression) assignmentStatement.children.getFirst();
        assertThat(assignmentChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(assignmentChainable.content()).hasSize(3);

        var assignmentLoad1 = (RealExpression) assignmentChainable.content().get(0);
        assertThat(assignmentLoad1.expressionType).isEqualTo(LOAD);
        assertThat(assignmentLoad1.description()).isEqualTo("Expression(load this)");
        assertThat(assignmentLoad1.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(assignmentLoad1.slot).isEqualTo(0);
        assertThat(assignmentLoad1.content()).isEmpty();

        var assignmentLoad2 = (RealExpression) assignmentChainable.content().get(1);
        assertThat(assignmentLoad2.expressionType).isEqualTo(LOAD);
        assertThat(assignmentLoad2.description()).isEqualTo("Expression(load answer)");
        assertThat(assignmentLoad2.descriptorString()).isEqualTo("I");
        assertThat(assignmentLoad2.slot).isEqualTo(1);
        assertThat(assignmentLoad2.content()).isEmpty();

        var propAssignment = (RealExpression) assignmentChainable.content().get(2);
        assertThat(propAssignment.expressionType).isEqualTo(PROP_ASSIGNMENT);
        assertThat(propAssignment.description()).isEqualTo("Expression(prop_assignment answer)");
        assertThat(propAssignment.ownerDescriptorString).isEqualTo("Lcom/example/Example;");
        assertThat(propAssignment.descriptorString()).isEqualTo("I");
        assertThat(propAssignment.invocation).isEqualTo(PUT_FIELD);
        assertThat(propAssignment.content()).isEmpty();

        assertThat(constructorCodeBlock.initCall).isNotNull();
        var superCallChainable = constructorCodeBlock.initCall;
        assertThat(superCallChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(superCallChainable.content()).hasSize(2);

        var loadExpression = (RealExpression) superCallChainable.content().getFirst();
        assertThat(loadExpression.expressionType).isEqualTo(LOAD);
        assertThat(loadExpression.description()).isEqualTo("Expression(load this)");
        assertThat(loadExpression.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(loadExpression.slot).isEqualTo(0);
        assertThat(loadExpression.content()).isEmpty();

        var superCall = (RealExpression) superCallChainable.content().getLast();
        assertThat(superCall.description()).isEqualTo("Expression(super_or_this <init>)");
        assertThat(superCall.expressionType).isEqualTo(SUPER_OR_THIS);
        assertThat(superCall.parent).isEqualTo(superCallChainable);
        assertThat(superCall.invocation).isEqualTo(INVOKE_SPECIAL);
        assertThat(superCall.ownerDescriptorString).isEqualTo("Ljava/lang/Object;");
        assertThat(superCall.identifiers).hasSize(1);
        assertThat(superCall.identifiers.getFirst().identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(superCall.typeDescriptorString).isEqualTo("()V");
        assertThat(superCall.content()).isEmpty();

        var codeBlock = verifyMainUntilCodeBlock(astFile);
        assertThat(codeBlock.statements).hasSize(2);
        var statement1 = codeBlock.statements.getFirst();
        var chainable1 = (RealExpression) statement1.children.getFirst();
        assertThat(chainable1.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable1.children).hasSize(2);

        var chainable11 = (RealExpression) chainable1.children.getFirst();
        assertThat(chainable11.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable11.children).hasSize(2);

        var funCallParamNew = (RealExpression) chainable11.content().getFirst();
        assertThat(funCallParamNew.expressionType).isEqualTo(NEW);
        assertThat(funCallParamNew.parent).isEqualTo(chainable11);
        assertThat(funCallParamNew.descriptorString()).isEqualTo("Lcom/example/Example;");

        var funCallParamClassInstantiation = (RealExpression) chainable11.content().getLast();
        assertThat(funCallParamClassInstantiation.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamClassInstantiation.parent).isEqualTo(chainable11);
        assertThat(funCallParamClassInstantiation.type).isNotNull();
        assertThat(funCallParamClassInstantiation.type.description())
                .isEqualTo("Type(Example)");
        assertThat(funCallParamClassInstantiation.invocation).isEqualTo(INVOKE_SPECIAL);
        assertThat(funCallParamClassInstantiation.ownerDescriptorString)
                .isEqualTo("Lcom/example/Example;");
        assertThat(funCallParamClassInstantiation.identifiers).hasSize(1);
        assertThat(funCallParamClassInstantiation.identifiers.getFirst().identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(funCallParamClassInstantiation.descriptorString())
                .isEqualTo("Lcom/example/Example;");
        assertThat(funCallParamClassInstantiation.typeDescriptorString).isEqualTo("(I)V");
        assertThat(funCallParamClassInstantiation.children).hasSize(1);

        var funCallParamClassInstantiationParam = (RealExpression) funCallParamClassInstantiation.children.getFirst();
        assertThat(funCallParamClassInstantiationParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParamClassInstantiationParam.ownerDescriptorString).isNull();
        assertThat(funCallParamClassInstantiationParam.identifiers).isEmpty();
        assertThat(funCallParamClassInstantiationParam.typeDescriptorString).isNull();
        assertThat(funCallParamClassInstantiationParam.children).hasSize(1);

        var funCallParamInt = (ConstantExpression) funCallParamClassInstantiationParam.children.getFirst();
        assertThat(funCallParamInt.description()).isEqualTo("ConstantExpression(42)");

        var variableStore = (RealExpression) chainable1.children.getLast();
        assertThat(variableStore.expressionType).isEqualTo(VARIABLE_STORE);
        assertThat(variableStore.invocation).isNull();
        assertThat(variableStore.identifiers).hasSize(1);
        assertThat(variableStore.identifiers.getFirst().identifier).isEqualTo("answerAsInterface");
        assertThat(variableStore.slot).isEqualTo(0);
        assertThat(variableStore.descriptorString())
                .isEqualTo("Lcom/example/" + interfaceName + ";");
        assertThat(variableStore.children).isEmpty();

        var statement2 = codeBlock.statements.getLast();
        var chainable2 = (RealExpression) statement2.children.getFirst();
        assertThat(chainable2.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable2.children).hasSize(2);
        var propAccess = (RealExpression) chainable2.children.getFirst();
        assertThat(propAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propAccess.invocation).isEqualTo(GET_STATIC);
        assertThat(propAccess.ownerDescriptorString).isEqualTo("Ljava/lang/System;");
        assertThat(propAccess.identifiers).hasSize(1);
        assertThat(propAccess.identifiers.getFirst().identifier).isEqualTo("out");
        assertThat(propAccess.descriptorString()).isEqualTo("Ljava/io/PrintStream;");
        assertThat(propAccess.children).isEmpty();

        var funCall = (RealExpression) chainable2.children.getLast();
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCall.ownerDescriptorString).isEqualTo("Ljava/io/PrintStream;");
        assertThat(funCall.identifiers).hasSize(1);
        assertThat(funCall.identifiers.getFirst().identifier).isEqualTo("println");
        assertThat(funCall.descriptorString()).isEqualTo("V");
        assertThat(funCall.typeDescriptorString).isEqualTo("(I)V");
        assertThat(funCall.children).hasSize(1);

        var funCallParam = (RealExpression) funCall.children.getFirst();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.ownerDescriptorString).isNull();
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.typeDescriptorString).isNull();
        assertThat(funCallParam.children).hasSize(1);

        var funCallParamChainable = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable.content()).hasSize(2);

        var funCallParamLoad = (RealExpression) funCallParamChainable.content().getFirst();
        assertThat(funCallParamLoad.expressionType).isEqualTo(LOAD);
        assertThat(funCallParamLoad.description()).isEqualTo("Expression(load answerAsInterface)");
        assertThat(funCallParamLoad.descriptorString()).isEqualTo("Lcom/example/" + interfaceName + ";");
        assertThat(funCallParamLoad.slot).isEqualTo(0);
        assertThat(funCallParamLoad.content()).isEmpty();

        var funCallParamFunPropAccess = (RealExpression) funCallParamChainable.content().getLast();
        assertThat(funCallParamFunPropAccess.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamFunPropAccess.invocation).isEqualTo(INVOKE_INTERFACE);
        assertThat(funCallParamFunPropAccess.ownerDescriptorString).isEqualTo("Lcom/example/" + interfaceName + ";");
        assertThat(funCallParamFunPropAccess.identifiers).hasSize(1);
        assertThat(funCallParamFunPropAccess.identifiers.getFirst().identifier).isEqualTo("answer");
        assertThat(funCallParamFunPropAccess.descriptorString()).isEqualTo("I");
        assertThat(funCallParamFunPropAccess.typeDescriptorString).isEqualTo("()I");
        assertThat(funCallParamFunPropAccess.children).isEmpty();
    }

    @Test
    public void parseClassWithProperty() {
        var astFile = astForCode("""
                package com.example
                class Example {
                val foo: String
                }""");
        var root = astFile.rootElements.getFirst();
        assertThat(root.children).hasSize(1);

        var classBody = (ClassBody) root.children.getLast();
        assertThat(classBody.children).hasSize(3);

        var defaultConstructor = classBody.children.get(0);
        assertThat(defaultConstructor.type).isNull();
        assertThat(defaultConstructor.description()).isEqualTo("Element(primary_constructor <init>)");

        var property = classBody.children.get(1);
        assertThat(property.type).isNotNull();
        assertThat(property.type.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(property.children).isEmpty();

        var funDeclaration = classBody.children.get(2);
        assertThat(funDeclaration.identifier).isNotNull();
        assertThat(funDeclaration.identifier.identifier).isEqualTo("foo");
        assertThat(funDeclaration.descriptorString()).isEqualTo("Ljava/lang/String;");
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
        var root = astFile.rootElements.getFirst();

        var interfaceAncestor = (RealAstType) root.children.getFirst();
        assertThat(interfaceAncestor.descriptorString()).isEqualTo("Ljava/security/Principal;");
        assertThat(interfaceAncestor.content()).isEmpty();

        var classBody = (ClassBody) root.children.getLast();
        assertThat(classBody.children).hasSize(4);

        var defaultConstructor = classBody.children.get(0);
        assertThat(defaultConstructor.type).isNull();
        assertThat(defaultConstructor.description()).isEqualTo("Element(primary_constructor <init>)");

        var property = classBody.children.get(1);
        assertThat(property.type).isNotNull();
        assertThat(property.type.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(property.children).isEmpty();

        var getter = classBody.children.get(2);
        assertThat(getter.identifier).isNotNull();
        assertThat(getter.identifier.identifier).isEqualTo("name");
        assertThat(getter.descriptorString()).isEqualTo("Ljava/lang/String;");

        var oldSchoolGetter = classBody.children.get(3);
        assertThat(oldSchoolGetter.identifier).isNotNull();
        assertThat(oldSchoolGetter.identifier.identifier).isEqualTo("getName");
        assertThat(oldSchoolGetter.descriptorString()).isEqualTo("Ljava/lang/String;");
    }

    @Test
    public void parseClassWithMutableProperty() {
        var astFile = astForCode("""
                package com.example
                class Example {
                var foo: String
                }""");
        var root = astFile.rootElements.getFirst();

        var classBody = (ClassBody) root.children.getLast();
        assertThat(classBody.children).hasSize(4);

        var defaultConstructor = classBody.children.get(0);
        assertThat(defaultConstructor.type).isNull();
        assertThat(defaultConstructor.description()).isEqualTo("Element(primary_constructor <init>)");

        var property = classBody.children.get(1);
        assertThat(property.type).isNotNull();
        assertThat(property.type.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(property.children).isEmpty();

        var getter = classBody.children.get(2);
        assertThat(getter.identifier).isNotNull();
        assertThat(getter.identifier.identifier).isEqualTo("foo");
        assertThat(getter.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(getter.children).hasSize(1);

        var getterCodeBlock = (CodeBlock) getter.children.getFirst();
        assertThat(getterCodeBlock.statements).hasSize(1);
        var returnPropertyStatement = getterCodeBlock.statements.getFirst();
        assertThat(returnPropertyStatement.children).hasSize(1);

        var propAccessChainable = (RealExpression) returnPropertyStatement.children.getFirst();
        assertThat(propAccessChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(propAccessChainable.content()).hasSize(2);

        var loadExpression = (RealExpression) propAccessChainable.content().getFirst();
        assertThat(loadExpression.expressionType).isEqualTo(LOAD);
        assertThat(loadExpression.description()).isEqualTo("Expression(load this)");
        assertThat(loadExpression.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(loadExpression.slot).isEqualTo(0);
        assertThat(loadExpression.content()).isEmpty();

        var propAccess = (RealExpression) propAccessChainable.content().getLast();
        assertThat(propAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propAccess.description()).isEqualTo("Expression(prop_access foo)");
        assertThat(propAccess.ownerDescriptorString).isEqualTo("Lcom/example/Example;");
        assertThat(propAccess.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(propAccess.invocation).isEqualTo(GET_FIELD);
        assertThat(propAccess.content()).isEmpty();

        var setter = classBody.children.get(3);
        assertThat(setter.identifier).isNotNull();
        assertThat(setter.identifier.identifier).isEqualTo("foo");
        assertThat(setter.descriptorString()).isEqualTo("V");
        assertThat(setter.children).hasSize(2);

        var setterParam = (RealElement) setter.children.getFirst();
        assertThat(setterParam.type).isNotNull();
        assertThat(setterParam.type.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(setterParam.description()).isEqualTo("Element(parameter foo:Ljava/lang/String;)");

        var setterCodeBlock = (CodeBlock) setter.children.getLast();
        assertThat(setterCodeBlock.statements).hasSize(1);
        var assignmentStatement = setterCodeBlock.statements.getFirst();
        assertThat(assignmentStatement.children).hasSize(1);

        var propAssignmentChainable = (RealExpression) assignmentStatement.children.getFirst();
        assertThat(propAssignmentChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(propAssignmentChainable.content()).hasSize(3);

        loadExpression = (RealExpression) propAssignmentChainable.content().getFirst();
        assertThat(loadExpression.expressionType).isEqualTo(LOAD);
        assertThat(loadExpression.description()).isEqualTo("Expression(load this)");
        assertThat(loadExpression.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(loadExpression.slot).isEqualTo(0);
        assertThat(loadExpression.content()).isEmpty();

        loadExpression = (RealExpression) propAssignmentChainable.content().get(1);
        assertThat(loadExpression.expressionType).isEqualTo(LOAD);
        assertThat(loadExpression.description()).isEqualTo("Expression(load foo)");
        assertThat(loadExpression.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(loadExpression.slot).isEqualTo(1);
        assertThat(loadExpression.content()).isEmpty();

        var propAssignment = (RealExpression) propAssignmentChainable.content().getLast();
        assertThat(propAssignment.expressionType).isEqualTo(PROP_ASSIGNMENT);
        assertThat(propAssignment.description()).isEqualTo("Expression(prop_assignment foo)");
        assertThat(propAssignment.ownerDescriptorString).isEqualTo("Lcom/example/Example;");
        assertThat(propAssignment.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(propAssignment.invocation).isEqualTo(PUT_FIELD);
        assertThat(propAssignment.content()).isEmpty();
    }

    @Test
    public void parseClassWithSimpleFunction() {
        var astFile = astForCode("""
                package com.example
                import java.math.BigInteger
                class Example {
                fun foo(): BigInteger {}
                }""");
        var root = astFile.rootElements.getFirst();
        var classBody = (ClassBody) root.children.getFirst();
        assertThat(classBody.children).hasSize(2);

        var defaultConstructor = classBody.children.getFirst();
        assertThat(defaultConstructor.type).isNull();
        assertThat(defaultConstructor.description()).isEqualTo("Element(primary_constructor <init>)");

        var funDeclaration = classBody.children.getLast();
        assertThat(funDeclaration.type).isNotNull();
        assertThat(funDeclaration.type.descriptorString()).isEqualTo("Ljava/math/BigInteger;");
    }

    @Test
    public void parseClassWithFunctionWithParameters() {
        var astFile = astForCode("""
                package com.example
                class Example {
                fun foo(bar: Int, baz: Long) {}
                }""");
        var root = astFile.rootElements.getFirst();
        var classBody = (ClassBody) root.children.getLast();
        var funDeclaration = classBody.children.getLast();
        assertThat(funDeclaration.type).isNull();
        var funParam1 = (RealElement) funDeclaration.children.getFirst();
        assertThat(funParam1.type).isNotNull();
        assertThat(funParam1.type.descriptorString()).isEqualTo("I");
        var funParam2 = (RealElement) funDeclaration.children.get(1);
        assertThat(funParam2.type).isNotNull();
        assertThat(funParam2.type.descriptorString()).isEqualTo("J");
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
        var chainable = verifyMainUntilStatementExpression(astFile);
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.children).hasSize(2);
        var propAccess = (RealExpression) chainable.children.getFirst();
        assertThat(propAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propAccess.invocation).isEqualTo(GET_STATIC);
        assertThat(propAccess.ownerDescriptorString).isEqualTo("Ljava/lang/System;");
        assertThat(propAccess.identifiers).hasSize(1);
        assertThat(propAccess.identifiers.getFirst().identifier).isEqualTo("out");
        assertThat(propAccess.descriptorString()).isEqualTo("Ljava/io/PrintStream;");
        assertThat(propAccess.children).isEmpty();

        var funCall = (RealExpression) chainable.children.getLast();
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCall.ownerDescriptorString).isEqualTo("Ljava/io/PrintStream;");
        assertThat(funCall.identifiers).hasSize(1);
        assertThat(funCall.identifiers.getFirst().identifier).isEqualTo("println");
        assertThat(funCall.descriptorString()).isEqualTo("V");
        assertThat(funCall.typeDescriptorString).isEqualTo("(Ljava/lang/String;)V");
        assertThat(funCall.children).hasSize(1);

        var funCallParam = (RealExpression) funCall.children.getFirst();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.ownerDescriptorString).isNull();
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.typeDescriptorString).isNull();
        assertThat(funCallParam.children).hasSize(1);
        var funCallParamString = (ConstantExpression) funCallParam.children.getFirst();
        assertThat(funCallParamString.value).isEqualTo("Hello, World!");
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
        var chainable = verifyMainUntilStatementExpression(astFile);
        assertThat(chainable.children).hasSize(2);
        var funCall = (RealExpression) chainable.children.getLast();
        assertThat(funCall.children).hasSize(1);
        var funCallParam = (RealExpression) funCall.children.getFirst();
        assertThat(funCallParam.children).hasSize(1);
        var funCallParamAdd = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamAdd.description()).isEqualTo("Expression(add)");
        assertThat(funCallParamAdd.expressionType).isEqualTo(ADD);
        assertThat(funCallParamAdd.ownerDescriptorString).isNull();
        assertThat(funCallParamAdd.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamAdd.content()).hasSize(4);

        var funCallParamConstant1 = (ConstantExpression) funCallParamAdd.content().get(0);
        assertThat(funCallParamConstant1.description()).isEqualTo("ConstantExpression(\"Hello, \")");
        assertThat(funCallParamConstant1.descriptorString()).isEqualTo("Ljava/lang/String;");

        var funCallParamChainable1 = (RealExpression) funCallParamAdd.content().get(1);
        assertThat(funCallParamChainable1.description()).isEqualTo("Expression(chainable)");
        assertThat(funCallParamChainable1.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable1.content()).hasSize(2);

        var funCallParamArrayLoad1 = (RealExpression) funCallParamChainable1.content().getFirst();
        assertThat(funCallParamArrayLoad1.expressionType).isEqualTo(LOAD);
        assertThat(funCallParamArrayLoad1.description()).isEqualTo("Expression(load args)");
        assertThat(funCallParamArrayLoad1.descriptorString()).isEqualTo("[Ljava/lang/String;");
        assertThat(funCallParamArrayLoad1.slot).isEqualTo(0);
        assertThat(funCallParamArrayLoad1.content()).isEmpty();

        var funCallParamArray1 = (RealExpression) funCallParamChainable1.content().getLast();
        assertThat(funCallParamArray1.description()).isEqualTo("Expression(indexing)");
        assertThat(funCallParamArray1.expressionType).isEqualTo(INDEXING);
        assertThat(funCallParamArray1.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamArray1.parent).isEqualTo(funCallParamChainable1);
        assertThat(funCallParamArray1.content()).hasSize(1);
        var funCallParamArrayIndex1 = (ConstantExpression) funCallParamArray1.content().getFirst();
        assertThat(funCallParamArrayIndex1.description()).isEqualTo("ConstantExpression(0)");

        var funCallParamConstant2 = (ConstantExpression) funCallParamAdd.content().get(2);
        assertThat(funCallParamConstant2.description()).isEqualTo("ConstantExpression(\" and \")");
        assertThat(funCallParamConstant2.descriptorString()).isEqualTo("Ljava/lang/String;");

        var funCallParamChainable2 = (RealExpression) funCallParamAdd.content().get(3);
        assertThat(funCallParamChainable2.description()).isEqualTo("Expression(chainable)");
        assertThat(funCallParamChainable2.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable2.content()).hasSize(2);

        var funCallParamArrayLoad2 = (RealExpression) funCallParamChainable2.content().getFirst();
        assertThat(funCallParamArrayLoad2.expressionType).isEqualTo(LOAD);
        assertThat(funCallParamArrayLoad2.description()).isEqualTo("Expression(load args)");
        assertThat(funCallParamArrayLoad2.descriptorString()).isEqualTo("[Ljava/lang/String;");
        assertThat(funCallParamArrayLoad2.slot).isEqualTo(0);
        assertThat(funCallParamArrayLoad2.content()).isEmpty();

        var funCallParamArray2 = (RealExpression) funCallParamChainable2.content().getLast();
        assertThat(funCallParamArray2.description()).isEqualTo("Expression(indexing)");
        assertThat(funCallParamArray2.expressionType).isEqualTo(INDEXING);
        assertThat(funCallParamArray2.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamArray2.parent).isEqualTo(funCallParamChainable2);
        assertThat(funCallParamArray2.content()).hasSize(1);

        var funCallParamArrayIndex2 = (ConstantExpression) funCallParamArray2.content().getFirst();
        assertThat(funCallParamArrayIndex2.description()).isEqualTo("ConstantExpression(1)");

        print(astFile);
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
        var chainable = verifyMainUntilStatementExpression(astFile);
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.children).hasSize(2);
        var propAccess = (RealExpression) chainable.children.getFirst();
        assertThat(propAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propAccess.invocation).isEqualTo(GET_STATIC);
        assertThat(propAccess.ownerDescriptorString).isEqualTo("Ljava/lang/System;");
        assertThat(propAccess.identifiers).hasSize(1);
        assertThat(propAccess.identifiers.getFirst().identifier).isEqualTo("out");
        assertThat(propAccess.descriptorString()).isEqualTo("Ljava/io/PrintStream;");
        assertThat(propAccess.children).isEmpty();

        var funCall = (RealExpression) chainable.children.getLast();
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCall.ownerDescriptorString).isEqualTo("Ljava/io/PrintStream;");
        assertThat(funCall.identifiers).hasSize(1);
        assertThat(funCall.identifiers.getFirst().identifier).isEqualTo("println");
        assertThat(funCall.descriptorString()).isEqualTo("V");
        assertThat(funCall.typeDescriptorString).isEqualTo("(Ljava/lang/String;)V");
        assertThat(funCall.children).hasSize(1);

        var funCallParam = (RealExpression) funCall.children.getFirst();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.ownerDescriptorString).isNull();
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.typeDescriptorString).isNull();
        assertThat(funCallParam.children).hasSize(1);

        var funCallParamChainable = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable.content()).hasSize(2);

        var funCallParamFactory = (RealExpression) funCallParamChainable.content().get(0);
        assertThat(funCallParamFactory.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamFactory.invocation).isEqualTo(INVOKE_STATIC);
        assertThat(funCallParamFactory.ownerDescriptorString)
                .isEqualTo("Lorg/oolang/test/OldSchoolFunctionProperty;");
        assertThat(funCallParamFactory.identifiers).hasSize(1);
        assertThat(funCallParamFactory.identifiers.getFirst().identifier).isEqualTo("createPrincipal");
        assertThat(funCallParamFactory.descriptorString()).isEqualTo("Ljava/security/Principal;");
        assertThat(funCallParamFactory.typeDescriptorString).isEqualTo("()Ljava/security/Principal;");
        assertThat(funCallParamFactory.children).isEmpty();

        var funCallParamFunPropAccess = (RealExpression) funCallParamChainable.content().get(1);
        assertThat(funCallParamFunPropAccess.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamFunPropAccess.invocation).isEqualTo(INVOKE_INTERFACE);
        assertThat(funCallParamFunPropAccess.ownerDescriptorString).isEqualTo("Ljava/security/Principal;");
        assertThat(funCallParamFunPropAccess.identifiers).hasSize(1);
        assertThat(funCallParamFunPropAccess.identifiers.getFirst().identifier).isEqualTo("getName");
        assertThat(funCallParamFunPropAccess.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess.typeDescriptorString).isEqualTo("()Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess.children).isEmpty();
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
        var chainable = verifyMainUntilStatementExpression(astFile);
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.children).hasSize(2);
        var propAccess = (RealExpression) chainable.children.getFirst();
        assertThat(propAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propAccess.invocation).isEqualTo(GET_STATIC);
        assertThat(propAccess.ownerDescriptorString).isEqualTo("Ljava/lang/System;");
        assertThat(propAccess.identifiers).hasSize(1);
        assertThat(propAccess.identifiers.getFirst().identifier).isEqualTo("out");
        assertThat(propAccess.descriptorString()).isEqualTo("Ljava/io/PrintStream;");
        assertThat(propAccess.children).isEmpty();

        var funCall = (RealExpression) chainable.children.getLast();
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCall.ownerDescriptorString).isEqualTo("Ljava/io/PrintStream;");
        assertThat(funCall.identifiers).hasSize(1);
        assertThat(funCall.identifiers.getFirst().identifier).isEqualTo("println");
        assertThat(funCall.descriptorString()).isEqualTo("V");
        assertThat(funCall.typeDescriptorString).isEqualTo("(Ljava/lang/String;)V");
        assertThat(funCall.children).hasSize(1);

        var funCallParam = (RealExpression) funCall.children.getFirst();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.ownerDescriptorString).isNull();
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.typeDescriptorString).isNull();
        assertThat(funCallParam.children).hasSize(1);

        var funCallParamChainable = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable.content()).hasSize(3);

        var funCallParamNew = (RealExpression) funCallParamChainable.content().get(0);
        assertThat(funCallParamNew.expressionType).isEqualTo(NEW);
        assertThat(funCallParamNew.parent).isEqualTo(funCallParamChainable);
        assertThat(funCallParamNew.descriptorString()).isEqualTo("Lorg/oolang/test/OldSchoolFunctionProperty;");

        var funCallParamClassInstantiation = (RealExpression) funCallParamChainable.content().get(1);
        assertThat(funCallParamClassInstantiation.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamClassInstantiation.parent).isEqualTo(funCallParamChainable);
        assertThat(funCallParamClassInstantiation.type).isNotNull();
        assertThat(funCallParamClassInstantiation.type.description())
                .isEqualTo("Type(OldSchoolFunctionProperty)");
        assertThat(funCallParamClassInstantiation.invocation).isEqualTo(INVOKE_SPECIAL);
        assertThat(funCallParamClassInstantiation.ownerDescriptorString)
                .isEqualTo("Lorg/oolang/test/OldSchoolFunctionProperty;");
        assertThat(funCallParamClassInstantiation.identifiers).hasSize(1);
        assertThat(funCallParamClassInstantiation.identifiers.getFirst().identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(funCallParamClassInstantiation.descriptorString())
                .isEqualTo("Lorg/oolang/test/OldSchoolFunctionProperty;");
        assertThat(funCallParamClassInstantiation.typeDescriptorString).isEqualTo("()V");
        assertThat(funCallParamClassInstantiation.content()).isEmpty();

        var funCallParamFunPropAccess = (RealExpression) funCallParamChainable.content().get(2);
        assertThat(funCallParamFunPropAccess.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamFunPropAccess.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCallParamFunPropAccess.ownerDescriptorString)
                .isEqualTo("Lorg/oolang/test/OldSchoolFunctionProperty;");
        assertThat(funCallParamFunPropAccess.identifiers).hasSize(1);
        assertThat(funCallParamFunPropAccess.identifiers.getFirst().identifier).isEqualTo("getName");
        assertThat(funCallParamFunPropAccess.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess.typeDescriptorString).isEqualTo("()Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess.children).isEmpty();
    }

    /// tests `com.example.OolangFunctionProperty` (present in src/test/resources -> oolang-classes)
    @Test
    public void parseClassWithMainFunctionAndOolangFunctionPropertyAccess1() {
        var astFile = astForCode("""
                package com.example
                class Example {
                static fun main(args: Array<String>) {
                System.out.println(new OolangFunctionProperty().name)
                }
                }""");
        var chainable = verifyMainUntilStatementExpression(astFile);
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.children).hasSize(2);
        var propAccess = (RealExpression) chainable.children.getFirst();
        assertThat(propAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propAccess.invocation).isEqualTo(GET_STATIC);
        assertThat(propAccess.ownerDescriptorString).isEqualTo("Ljava/lang/System;");
        assertThat(propAccess.identifiers).hasSize(1);
        assertThat(propAccess.identifiers.getFirst().identifier).isEqualTo("out");
        assertThat(propAccess.descriptorString()).isEqualTo("Ljava/io/PrintStream;");
        assertThat(propAccess.children).isEmpty();

        var funCall = (RealExpression) chainable.children.getLast();
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCall.ownerDescriptorString).isEqualTo("Ljava/io/PrintStream;");
        assertThat(funCall.identifiers).hasSize(1);
        assertThat(funCall.identifiers.getFirst().identifier).isEqualTo("println");
        assertThat(funCall.descriptorString()).isEqualTo("V");
        assertThat(funCall.typeDescriptorString).isEqualTo("(Ljava/lang/String;)V");
        assertThat(funCall.children).hasSize(1);

        var funCallParam = (RealExpression) funCall.children.getFirst();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.ownerDescriptorString).isNull();
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.typeDescriptorString).isNull();
        assertThat(funCallParam.children).hasSize(1);

        var funCallParamChainable = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable.content()).hasSize(3);

        var funCallParamNew = (RealExpression) funCallParamChainable.content().get(0);
        assertThat(funCallParamNew.expressionType).isEqualTo(NEW);
        assertThat(funCallParamNew.parent).isEqualTo(funCallParamChainable);
        assertThat(funCallParamNew.descriptorString()).isEqualTo("Lcom/example/OolangFunctionProperty;");

        var funCallParamClassInstantiation = (RealExpression) funCallParamChainable.content().get(1);
        assertThat(funCallParamClassInstantiation.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamClassInstantiation.parent).isEqualTo(funCallParamChainable);
        assertThat(funCallParamClassInstantiation.type).isNotNull();
        assertThat(funCallParamClassInstantiation.type.description())
                .isEqualTo("Type(OolangFunctionProperty)");
        assertThat(funCallParamClassInstantiation.invocation).isEqualTo(INVOKE_SPECIAL);
        assertThat(funCallParamClassInstantiation.ownerDescriptorString)
                .isEqualTo("Lcom/example/OolangFunctionProperty;");
        assertThat(funCallParamClassInstantiation.identifiers).hasSize(1);
        assertThat(funCallParamClassInstantiation.identifiers.getFirst().identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(funCallParamClassInstantiation.descriptorString())
                .isEqualTo("Lcom/example/OolangFunctionProperty;");
        assertThat(funCallParamClassInstantiation.typeDescriptorString).isEqualTo("()V");
        assertThat(funCallParamClassInstantiation.content()).isEmpty();

        var funCallParamFunPropAccess = (RealExpression) funCallParamChainable.content().get(2);
        assertThat(funCallParamFunPropAccess.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamFunPropAccess.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCallParamFunPropAccess.ownerDescriptorString)
                .isEqualTo("Lcom/example/OolangFunctionProperty;");
        assertThat(funCallParamFunPropAccess.identifiers).hasSize(1);
        assertThat(funCallParamFunPropAccess.identifiers.getFirst().identifier).isEqualTo("name");
        assertThat(funCallParamFunPropAccess.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess.typeDescriptorString).isEqualTo("()Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess.children).isEmpty();
    }

    @Test
    public void parseClassWithMainFunctionAndOolangFunctionPropertyAccess2() {
        var astFile = astForCode("""
                package com.example
                class Example {
                static fun main(args: Array<String>) {
                System.out.println(OolangFunctionProperty.createPrincipal().name)
                }
                }""");
        var chainable = verifyMainUntilStatementExpression(astFile);
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.children).hasSize(2);
        var propAccess = (RealExpression) chainable.children.getFirst();
        assertThat(propAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propAccess.invocation).isEqualTo(GET_STATIC);
        assertThat(propAccess.ownerDescriptorString).isEqualTo("Ljava/lang/System;");
        assertThat(propAccess.identifiers).hasSize(1);
        assertThat(propAccess.identifiers.getFirst().identifier).isEqualTo("out");
        assertThat(propAccess.descriptorString()).isEqualTo("Ljava/io/PrintStream;");
        assertThat(propAccess.children).isEmpty();

        var funCall = (RealExpression) chainable.children.getLast();
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCall.ownerDescriptorString).isEqualTo("Ljava/io/PrintStream;");
        assertThat(funCall.identifiers).hasSize(1);
        assertThat(funCall.identifiers.getFirst().identifier).isEqualTo("println");
        assertThat(funCall.descriptorString()).isEqualTo("V");
        assertThat(funCall.typeDescriptorString).isEqualTo("(Ljava/lang/String;)V");
        assertThat(funCall.children).hasSize(1);

        var funCallParam = (RealExpression) funCall.children.getFirst();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.ownerDescriptorString).isNull();
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.typeDescriptorString).isNull();
        assertThat(funCallParam.children).hasSize(1);

        var funCallParamChainable = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable.content()).hasSize(2);

        var funCallParamFactory = (RealExpression) funCallParamChainable.content().get(0);
        assertThat(funCallParamFactory.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamFactory.invocation).isEqualTo(INVOKE_STATIC);
        assertThat(funCallParamFactory.ownerDescriptorString)
                .isEqualTo("Lcom/example/OolangFunctionProperty;");
        assertThat(funCallParamFactory.identifiers).hasSize(1);
        assertThat(funCallParamFactory.identifiers.getFirst().identifier).isEqualTo("createPrincipal");
        assertThat(funCallParamFactory.descriptorString()).isEqualTo("Ljava/security/Principal;");
        assertThat(funCallParamFactory.typeDescriptorString).isEqualTo("()Ljava/security/Principal;");
        assertThat(funCallParamFactory.children).isEmpty();

        var funCallParamFunPropAccess = (RealExpression) funCallParamChainable.content().get(1);
        assertThat(funCallParamFunPropAccess.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamFunPropAccess.invocation).isEqualTo(INVOKE_INTERFACE);
        assertThat(funCallParamFunPropAccess.ownerDescriptorString).isEqualTo("Ljava/security/Principal;");
        assertThat(funCallParamFunPropAccess.identifiers).hasSize(1);
        assertThat(funCallParamFunPropAccess.identifiers.getFirst().identifier).isEqualTo("getName");
        assertThat(funCallParamFunPropAccess.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess.typeDescriptorString).isEqualTo("()Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess.children).isEmpty();
    }

    @Test
    public void parseClassWithMainFunctionAndOolangFunctionPropertyAccess3() {
        var astFile = astForCodes("""
                        package com.example
                        class OolangFunctionProperty2 {
                        val name = ""
                        }"""
                , """
                        package com.example
                        class Example {
                        static fun main(args: Array<String>) {
                        System.out.println(new OolangFunctionProperty2().name)
                        }
                        }""");
        var chainable = verifyMainUntilStatementExpression(astFile);
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.children).hasSize(2);
        var propAccess = (RealExpression) chainable.children.getFirst();
        assertThat(propAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propAccess.invocation).isEqualTo(GET_STATIC);
        assertThat(propAccess.ownerDescriptorString).isEqualTo("Ljava/lang/System;");
        assertThat(propAccess.identifiers).hasSize(1);
        assertThat(propAccess.identifiers.getFirst().identifier).isEqualTo("out");
        assertThat(propAccess.descriptorString()).isEqualTo("Ljava/io/PrintStream;");
        assertThat(propAccess.children).isEmpty();

        var funCall = (RealExpression) chainable.children.getLast();
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCall.ownerDescriptorString).isEqualTo("Ljava/io/PrintStream;");
        assertThat(funCall.identifiers).hasSize(1);
        assertThat(funCall.identifiers.getFirst().identifier).isEqualTo("println");
        assertThat(funCall.descriptorString()).isEqualTo("V");
        assertThat(funCall.typeDescriptorString).isEqualTo("(Ljava/lang/String;)V");
        assertThat(funCall.children).hasSize(1);

        var funCallParam = (RealExpression) funCall.children.getFirst();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.ownerDescriptorString).isNull();
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.typeDescriptorString).isNull();
        assertThat(funCallParam.children).hasSize(1);

        var funCallParamChainable = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable.content()).hasSize(3);

        var funCallParamNew = (RealExpression) funCallParamChainable.content().get(0);
        assertThat(funCallParamNew.expressionType).isEqualTo(NEW);
        assertThat(funCallParamNew.parent).isEqualTo(funCallParamChainable);
        assertThat(funCallParamNew.descriptorString()).isEqualTo("Lcom/example/OolangFunctionProperty2;");

        var funCallParamClassInstantiation = (RealExpression) funCallParamChainable.content().get(1);
        assertThat(funCallParamClassInstantiation.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamClassInstantiation.parent).isEqualTo(funCallParamChainable);
        assertThat(funCallParamClassInstantiation.type).isNotNull();
        assertThat(funCallParamClassInstantiation.type.description())
                .isEqualTo("Type(OolangFunctionProperty2)");
        assertThat(funCallParamClassInstantiation.invocation).isEqualTo(INVOKE_SPECIAL);
        assertThat(funCallParamClassInstantiation.ownerDescriptorString)
                .isEqualTo("Lcom/example/OolangFunctionProperty2;");
        assertThat(funCallParamClassInstantiation.identifiers).hasSize(1);
        assertThat(funCallParamClassInstantiation.identifiers.getFirst().identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(funCallParamClassInstantiation.descriptorString())
                .isEqualTo("Lcom/example/OolangFunctionProperty2;");
        assertThat(funCallParamClassInstantiation.typeDescriptorString).isEqualTo("()V");
        assertThat(funCallParamClassInstantiation.content()).isEmpty();

        var funCallParamFunPropAccess = (RealExpression) funCallParamChainable.content().get(2);
        assertThat(funCallParamFunPropAccess.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamFunPropAccess.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCallParamFunPropAccess.ownerDescriptorString)
                .isEqualTo("Lcom/example/OolangFunctionProperty2;");
        assertThat(funCallParamFunPropAccess.identifiers).hasSize(1);
        assertThat(funCallParamFunPropAccess.identifiers.getFirst().identifier).isEqualTo("name");
        assertThat(funCallParamFunPropAccess.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess.typeDescriptorString).isEqualTo("()Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess.children).isEmpty();
    }

    @Test
    public void parseClassWithMainFunctionAndOolangFunctionPropertyAssignAndAccess1() {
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
        var codeBlock = verifyMainUntilCodeBlock(astFile);
        assertThat(codeBlock.statements).hasSize(3);

        // statement 1: `val oolangInstance = new OolangFunctionProperty2()`
        var statement = codeBlock.statements.get(0);

        var chainable = (RealExpression) statement.children.getFirst();
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.children).hasSize(2);

        var variableStoreChainable = (RealExpression) chainable.children.getFirst();
        assertThat(variableStoreChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(variableStoreChainable.content()).hasSize(2);

        var variableValueNew = (RealExpression) variableStoreChainable.content().get(0);
        assertThat(variableValueNew.expressionType).isEqualTo(NEW);
        assertThat(variableValueNew.parent).isEqualTo(variableStoreChainable);
        assertThat(variableValueNew.descriptorString())
                .isEqualTo("Lorg/oolang/test/OldSchoolMutableFunctionProperty;");

        var variableValueInstantiation = (RealExpression) variableStoreChainable.content().get(1);
        assertThat(variableValueInstantiation.expressionType).isEqualTo(FUN_CALL);
        assertThat(variableValueInstantiation.parent).isEqualTo(variableStoreChainable);
        assertThat(variableValueInstantiation.type).isNotNull();
        assertThat(variableValueInstantiation.type.description())
                .isEqualTo("Type(OldSchoolMutableFunctionProperty)");
        assertThat(variableValueInstantiation.invocation).isEqualTo(INVOKE_SPECIAL);
        assertThat(variableValueInstantiation.ownerDescriptorString)
                .isEqualTo("Lorg/oolang/test/OldSchoolMutableFunctionProperty;");
        assertThat(variableValueInstantiation.identifiers).hasSize(1);
        assertThat(variableValueInstantiation.identifiers.getFirst().identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(variableValueInstantiation.descriptorString())
                .isEqualTo("Lorg/oolang/test/OldSchoolMutableFunctionProperty;");
        assertThat(variableValueInstantiation.typeDescriptorString).isEqualTo("()V");
        assertThat(variableValueInstantiation.content()).isEmpty();

        var variableStore = (RealExpression) chainable.children.getLast();
        assertThat(variableStore.expressionType).isEqualTo(VARIABLE_STORE);
        assertThat(variableStore.invocation).isNull();
        assertThat(variableStore.identifiers).hasSize(1);
        assertThat(variableStore.identifiers.getFirst().identifier).isEqualTo("oolangInstance");
        assertThat(variableStore.slot).isEqualTo(0);
        assertThat(variableStore.descriptorString())
                .isEqualTo("Lorg/oolang/test/OldSchoolMutableFunctionProperty;");
        assertThat(variableStore.children).isEmpty();

        // statement 2: `oolangInstance.name = "World!"`
        statement = codeBlock.statements.get(1);

        var propAssignmentChainable = (RealExpression) statement.children.getFirst();
        assertThat(propAssignmentChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(propAssignmentChainable.content()).hasSize(3);

        var loadVariable1 = (RealExpression) propAssignmentChainable.content().get(0);
        assertThat(loadVariable1.expressionType).isEqualTo(LOAD);
        assertThat(loadVariable1.description()).isEqualTo("Expression(load oolangInstance)");
        assertThat(loadVariable1.descriptorString())
                .isEqualTo("Lorg/oolang/test/OldSchoolMutableFunctionProperty;");
        assertThat(loadVariable1.slot).isEqualTo(0);
        assertThat(loadVariable1.content()).isEmpty();

        var constant = (ConstantExpression) propAssignmentChainable.content().get(1);
        assertThat(constant.value).isEqualTo("World!");

        var propAssignment = (RealExpression) propAssignmentChainable.content().get(2);
        assertThat(propAssignment.expressionType).isEqualTo(FUN_CALL);
        assertThat(propAssignment.description()).isEqualTo("Expression(fun_call setName)");
        assertThat(propAssignment.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(propAssignment.ownerDescriptorString)
                .isEqualTo("Lorg/oolang/test/OldSchoolMutableFunctionProperty;");
        assertThat(propAssignment.descriptorString()).isEqualTo("V");
        assertThat(propAssignment.typeDescriptorString).isEqualTo("(Ljava/lang/String;)V");
        assertThat(propAssignment.content()).isEmpty();

        // statement 3: `System.out.println("Hello, " + oolangInstance.name)`
        statement = codeBlock.statements.get(2);

        var funCallParamChainable1 = (RealExpression) statement.children.getFirst();
        assertThat(funCallParamChainable1.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable1.content()).hasSize(2);

        var propAccess = (RealExpression) funCallParamChainable1.children.getFirst();
        assertThat(propAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propAccess.invocation).isEqualTo(GET_STATIC);
        assertThat(propAccess.ownerDescriptorString).isEqualTo("Ljava/lang/System;");
        assertThat(propAccess.identifiers).hasSize(1);
        assertThat(propAccess.identifiers.getFirst().identifier).isEqualTo("out");
        assertThat(propAccess.descriptorString()).isEqualTo("Ljava/io/PrintStream;");
        assertThat(propAccess.children).isEmpty();

        var funCall = (RealExpression) funCallParamChainable1.children.getLast();
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCall.ownerDescriptorString).isEqualTo("Ljava/io/PrintStream;");
        assertThat(funCall.identifiers).hasSize(1);
        assertThat(funCall.identifiers.getFirst().identifier).isEqualTo("println");
        assertThat(funCall.descriptorString()).isEqualTo("V");
        assertThat(funCall.typeDescriptorString).isEqualTo("(Ljava/lang/String;)V");
        assertThat(funCall.children).hasSize(1);

        var funCallParam = (RealExpression) funCall.children.getFirst();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.ownerDescriptorString).isNull();
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.typeDescriptorString).isNull();
        assertThat(funCallParam.children).hasSize(1);

        var funCallParamFunPropAccess1 = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamFunPropAccess1.description()).isEqualTo("Expression(add)");
        assertThat(funCallParamFunPropAccess1.expressionType).isEqualTo(ADD);
        assertThat(funCallParamFunPropAccess1.ownerDescriptorString).isNull();
        assertThat(funCallParamFunPropAccess1.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess1.content()).hasSize(2);

        var funCallParamConstant = (ConstantExpression) funCallParamFunPropAccess1.content().getFirst();
        assertThat(funCallParamConstant.description()).isEqualTo("ConstantExpression(\"Hello, \")");
        assertThat(funCallParamConstant.descriptorString()).isEqualTo("Ljava/lang/String;");

        var funCallParamChainable2 = (RealExpression) funCallParamFunPropAccess1.content().getLast();
        assertThat(funCallParamChainable2.description()).isEqualTo("Expression(chainable)");
        assertThat(funCallParamChainable2.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable2.content()).hasSize(2);

        var loadVariable2 = (RealExpression) funCallParamChainable2.content().getFirst();
        assertThat(loadVariable2.expressionType).isEqualTo(LOAD);
        assertThat(loadVariable2.description()).isEqualTo("Expression(load oolangInstance)");
        assertThat(loadVariable2.descriptorString())
                .isEqualTo("Lorg/oolang/test/OldSchoolMutableFunctionProperty;");
        assertThat(loadVariable2.slot).isEqualTo(0);
        assertThat(loadVariable2.content()).isEmpty();

        var funCallParamFunPropAccess2 = (RealExpression) funCallParamChainable2.content().getLast();
        assertThat(funCallParamFunPropAccess2.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamFunPropAccess2.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCallParamFunPropAccess2.ownerDescriptorString)
                .isEqualTo("Lorg/oolang/test/OldSchoolMutableFunctionProperty;");
        assertThat(funCallParamFunPropAccess2.identifiers).hasSize(1);
        assertThat(funCallParamFunPropAccess2.identifiers.getFirst().identifier).isEqualTo("getName");
        assertThat(funCallParamFunPropAccess2.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess2.typeDescriptorString).isEqualTo("()Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess2.children).isEmpty();
    }

    @Test
    public void parseClassWithMainFunctionAndOolangFunctionPropertyAssignAndAccess2() {
        var astFile = astForCode("""
                package com.example
                class Example {
                static fun main(args: Array<String>) {
                val oolangInstance = new OolangMutableFunctionProperty()
                oolangInstance.name = "World!"
                System.out.println("Hello, " + oolangInstance.name)
                }
                }""");
        var codeBlock = verifyMainUntilCodeBlock(astFile);
        assertThat(codeBlock.statements).hasSize(3);

        // statement 1: `val oolangInstance = new OolangFunctionProperty2()`
        var statement = codeBlock.statements.get(0);

        var chainable = (RealExpression) statement.children.getFirst();
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.children).hasSize(2);

        var variableStoreChainable = (RealExpression) chainable.children.getFirst();
        assertThat(variableStoreChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(variableStoreChainable.content()).hasSize(2);

        var variableValueNew = (RealExpression) variableStoreChainable.content().get(0);
        assertThat(variableValueNew.expressionType).isEqualTo(NEW);
        assertThat(variableValueNew.parent).isEqualTo(variableStoreChainable);
        assertThat(variableValueNew.descriptorString())
                .isEqualTo("Lcom/example/OolangMutableFunctionProperty;");

        var variableValueInstantiation = (RealExpression) variableStoreChainable.content().get(1);
        assertThat(variableValueInstantiation.expressionType).isEqualTo(FUN_CALL);
        assertThat(variableValueInstantiation.parent).isEqualTo(variableStoreChainable);
        assertThat(variableValueInstantiation.type).isNotNull();
        assertThat(variableValueInstantiation.type.description())
                .isEqualTo("Type(OolangMutableFunctionProperty)");
        assertThat(variableValueInstantiation.invocation).isEqualTo(INVOKE_SPECIAL);
        assertThat(variableValueInstantiation.ownerDescriptorString)
                .isEqualTo("Lcom/example/OolangMutableFunctionProperty;");
        assertThat(variableValueInstantiation.identifiers).hasSize(1);
        assertThat(variableValueInstantiation.identifiers.getFirst().identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(variableValueInstantiation.descriptorString())
                .isEqualTo("Lcom/example/OolangMutableFunctionProperty;");
        assertThat(variableValueInstantiation.typeDescriptorString).isEqualTo("()V");
        assertThat(variableValueInstantiation.content()).isEmpty();

        var variableStore = (RealExpression) chainable.children.getLast();
        assertThat(variableStore.expressionType).isEqualTo(VARIABLE_STORE);
        assertThat(variableStore.invocation).isNull();
        assertThat(variableStore.identifiers).hasSize(1);
        assertThat(variableStore.identifiers.getFirst().identifier).isEqualTo("oolangInstance");
        assertThat(variableStore.slot).isEqualTo(0);
        assertThat(variableStore.descriptorString()).isEqualTo("Lcom/example/OolangMutableFunctionProperty;");
        assertThat(variableStore.children).isEmpty();

        // statement 2: `oolangInstance.name = "World!"`
        statement = codeBlock.statements.get(1);

        var propAssignmentChainable = (RealExpression) statement.children.getFirst();
        assertThat(propAssignmentChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(propAssignmentChainable.content()).hasSize(3);

        var loadVariable1 = (RealExpression) propAssignmentChainable.content().get(0);
        assertThat(loadVariable1.expressionType).isEqualTo(LOAD);
        assertThat(loadVariable1.description()).isEqualTo("Expression(load oolangInstance)");
        assertThat(loadVariable1.descriptorString()).isEqualTo("Lcom/example/OolangMutableFunctionProperty;");
        assertThat(loadVariable1.slot).isEqualTo(0);
        assertThat(loadVariable1.content()).isEmpty();

        var constant = (ConstantExpression) propAssignmentChainable.content().get(1);
        assertThat(constant.value).isEqualTo("World!");

        var propAssignment = (RealExpression) propAssignmentChainable.content().get(2);
        assertThat(propAssignment.expressionType).isEqualTo(FUN_CALL);
        assertThat(propAssignment.description()).isEqualTo("Expression(fun_call name)");
        assertThat(propAssignment.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(propAssignment.ownerDescriptorString)
                .isEqualTo("Lcom/example/OolangMutableFunctionProperty;");
        assertThat(propAssignment.descriptorString()).isEqualTo("V");
        assertThat(propAssignment.typeDescriptorString).isEqualTo("(Ljava/lang/String;)V");
        assertThat(propAssignment.content()).isEmpty();

        // statement 3: `System.out.println("Hello, " + oolangInstance.name)`
        statement = codeBlock.statements.get(2);

        var funCallParamChainable1 = (RealExpression) statement.children.getFirst();
        assertThat(funCallParamChainable1.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable1.content()).hasSize(2);

        var propAccess = (RealExpression) funCallParamChainable1.children.getFirst();
        assertThat(propAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propAccess.invocation).isEqualTo(GET_STATIC);
        assertThat(propAccess.ownerDescriptorString).isEqualTo("Ljava/lang/System;");
        assertThat(propAccess.identifiers).hasSize(1);
        assertThat(propAccess.identifiers.getFirst().identifier).isEqualTo("out");
        assertThat(propAccess.descriptorString()).isEqualTo("Ljava/io/PrintStream;");
        assertThat(propAccess.children).isEmpty();

        var funCall = (RealExpression) funCallParamChainable1.children.getLast();
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCall.ownerDescriptorString).isEqualTo("Ljava/io/PrintStream;");
        assertThat(funCall.identifiers).hasSize(1);
        assertThat(funCall.identifiers.getFirst().identifier).isEqualTo("println");
        assertThat(funCall.descriptorString()).isEqualTo("V");
        assertThat(funCall.typeDescriptorString).isEqualTo("(Ljava/lang/String;)V");
        assertThat(funCall.children).hasSize(1);

        var funCallParam = (RealExpression) funCall.children.getFirst();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.ownerDescriptorString).isNull();
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.typeDescriptorString).isNull();
        assertThat(funCallParam.children).hasSize(1);

        var funCallParamFunPropAccess1 = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamFunPropAccess1.description()).isEqualTo("Expression(add)");
        assertThat(funCallParamFunPropAccess1.expressionType).isEqualTo(ADD);
        assertThat(funCallParamFunPropAccess1.ownerDescriptorString).isNull();
        assertThat(funCallParamFunPropAccess1.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess1.content()).hasSize(2);

        var funCallParamConstant = (ConstantExpression) funCallParamFunPropAccess1.content().getFirst();
        assertThat(funCallParamConstant.description()).isEqualTo("ConstantExpression(\"Hello, \")");
        assertThat(funCallParamConstant.descriptorString()).isEqualTo("Ljava/lang/String;");

        var funCallParamChainable2 = (RealExpression) funCallParamFunPropAccess1.content().getLast();
        assertThat(funCallParamChainable2.description()).isEqualTo("Expression(chainable)");
        assertThat(funCallParamChainable2.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable2.content()).hasSize(2);

        var loadVariable2 = (RealExpression) funCallParamChainable2.content().getFirst();
        assertThat(loadVariable2.expressionType).isEqualTo(LOAD);
        assertThat(loadVariable2.description()).isEqualTo("Expression(load oolangInstance)");
        assertThat(loadVariable2.descriptorString()).isEqualTo("Lcom/example/OolangMutableFunctionProperty;");
        assertThat(loadVariable2.slot).isEqualTo(0);
        assertThat(loadVariable2.content()).isEmpty();

        var funCallParamFunPropAccess2 = (RealExpression) funCallParamChainable2.content().getLast();
        assertThat(funCallParamFunPropAccess2.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamFunPropAccess2.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCallParamFunPropAccess2.ownerDescriptorString)
                .isEqualTo("Lcom/example/OolangMutableFunctionProperty;");
        assertThat(funCallParamFunPropAccess2.identifiers).hasSize(1);
        assertThat(funCallParamFunPropAccess2.identifiers.getFirst().identifier).isEqualTo("name");
        assertThat(funCallParamFunPropAccess2.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess2.typeDescriptorString).isEqualTo("()Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess2.children).isEmpty();
    }

    @Test
    public void parseClassWithMainFunctionAndOolangFunctionPropertyAssignAndAccess3() {
        var astFile = astForCodes("""
                        package com.example
                        class OolangMutableFunctionProperty2 {
                        var name: String
                        }"""
                , """
                        package com.example
                        class Example {
                        static fun main(args: Array<String>) {
                        val oolangInstance = new OolangMutableFunctionProperty2()
                        oolangInstance.name = "World!"
                        System.out.println("Hello, " + oolangInstance.name)
                        }
                        }""");
        var codeBlock = verifyMainUntilCodeBlock(astFile);
        assertThat(codeBlock.statements).hasSize(3);

        // statement 1: `val oolangInstance = new OolangFunctionProperty2()`
        var statement = codeBlock.statements.get(0);

        var chainable = (RealExpression) statement.children.getFirst();
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.children).hasSize(2);

        var variableStoreChainable = (RealExpression) chainable.children.getFirst();
        assertThat(variableStoreChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(variableStoreChainable.content()).hasSize(2);

        var variableValueNew = (RealExpression) variableStoreChainable.content().get(0);
        assertThat(variableValueNew.expressionType).isEqualTo(NEW);
        assertThat(variableValueNew.parent).isEqualTo(variableStoreChainable);
        assertThat(variableValueNew.descriptorString())
                .isEqualTo("Lcom/example/OolangMutableFunctionProperty2;");

        var variableValueInstantiation = (RealExpression) variableStoreChainable.content().get(1);
        assertThat(variableValueInstantiation.expressionType).isEqualTo(FUN_CALL);
        assertThat(variableValueInstantiation.parent).isEqualTo(variableStoreChainable);
        assertThat(variableValueInstantiation.type).isNotNull();
        assertThat(variableValueInstantiation.type.description())
                .isEqualTo("Type(OolangMutableFunctionProperty2)");
        assertThat(variableValueInstantiation.invocation).isEqualTo(INVOKE_SPECIAL);
        assertThat(variableValueInstantiation.ownerDescriptorString)
                .isEqualTo("Lcom/example/OolangMutableFunctionProperty2;");
        assertThat(variableValueInstantiation.identifiers).hasSize(1);
        assertThat(variableValueInstantiation.identifiers.getFirst().identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(variableValueInstantiation.descriptorString())
                .isEqualTo("Lcom/example/OolangMutableFunctionProperty2;");
        assertThat(variableValueInstantiation.typeDescriptorString).isEqualTo("()V");
        assertThat(variableValueInstantiation.content()).isEmpty();

        var variableStore = (RealExpression) chainable.children.getLast();
        assertThat(variableStore.expressionType).isEqualTo(VARIABLE_STORE);
        assertThat(variableStore.invocation).isNull();
        assertThat(variableStore.identifiers).hasSize(1);
        assertThat(variableStore.identifiers.getFirst().identifier).isEqualTo("oolangInstance");
        assertThat(variableStore.slot).isEqualTo(0);
        assertThat(variableStore.descriptorString()).isEqualTo("Lcom/example/OolangMutableFunctionProperty2;");
        assertThat(variableStore.children).isEmpty();

        // statement 2: `oolangInstance.name = "World!"`
        statement = codeBlock.statements.get(1);

        var propAssignmentChainable = (RealExpression) statement.children.getFirst();
        assertThat(propAssignmentChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(propAssignmentChainable.content()).hasSize(3);

        var loadVariable1 = (RealExpression) propAssignmentChainable.content().get(0);
        assertThat(loadVariable1.expressionType).isEqualTo(LOAD);
        assertThat(loadVariable1.description()).isEqualTo("Expression(load oolangInstance)");
        assertThat(loadVariable1.descriptorString()).isEqualTo("Lcom/example/OolangMutableFunctionProperty2;");
        assertThat(loadVariable1.slot).isEqualTo(0);
        assertThat(loadVariable1.content()).isEmpty();

        var constant = (ConstantExpression) propAssignmentChainable.content().get(1);
        assertThat(constant.value).isEqualTo("World!");

        var propAssignment = (RealExpression) propAssignmentChainable.content().get(2);
        assertThat(propAssignment.expressionType).isEqualTo(FUN_CALL);
        assertThat(propAssignment.description()).isEqualTo("Expression(fun_call name)");
        assertThat(propAssignment.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(propAssignment.ownerDescriptorString)
                .isEqualTo("Lcom/example/OolangMutableFunctionProperty2;");
        assertThat(propAssignment.descriptorString()).isEqualTo("V");
        assertThat(propAssignment.typeDescriptorString).isEqualTo("(Ljava/lang/String;)V");
        assertThat(propAssignment.content()).isEmpty();

        // statement 3: `System.out.println("Hello, " + oolangInstance.name)`
        statement = codeBlock.statements.get(2);

        var funCallParamChainable1 = (RealExpression) statement.children.getFirst();
        assertThat(funCallParamChainable1.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable1.content()).hasSize(2);

        var propAccess = (RealExpression) funCallParamChainable1.children.getFirst();
        assertThat(propAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propAccess.invocation).isEqualTo(GET_STATIC);
        assertThat(propAccess.ownerDescriptorString).isEqualTo("Ljava/lang/System;");
        assertThat(propAccess.identifiers).hasSize(1);
        assertThat(propAccess.identifiers.getFirst().identifier).isEqualTo("out");
        assertThat(propAccess.descriptorString()).isEqualTo("Ljava/io/PrintStream;");
        assertThat(propAccess.children).isEmpty();

        var funCall = (RealExpression) funCallParamChainable1.children.getLast();
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCall.ownerDescriptorString).isEqualTo("Ljava/io/PrintStream;");
        assertThat(funCall.identifiers).hasSize(1);
        assertThat(funCall.identifiers.getFirst().identifier).isEqualTo("println");
        assertThat(funCall.descriptorString()).isEqualTo("V");
        assertThat(funCall.typeDescriptorString).isEqualTo("(Ljava/lang/String;)V");
        assertThat(funCall.children).hasSize(1);

        var funCallParam = (RealExpression) funCall.children.getFirst();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.ownerDescriptorString).isNull();
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.typeDescriptorString).isNull();
        assertThat(funCallParam.children).hasSize(1);

        var funCallParamFunPropAccess1 = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamFunPropAccess1.description()).isEqualTo("Expression(add)");
        assertThat(funCallParamFunPropAccess1.expressionType).isEqualTo(ADD);
        assertThat(funCallParamFunPropAccess1.ownerDescriptorString).isNull();
        assertThat(funCallParamFunPropAccess1.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess1.content()).hasSize(2);

        var funCallParamConstant = (ConstantExpression) funCallParamFunPropAccess1.content().getFirst();
        assertThat(funCallParamConstant.description()).isEqualTo("ConstantExpression(\"Hello, \")");
        assertThat(funCallParamConstant.descriptorString()).isEqualTo("Ljava/lang/String;");

        var funCallParamChainable2 = (RealExpression) funCallParamFunPropAccess1.content().getLast();
        assertThat(funCallParamChainable2.description()).isEqualTo("Expression(chainable)");
        assertThat(funCallParamChainable2.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable2.content()).hasSize(2);

        var loadVariable2 = (RealExpression) funCallParamChainable2.content().getFirst();
        assertThat(loadVariable2.expressionType).isEqualTo(LOAD);
        assertThat(loadVariable2.description()).isEqualTo("Expression(load oolangInstance)");
        assertThat(loadVariable2.descriptorString()).isEqualTo("Lcom/example/OolangMutableFunctionProperty2;");
        assertThat(loadVariable2.slot).isEqualTo(0);
        assertThat(loadVariable2.content()).isEmpty();

        var funCallParamFunPropAccess2 = (RealExpression) funCallParamChainable2.content().getLast();
        assertThat(funCallParamFunPropAccess2.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamFunPropAccess2.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCallParamFunPropAccess2.ownerDescriptorString)
                .isEqualTo("Lcom/example/OolangMutableFunctionProperty2;");
        assertThat(funCallParamFunPropAccess2.identifiers).hasSize(1);
        assertThat(funCallParamFunPropAccess2.identifiers.getFirst().identifier).isEqualTo("name");
        assertThat(funCallParamFunPropAccess2.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess2.typeDescriptorString).isEqualTo("()Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess2.children).isEmpty();
    }

    @NonNull CodeBlock verifyMainUntilCodeBlock(AstFile astFile) {
        var root = astFile.rootElements.getFirst();
        var classBody = (ClassBody) root.children.getLast();
        var funDeclaration = classBody.children.getLast();
        assertThat(funDeclaration.type).isNull();
        assertThat(funDeclaration.children).hasSize(2);
        var funParam = (RealElement) funDeclaration.children.getFirst();
        assertThat(funParam.type).isNotNull();
        assertThat(funParam.type.descriptorString()).isEqualTo("[Ljava/lang/String;");
        assertThat(funDeclaration.children.getLast()).isInstanceOf(CodeBlock.class);
        return (CodeBlock) funDeclaration.children.getLast();
    }

    private @NonNull RealExpression verifyMainUntilStatementExpression(AstFile astFile) {
        var codeBlock = verifyMainUntilCodeBlock(astFile);
        var statement = codeBlock.statements.getFirst();
        return (RealExpression) statement.children.getFirst();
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
        var root = astFile.rootElements.getFirst();
        var classBody = (ClassBody) root.children.getFirst();
        assertThat(classBody.children).hasSize(2);
        var property = classBody.children.get(0);
        assertThat(property.type).isNull();
        assertThat(property.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(property.children).hasSize(1);
        var propertyInit = (RealElement) property.children.getFirst();
        assertThat(propertyInit.elementType).isEqualTo(PROPERTY_INITIALIZER);
        var propertyExpression = (ConstantExpression) propertyInit.children.getFirst();
        assertThat(propertyExpression.descriptorString()).isEqualTo("Ljava/lang/String;");

        // we do not check everything this time, full verification is done in previous tests
        var funDeclaration = classBody.children.get(1);
        var codeBlock = (CodeBlock) funDeclaration.children.getLast();
        var statement = codeBlock.statements.getFirst();
        var chainable = (RealExpression) statement.children.getFirst();
        var funCall = (RealExpression) chainable.children.getLast();
        var funCallParam = (RealExpression) funCall.children.getLast();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.ownerDescriptorString).isNull();
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.typeDescriptorString).isNull();
        assertThat(funCallParam.children).hasSize(1);

        var funCallParamPropAccess = (RealExpression) funCallParam.children.getFirst();
        assertThat(funCallParamPropAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(funCallParamPropAccess.description()).isEqualTo("Expression(prop_access PROP)");
        assertThat(funCallParamPropAccess.ownerDescriptorString).isEqualTo("Lcom/example/Example;");
        assertThat(funCallParamPropAccess.invocation).isEqualTo("getStatic");
        assertThat(funCallParamPropAccess.identifiers).hasSize(1);
        assertThat(funCallParamPropAccess.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamPropAccess.children).isEmpty();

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

        var root = astFile.rootElements.getFirst();

        var classBody = (ClassBody) root.children.getLast();
        assertThat(classBody.children).hasSize(4);

        var defaultConstructor = classBody.children.get(0);
        assertThat(defaultConstructor.type).isNull();
        assertThat(defaultConstructor.description()).isEqualTo("Element(primary_constructor <init>)");
        assertThat(defaultConstructor.modifiers).hasSize(1);
        assertThat(defaultConstructor.modifiers.getFirst().modifier).isEqualTo("open");
        assertThat(defaultConstructor.children).hasSize(1);
        var constructorCodeBlock = (ConstructorCodeBlock) defaultConstructor.children.getFirst();
        assertThat(constructorCodeBlock.initBlock.statements).hasSize(1);
        var assignmentStatement = constructorCodeBlock.initBlock.statements.getFirst();
        assertThat(assignmentStatement.children).hasSize(1);

        var assignmentChainable = (RealExpression) assignmentStatement.children.getFirst();
        assertThat(assignmentChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(assignmentChainable.content()).hasSize(3);

        var assignmentLoad = (RealExpression) assignmentChainable.content().getFirst();
        assertThat(assignmentLoad.expressionType).isEqualTo(LOAD);
        assertThat(assignmentLoad.description()).isEqualTo("Expression(load this)");
        assertThat(assignmentLoad.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(assignmentLoad.slot).isEqualTo(0);
        assertThat(assignmentLoad.content()).isEmpty();

        var assignmentValue = (AlreadyVisitedExpression) assignmentChainable.content().get(1);

        var constant = (ConstantExpression) assignmentValue.delegate;
        assertThat(constant.value).isEqualTo("Hello, World!");

        var propAssignment = (RealExpression) assignmentChainable.content().get(2);
        assertThat(propAssignment.expressionType).isEqualTo(PROP_ASSIGNMENT);
        assertThat(propAssignment.description()).isEqualTo("Expression(prop_assignment prop)");
        assertThat(propAssignment.ownerDescriptorString).isEqualTo("Lcom/example/Example;");
        assertThat(propAssignment.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(propAssignment.invocation).isEqualTo(PUT_FIELD);
        assertThat(propAssignment.content()).isEmpty();

        assertThat(constructorCodeBlock.initCall).isNotNull();
        var superCall = constructorCodeBlock.initCall;
        assertThat(superCall.expressionType).isEqualTo(CHAINABLE);
        assertThat(superCall.content()).hasSize(2);

        var superCallLoad = (RealExpression) superCall.content().getFirst();
        assertThat(superCallLoad.expressionType).isEqualTo(LOAD);
        assertThat(superCallLoad.description()).isEqualTo("Expression(load this)");
        assertThat(superCallLoad.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(superCallLoad.slot).isEqualTo(0);
        assertThat(superCallLoad.content()).isEmpty();

        var superFunCall = (RealExpression) superCall.content().getLast();
        assertThat(superFunCall.expressionType).isEqualTo(SUPER_OR_THIS);
        assertThat(superFunCall.type).isNotNull();
        assertThat(superFunCall.invocation).isEqualTo(INVOKE_SPECIAL);
        assertThat(superFunCall.ownerDescriptorString).isEqualTo("Ljava/lang/Object;");
        assertThat(superFunCall.identifiers).hasSize(1);
        assertThat(superFunCall.identifiers.getFirst().identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(superFunCall.descriptorString()).isEqualTo("Ljava/lang/Object;");
        assertThat(superFunCall.typeDescriptorString).isEqualTo("()V");
        assertThat(superFunCall.content()).isEmpty();

        var property = classBody.children.get(1);
        assertThat(property.type).isNull();
        assertThat(property.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(property.children).hasSize(1);
        var propertyInit = (RealElement) property.children.getFirst();
        assertThat(propertyInit.elementType).isEqualTo(PROPERTY_INITIALIZER);
        var propertyExpression = (ConstantExpression) propertyInit.children.getFirst();
        assertThat(propertyExpression.descriptorString()).isEqualTo("Ljava/lang/String;");

        verifyMainWithPropUsageAndPropGetter(classBody);

        print(astFile);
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

        var root = astFile.rootElements.getFirst();
        var classBody = (ClassBody) root.children.getLast();
        assertThat(classBody.children).hasSize(5);

        var defaultConstructor = classBody.children.get(0);
        assertThat(defaultConstructor.type).isNull();
        assertThat(defaultConstructor.description()).isEqualTo("Element(primary_constructor <init>)");
        assertThat(defaultConstructor.modifiers).hasSize(1);
        assertThat(defaultConstructor.modifiers.getFirst().modifier).isEqualTo("open");
        assertThat(defaultConstructor.children).hasSize(1);
        var constructorCodeBlock = (ConstructorCodeBlock) defaultConstructor.children.getFirst();
        assertThat(constructorCodeBlock.initBlock.statements).hasSize(1);
        var assignmentStatement = constructorCodeBlock.initBlock.statements.getFirst();
        assertThat(assignmentStatement.children).hasSize(1);

        var assignmentChainable = (RealExpression) assignmentStatement.children.getFirst();
        assertThat(assignmentChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(assignmentChainable.content()).hasSize(3);

        var assignmentLoad = (RealExpression) assignmentChainable.content().getFirst();
        assertThat(assignmentLoad.expressionType).isEqualTo(LOAD);
        assertThat(assignmentLoad.description()).isEqualTo("Expression(load this)");
        assertThat(assignmentLoad.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(assignmentLoad.slot).isEqualTo(0);
        assertThat(assignmentLoad.content()).isEmpty();

        var assignmentValue = (AlreadyVisitedExpression) assignmentChainable.content().get(1);

        var assignmentConcat = (RealExpression) assignmentValue.delegate;
        assertThat(assignmentConcat.expressionType).isEqualTo(ADD);
        assertThat(assignmentConcat.children).hasSize(2);

        var assignmentPropAccess = (RealExpression) assignmentConcat.children.getFirst();
        assertThat(assignmentPropAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(assignmentPropAccess.description()).isEqualTo("Expression(prop_access HELLO)");
        assertThat(assignmentPropAccess.ownerDescriptorString).isEqualTo("Lcom/example/Example;");
        assertThat(assignmentPropAccess.invocation).isEqualTo("getStatic");
        assertThat(assignmentPropAccess.identifiers).hasSize(1);
        assertThat(assignmentPropAccess.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(assignmentPropAccess.children).isEmpty();

        var constant = (ConstantExpression) assignmentConcat.children.getLast();
        assertThat(constant.value).isEqualTo("World!");

        var propAssignment = (RealExpression) assignmentChainable.content().get(2);
        assertThat(propAssignment.expressionType).isEqualTo(PROP_ASSIGNMENT);
        assertThat(propAssignment.description()).isEqualTo("Expression(prop_assignment prop)");
        assertThat(propAssignment.ownerDescriptorString).isEqualTo("Lcom/example/Example;");
        assertThat(propAssignment.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(propAssignment.invocation).isEqualTo(PUT_FIELD);
        assertThat(propAssignment.content()).isEmpty();

        assertThat(constructorCodeBlock.initCall).isNotNull();
        var superCall = constructorCodeBlock.initCall;
        assertThat(superCall.expressionType).isEqualTo(CHAINABLE);
        assertThat(superCall.content()).hasSize(2);

        var superCallLoad = (RealExpression) superCall.content().getFirst();
        assertThat(superCallLoad.expressionType).isEqualTo(LOAD);
        assertThat(superCallLoad.description()).isEqualTo("Expression(load this)");
        assertThat(superCallLoad.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(superCallLoad.slot).isEqualTo(0);
        assertThat(superCallLoad.content()).isEmpty();

        var superFunCall = (RealExpression) superCall.content().getLast();
        assertThat(superFunCall.expressionType).isEqualTo(SUPER_OR_THIS);
        assertThat(superFunCall.type).isNotNull();
        assertThat(superFunCall.invocation).isEqualTo(INVOKE_SPECIAL);
        assertThat(superFunCall.ownerDescriptorString).isEqualTo("Ljava/lang/Object;");
        assertThat(superFunCall.identifiers).hasSize(1);
        assertThat(superFunCall.identifiers.getFirst().identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(superFunCall.descriptorString()).isEqualTo("Ljava/lang/Object;");
        assertThat(superFunCall.typeDescriptorString).isEqualTo("()V");
        assertThat(superFunCall.content()).isEmpty();

        var property = classBody.children.get(1);
        assertThat(property.type).isNull();
        assertThat(property.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(property.children).hasSize(1);
        var propertyInit = (RealElement) property.children.getFirst();
        assertThat(propertyInit.elementType).isEqualTo(PROPERTY_INITIALIZER);
        var propertyExpression = (ConstantExpression) propertyInit.children.getFirst();
        assertThat(propertyExpression.descriptorString()).isEqualTo("Ljava/lang/String;");

        verifyMainWithPropUsageAndPropGetter(classBody);

        print(astFile);
    }

    private void verifyMainWithPropUsageAndPropGetter(ClassBody classBody) {
        var propertyGetter = classBody.children.get(classBody.children.size() - 2);
        assertThat(propertyGetter.elementType).isEqualTo(FUN);
        assertThat(propertyGetter.type).isNull();
        assertThat(propertyGetter.description()).isEqualTo("Element(fun prop)");
        assertThat(propertyGetter.modifiers).isEmpty();
        assertThat(propertyGetter.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(propertyGetter.hasCustomAttribute).isTrue();
        assertThat(propertyGetter.children).hasSize(1);

        var propertyGetterCodeBlock = (CodeBlock) propertyGetter.children.getFirst();
        assertThat(propertyGetterCodeBlock.statements).hasSize(1);

        var propertyGetterReturn = propertyGetterCodeBlock.statements.getFirst();
        assertThat(propertyGetterReturn.statementType).isEqualTo(RETURN);
        assertThat(propertyGetterReturn.children).hasSize(1);

        var chainablePropertyAccess = (RealExpression) propertyGetterReturn.children.getFirst();
        assertThat(chainablePropertyAccess.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainablePropertyAccess.children).hasSize(2);

        var propertyAccessLoad = (RealExpression) chainablePropertyAccess.children.getFirst();
        assertThat(propertyAccessLoad.expressionType).isEqualTo(LOAD);
        assertThat(propertyAccessLoad.description()).isEqualTo("Expression(load this)");
        assertThat(propertyAccessLoad.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(propertyAccessLoad.slot).isEqualTo(0);
        assertThat(propertyAccessLoad.content()).isEmpty();

        var propertyAccess = (RealExpression) chainablePropertyAccess.children.getLast();
        assertThat(propertyAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propertyAccess.description()).isEqualTo("Expression(prop_access prop)");
        assertThat(propertyAccess.ownerDescriptorString).isEqualTo("Lcom/example/Example;");
        assertThat(propertyAccess.invocation).isEqualTo("getField");
        assertThat(propertyAccess.identifiers).hasSize(1);
        assertThat(propertyAccess.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(propertyAccess.children).isEmpty();

        // we do not check everything this time, full verification is done in previous tests
        var funDeclaration = classBody.children.getLast();
        var codeBlock = (CodeBlock) funDeclaration.children.getLast();
        var statement = codeBlock.statements.getFirst();
        var chainable = (RealExpression) statement.children.getFirst();
        var funCall = (RealExpression) chainable.children.getLast();

        var funCallParam = (RealExpression) funCall.children.getLast();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.ownerDescriptorString).isNull();
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.typeDescriptorString).isNull();
        assertThat(funCallParam.children).hasSize(1);

        var funCallParamChainable = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable.content()).hasSize(3);

        var funCallParamNew = (RealExpression) funCallParamChainable.content().get(0);
        assertThat(funCallParamNew.expressionType).isEqualTo(NEW);
        assertThat(funCallParamNew.parent).isEqualTo(funCallParamChainable);
        assertThat(funCallParamNew.descriptorString()).isEqualTo("Lcom/example/Example;");

        var funCallParamClassInstantiation = (RealExpression) funCallParamChainable.content().get(1);
        assertThat(funCallParamClassInstantiation.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamClassInstantiation.parent).isEqualTo(funCallParamChainable);
        assertThat(funCallParamClassInstantiation.type).isNotNull();
        assertThat(funCallParamClassInstantiation.type.description()).isEqualTo("Type(Example)");
        assertThat(funCallParamClassInstantiation.invocation).isEqualTo(INVOKE_SPECIAL);
        assertThat(funCallParamClassInstantiation.ownerDescriptorString).isEqualTo("Lcom/example/Example;");
        assertThat(funCallParamClassInstantiation.identifiers).hasSize(1);
        assertThat(funCallParamClassInstantiation.identifiers.getFirst().identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(funCallParamClassInstantiation.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(funCallParamClassInstantiation.typeDescriptorString).isEqualTo("()V");
        assertThat(funCallParamClassInstantiation.content()).isEmpty();

        var funCallParamPropAccess = (RealExpression) funCallParamChainable.content().get(2);
        assertThat(funCallParamPropAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(funCallParamClassInstantiation.parent).isEqualTo(funCallParamChainable);
        assertThat(funCallParamPropAccess.description()).isEqualTo("Expression(prop_access prop)");
        assertThat(funCallParamPropAccess.ownerDescriptorString).isEqualTo("Lcom/example/Example;");
        assertThat(funCallParamPropAccess.invocation).isEqualTo("getField");
        assertThat(funCallParamPropAccess.identifiers).hasSize(1);
        assertThat(funCallParamPropAccess.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamPropAccess.children).isEmpty();
    }

    @Test
    public void parseClassWithPrimaryConstructor() {
        var astFile = astForCode("""
                package com.example
                class Example(val foo: String, val bar: Int)""");
        var root = astFile.rootElements.getFirst();
        var classBody = (ClassBody) root.children.getFirst();

        var constructor = classBody.children.get(0);
        assertThat(constructor.elementType).isEqualTo(PRIMARY_CONSTRUCTOR);
        assertThat(constructor.identifier).isNotNull();
        assertThat(constructor.identifier.identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(constructor.children).hasSize(3);

        var constructorParam1 = (RealElement) constructor.children.get(0);
        assertThat(constructorParam1.type).isNotNull();
        assertThat(constructorParam1.type.descriptorString()).isEqualTo("Ljava/lang/String;");

        var constructorParam2 = (RealElement) constructor.children.get(1);
        assertThat(constructorParam2.type).isNotNull();
        assertThat(constructorParam2.type.descriptorString()).isEqualTo("I");

        assertThat(constructor.children.get(2)).isInstanceOf(ConstructorCodeBlock.class);
        var constructorCodeBlock = (ConstructorCodeBlock) constructor.children.get(2);
        assertThat(constructorCodeBlock.initBlock.statements).hasSize(2);

        var assignmentStatement1 = constructorCodeBlock.initBlock.statements.getFirst();
        assertThat(assignmentStatement1.children).hasSize(1);

        var propAssignmentChainable1 = (RealExpression) assignmentStatement1.children.getFirst();
        assertThat(propAssignmentChainable1.expressionType).isEqualTo(CHAINABLE);
        assertThat(propAssignmentChainable1.content()).hasSize(3);

        var loadExpression11 = (RealExpression) propAssignmentChainable1.content().getFirst();
        assertThat(loadExpression11.expressionType).isEqualTo(LOAD);
        assertThat(loadExpression11.description()).isEqualTo("Expression(load this)");
        assertThat(loadExpression11.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(loadExpression11.slot).isEqualTo(0);
        assertThat(loadExpression11.content()).isEmpty();

        var loadExpression12 = (RealExpression) propAssignmentChainable1.content().get(1);
        assertThat(loadExpression12.expressionType).isEqualTo(LOAD);
        assertThat(loadExpression12.description()).isEqualTo("Expression(load foo)");
        assertThat(loadExpression12.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(loadExpression12.slot).isEqualTo(1);
        assertThat(loadExpression12.content()).isEmpty();

        var propAssignment1 = (RealExpression) propAssignmentChainable1.content().getLast();
        assertThat(propAssignment1.expressionType).isEqualTo(PROP_ASSIGNMENT);
        assertThat(propAssignment1.description()).isEqualTo("Expression(prop_assignment foo)");
        assertThat(propAssignment1.ownerDescriptorString).isEqualTo("Lcom/example/Example;");
        assertThat(propAssignment1.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(propAssignment1.invocation).isEqualTo(PUT_FIELD);
        assertThat(propAssignment1.content()).isEmpty();

        var assignmentStatement2 = constructorCodeBlock.initBlock.statements.getLast();
        assertThat(assignmentStatement2.children).hasSize(1);

        var propAssignmentChainable2 = (RealExpression) assignmentStatement2.children.getFirst();
        assertThat(propAssignmentChainable2.expressionType).isEqualTo(CHAINABLE);
        assertThat(propAssignmentChainable2.content()).hasSize(3);

        var loadExpression21 = (RealExpression) propAssignmentChainable2.content().getFirst();
        assertThat(loadExpression21.expressionType).isEqualTo(LOAD);
        assertThat(loadExpression21.description()).isEqualTo("Expression(load this)");
        assertThat(loadExpression21.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(loadExpression21.slot).isEqualTo(0);
        assertThat(loadExpression21.content()).isEmpty();

        var loadExpression22 = (RealExpression) propAssignmentChainable2.content().get(1);
        assertThat(loadExpression22.expressionType).isEqualTo(LOAD);
        assertThat(loadExpression22.description()).isEqualTo("Expression(load bar)");
        assertThat(loadExpression22.descriptorString()).isEqualTo("I");
        assertThat(loadExpression22.slot).isEqualTo(2);
        assertThat(loadExpression22.content()).isEmpty();

        var propAssignment2 = (RealExpression) propAssignmentChainable2.content().getLast();
        assertThat(propAssignment2.expressionType).isEqualTo(PROP_ASSIGNMENT);
        assertThat(propAssignment2.description()).isEqualTo("Expression(prop_assignment bar)");
        assertThat(propAssignment2.ownerDescriptorString).isEqualTo("Lcom/example/Example;");
        assertThat(propAssignment2.descriptorString()).isEqualTo("I");
        assertThat(propAssignment2.invocation).isEqualTo(PUT_FIELD);
        assertThat(propAssignment2.content()).isEmpty();

        var getter1 = classBody.children.get(1);
        assertThat(getter1.identifier).isNotNull();
        assertThat(getter1.identifier.identifier).isEqualTo("foo");
        assertThat(getter1.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(getter1.children).hasSize(1);

        var getterCodeBlock1 = (CodeBlock) getter1.children.getFirst();
        assertThat(getterCodeBlock1.statements).hasSize(1);

        var returnPropertyStatement1 = getterCodeBlock1.statements.getFirst();
        assertThat(returnPropertyStatement1.children).hasSize(1);

        var propAccessChainable1 = (RealExpression) returnPropertyStatement1.children.getFirst();
        assertThat(propAccessChainable1.expressionType).isEqualTo(CHAINABLE);
        assertThat(propAccessChainable1.content()).hasSize(2);

        var loadExpression1 = (RealExpression) propAccessChainable1.content().getFirst();
        assertThat(loadExpression1.expressionType).isEqualTo(LOAD);
        assertThat(loadExpression1.description()).isEqualTo("Expression(load this)");
        assertThat(loadExpression1.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(loadExpression1.slot).isEqualTo(0);
        assertThat(loadExpression1.content()).isEmpty();

        var propAccess1 = (RealExpression) propAccessChainable1.content().getLast();
        assertThat(propAccess1.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propAccess1.description()).isEqualTo("Expression(prop_access foo)");
        assertThat(propAccess1.ownerDescriptorString).isEqualTo("Lcom/example/Example;");
        assertThat(propAccess1.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(propAccess1.invocation).isEqualTo(GET_FIELD);
        assertThat(propAccess1.content()).isEmpty();

        var getter2 = classBody.children.get(2);
        assertThat(getter2.identifier).isNotNull();
        assertThat(getter2.identifier.identifier).isEqualTo("bar");
        assertThat(getter2.descriptorString()).isEqualTo("I");
        assertThat(getter2.children).hasSize(1);

        var getterCodeBlock2 = (CodeBlock) getter2.children.getFirst();
        assertThat(getterCodeBlock2.statements).hasSize(1);

        var returnPropertyStatement2 = getterCodeBlock2.statements.getFirst();
        assertThat(returnPropertyStatement2.children).hasSize(1);

        var propAccessChainable2 = (RealExpression) returnPropertyStatement2.children.getFirst();
        assertThat(propAccessChainable2.expressionType).isEqualTo(CHAINABLE);
        assertThat(propAccessChainable2.content()).hasSize(2);

        var loadExpression2 = (RealExpression) propAccessChainable2.content().getFirst();
        assertThat(loadExpression2.expressionType).isEqualTo(LOAD);
        assertThat(loadExpression2.description()).isEqualTo("Expression(load this)");
        assertThat(loadExpression2.descriptorString()).isEqualTo("Lcom/example/Example;");
        assertThat(loadExpression2.slot).isEqualTo(0);
        assertThat(loadExpression2.content()).isEmpty();

        var propAccess2 = (RealExpression) propAccessChainable2.content().getLast();
        assertThat(propAccess2.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propAccess2.description()).isEqualTo("Expression(prop_access bar)");
        assertThat(propAccess2.ownerDescriptorString).isEqualTo("Lcom/example/Example;");
        assertThat(propAccess2.descriptorString()).isEqualTo("I");
        assertThat(propAccess2.invocation).isEqualTo(GET_FIELD);
        assertThat(propAccess2.content()).isEmpty();

        print(astFile);
    }

    @Test
    public void parseClassWithPrimaryConstructorCall1() {
        var astFile = astForCode("""
                package com.example
                class Example {
                static fun main(args: Array<String>) {
                val oolangInstance = new OolangPrimaryConstructor("Hello, ", "World!")
                System.out.println(oolangInstance.hello + oolangInstance.world)
                }
                }""");

        parseClassWithPrimaryConstructorCallVerifications(astFile, "OolangPrimaryConstructor");
        print(astFile);
    }

    @Test
    public void parseClassWithPrimaryConstructorCall2() {
        var astFile = astForCodes("""
                        package com.example
                        class OolangPrimaryConstructor2(val hello: String, val world: String)"""
                , """
                        package com.example
                        class Example {
                        static fun main(args: Array<String>) {
                        val oolangInstance = new OolangPrimaryConstructor2("Hello, ", "World!")
                        System.out.println(oolangInstance.hello + oolangInstance.world)
                        }
                        }""");

        parseClassWithPrimaryConstructorCallVerifications(astFile, "OolangPrimaryConstructor2");
        print(astFile);
    }

    @Test
    public void parseClassWithMainFunctionAndNamedConstructorAndInstancePropertyUsage1() {
        var astFile = astForCode("""
                package com.example
                class Example {
                static fun main(args: Array<String>) {
                val oolangInstance = new OolangPrimaryConstructor(world = "World!", hello = "Hello, ")
                System.out.println(oolangInstance.hello + oolangInstance.world)
                }
                }""");

        parseClassWithPrimaryConstructorCallVerifications(astFile, "OolangPrimaryConstructor");
        print(astFile);
    }

    @Test
    public void parseClassWithMainFunctionAndNamedConstructorAndInstancePropertyUsage2() {
        var astFile = astForCodes("""
                        package com.example
                        class OolangPrimaryConstructor2(val hello: String, val world: String)"""
                , """
                        package com.example
                        class Example {
                        static fun main(args: Array<String>) {
                        val oolangInstance = new OolangPrimaryConstructor2(world = "World!", hello = "Hello, ")
                        System.out.println(oolangInstance.hello + oolangInstance.world)
                        }
                        }""");

        parseClassWithPrimaryConstructorCallVerifications(astFile, "OolangPrimaryConstructor2");
        print(astFile);
    }

    private void parseClassWithPrimaryConstructorCallVerifications(AstFile astFile, String primaryConstructorName) {
        var root = astFile.rootElements.getFirst();
        var classBody = (ClassBody) root.children.getFirst();

        // we do not check everything this time, full verification is done in previous tests
        var funDeclaration = classBody.children.getLast();
        var codeBlock = (CodeBlock) funDeclaration.children.getLast();

        // statement 1: `val oolangInstance = new OolangPrimaryConstructor("Hello, ", "World!")`
        var statement = codeBlock.statements.get(0);

        var chainable = (RealExpression) statement.children.getFirst();
        assertThat(chainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(chainable.children).hasSize(2);

        var variableStoreChainable = (RealExpression) chainable.children.getFirst();
        assertThat(variableStoreChainable.expressionType).isEqualTo(CHAINABLE);
        assertThat(variableStoreChainable.content()).hasSize(2);

        var variableValueNew = (RealExpression) variableStoreChainable.content().get(0);
        assertThat(variableValueNew.expressionType).isEqualTo(NEW);
        assertThat(variableValueNew.parent).isEqualTo(variableStoreChainable);
        assertThat(variableValueNew.descriptorString())
                .isEqualTo("Lcom/example/" + primaryConstructorName + ";");

        var variableValueInstantiation = (RealExpression) variableStoreChainable.content().get(1);
        assertThat(variableValueInstantiation.expressionType).isEqualTo(FUN_CALL);
        assertThat(variableValueInstantiation.parent).isEqualTo(variableStoreChainable);
        assertThat(variableValueInstantiation.type).isNotNull();
        assertThat(variableValueInstantiation.type.description())
                .isEqualTo("Type(" + primaryConstructorName + ")");
        assertThat(variableValueInstantiation.invocation).isEqualTo(INVOKE_SPECIAL);
        assertThat(variableValueInstantiation.ownerDescriptorString)
                .isEqualTo("Lcom/example/" + primaryConstructorName + ";");
        assertThat(variableValueInstantiation.identifiers).hasSize(1);
        assertThat(variableValueInstantiation.identifiers.getFirst().identifier).isEqualTo(ConstantDescs.INIT_NAME);
        assertThat(variableValueInstantiation.descriptorString())
                .isEqualTo("Lcom/example/" + primaryConstructorName + ";");
        assertThat(variableValueInstantiation.typeDescriptorString)
                .isEqualTo("(Ljava/lang/String;Ljava/lang/String;)V");
        assertThat(variableValueInstantiation.content()).hasSize(2);

        var param1 = (RealExpression) variableValueInstantiation.content().getFirst();
        assertThat(param1.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(param1.content()).hasSize(1);

        var param1Value = (ConstantExpression) param1.content().getFirst();
        assertThat(param1Value.value).isEqualTo("Hello, ");
        assertThat(param1Value.descriptorString()).isEqualTo("Ljava/lang/String;");

        var param2 = (RealExpression) variableValueInstantiation.content().getLast();
        assertThat(param2.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(param2.content()).hasSize(1);

        var param2Value = (ConstantExpression) param2.content().getFirst();
        assertThat(param2Value.value).isEqualTo("World!");
        assertThat(param2Value.descriptorString()).isEqualTo("Ljava/lang/String;");

        var variableStore = (RealExpression) chainable.children.getLast();
        assertThat(variableStore.expressionType).isEqualTo(VARIABLE_STORE);
        assertThat(variableStore.invocation).isNull();
        assertThat(variableStore.identifiers).hasSize(1);
        assertThat(variableStore.identifiers.getFirst().identifier).isEqualTo("oolangInstance");
        assertThat(variableStore.slot).isEqualTo(0);
        assertThat(variableStore.descriptorString()).isEqualTo("Lcom/example/" + primaryConstructorName + ";");
        assertThat(variableStore.children).isEmpty();

        // statement 2: `System.out.println(oolangInstance.hello + oolangInstance.world)`
        statement = codeBlock.statements.get(1);

        var funCallParamChainable1 = (RealExpression) statement.children.getFirst();
        assertThat(funCallParamChainable1.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable1.content()).hasSize(2);

        var propAccess = (RealExpression) funCallParamChainable1.children.getFirst();
        assertThat(propAccess.expressionType).isEqualTo(PROP_ACCESS);
        assertThat(propAccess.invocation).isEqualTo(GET_STATIC);
        assertThat(propAccess.ownerDescriptorString).isEqualTo("Ljava/lang/System;");
        assertThat(propAccess.identifiers).hasSize(1);
        assertThat(propAccess.identifiers.getFirst().identifier).isEqualTo("out");
        assertThat(propAccess.descriptorString()).isEqualTo("Ljava/io/PrintStream;");
        assertThat(propAccess.children).isEmpty();

        var funCall = (RealExpression) funCallParamChainable1.children.getLast();
        assertThat(funCall.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCall.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCall.ownerDescriptorString).isEqualTo("Ljava/io/PrintStream;");
        assertThat(funCall.identifiers).hasSize(1);
        assertThat(funCall.identifiers.getFirst().identifier).isEqualTo("println");
        assertThat(funCall.descriptorString()).isEqualTo("V");
        assertThat(funCall.typeDescriptorString).isEqualTo("(Ljava/lang/String;)V");
        assertThat(funCall.children).hasSize(1);

        var funCallParam = (RealExpression) funCall.children.getFirst();
        assertThat(funCallParam.expressionType).isEqualTo(FUN_CALL_PARAMETER);
        assertThat(funCallParam.ownerDescriptorString).isNull();
        assertThat(funCallParam.identifiers).isEmpty();
        assertThat(funCallParam.typeDescriptorString).isNull();
        assertThat(funCallParam.children).hasSize(1);

        var funCallParamFunPropAccess = (RealExpression) funCallParam.content().getFirst();
        assertThat(funCallParamFunPropAccess.description()).isEqualTo("Expression(add)");
        assertThat(funCallParamFunPropAccess.expressionType).isEqualTo(ADD);
        assertThat(funCallParamFunPropAccess.ownerDescriptorString).isNull();
        assertThat(funCallParamFunPropAccess.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess.content()).hasSize(2);

        var funCallParamChainable11 = (RealExpression) funCallParamFunPropAccess.content().getFirst();
        assertThat(funCallParamChainable11.description()).isEqualTo("Expression(chainable)");
        assertThat(funCallParamChainable11.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable11.content()).hasSize(2);

        var loadVariable11 = (RealExpression) funCallParamChainable11.content().getFirst();
        assertThat(loadVariable11.expressionType).isEqualTo(LOAD);
        assertThat(loadVariable11.description()).isEqualTo("Expression(load oolangInstance)");
        assertThat(loadVariable11.descriptorString())
                .isEqualTo("Lcom/example/" + primaryConstructorName + ";");
        assertThat(loadVariable11.slot).isEqualTo(0);
        assertThat(loadVariable11.content()).isEmpty();

        var funCallParamFunPropAccess12 = (RealExpression) funCallParamChainable11.content().getLast();
        assertThat(funCallParamFunPropAccess12.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamFunPropAccess12.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCallParamFunPropAccess12.ownerDescriptorString)
                .isEqualTo("Lcom/example/" + primaryConstructorName + ";");
        assertThat(funCallParamFunPropAccess12.identifiers).hasSize(1);
        assertThat(funCallParamFunPropAccess12.identifiers.getFirst().identifier).isEqualTo("hello");
        assertThat(funCallParamFunPropAccess12.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess12.typeDescriptorString).isEqualTo("()Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess12.children).isEmpty();

        var funCallParamChainable21 = (RealExpression) funCallParamFunPropAccess.content().getLast();
        assertThat(funCallParamChainable21.description()).isEqualTo("Expression(chainable)");
        assertThat(funCallParamChainable21.expressionType).isEqualTo(CHAINABLE);
        assertThat(funCallParamChainable21.content()).hasSize(2);

        var loadVariable21 = (RealExpression) funCallParamChainable21.content().getFirst();
        assertThat(loadVariable21.expressionType).isEqualTo(LOAD);
        assertThat(loadVariable21.description()).isEqualTo("Expression(load oolangInstance)");
        assertThat(loadVariable21.descriptorString()).isEqualTo("Lcom/example/" + primaryConstructorName + ";");
        assertThat(loadVariable21.slot).isEqualTo(0);
        assertThat(loadVariable21.content()).isEmpty();

        var funCallParamFunPropAccess22 = (RealExpression) funCallParamChainable21.content().getLast();
        assertThat(funCallParamFunPropAccess22.expressionType).isEqualTo(FUN_CALL);
        assertThat(funCallParamFunPropAccess22.invocation).isEqualTo(INVOKE_VIRTUAL);
        assertThat(funCallParamFunPropAccess22.ownerDescriptorString)
                .isEqualTo("Lcom/example/" + primaryConstructorName + ";");
        assertThat(funCallParamFunPropAccess22.identifiers).hasSize(1);
        assertThat(funCallParamFunPropAccess22.identifiers.getFirst().identifier).isEqualTo("world");
        assertThat(funCallParamFunPropAccess22.descriptorString()).isEqualTo("Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess22.typeDescriptorString).isEqualTo("()Ljava/lang/String;");
        assertThat(funCallParamFunPropAccess22.children).isEmpty();
    }
}
