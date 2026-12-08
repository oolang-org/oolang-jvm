/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.parser;

import org.antlr.v4.runtime.ParserRuleContext;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.oolang.ast.*;
import org.oolang.ast.Identifier.MultipleIdentifier;
import org.oolang.ast.Identifier.SimpleIdentifier;
import org.oolang.ast.element.ClassBody;
import org.oolang.ast.element.ElementModifier;
import org.oolang.ast.element.RealElement;
import org.oolang.ast.expression.ConstantExpression;
import org.oolang.ast.expression.Expression;
import org.oolang.ast.expression.RealExpression;
import org.oolang.ast.expression.RealExpression.ExpressionType;
import org.oolang.ast.statement.CodeBlock;
import org.oolang.ast.statement.ConstructorCodeBlock;
import org.oolang.ast.statement.RealStatement;
import org.oolang.parser.generated.OolangParser.*;
import org.oolang.parser.generated.OolangParserBaseVisitor;

import java.lang.constant.ConstantDesc;
import java.lang.constant.ConstantDescs;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static org.oolang.ast.element.RealElement.ElementType.*;
import static org.oolang.ast.element.RealElement.ElementType.CLASS;
import static org.oolang.ast.element.RealElement.ElementType.FUN;
import static org.oolang.ast.element.RealElement.ElementType.VAL;
import static org.oolang.ast.element.RealElement.ElementType.VAR;
import static org.oolang.ast.expression.ExpressionUtils.addExpressionToChain;
import static org.oolang.ast.expression.RealExpression.ExpressionType.*;
import static org.oolang.ast.expression.RealExpression.ExpressionType.ADD;
import static org.oolang.ast.expression.RealExpression.ExpressionType.SUB;
import static org.oolang.ast.statement.RealStatement.StatementType.*;
import static org.oolang.ast.statement.RealStatement.StatementType.ASSIGNMENT;

public final class OolangAstVisitor extends OolangParserBaseVisitor<Ast> {
    private static final @NonNull ConstantExpression EMPTY_STRING_EXPRESSION = new ConstantExpression("");

    /// ```
    /// packageHeader? importList anysemi* classDeclaration (anysemi+ classDeclaration?)* EOF
    /// ```
    @Override
    public @NonNull AstFile visitOolangFile(final @NonNull OolangFileContext ctx) {
        assert ctx != null;

        final var astFile = new AstFile();

        // package
        astFile.packageHeader = visitPackageHeader(ctx.packageHeader());

        // imports
        for (final var importHeaderCtx : ctx.importList().importHeader()) {
            astFile.imports.add(visitImportHeader(importHeaderCtx));
        }

        for (final var classDeclarationCtx : ctx.classDeclaration()) {
            astFile.rootElements.add(visitClassDeclaration(classDeclarationCtx));
        }

        return addAstInfo(astFile, ctx);
    }

    /// ```
    /// PACKAGE identifier semi?
    /// ```
    @Override
    public @NonNull PackageHeader visitPackageHeader(final @NonNull PackageHeaderContext ctx) {
        assert ctx != null;

        final var packageHeader = new PackageHeader();
        for (final var simpleIdentifierCtx : ctx.identifier().simpleIdentifier()) {
            packageHeader.identifiers.add(visitSimpleIdentifier(simpleIdentifierCtx));
        }
        return addAstInfo(packageHeader, ctx);
    }

    /// ```
    /// IMPORT identifier importAlias? semi?
    /// ```
    @Override
    public @NonNull Import visitImportHeader(final @NonNull ImportHeaderContext ctx) {
        assert ctx != null;

        final var importHeader = new Import();
        for (final var simpleIdentifierCtx : ctx.identifier().simpleIdentifier()) {
            importHeader.identifiers.add(visitSimpleIdentifier(simpleIdentifierCtx));
        }
        return addAstInfo(importHeader, ctx);
    }

    /// ```
    /// modifiers? (CLASS | (FUN NL*)? INTERFACE) NL* simpleIdentifier (NL* typeParameters)? (NL* primaryConstructor)?
    /// (NL* COLON NL* delegationSpecifiers)? (NL* typeConstraints)? (NL* classBody | NL* enumClassBody)?
    /// ```
    @Override
    public @NonNull RealElement visitClassDeclaration(final @NonNull ClassDeclarationContext ctx) {
        assert ctx != null;

        final RealElement classOrInterface;
        if (ctx.INTERFACE() != null) {
            classOrInterface = new RealElement(INTERFACE);
        } else {
            classOrInterface = new RealElement(CLASS);
        }

        classOrInterface.identifier = visitSimpleIdentifier(ctx.simpleIdentifier());

        addModifiersAndAnnotations(ctx.modifiers(), classOrInterface);

        // annotatedDelegationSpecifier (NL* COMMA NL* annotatedDelegationSpecifier)*
        final var delegationSpecifiersCtx = ctx.delegationSpecifiers();
        if (delegationSpecifiersCtx != null) {
            for (final var annotatedDelegationSpecifierCtx : delegationSpecifiersCtx.annotatedDelegationSpecifier()) {
                classOrInterface.children.add(visitAnnotatedDelegationSpecifier(annotatedDelegationSpecifierCtx));
            }
        }

        final var classBody = new ClassBody();

        // Note: we include the primary inside the class body to simplify next compilation steps
        final var primaryConstructorCtx = ctx.primaryConstructor();
        if (primaryConstructorCtx != null) {
            classBody.children.add(visitPrimaryConstructor(primaryConstructorCtx));
        }

        // ```
        // LCURL NL* classMemberDeclaration* NL* RCURL
        // ```
        final var classBodyCtx = ctx.classBody();
        if (classBodyCtx != null) {
            for (final var classMemberDeclarationCtx : classBodyCtx.classMemberDeclaration()) {
                classBody.children.add(visitClassMemberDeclaration(classMemberDeclarationCtx));
            }
        }

        classOrInterface.children.add(classBody);
        return addAstInfo(classOrInterface, ctx);
    }

