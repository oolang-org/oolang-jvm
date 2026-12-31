/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.bytecode.generator;

import org.jspecify.annotations.NonNull;
import org.oolang.OolangPropCustomAttribute;
import org.oolang.ast.AstType;
import org.oolang.ast.Import;
import org.oolang.ast.PackageHeader;
import org.oolang.ast.element.ClassBody;
import org.oolang.ast.element.ElementModifier;
import org.oolang.ast.element.RealElement;
import org.oolang.ast.expression.ConstantExpression;
import org.oolang.ast.expression.DelegateExpression;
import org.oolang.ast.expression.Expression;
import org.oolang.ast.expression.RealExpression;
import org.oolang.ast.statement.CodeBlock;
import org.oolang.ast.statement.ConstructorCodeBlock;
import org.oolang.ast.statement.RealStatement;
import org.oolang.ast.statement.Statement;
import org.oolang.bytecode.generator.impl.InvokeDynamicExpression;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.classfile.*;
import java.lang.classfile.attribute.*;
import java.lang.constant.*;
import java.lang.reflect.AccessFlag;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static java.lang.System.Logger.Level.DEBUG;
import static org.oolang.JvmInvocationUtils.*;
import static org.oolang.OolangUtils.OOLANG_COMPILER_METADATA;
import static org.oolang.ast.element.RealElement.ElementType.*;
import static org.oolang.ast.expression.RealExpression.ExpressionType.*;
import static org.oolang.ast.statement.RealStatement.StatementType.RETURN;
import static org.oolang.bytecode.generator.impl.Descriptors.STRING;
import static org.oolang.bytecode.generator.impl.StringCompilationUtils.stringConcatenation;

public final class OolangBytecodeGenerator {
    // un-instantiable
    private OolangBytecodeGenerator() {
    }

    private static final System.Logger LOGGER = System.getLogger("oolang.compiler.OolangCompiler");

    private static final @NonNull String PUBLIC = "public";
    private static final @NonNull String FINAL = "final";
    private static final @NonNull String ABSTRACT = "abstract";
    private static final @NonNull String OPEN = "open";

    static final @NonNull Annotation OVERRIDE_ANNOTATION = Annotation.of(
            ClassDesc.of("java.lang.Override"),
            List.of()  // @Override has no elements
    );

