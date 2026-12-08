/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.symbol.table;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.oolang.ast.AstFile;
import org.oolang.ast.Identifier.SimpleIdentifier;
import org.oolang.ast.RealAstType;
import org.oolang.ast.element.ClassBody;
import org.oolang.ast.element.ElementModifier;
import org.oolang.ast.element.RealElement;
import org.oolang.ast.expression.Expression;
import org.oolang.ast.expression.RealExpression;
import org.oolang.ast.statement.CodeBlock;
import org.oolang.ast.statement.ConstructorCodeBlock;
import org.oolang.semantic.analyzer.impl.LazyAstType;
import org.oolang.semantic.analyzer.impl.TypeResolver;
import org.oolang.symbol.table.Function.Parameter;

import java.lang.constant.ConstantDescs;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.oolang.ast.element.ElementModifier.ModifierType.INHERITANCE;
import static org.oolang.ast.element.ElementModifier.ModifierType.VISIBILITY;
import static org.oolang.ast.element.RealElement.ElementType.*;
import static org.oolang.ast.expression.ExpressionUtils.addExpressionToChain;
import static org.oolang.ast.expression.RealExpression.ExpressionType.CHAINABLE;
import static org.oolang.ast.expression.RealExpression.ExpressionType.VARIABLE_OR_PROP_ACCESS;
import static org.oolang.semantic.analyzer.impl.SemanticAnalysisUtils.propAssignment;
import static org.oolang.semantic.analyzer.impl.TypeResolver.VOID_KLASS;

public final class SymbolTableBuilder {
    // un-instantiable
    private SymbolTableBuilder() {
    }

    /// @return a virtual [class][OolangKlass] representing the symbol table of the given [AstFile].
    public static @NonNull OolangKlass build(final @NonNull AstFile ast,
                                             final @NonNull Map<@NonNull String, @NonNull String> imports) {
        assert ast != null;
        assert imports != null;

        final var symbolTable = OolangKlass.createRoot(ast.packageHeader.raw(), imports);
        for (final var element : ast.rootElements) {
            visitClassOrInterface(element, symbolTable.addKlass(
                    baseSymbol(element, /* defaultStatic */ true, /* defaultFinal */ true),
                    /* isInterface */ element.elementType == INTERFACE));
        }
        return symbolTable;
    }

    private static void visitClassOrInterface(final @NonNull RealElement classOrInterfaceElement,
                                              final @NonNull OolangKlass klass) {
        assert classOrInterfaceElement != null;
        assert klass != null;

        var hasSuperclass = false;
        for (final var child : classOrInterfaceElement.children) {
            switch (child) /* of mine */ {
                // super-class constructor call
                case RealExpression realExpression -> {
                    assert realExpression.expressionType == CHAINABLE;
                    assert realExpression.children.size() == 1;
                    final var superCall = (RealExpression) realExpression.children.getFirst();
                    assert superCall.type != null;
                    klass.rawAncestors.add(new Type.Lazy(superCall.type, klass));
                    hasSuperclass = true;
                }
                // super-interface
                case RealAstType realAstType -> klass.rawAncestors.add(new Type.Lazy(realAstType, klass));
                case ClassBody classBody -> visitClassBody(classBody.children, hasSuperclass, klass);
                default -> throw new IllegalStateException("Unexpected child type: " + child.getClass());
            }
        }
    }

    private static void visitClassBody(final @NonNull List<@NonNull RealElement> children,
                                       final boolean hasSuperclass,
                                       final @NonNull OolangKlass klass) {
        assert children != null;
        assert klass != null;

        var hasConstructor = false;
        var hasInstanceFunOrProp = false;
        // iterate on a copy of children, because this list may be updated with new functions while iterating
        for (final var child : List.copyOf(children)) {
            switch (child.elementType) {
                case PRIMARY_CONSTRUCTOR -> {
                    hasConstructor = true;
                    visitPrimaryConstructor(child, children, klass);
                }
                case CONSTRUCTOR -> {
                    hasConstructor = true;
                    visitFunction(child, klass, klass);
                }
                case VAL, VAR -> {
                    final var property = visitProperty(child, children, klass, children.indexOf(child) + 1);
                    if (!property.isStatic()) {
                        hasInstanceFunOrProp = true;
                    }
                }
                case FUN -> {
                    final var function = visitFunction(child, klass, null);
                    if (!function.isStatic()) {
                        hasInstanceFunOrProp = true;
                    }
                }
                case CLASS, INTERFACE -> visitClassOrInterface(child,
                        klass.addKlass(baseSymbol(child, /* defaultStatic */ true, /* defaultFinal */ true),
                                /* isInterface */ child.elementType == INTERFACE));
            }
        }

        // if no explicit constructor was found, we must create a default constructor
        if (!klass.isInterface() && !hasConstructor && (hasInstanceFunOrProp || hasSuperclass)) {
            // create a public empty default primary constructor and visit it
            final var defaultConstructor = new RealElement(PRIMARY_CONSTRUCTOR);
            defaultConstructor.identifier = new SimpleIdentifier(ConstantDescs.INIT_NAME);
            defaultConstructor.children.add(new ConstructorCodeBlock());
            visitPrimaryConstructor(defaultConstructor, children, klass);
            // This default constructor is first in the class body
            children.addFirst(defaultConstructor);
        }
    }