    /// ```
    /// modifiers? (CONSTRUCTOR NL*)? classParameters
    /// ```
    @Override
    public @NonNull RealElement visitPrimaryConstructor(final @NonNull PrimaryConstructorContext ctx) {
        assert ctx != null;

        final var constructor = new RealElement(PRIMARY_CONSTRUCTOR);
        addModifiersAndAnnotations(ctx.modifiers(), constructor);
        constructor.identifier = new Identifier.SimpleIdentifier(ConstantDescs.INIT_NAME);

        for (final var classParamCtx : ctx.classParameters().classParameter()) {
            constructor.children.add(visitClassParameter(classParamCtx));
        }
        constructor.children.add(new ConstructorCodeBlock());

        return addAstInfo(constructor, ctx);
    }

    /// ```
    /// modifiers? (VAL | VAR)? NL* simpleIdentifier COLON NL* type (NL* ASSIGNMENT NL* expression)?
    /// ```
    @Override
    public @NonNull RealElement visitClassParameter(final @NonNull ClassParameterContext ctx) {
        assert ctx != null;

        final RealElement classParam;
        if (ctx.VAL() != null) {
            classParam = new RealElement(VAL);
        } else if (ctx.VAR() != null) {
            classParam = new RealElement(VAR);
        } else {
            classParam = new RealElement(PARAMETER);
        }
        classParam.identifier = visitSimpleIdentifier(ctx.simpleIdentifier());

        classParam.type = visitType(ctx.type());
        addModifiersAndAnnotations(ctx.modifiers(), classParam);

        return addAstInfo(classParam, ctx);
    }

    /// ```
    /// singleAnnotation* NL* delegationSpecifier
    /// ```
    @Override
    public Ast.@NonNull Node visitAnnotatedDelegationSpecifier(final @NonNull AnnotatedDelegationSpecifierContext ctx) {
        assert ctx != null;

        final var delegation = visitDelegationSpecifier(ctx.delegationSpecifier());

        final var singleAnnotationsCtx = ctx.singleAnnotation();
        if (!singleAnnotationsCtx.isEmpty()) {
            final var annotations = new ArrayList<@NonNull Annotation>();
            for (final var singleAnnotationCtx : singleAnnotationsCtx) {
                annotations.add(visitAnnotation(singleAnnotationCtx.unescapedAnnotation(),
                        singleAnnotationCtx.annotationUseSiteTarget()));
            }
            switch (delegation) {
                case RealAstType realAstType -> realAstType.annotations = annotations;
                case RealExpression realExpression -> realExpression.annotations = annotations;
                default -> throw new IllegalStateException("Unexpected delegation type: " + delegation.getClass());
            }
        }

        return addAstInfo(delegation, ctx);
    }

    /// ```
    /// : constructorInvocation
    /// | explicitDelegation
    /// | userType
    /// | functionType
    /// ```
    @Override
    public Ast.@NonNull Node visitDelegationSpecifier(final @NonNull DelegationSpecifierContext ctx) {
        assert ctx != null;

        final var userTypeCtx = ctx.userType();
        if (userTypeCtx != null) {
            return addAstInfo(visitUserType(userTypeCtx), ctx);
        }
        final var constructorInvocationCtx = ctx.constructorInvocation();
        if (constructorInvocationCtx != null) {
            final var constructorCallExpression = visitConstructorInvocation(constructorInvocationCtx);
            constructorCallExpression.expressionType = SUPER_OR_THIS;
            // Always add a chainable expression as parent to the constructor call,
            // so we can complete it in the semantic analysis phase
            final var chainableExpression = new RealExpression(CHAINABLE);
            addExpressionToChain(chainableExpression, constructorCallExpression);
            return addAstInfo(chainableExpression, ctx);
        }
        throw new UnsupportedOperationException();
    }

    /// ```
    /// : (declaration
    /// | anonymousInitializer
    /// | secondaryConstructor ) anysemi+
    /// ```
    @Override
    public @NonNull RealElement visitClassMemberDeclaration(final @NonNull ClassMemberDeclarationContext ctx) {
        assert ctx != null;

        if (ctx.declaration() != null) {
            return visitDeclaration(ctx.declaration());
        }
        throw new UnsupportedOperationException();
    }

    /// ```
    /// : classDeclaration
    /// | functionDeclaration
    /// | propertyDeclaration
    /// ```
    @Override
    public @NonNull RealElement visitDeclaration(final @NonNull DeclarationContext ctx) {
        assert ctx != null;

        if (ctx.functionDeclaration() != null) {
            return visitFunctionDeclaration(ctx.functionDeclaration());
        }
        if (ctx.propertyDeclaration() != null) {
            return visitPropertyDeclaration(ctx.propertyDeclaration());
        }
        if (ctx.classDeclaration() != null) {
            return visitClassDeclaration(ctx.classDeclaration());
        }
        throw new UnsupportedOperationException();
    }