    public static @NonNull Path writeClass(final @NonNull PackageHeader packageHeader,
                                           final @NonNull List<@NonNull Import> imports,
                                           final @NonNull RealElement element,
                                           final @NonNull Path rootPath) {
        Objects.requireNonNull(packageHeader);
        Objects.requireNonNull(imports);
        Objects.requireNonNull(element);
        Objects.requireNonNull(rootPath);

        final var classFile = ClassFile.of();
        try {
            final var package_ = packageHeader.raw().replace('.', '/');
            final var packagePath = rootPath.resolve(package_);
            Files.createDirectories(packagePath);

            assert element.identifier != null;
            final var className = element.identifier.identifier;
            final var classPath = packagePath.resolve(className + ".class");
            classFile.buildTo(classPath, ClassDesc.ofInternalName(package_ + "/" + className), classBuilder -> {
                // Add Oolang metadata
                classBuilder.with(SourceDebugExtensionAttribute.of(OOLANG_COMPILER_METADATA));
                visitClassOrInterface(element, classBuilder);
            });
            if (LOGGER.isLoggable(DEBUG)) {
                LOGGER.log(DEBUG, "Compiled {0} {1} to {2}",
                        element.elementType.name().toLowerCase(Locale.US), className, classPath);
            }
            return classPath;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void visitClassOrInterface(final @NonNull RealElement classElement,
                                              final @NonNull ClassBuilder classBuilder) {
        assert classElement != null;
        assert classBuilder != null;

        final int modifiers;
        if (classElement.elementType == INTERFACE) {
            var interfaceModifiers = computeModifiers(classElement.modifiers, ABSTRACT).getKey();
            modifiers = interfaceModifiers | AccessFlag.INTERFACE.mask();
        } else {
            modifiers = computeModifiers(classElement.modifiers, FINAL).getKey();
        }

        classBuilder.withFlags(modifiers);

        final var interfaces = new ArrayList<@NonNull ClassDesc>();
        for (final var child : classElement.children) {
            switch (child) /* of mine */ {
                // super-class constructor call
                case RealExpression realExpression -> {
                    assert realExpression.expressionType == CHAINABLE;
                    assert realExpression.children.size() == 2;
                    final var superCall = (RealExpression) realExpression.children.getLast();
                    assert superCall.expressionType == SUPER_OR_THIS;
                    String superClassDescriptor = superCall.descriptorString();
                    assert superClassDescriptor != null;
                    classBuilder.withSuperclass(ClassDesc.ofDescriptor(superClassDescriptor));
                }
                // interface ancestor(s)
                case AstType astType -> interfaces.add(ClassDesc.ofDescriptor(astType.descriptorString()));
                case ClassBody classBody -> visitClassBody(classBody, classBuilder);
                default -> throw new IllegalStateException("Unexpected child type: " + child.getClass());
            }
        }
        classBuilder.withInterfaceSymbols(interfaces);
    }

    private static void visitClassBody(final @NonNull ClassBody classBody, final @NonNull ClassBuilder classBuilder) {
        assert classBody != null;
        assert classBuilder != null;

        for (final var child : classBody.children) {
            switch (child.elementType) {
                case PRIMARY_CONSTRUCTOR -> {
                    // compared to a regular constructor, the primary constructor may declare properties
                    for (final var constructorChild : child.children) {
                        if (constructorChild instanceof RealElement parameterElement
                                && (parameterElement.elementType == VAL || parameterElement.elementType == VAR)) {
                            visitProperty(parameterElement, classBuilder);
                        }
                    }
                    visitConstructor(child, classBuilder);
                }
                case CONSTRUCTOR -> visitConstructor(child, classBuilder);
                case VAL, VAR -> visitProperty(child, classBuilder);
                case FUN -> visitFunction(child, classBuilder);
                case CLASS -> visitClassOrInterface(child, classBuilder);
                case INTERFACE -> throw new UnsupportedOperationException();
                default -> throw new IllegalStateException("Unknown element type: " + child.elementType);
            }
        }
    }

    private static void visitConstructor(final @NonNull RealElement constructorElement,
                                         final @NonNull ClassBuilder classBuilder) {
        assert constructorElement != null;
        assert classBuilder != null;

        final var paramDescs = new ArrayList<@NonNull ClassDesc>();
        final var parameterInfos = new ArrayList<@NonNull MethodParameterInfo>();
        for (final var constructorChild : constructorElement.children) {
            if (constructorChild instanceof RealElement parameterElement
                    && (parameterElement.elementType == PARAMETER
                    || parameterElement.elementType == VAL
                    || parameterElement.elementType == VAR)) {
                paramDescs.add(computeType(parameterElement));
                // We define name metadata info for each parameter in sequential order
                assert parameterElement.identifier != null;
                parameterInfos.add(MethodParameterInfo.of(Optional.of(parameterElement.identifier.identifier)));
            }
        }

        classBuilder.withMethod(
                ConstantDescs.INIT_NAME,
                MethodTypeDesc.of(ConstantDescs.CD_void, paramDescs),
                computeModifiers(constructorElement.modifiers, FINAL).getKey(),
                methodBuilder -> {
                    if (!parameterInfos.isEmpty()) {
                        // Inject the attribute that holds parameters' names into the method metadata
                        methodBuilder.with(MethodParametersAttribute.of(parameterInfos));
                    }
                    methodBuilder.withCode(codeBuilder ->
                            // constructor code block is always the last child
                            visitConstructorCodeBlock((ConstructorCodeBlock) constructorElement.children.getLast(),
                                    codeBuilder));
                }
        );
    }

    private static void visitConstructorCodeBlock(final @NonNull ConstructorCodeBlock constructorCodeBlock,
                                                  final @NonNull CodeBuilder codeBuilder) {
        assert constructorCodeBlock != null;
        assert codeBuilder != null;

        // 1) execute early-larval statements
        for (final var earlyStatement : constructorCodeBlock.initBlock.statements) {
            visitStatement(earlyStatement, codeBuilder);
        }

        // 2) call another constructor in the current class or a super constructor.
        assert constructorCodeBlock.initCall != null;
        visitRealExpression(constructorCodeBlock.initCall, codeBuilder);

        // 3) execute late-larval statements
        for (final var lateStatement : constructorCodeBlock.postConstructBlock.statements) {
            visitStatement(lateStatement, codeBuilder);
        }

        codeBuilder.return_(); // 4) return
    }

    private static void visitProperty(final @NonNull RealElement propElement,
                                      final @NonNull ClassBuilder classBuilder) {
        assert propElement != null;
        assert classBuilder != null;

        assert propElement.identifier != null;
        classBuilder.withField(propElement.identifier.identifier, computeType(propElement), fieldBuilder -> {
            final var inheritance = (propElement.elementType == VAL) ? FINAL : OPEN;
            fieldBuilder.withFlags(computeModifiers(propElement.modifiers, inheritance).getKey());

            // if an initializer is present and constant, set it here. Else it is set in init or clinit.
            for (final var propChild : propElement.children) {
                if (propChild instanceof RealElement propChildElement
                        && propChildElement.elementType == PROPERTY_INITIALIZER
                        && propChildElement.children.getFirst() instanceof ConstantExpression initializerConstExpr) {
                    // For instance fields, this constant value is required for the Java compiler (javac), as this
                    // inlining also happens if you compile another class against this which accesses the field directly
                    fieldBuilder.with(ConstantValueAttribute.of(initializerConstExpr.value));
                    break;
                }
            }
        });
    }

    private static void visitFunction(final @NonNull RealElement funElement, final @NonNull ClassBuilder classBuilder) {
        assert funElement != null;
        assert classBuilder != null;


        final var paramDescs = new ArrayList<@NonNull ClassDesc>();
        final var parameterInfos = new ArrayList<@NonNull MethodParameterInfo>();
        for (final var funChild : funElement.children) {
            if (funChild instanceof RealElement funChildElement && funChildElement.elementType == PARAMETER) {
                paramDescs.add(computeType(funChildElement));
                // We define name metadata info for each parameter in sequential order
                assert funChildElement.identifier != null;
                parameterInfos.add(MethodParameterInfo.of(Optional.of(funChildElement.identifier.identifier)));
            }
        }

        final var modifiers = computeModifiers(funElement.modifiers, FINAL);
        final var flags = modifiers.getKey();
        assert funElement.identifier != null;
        classBuilder.withMethod(
                funElement.identifier.identifier,
                MethodTypeDesc.of(/* returnDesc */ computeType(funElement), paramDescs),
                flags,
                methodBuilder -> {
                    if (funElement.hasCustomAttribute) { // an Oolang getter or setter
                        methodBuilder.with(new OolangPropCustomAttribute());
                    }
                    if (modifiers.getValue()) { // an @Override function
                        methodBuilder.with(RuntimeVisibleAnnotationsAttribute.of(OVERRIDE_ANNOTATION));
                    }
                    if (!parameterInfos.isEmpty()) {
                        // Inject the attribute that holds parameters' names into the method metadata
                        methodBuilder.with(MethodParametersAttribute.of(parameterInfos));
                    }
                    if (!Modifier.isAbstract(flags)) {
                        methodBuilder.withCode(codeBuilder -> {
                            // code block is always the last child of a non-abstract function
                            visitCodeBlock((CodeBlock) funElement.children.getLast(), codeBuilder);
                        });
                    }
                });
    }

    private static void visitCodeBlock(final @NonNull CodeBlock codeBlock, final @NonNull CodeBuilder codeBuilder) {
        assert codeBlock != null;
        assert codeBuilder != null;

        var hasReturned = false;
        for (final var realStatement : codeBlock.statements) {
            if (realStatement.statementType == RETURN) {
                if (realStatement.children.size() == 1) {
                    // return with value. Visit the only child expression, then return
                    final var childExpression = (Expression) realStatement.children.getFirst();
                    visitExpression(childExpression, codeBuilder);

                    assert childExpression.descriptorString() != null;
                    codeBuilder.return_(TypeKind.fromDescriptor(childExpression.descriptorString()));
                } else {
                    codeBuilder.return_();
                }
                hasReturned = true;
            } else {
                visitStatement(realStatement, codeBuilder);
            }
        }
        // add implicit return unless a previous explicit one was declared.
        if (!hasReturned) {
            codeBuilder.return_();
        }
    }

    private static void visitStatement(final @NonNull Statement statement, final @NonNull CodeBuilder codeBuilder) {
        assert statement != null;
        assert codeBuilder != null;

        switch (statement) {
            case RealStatement realStatement -> visitRealStatement(realStatement, codeBuilder);
            default -> throw new UnsupportedOperationException("Unsupported statement: " + statement);
        }
    }

    private static void visitRealStatement(final @NonNull RealStatement realStatement,
                                           final @NonNull CodeBuilder codeBuilder) {
        assert realStatement != null;
        assert codeBuilder != null;

        switch (realStatement.statementType) {
            case EXPRESSION, ASSIGNMENT -> {
                for (final var childExpression : realStatement.children) {
                    visitExpression((Expression) childExpression, codeBuilder);
                }
            }
            default -> throw new UnsupportedOperationException("statement type not yet supported: " +
                    realStatement.statementType);
        }
    }

    private static void visitExpression(final @NonNull Expression expression, final @NonNull CodeBuilder codeBuilder) {
        assert expression != null;
        assert codeBuilder != null;

        switch (expression) {
            case ConstantExpression constantExpression -> visitConstantExpression(constantExpression, codeBuilder);
            case RealExpression realExpression -> visitRealExpression(realExpression, codeBuilder);
            case DelegateExpression delegateExpression -> visitExpression(delegateExpression.delegate, codeBuilder);
            default -> throw new UnsupportedOperationException("Unknown Expression: " + expression.getClass());
        }
    }

    private static void visitConstantExpression(final @NonNull ConstantExpression constantExpression,
                                                final @NonNull CodeBuilder codeBuilder) {
        assert constantExpression != null;
        assert codeBuilder != null;

        codeBuilder.loadConstant(constantExpression.value);
    }

    private static void visitRealExpression(final @NonNull RealExpression realExpression,
                                            final @NonNull CodeBuilder codeBuilder) {
        assert realExpression != null;
        assert codeBuilder != null;

        switch (realExpression.expressionType) {
            case NEW -> visitNewExpression(realExpression, codeBuilder);
            case CHAINABLE -> visitChainableExpression(realExpression, codeBuilder);
            case ADD -> visitAdditiveExpression(realExpression, codeBuilder);
            case INDEXING -> visitIndexingExpression(realExpression, codeBuilder);
            case LOAD -> visitLoadExpression(realExpression, codeBuilder);
            case VARIABLE_STORE -> visitVariableStoreExpression(realExpression, codeBuilder);
            case PROP_ACCESS -> visitPropAccess(realExpression, codeBuilder);
            case PROP_ASSIGNMENT -> visitPropAssignmentExpression(realExpression, codeBuilder);
            case FUN_CALL, SUPER_OR_THIS -> visitFunCallExpression(realExpression, codeBuilder);
            default ->
                    throw new UnsupportedOperationException("Unsupported expression type: " + realExpression.expressionType);
        }
    }

    private static void visitNewExpression(final @NonNull RealExpression newExpression,
                                           final @NonNull CodeBuilder codeBuilder) {
        assert newExpression != null;
        assert codeBuilder != null;

        final var descriptor = newExpression.descriptorString();
        assert descriptor != null;
        codeBuilder.new_(ClassDesc.ofDescriptor(descriptor));
        codeBuilder.dup();
    }

    private static void visitChainableExpression(final @NonNull RealExpression chainableExpression,
                                                 final @NonNull CodeBuilder codeBuilder) {
        assert chainableExpression != null;
        assert codeBuilder != null;

        for (final var child : chainableExpression.children) {
            visitExpression(child, codeBuilder);
        }
    }

    private static void visitAdditiveExpression(final @NonNull RealExpression additiveExpression,
                                                final @NonNull CodeBuilder codeBuilder) {
        assert additiveExpression != null;
        assert codeBuilder != null;

        final var descriptorString = additiveExpression.descriptorString();
        assert descriptorString != null;

        switch (descriptorString) {
            case STRING -> stringConcatenation(additiveExpression.children, codeBuilder);
            default -> throw new UnsupportedOperationException("Unsupported additive expression for type : " +
                    descriptorString);
        }
    }

    private static void visitIndexingExpression(final @NonNull RealExpression indexingExpression,
                                                final @NonNull CodeBuilder codeBuilder) {
        assert indexingExpression != null;
        assert codeBuilder != null;

        // loop on indexing children: preliminary expression, and index = a constant expression
        for (final var child : indexingExpression.children) {
            switch (child) /* of mine */ {
                case RealExpression realExpression -> {
                    assert realExpression.expressionType == PROP_ACCESS;
                    visitPropAccess(realExpression, codeBuilder);
                }
                case ConstantExpression constantExpression -> visitConstantExpression(constantExpression, codeBuilder);
                default -> throw new IllegalStateException("Unexpected expression type: " + child.getClass());
            }
        }

        // then load the array
        codeBuilder.aaload();
    }

    private static void visitLoadExpression(final @NonNull RealExpression loadExpression,
                                            final @NonNull CodeBuilder codeBuilder) {
        assert loadExpression != null;
        assert codeBuilder != null;

        final var loadDescriptorString = loadExpression.descriptorString();
        assert loadDescriptorString != null;
        codeBuilder.loadLocal(TypeKind.fromDescriptor(loadDescriptorString), loadExpression.slot);
    }

    private static void visitVariableStoreExpression(final @NonNull RealExpression variableStoreExpression,
                                                     final @NonNull CodeBuilder codeBuilder) {
        assert variableStoreExpression != null;
        assert codeBuilder != null;
        assert variableStoreExpression.children.isEmpty();

        final var variableDescriptorString = variableStoreExpression.descriptorString();
        assert variableDescriptorString != null;
        codeBuilder.storeLocal(TypeKind.fromDescriptor(variableDescriptorString), variableStoreExpression.slot);
    }

    private static void visitPropAccess(final @NonNull RealExpression propAccessExpression,
                                        final @NonNull CodeBuilder codeBuilder) {
        assert propAccessExpression != null;
        assert codeBuilder != null;

        final var propDescriptorString = propAccessExpression.descriptorString();
        assert propAccessExpression.ownerDescriptorString != null;
        assert propDescriptorString != null;
        assert propAccessExpression.invocation != null;
        assert propAccessExpression.identifiers.size() == 1;

        final var owner = ClassDesc.ofDescriptor(propAccessExpression.ownerDescriptorString);
        final var name = propAccessExpression.identifiers.getFirst().identifier; // a property has a simple identifier
        final var type = ClassDesc.ofDescriptor(propDescriptorString);

        switch (propAccessExpression.invocation) {
            case GET_STATIC -> codeBuilder.getstatic(owner, name, type);
            case GET_FIELD -> codeBuilder.getfield(owner, name, type);
        }
    }

    private static void visitPropAssignmentExpression(final @NonNull RealExpression propAssignmentExpression,
                                                      final @NonNull CodeBuilder codeBuilder) {
        assert propAssignmentExpression != null;
        assert codeBuilder != null;

        final var propDescriptorString = propAssignmentExpression.descriptorString();
        assert propAssignmentExpression.ownerDescriptorString != null;
        assert propDescriptorString != null;
        assert propAssignmentExpression.invocation != null;
        assert propAssignmentExpression.identifiers.size() == 1;

        final var owner = ClassDesc.ofDescriptor(propAssignmentExpression.ownerDescriptorString);
        // a property has a simple identifier
        final var name = propAssignmentExpression.identifiers.getFirst().identifier;
        final var type = ClassDesc.ofDescriptor(propDescriptorString);

        switch (propAssignmentExpression.invocation) {
            case PUT_STATIC -> codeBuilder.putstatic(owner, name, type);
            case PUT_FIELD -> codeBuilder.putfield(owner, name, type);
        }
    }

    public static void visitFunCallExpression(final @NonNull RealExpression funCallExpression,
                                              final @NonNull CodeBuilder codeBuilder) {
        assert funCallExpression != null;
        assert codeBuilder != null;

        // loop on fun call children: preliminary expressions and parameters, if any
        for (final var childRaw : funCallExpression.children) {
            if (!(childRaw instanceof RealExpression child)) {
                throw new IllegalStateException("Fun call children should be RealExpression, was: " +
                        childRaw.getClass());
            }
            switch (child.expressionType) {
                case PROP_ACCESS -> visitPropAccess(child, codeBuilder);
                case FUN_CALL_PARAMETER -> {
                    assert child.children.size() == 1;
                    visitExpression(child.children.getFirst(), codeBuilder);
                }
                default ->
                        throw new UnsupportedOperationException("Unsupported expression type: " + child.expressionType);
            }
        }

        if (funCallExpression instanceof InvokeDynamicExpression invokeDynamicExpression) {
            invokeDynamic(invokeDynamicExpression, codeBuilder);
        } else {
            invokeNonDynamic(funCallExpression, codeBuilder);
        }
    }

    private static void invokeNonDynamic(final @NonNull RealExpression invokeExpression,
                                         final @NonNull CodeBuilder codeBuilder) {
        assert codeBuilder != null;
        assert invokeExpression != null;
        assert invokeExpression.ownerDescriptorString != null;
        assert invokeExpression.identifiers.size() == 1;
        assert invokeExpression.typeDescriptorString != null;
        assert invokeExpression.invocation != null;

        final var owner = ClassDesc.ofDescriptor(invokeExpression.ownerDescriptorString);
        final var name = invokeExpression.identifiers.getFirst().identifier; // a function has a simple identifier
        final var type = MethodTypeDesc.ofDescriptor(invokeExpression.typeDescriptorString);

        switch (invokeExpression.invocation) {
            case INVOKE_INTERFACE -> codeBuilder.invokeinterface(owner, name, type);
            case INVOKE_SPECIAL -> codeBuilder.invokespecial(owner, name, type);
            case INVOKE_STATIC -> codeBuilder.invokestatic(owner, name, type);
            case INVOKE_VIRTUAL -> codeBuilder.invokevirtual(owner, name, type);
            default -> throw new UnsupportedOperationException(invokeExpression.invocation +
                    " invocation is not supported yet");
        }
    }

    private static void invokeDynamic(final @NonNull InvokeDynamicExpression invokeDynamicExpression,
                                      final @NonNull CodeBuilder codeBuilder) {
        assert codeBuilder != null;
        assert invokeDynamicExpression != null;
        assert invokeDynamicExpression.identifiers.size() == 1;
        assert invokeDynamicExpression.typeDescriptorString != null;

        // a function has a simple identifier
        final var invocationName = invokeDynamicExpression.identifiers.getFirst().identifier;
        final var invocationType = MethodTypeDesc.ofDescriptor(invokeDynamicExpression.typeDescriptorString);

        // Create the invokedynamic call site descriptor
        final var callSite = DynamicCallSiteDesc.of(
                invokeDynamicExpression.bootstrapMethod,
                invocationName,
                invocationType,
                invokeDynamicExpression.bootstrapArgs.toArray(new ConstantDesc[0])
        );

        codeBuilder.invokedynamic(callSite);
    }

    private static @NonNull ClassDesc computeType(final @NonNull RealElement element) {
        assert element != null;

        final var descriptorString = element.descriptorString();
        return (descriptorString != null) ? ClassDesc.ofDescriptor(descriptorString) : ConstantDescs.CD_void;
    }

    /// @return an `Entry` with key = flags and value = override (boolean).
    private static Map.Entry<Integer, Boolean> computeModifiers(
            final @NonNull List<@NonNull ElementModifier> modifiers,
            final @NonNull String defaultInheritance
    ) {
        assert modifiers != null;
        assert defaultInheritance != null;

        var visibility = PUBLIC;
        var inheritance = defaultInheritance;
        var isStatic = false;
        var override = false;
        for (final var modifier : modifiers) {
            switch (modifier.type) {
                case VISIBILITY -> visibility = modifier.modifier;
                case INHERITANCE -> inheritance = modifier.modifier;
                case MEMBER -> {
                    switch (modifier.modifier) {
                        case "static" -> isStatic = true;
                        case "override" -> override = true;
                    }
                }
                default -> throw new IllegalStateException("Unknown modifier type: " + modifier.type);
            }
        }

        return Map.entry(modifiers(visibility, inheritance, isStatic), override);
    }

    private static int modifiers(final @NonNull String visibility,
                                 final @NonNull String inheritance,
                                 final boolean isStatic) {
        assert visibility != null;
        assert inheritance != null;

        final var visibilityFlag = switch (visibility) {
            case "public" -> AccessFlag.PUBLIC;
            case "private" -> AccessFlag.PRIVATE;
            case "protected" -> AccessFlag.PROTECTED;
            default -> throw new IllegalStateException("Unknown visibility: " + visibility);
        };

        final var inheritanceFlag = switch (inheritance) {
            case "final" -> AccessFlag.FINAL;
            case "abstract" -> AccessFlag.ABSTRACT;
            case "open" -> null;
            default -> throw new IllegalStateException("Unknown inheritance: " + inheritance);
        };

        var modifiers = visibilityFlag.mask();
        if (inheritanceFlag != null) {
            modifiers |= inheritanceFlag.mask();
        }
        if (isStatic) {
            modifiers |= AccessFlag.STATIC.mask();
        }
        return modifiers;
    }
}