    private static void visitPrimaryConstructor(final @NonNull RealElement funElement,
                                                final @NonNull List<@NonNull RealElement> children,
                                                final @NonNull OolangKlass klass) {
        assert funElement != null;
        assert children != null;
        assert klass != null;

        final var parameters = new ArrayList<@NonNull Parameter>();
        var propertyIndex = 1; // we start with 1, child 0 is this primary constructor
        for (final var child : funElement.children) {
            if (child instanceof RealElement realElement) {
                switch (realElement.elementType) {
                    case PARAMETER -> addFunctionParameter(realElement, klass, parameters);
                    case VAL, VAR -> {
                        // add both the property and the function parameter
                        visitProperty(realElement, children, klass, propertyIndex++);
                        addFunctionParameter(realElement, klass, parameters);
                    }
                }
            }
        }

        final var function = new Function(
                klass,
                baseSymbol(funElement, false, true),
                klass, // for easier semantic analysis, the return type of a constructor is the class it constructs.
                parameters);
        klass.rawFunctions.addFirst(function); // primary constructor is always the first function in the class body
    }

    private static @NonNull Function visitFunction(final @NonNull RealElement funElement,
                                                   final @NonNull OolangKlass klass,
                                                   final @Nullable Type returnType) {
        assert funElement != null;
        assert klass != null;

        Type functionReturnType = null;
        if (returnType != null) {
            // type case (1) : type is directly provided as method parameter
            assert funElement.type == null;
            functionReturnType = returnType;
        } else if (funElement.type != null) {
            // type case (2) : type is explicit in the function declaration
            functionReturnType = new Type.Lazy(funElement.type, klass);
        }

        final var parameters = new ArrayList<@NonNull Parameter>();
        for (final var child : funElement.children) {
            switch (child) /* of mine */ {
                case RealElement element -> {
                    if (element.elementType == PARAMETER) {
                        addFunctionParameter(element, klass, parameters);
                    }
                }
                case Expression expression -> {
                    if (functionReturnType == null) {
                        // type case (3) :  type can be directly inferred from the expression itself for some cases,
                        // or it will have to be resolved during semantic analysis
                        final var typeOrNull = TypeResolver.inferType(expression, klass);
                        functionReturnType = (typeOrNull != null) ? typeOrNull : new Type.Lateinit();
                    }
                }
                default -> { // no-op
                }
            }
        }

        final var function = new Function(
                klass,
                baseSymbol(funElement, false, true),
                (functionReturnType != null) ? functionReturnType : VOID_KLASS,
                parameters);
        klass.rawFunctions.add(function);
        return function;
    }

    private static void addFunctionParameter(final @NonNull RealElement element,
                                             final @NonNull OolangKlass klass,
                                             final @NonNull List<@NonNull Parameter> parameters) {
        assert element != null;
        assert klass != null;
        assert parameters != null;

        assert element.identifier != null;
        final var paramName = element.identifier.identifier; // a function parameter has a simple identifier
        assert element.type != null;
        parameters.add(new Parameter(paramName, TypeResolver.getTypeFromAstType(element.type, klass)));
    }

    /// Visit a property, optionally adding functions for getter and setter
    ///
    /// @param propertyElement the element
    /// @param children        The child nodes of the current class, where we add the property and optional getter and
    ///                        setter functions.
    /// @param klass           the current class we are analyzing and enriching
    /// @return the property
    private static @NonNull Property visitProperty(final @NonNull RealElement propertyElement,
                                                   final @NonNull List<@NonNull RealElement> children,
                                                   final @NonNull OolangKlass klass,
                                                   final int getterIndex) {
        assert propertyElement != null;
        assert children != null;
        assert klass != null;

        final var baseSymbol = baseSymbol(propertyElement, false,
                propertyElement.elementType == RealElement.ElementType.VAL);

        final Type propType;
        // type case (1) : type is explicit in the property declaration
        if (propertyElement.type != null) {
            propType = new Type.Lazy(propertyElement.type, klass);
        } else {
            // type case (2) :  type can be directly inferred from the expression itself for some cases,
            // or it will have to be resolved during semantic analysis
            Type typeOrNull = null;
            for (final var child : propertyElement.children) {
                if (child instanceof RealElement realElement && realElement.elementType == PROPERTY_INITIALIZER) {
                    typeOrNull = TypeResolver.inferType((Expression) realElement.children.getFirst(), klass);
                    break;
                }
            }
            propType = (typeOrNull != null) ? typeOrNull : new Type.Lateinit();
        }

        final var property = new Property(klass, baseSymbol, propType);

        // if not private and not static, we add a getter function and visit it
        if (!property.isStatic() && property.visibility() != Visibility.PRIVATE) {
            final var getterFunction = buildGetterFunction(property, klass.isInterface());
            property.getter = visitFunction(getterFunction, klass, propType);
            children.add(getterIndex, getterFunction);

            if (!property.isFinal()) {
                // non-final, also add the setter function and visit it
                final var setterFunction = buildSetterFunction(property, klass.isInterface());
                property.setter = visitFunction(setterFunction, klass, null);
                children.add(getterIndex + 1, setterFunction);
            }

            // we must lower the property's visibility, and update the AST
            if (klass.isInterface()) {
                property.visibility = Visibility.HIDDEN;
                // remove the property Element, an Interface only contains functions.
                if (getterIndex != 0) {
                    children.remove(getterIndex - 1);
                }
            } else {
                property.visibility = Visibility.PRIVATE;
                makeElementPrivate(propertyElement);
            }
        }

        klass.rawProperties.put(baseSymbol.name(), property);
        return property;
    }