    /// ``````
    /// modifiers? (VAL | VAR) (NL* typeParameters)? (NL* receiverType NL* DOT)? (NL* variableDeclaration)
    /// (NL* typeConstraints)? (NL* (BY | ASSIGNMENT) NL* expression)? (NL* SEMICOLON)? NL*
    /// (getter (NL* semi? setter)? | setter (NL* semi? getter))?
    /// ``````
    @Override
    public @NonNull RealElement visitPropertyDeclaration(final @NonNull PropertyDeclarationContext ctx) {
        assert ctx != null;

        final RealElement property;
        if (ctx.VAL() != null) {
            property = new RealElement(VAL);
        } else {
            property = new RealElement(VAR);
        }
        final var variableDeclarationCtx = ctx.variableDeclaration();
        final var simpleIdentifierCtx = variableDeclarationCtx.simpleIdentifier();
        property.identifier = visitSimpleIdentifier(simpleIdentifierCtx);

        // type is optional, it may be inferred
        final var typeCtx = variableDeclarationCtx.type();
        if (typeCtx != null) {
            property.type = visitType(typeCtx);
        }

        final var expression = ctx.expression();
        if (expression != null) {
            final var propertyInitializer = new RealElement(PROPERTY_INITIALIZER);
            final var propertyExpression = visitExpression(expression);
            propertyInitializer.children.add(propertyExpression);
            property.children.add(addAstInfo(propertyInitializer, expression));
        } else if (typeCtx == null) {
            throw new OolangSyntaxException("Variable '" + simpleIdentifierCtx.getText() +
                    "' without explicit type nor expression to infer its type");
        }

        addModifiersAndAnnotations(ctx.modifiers(), property);

        return addAstInfo(property, ctx);
    }

    /// ```
    /// modifiers? FUN (NL* typeParameters)? (NL* receiverType NL* DOT)? NL* simpleIdentifier NL*
    /// functionValueParameters (NL* COLON NL* type)? (NL* typeConstraints)? (NL* functionBody)?
    /// ```
    @Override
    public @NonNull RealElement visitFunctionDeclaration(final @NonNull FunctionDeclarationContext ctx) {
        assert ctx != null;

        final var function = new RealElement(FUN);
        function.identifier = visitSimpleIdentifier(ctx.simpleIdentifier());
        // type is optional, it may be inferred or Void by default
        final var typeCtx = ctx.type();
        if (typeCtx != null) {
            function.type = visitType(typeCtx);
        }
        addModifiersAndAnnotations(ctx.modifiers(), function);

        for (final var funParamCtx : ctx.functionValueParameters().functionValueParameter()) {
            function.children.add(visitFunctionValueParameter(funParamCtx));
        }

        function.children.add(visitFunctionBody(ctx.functionBody()));

        return addAstInfo(function, ctx);
    }

    /// ```
    /// parameterModifiers? parameter (NL* ASSIGNMENT NL* expression)?
    /// ```
    @Override
    public @NonNull RealElement visitFunctionValueParameter(final @NonNull FunctionValueParameterContext ctx) {
        assert ctx != null;

        final var funParam = new RealElement(PARAMETER);
        final var parameterCtx = ctx.parameter();
        funParam.identifier = visitSimpleIdentifier(parameterCtx.simpleIdentifier());
        funParam.type = visitType(parameterCtx.type());

        if (ctx.parameterModifiers() != null) {
            if (ctx.parameterModifiers().VARARG() != null) {
                funParam.modifiers.add(new ElementModifier(ElementModifier.ModifierType.PARAMETER, "vararg"));
            }
            funParam.annotations = visitAnnotations(ctx.parameterModifiers().annotation());
        }

        return addAstInfo(funParam, ctx);
    }

    /// ```
    /// : block
    /// | ASSIGNMENT NL* expression
    /// ```
    @Override
    public @NonNull Ast visitFunctionBody(final @NonNull FunctionBodyContext ctx) {
        assert ctx != null;

        // 1) function with code block
        final var blockCtx = ctx.block();
        if (blockCtx != null) {
            final var functionBody = new CodeBlock();
            for (final var statementCtx : blockCtx.statements().statement()) {
                functionBody.statements.add(visitStatement(statementCtx));
            }
            return addAstInfo(functionBody, ctx);
        }

        // 2) function with single expression assignment
        final var expression = ctx.expression();
        assert expression != null;
        return visitExpression(expression);
    }

    /// ```
    /// : blockLevelExpression
    /// | jumpExpression
    /// | blockLevelDeclaration
    /// ```
    @Override
    public @NonNull RealStatement visitStatement(final @NonNull StatementContext ctx) {
        assert ctx != null;

        final var blockLevelExpressionCtx = ctx.blockLevelExpression();
        if (blockLevelExpressionCtx != null) {
            return addAstInfo(visitBlockLevelExpression(blockLevelExpressionCtx), ctx);
        }

        final var blockLevelDeclarationCtx = ctx.blockLevelDeclaration();
        assert blockLevelDeclarationCtx != null;
        return addAstInfo(visitBlockLevelDeclaration(blockLevelDeclarationCtx), ctx);
    }