    private static @NonNull RealElement buildGetterFunction(final @NonNull Property property,
                                                            final boolean isInterface) {
        assert property != null;

        final var getterFunction = new RealElement(FUN);
        getterFunction.identifier = new SimpleIdentifier(property.name());
        getterFunction.hasCustomAttribute = true;

        if (isInterface) {
            getterFunction.modifiers.add(new ElementModifier(INHERITANCE, "abstract"));
            return getterFunction;
        }
        makeProtectedIfNeeded(getterFunction, property);
        final var chainableExpression = new RealExpression(CHAINABLE);
        final var propAccessExpression = new RealExpression(VARIABLE_OR_PROP_ACCESS);
        propAccessExpression.identifiers.add(new SimpleIdentifier(property.name()));
        addExpressionToChain(chainableExpression, propAccessExpression);
        getterFunction.children.add(chainableExpression);
        return getterFunction;
    }

    private static @NonNull RealElement buildSetterFunction(final @NonNull Property property,
                                                            final boolean isInterface) {
        assert property != null;

        final var setterFunction = new RealElement(FUN);
        setterFunction.identifier = new SimpleIdentifier(property.name());
        setterFunction.hasCustomAttribute = true;
        final var funParam = new RealElement(PARAMETER);
        funParam.identifier = setterFunction.identifier; // the function parameter has the same name as the property
        funParam.type = new LazyAstType(property.type);
        setterFunction.children.add(funParam);

        if (isInterface) {
            setterFunction.modifiers.add(new ElementModifier(INHERITANCE, "abstract"));
            return setterFunction;
        }
        makeProtectedIfNeeded(setterFunction, property);
        final var functionBody = new CodeBlock();
        functionBody.statements.add(propAssignment(property.name()));
        setterFunction.children.add(functionBody);
        return setterFunction;
    }

    private static void makeProtectedIfNeeded(final @NonNull RealElement getterOrSetterFunction,
                                              final @NonNull Property property) {
        assert getterOrSetterFunction != null;
        assert property != null;

        if (property.visibility == Visibility.JAVA_PROTECTED || property.visibility == Visibility.OOLANG_PROTECTED) {
            getterOrSetterFunction.modifiers.add(new ElementModifier(VISIBILITY, "protected"));
        }
    }

    private static void makeElementPrivate(final @NonNull RealElement propertyElement) {
        assert propertyElement != null;

        var hasVisibility = false;
        for (final var modifier : propertyElement.modifiers) {
            if (modifier.type == VISIBILITY) {
                modifier.modifier = "private";
                hasVisibility = true;
            }
        }
        if (!hasVisibility) {
            propertyElement.modifiers.add(new ElementModifier(VISIBILITY, "private"));
        }
    }

    private static @NonNull BaseSymbol baseSymbol(final @NonNull RealElement element,
                                                  final boolean defaultStatic,
                                                  final boolean defaultFinal) {
        assert element != null;
        assert element.identifier != null;

        final var name = element.identifier.identifier; // a function, property or class has a simple identifier

        Visibility visibility = null;
        var isStatic = defaultStatic; // a class is static by default
        var isAbstract = false;
        var isFinal = defaultFinal;
        for (final var modifier : element.modifiers) {
            switch (modifier.modifier) {
                case "private" -> visibility = Visibility.PRIVATE;
                case "static" -> isStatic = true;
                case "abstract" -> isAbstract = true;
                case "protected" -> visibility = Visibility.OOLANG_PROTECTED;
                case "open" -> isFinal = false;
                case "inner" -> isStatic = false;
                case "public" -> visibility = Visibility.PUBLIC;
                case "final" -> isFinal = true;
            }
        }

        return new BaseSymbol(
                name, (visibility != null) ? visibility : Visibility.PUBLIC, isStatic, isAbstract, isFinal);
    }
}