    /// ```
    /// annotation* NL* expression
    /// ```
    @Override
    public @NonNull RealStatement visitBlockLevelExpression(final @NonNull BlockLevelExpressionContext ctx) {
        assert ctx != null;

        final var statement = new RealStatement(EXPRESSION);
        statement.children.add(visitExpression(ctx.expression()));
        statement.annotations = visitAnnotations(ctx.annotation());
        return statement;
    }

    /// ```
    /// label* ( declaration | assignment | loopStatement)
    /// ```
    @Override
    public @NonNull RealStatement visitBlockLevelDeclaration(final @NonNull BlockLevelDeclarationContext ctx) {
        assert ctx != null;

        if (!ctx.label().isEmpty()) {
            throw new UnsupportedOperationException("Label in declaration statement not supported yet");
        }

        final var assignmentCtx = ctx.assignment();
        if (assignmentCtx != null) {
            return visitAssignment(assignmentCtx);
        }

        final var declarationCtx = ctx.declaration();
        if (declarationCtx != null) {
            final var declarationStatement = new RealStatement(DECLARATION);
            declarationStatement.children.add(visitDeclaration(declarationCtx));
            return declarationStatement;
        }
        throw new UnsupportedOperationException("Loop statement is not supported yet");
    }

    /// ```
    /// (directlyAssignableExpression ASSIGNMENT | prefixUnaryExpression assignmentAndOperator) NL* expression
    /// ```
    @Override
    public @NonNull RealStatement visitAssignment(final @NonNull AssignmentContext ctx) {
        assert ctx != null;

        final var statement = new RealStatement(ASSIGNMENT);

        // normal assignment '='
        final RealExpression variableOrPropAssignmentExpression;
        final var directlyAssignableExpressionCtx = ctx.directlyAssignableExpression();
        if (directlyAssignableExpressionCtx != null) {
            final var assignmentExpression = visitDirectlyAssignableExpression(directlyAssignableExpressionCtx);
            variableOrPropAssignmentExpression = (RealExpression) assignmentExpression.children.getFirst();
            statement.children.add(assignmentExpression);
        } else {
            throw new UnsupportedOperationException("Assignment statement with operator not supported yet");
        }

        // the right-side of the assignment (= the value) is added as child to the var/prop assignment expression
        variableOrPropAssignmentExpression.children.add(visitExpression(ctx.expression()));

        return statement;
    }

    /// ```
    /// : postfixUnaryExpression assignableSuffix
    /// | simpleIdentifier
    /// ```
    @Override
    public @NonNull RealExpression visitDirectlyAssignableExpression(
            final @NonNull DirectlyAssignableExpressionContext ctx
    ) {
        assert ctx != null;

        final var simpleIdentifierCtx = ctx.simpleIdentifier();
        if (simpleIdentifierCtx != null) {
            final var realExpression = new RealExpression(VARIABLE_OR_PROP_ASSIGNMENT);
            realExpression.identifiers.add(visitSimpleIdentifier(simpleIdentifierCtx));
            // Always add a chainable expression as parent to the variable or property access,
            // so we can clean it in the semantic analysis phase
            final var chainableExpression = new RealExpression(CHAINABLE);
            addExpressionToChain(chainableExpression, realExpression);
            return addAstInfo(chainableExpression, ctx);
        }

        final var postfixUnaryExpression = visitPostfixUnaryExpression(ctx.postfixUnaryExpression());
        assert postfixUnaryExpression != null;
        if (!(postfixUnaryExpression instanceof RealExpression chainableExpression)
                || chainableExpression.expressionType != CHAINABLE
                || chainableExpression.children.size() != 1
                || !(chainableExpression.children.getFirst() instanceof RealExpression variableOrProp)
                || variableOrProp.expressionType != VARIABLE_OR_PROP_ACCESS) {
            throw new OolangSyntaxException("Not a valid assignment expression: " + postfixUnaryExpression);
        }
        variableOrProp.expressionType = VARIABLE_OR_PROP_ASSIGNMENT;
        final var assignableSuffixCtx = ctx.assignableSuffix();
        assert assignableSuffixCtx != null;
        final var navSuffixCtx = assignableSuffixCtx.navigationSuffix();
        if (navSuffixCtx != null) {
            if (navSuffixCtx.memberAccessOperator().DOT() != null) {
                variableOrProp.identifiers.add(visitSimpleIdentifier(navSuffixCtx.simpleIdentifier()));
            }
        }

        final var typeArgumentsCtx = assignableSuffixCtx.typeArguments();
        if (typeArgumentsCtx != null) {
            throw new UnsupportedOperationException("Type arguments are not supported yet: " +
                    typeArgumentsCtx.getText());
        }

        return addAstInfo(chainableExpression, ctx);
    }

    /// ```
    /// expression
    ///     : disjunction
    ///     ;
    ///
    /// disjunction
    ///     : conjunction (NL* DISJ NL* conjunction)*
    ///     ;
    ///
    /// conjunction
    ///     : equality (NL* CONJ NL* equality)*
    ///     ;
    ///
    /// equality
    ///     : comparison (equalityOperator NL* comparison)*
    ///     ;
    ///
    /// comparison
    ///     : genericCallLikeComparison (comparisonOperator NL* genericCallLikeComparison)*
    ///     ;
    ///
    /// genericCallLikeComparison
    ///     : isExpression callSuffix*
    ///     ;
    ///
    /// isExpression
    ///     : elvisExpression (isOperator NL* type)?
    ///     ;
    ///
    /// elvisExpression
    ///     : additiveExpression (NL* elvis NL* additiveExpression)*
    ///     ;
    /// ```
    @Override
    public @NonNull Expression visitExpression(final @NonNull ExpressionContext ctx) {
        assert ctx != null;

        for (final var conjunctionCtx : ctx.disjunction().conjunction()) {
            for (final var equalityCtx : conjunctionCtx.equality()) {
                for (final var comparisonCtx : equalityCtx.comparison()) {
                    for (final var genericCallLikeComparisonCtx : comparisonCtx.genericCallLikeComparison()) {
                        final var isExpressionCtx = genericCallLikeComparisonCtx.isExpression();
                        final var elvisExpressionCtx = isExpressionCtx.elvisExpression();
                        for (final var additiveExpressionCtx : elvisExpressionCtx.additiveExpression()) {
                            return visitAdditiveExpression(additiveExpressionCtx);
                        }
                    }
                }
            }
        }
        throw new UnsupportedOperationException();
    }

    /// ```
    /// multiplicativeExpression (additiveOperator NL* multiplicativeExpression)*
    /// ```
    @Override
    public @NonNull Expression visitAdditiveExpression(final @NonNull AdditiveExpressionContext ctx) {
        assert ctx != null;

        final var additiveOperators = ctx.additiveOperator();
        final var multiplicativeExpressions = ctx.multiplicativeExpression();
        // note that: multiplicativeExpressions.size() == additiveOperators.size() + 1

        // fast-path for non-additive expression
        if (additiveOperators.isEmpty()) {
            return visitMultiplicativeExpression(multiplicativeExpressions.getFirst());
        }

        // additive expressions support chaining, so we can have a simple ADD expression with all children
        // "a + b + c" -> ADD(a, b, c)
        // "a - b + c" -> ADD(SUB(a, b), c)
        var i = 0;
        var expression = visitMultiplicativeExpression(multiplicativeExpressions.get(i));
        ExpressionType lastExpressionType = null;
        while (i < additiveOperators.size()) {
            final var expressionType = (additiveOperators.get(i).ADD() != null) ? ADD : SUB;
            final var nextExpression = visitMultiplicativeExpression(multiplicativeExpressions.get(++i));
            if (expressionType != lastExpressionType || expressionType == SUB) {
                final var additiveExpression = new RealExpression(expressionType);
                additiveExpression.children.add(expression);
                additiveExpression.children.add(nextExpression);
                expression = additiveExpression;
            } else {
                ((RealExpression) expression).children.add(nextExpression);
            }
            lastExpressionType = expressionType;
        }

        return addAstInfo(expression, ctx);
    }

    /// ```
    /// multiplicativeExpression
    ///     : typeRHS (multiplicativeOperator NL* typeRHS)*
    ///     ;
    ///
    /// typeRHS
    ///     : prefixUnaryExpression (NL* typeOperation prefixUnaryExpression)*
    ///     ;
    ///
    /// prefixUnaryExpression
    ///     : unaryPrefix* postfixUnaryExpression
    ///     ;
    /// ```
    @Override
    public @NonNull Expression visitMultiplicativeExpression(final @NonNull MultiplicativeExpressionContext ctx) {
        assert ctx != null;

        for (final var typeRhsCtx : ctx.typeRHS()) {
            for (final var prefixUnaryExpressionCtx : typeRhsCtx.prefixUnaryExpression()) {
                return visitPostfixUnaryExpression(prefixUnaryExpressionCtx.postfixUnaryExpression());
            }
        }
        throw new UnsupportedOperationException();
    }

    /// ```
    /// postfixUnaryExpression
    ///     : atomicExpression postfixUnarySuffix*
    ///     ;
    ///
    /// atomicExpression
    ///     : parenthesizedExpression
    ///     | collectionLiteral
    ///     | simpleIdentifier
    ///     | literalConstant
    ///     | stringLiteral
    ///     | callableReference
    ///     | functionLiteral
    ///     | thisExpression
    ///     | superExpression
    ///     | NEW constructorInvocation
    ///     | ifExpression
    ///     | whenExpression
    ///     | tryExpression
    ///     ;
    /// ```
    @Override
    public @NonNull Expression visitPostfixUnaryExpression(final @NonNull PostfixUnaryExpressionContext ctx) {
        assert ctx != null;

        final var atomicExpressionCtx = ctx.atomicExpression();
        final var postfixUnarySuffixesCtx = ctx.postfixUnarySuffix();

        Expression expression;
        var mustCompleteExpression = false;
        if (atomicExpressionCtx.literalConstant() != null) {
            expression = visitLiteralConstant(atomicExpressionCtx.literalConstant());

        } else if (atomicExpressionCtx.stringLiteral() != null) {
            expression = visitStringLiteral(atomicExpressionCtx.stringLiteral());

        } else if (atomicExpressionCtx.simpleIdentifier() != null || atomicExpressionCtx.thisExpression() != null) {
            final var realExpression = new RealExpression();
            if (atomicExpressionCtx.thisExpression() != null) {
                realExpression.identifiers.add(visitThisExpression(atomicExpressionCtx.thisExpression()));
            } else {
                realExpression.identifiers.add(visitSimpleIdentifier(atomicExpressionCtx.simpleIdentifier()));
            }

            if (postfixUnarySuffixesCtx.isEmpty()) {
                realExpression.expressionType = VARIABLE_OR_PROP_ACCESS;
                // Always add a chainable expression as parent to the variable or property access,
                // so we can clean it in the semantic analysis phase
                final var chainableExpression = new RealExpression(CHAINABLE);
                addExpressionToChain(chainableExpression, realExpression);
                expression = addAstInfo(chainableExpression, ctx);
            } else {
                expression = realExpression;
                mustCompleteExpression = true;
            }

        } else if (atomicExpressionCtx.constructorInvocation() != null) {
            final var constructorCallExpression = visitConstructorInvocation(atomicExpressionCtx.constructorInvocation());
            constructorCallExpression.expressionType = FUN_CALL;
            if (postfixUnarySuffixesCtx.isEmpty()) {
                // Always add a chainable expression as parent to the constructor call,
                // so we can complete it in the semantic analysis phase
                final var chainableExpression = new RealExpression(CHAINABLE);
                addExpressionToChain(chainableExpression, constructorCallExpression);
                expression = addAstInfo(chainableExpression, ctx);
            } else {
                expression = constructorCallExpression;
            }

        } else {
            throw new UnsupportedOperationException();
        }

        // add suffixes or/and chained expressions
        if (!postfixUnarySuffixesCtx.isEmpty()) {
            expression = addAstInfo(
                    visitPostfixUnarySuffixes(postfixUnarySuffixesCtx, expression, mustCompleteExpression),
                    ctx);
        }

        return expression;
    }

    /// ```
    /// : BooleanLiteral
    /// | IntegerLiteral
    /// | HexLiteral
    /// | BinLiteral
    /// | CharacterLiteral
    /// | RealLiteral
    /// | NullLiteral
    /// | LongLiteral
    /// ```
    @Override
    public @NonNull Expression visitLiteralConstant(final @NonNull LiteralConstantContext ctx) {
        assert ctx != null;

        final ConstantDesc value;
        if (ctx.IntegerLiteral() != null) {
            value = Integer.parseInt(ctx.getText());
        } else if (ctx.LongLiteral() != null) {
            value = Long.parseLong(ctx.getText());
        } else {
            throw new UnsupportedOperationException();
        }

        return addAstInfo(new ConstantExpression(value), ctx);
    }

    /// ```
    /// : lineStringLiteral
    /// | multiLineStringLiteral
    /// ```
    @Override
    public @NonNull Expression visitStringLiteral(final @NonNull StringLiteralContext ctx) {
        assert ctx != null;

        if (ctx.lineStringLiteral() != null) {
            return visitLineStringLiteral(ctx.lineStringLiteral());
        }
        Objects.requireNonNull(ctx.multiLineStringLiteral());
        throw new UnsupportedOperationException();
    }

    /// ```
    /// QUOTE_OPEN (lineStringContent | lineStringExpression)* QUOTE_CLOSE
    /// ```
    @Override
    public @NonNull Expression visitLineStringLiteral(final @NonNull LineStringLiteralContext ctx) {
        assert ctx != null;

        // fast-path for single string content
        final var lineStringContent = ctx.lineStringContent();
        if (!lineStringContent.isEmpty()) {
            if (lineStringContent.size() == 1) {
                return addAstInfo(new ConstantExpression(ctx.lineStringContent().getFirst().getText()), ctx);
            } else {
                throw new UnsupportedOperationException();
            }
        }
        final var lineStringExpression = ctx.lineStringExpression();
        if (!lineStringExpression.isEmpty()) {
            throw new UnsupportedOperationException();
        }
        // else, empty string
        return addAstInfo(EMPTY_STRING_EXPRESSION, ctx);
    }

    /// ```
    /// userType NL* valueArguments
    /// ```
    @Override
    public @NonNull RealExpression visitConstructorInvocation(final @NonNull ConstructorInvocationContext ctx) {
        assert ctx != null;

        // constructor call is a function call
        final var constructorCall = new RealExpression();
        constructorCall.type = visitUserType(ctx.userType());
        constructorCall.identifiers.add(new SimpleIdentifier(ConstantDescs.INIT_NAME));
        // add function call parameters
        addFunCallParameters(constructorCall, ctx.valueArguments());

        return addAstInfo(constructorCall, ctx);
    }

    /// ```
    /// : postfixUnaryOperator
    /// | typeArguments
    /// | callSuffix
    /// | indexingSuffix
    /// | navigationSuffix
    /// ```
    private @NonNull RealExpression visitPostfixUnarySuffixes(
            final @NonNull List<@NonNull PostfixUnarySuffixContext> postfixUnarySuffixesCtx,
            final @NonNull Expression expression,
            final boolean mustCompleteExpression
    ) {
        assert postfixUnarySuffixesCtx != null;
        assert !postfixUnarySuffixesCtx.isEmpty();
        assert expression != null;

        final var chainableExpression = new RealExpression(CHAINABLE);
        RealExpression currentExpression = (mustCompleteExpression) ? (RealExpression) expression : null;
        addExpressionToChain(chainableExpression, expression);

        for (final var postfixUnarySuffixCtx : postfixUnarySuffixesCtx) {
            if (currentExpression == null) {
                currentExpression = new RealExpression();
                addExpressionToChain(chainableExpression, currentExpression);
            }

            final var navSuffixCtx = postfixUnarySuffixCtx.navigationSuffix();
            if (navSuffixCtx != null) {
                if (navSuffixCtx.memberAccessOperator().DOT() != null) {
                    currentExpression.identifiers.add(visitSimpleIdentifier(navSuffixCtx.simpleIdentifier()));
                }
                continue;
            }

            final var typeArgumentsCtx = postfixUnarySuffixCtx.typeArguments();
            if (typeArgumentsCtx != null) {
                throw new UnsupportedOperationException("Type arguments are not supported yet: " +
                        typeArgumentsCtx.getText());
            }

            final var callSuffixCtx = postfixUnarySuffixCtx.callSuffix();
            if (callSuffixCtx != null) {
                currentExpression.expressionType = FUN_CALL;
                // add function call parameters
                addFunCallParameters(currentExpression, callSuffixCtx);
                addAstInfo(currentExpression, callSuffixCtx);
                currentExpression = null;
                continue;
            }

            // "args[index]"
            final var indexingSuffixCtx = postfixUnarySuffixCtx.indexingSuffix();
            if (indexingSuffixCtx != null) {
                currentExpression.expressionType = INDEXING;
                for (final var indexedExpressionCtx : indexingSuffixCtx.expression()) {
                    currentExpression.children.add(visitExpression(indexedExpressionCtx));
                }
                addAstInfo(currentExpression, indexingSuffixCtx);
                currentExpression = null;
            }
        }

        if (currentExpression != null) {
            // no expression type yet = variable or prop access
            currentExpression.expressionType = VARIABLE_OR_PROP_ACCESS;
        }

        return chainableExpression;
    }

    /// ```
    /// typeArguments? (valueArguments? annotatedLambda | valueArguments)
    /// ```
    private void addFunCallParameters(final @NonNull RealExpression expression,
                                      final @NonNull CallSuffixContext callSuffixCtx) {
        assert expression != null;
        assert callSuffixCtx != null;

        final var valueArgsCtx = callSuffixCtx.valueArguments();
        if (valueArgsCtx != null) {
            addFunCallParameters(expression, valueArgsCtx);
        }
        // todo trailing lambda etc
    }

    /// loop on `valueArguments` to add parameters
    private void addFunCallParameters(final @NonNull RealExpression expression,
                                      final @NonNull ValueArgumentsContext valueArgsCtx) {
        assert expression != null;
        assert valueArgsCtx != null;

        for (final var valueArgCtx : valueArgsCtx.valueArgument()) {
            final var callArgument = new RealExpression(FUN_CALL_PARAMETER);
            if (valueArgCtx.simpleIdentifier() != null) {
                // for named argument
                callArgument.identifiers.add(visitSimpleIdentifier(valueArgCtx.simpleIdentifier()));
            }
            callArgument.children.add(visitExpression(valueArgCtx.expression()));
            expression.children.add(addAstInfo(callArgument, valueArgCtx));
        }
    }

    /// ```
    /// annotation* (functionType | parenthesizedType | nullableType | userType)
    /// ```
    @Override
    public @NonNull RealAstType visitType(final @NonNull TypeContext ctx) {
        assert ctx != null;

        final RealAstType type;
        final var userTypeCtx = ctx.userType();
        if (userTypeCtx != null) {
            type = visitUserType(userTypeCtx);
        } else {
            throw new UnsupportedOperationException();
        }
        type.annotations = visitAnnotations(ctx.annotation());
        return type;
    }

    /// ```
    /// simpleUserType (NL* DOT NL* simpleUserType)*
    /// ```
    @Override
    public @NonNull RealAstType visitUserType(final @NonNull UserTypeContext ctx) {
        assert ctx != null;

        final var simpleUserTypes = ctx.simpleUserType();
        if (simpleUserTypes.size() == 1) {
            final var simpleUserTypeCtx = simpleUserTypes.getFirst();
            return new RealAstType(
                    visitSimpleIdentifier(simpleUserTypeCtx.simpleIdentifier()),
                    genericParameters(simpleUserTypeCtx) // add generic parameters
            );
        }

        // else multiple identifiers
        final var multipleIdentifier = new MultipleIdentifier();
        for (final var simpleUserTypeCtx : simpleUserTypes) {
            multipleIdentifier.identifiers.add(visitSimpleIdentifier(simpleUserTypeCtx.simpleIdentifier()));
        }
        return new RealAstType(
                multipleIdentifier,
                genericParameters(simpleUserTypes.getLast()) // the last item contains the generic parameters
        );
    }

    /// ```
    /// simpleIdentifier (NL* typeArguments)?
    /// ```
    private @Nullable List<@NonNull AstType> genericParameters(final @NonNull SimpleUserTypeContext ctx) {
        assert ctx != null;

        if (ctx.typeArguments() == null) {
            return null;
        }

        final var parameters = new ArrayList<@NonNull AstType>();
        for (final var typeProjectionCtx : ctx.typeArguments().typeProjection()) {
            parameters.add(visitTypeProjection(typeProjectionCtx));
        }
        return parameters;
    }

    /// ```
    /// : typeProjectionModifiers? type
    /// | MULT
    /// ```
    @Override
    public @NonNull RealAstType visitTypeProjection(final @NonNull TypeProjectionContext ctx) {
        assert ctx != null;

        final var type = visitType(ctx.type());
        if (ctx.typeProjectionModifiers() != null) {
            throw new UnsupportedOperationException();
        }
        return addAstInfo(type, ctx);
    }

    /// ```
    /// : (classModifier
    /// | memberModifier
    /// | visibilityModifier
    /// | inheritanceModifier
    /// | VARARG ) NL*
    /// ```
    @Override
    public @NonNull ElementModifier visitModifier(final @NonNull ModifierContext ctx) {
        assert ctx != null;

        final ElementModifier.ModifierType type;
        if (ctx.visibilityModifier() != null) {
            type = ElementModifier.ModifierType.VISIBILITY;
        } else if (ctx.classModifier() != null) {
            type = ElementModifier.ModifierType.CLASS;
        } else if (ctx.VARARG() != null) {
            type = ElementModifier.ModifierType.PARAMETER;
        } else if (ctx.inheritanceModifier() != null) {
            type = ElementModifier.ModifierType.INHERITANCE;
        } else if (ctx.memberModifier() != null) {
            type = ElementModifier.ModifierType.MEMBER;
        } else {
            throw new IllegalStateException("Unknown modifier: " + ctx.getText());
        }
        return addAstInfo(new ElementModifier(type, ctx.getText()), ctx, true);
    }

    private void addModifiersAndAnnotations(final @Nullable ModifiersContext ctx, final @NonNull RealElement element) {
        assert element != null;
        if (ctx == null) {
            return;
        }

        for (final var modifierCtx : ctx.modifier()) {
            element.modifiers.add(visitModifier(modifierCtx));
        }
        element.annotations = visitAnnotations(ctx.annotation());
    }

    /// ```
    /// (singleAnnotation | multiAnnotations) NL*
    /// ```
    private @Nullable List<@NonNull Annotation> visitAnnotations(
            final @NonNull List<@NonNull AnnotationContext> annotationsCtx
    ) {
        assert annotationsCtx != null;

        if (annotationsCtx.isEmpty()) {
            return null;
        }

        final var annotations = new ArrayList<@NonNull Annotation>();
        for (final var annotationCtx : annotationsCtx) {
            final var singleAnnotationCtx = annotationCtx.singleAnnotation();
            if (singleAnnotationCtx != null) {
                annotations.add(visitAnnotation(singleAnnotationCtx.unescapedAnnotation(),
                        singleAnnotationCtx.annotationUseSiteTarget()));
            } else {
                final var multiAnnotationsCtx = annotationCtx.multiAnnotations();
                for (final var unescapedAnnotation : multiAnnotationsCtx.unescapedAnnotation()) {
                    annotations.add(visitAnnotation(unescapedAnnotation,
                            multiAnnotationsCtx.annotationUseSiteTarget()));
                }
            }
        }
        return annotations;
    }

    private @NonNull Annotation visitAnnotation(
            final @NonNull UnescapedAnnotationContext unescapedAnnotationCtx,
            final @Nullable AnnotationUseSiteTargetContext annotationUseSiteTargetCtx
    ) {
        assert unescapedAnnotationCtx != null;

        final var annotation = new Annotation(visitUserType(unescapedAnnotationCtx.userType()));
        if (annotationUseSiteTargetCtx != null) {
            final var useSiteTarget = annotationUseSiteTargetCtx.getText();
            annotation.useSiteTarget = toEnumUseSiteTarget(useSiteTarget);
        }
        return addAstInfo(annotation, unescapedAnnotationCtx);
    }

    private static Annotation.@NonNull UseSiteTarget toEnumUseSiteTarget(final @NonNull String useSiteTarget) {
        assert useSiteTarget != null;

        // A use-site target is like '@get', we want 'GET'
        final var cleaned = useSiteTarget.substring(1).toUpperCase(Locale.US);
        return Annotation.UseSiteTarget.valueOf(cleaned);
    }

    @Override
    public @NonNull SimpleIdentifier visitSimpleIdentifier(final @NonNull SimpleIdentifierContext ctx) {
        assert ctx != null;
        return addAstInfo(new SimpleIdentifier(ctx.getText()), ctx, true);
    }

    @Override
    public @NonNull SimpleIdentifier visitThisExpression(final @NonNull ThisExpressionContext ctx) {
        assert ctx != null;
        return addAstInfo(new SimpleIdentifier(ctx.getText()), ctx, true);
    }

    private <T extends Ast> T addAstInfo(final @NonNull T ast,
                                         final @NonNull ParserRuleContext ctx) {
        return addAstInfo(ast, ctx, false);
    }

    private <T extends Ast> T addAstInfo(final @NonNull T ast,
                                         final @NonNull ParserRuleContext ctx,
                                         final boolean excludeStopText) {
        assert ast != null;
        assert ctx != null;

        final var start = new Position(
                ctx.start.getStartIndex(),
                ctx.start.getLine(),
                ctx.start.getCharPositionInLine() + 1
        );

        final var stopTextLength = excludeStopText ? ctx.stop.getText().length() : 0;
        final var stop = new Position(
                ctx.stop.getStopIndex() + 1,
                ctx.stop.getLine(),
                ctx.stop.getCharPositionInLine() + 1 + stopTextLength
        );

        ast.setInfo(new AstInfo(ctx.start.getTokenIndex(), start, stop));
        return ast;
    }
}
