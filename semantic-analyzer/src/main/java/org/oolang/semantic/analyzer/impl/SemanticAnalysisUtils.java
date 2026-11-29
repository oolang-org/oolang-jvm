/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.semantic.analyzer.impl;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.oolang.ast.Identifier;
import org.oolang.ast.Identifier.SimpleIdentifier;
import org.oolang.ast.expression.Expression;
import org.oolang.ast.expression.RealExpression;
import org.oolang.ast.statement.RealStatement;
import org.oolang.symbol.table.*;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.oolang.ast.expression.ExpressionUtils.addExpressionToChain;
import static org.oolang.ast.expression.RealExpression.ExpressionType.*;
import static org.oolang.ast.statement.RealStatement.StatementType.ASSIGNMENT;

public final class SemanticAnalysisUtils {
    // un-instantiable
    private SemanticAnalysisUtils() {
    }

    public static final @NonNull SimpleIdentifier THIS_IDENTIFIER = new Identifier.SimpleIdentifier("this");

    public static @Nullable MatchingFunction compatibleParameters(
            final @NonNull Function candidateFunction,
            final @NonNull CallParametersResolver callParametersResolver
    ) {
        assert candidateFunction != null;
        assert callParametersResolver != null;

        // fail-fast if candidate function has wrong number of parameters
        if (candidateFunction.parameters.size() != callParametersResolver.callParameterTypes().size()) {
            return null;
        }

        if (callParametersResolver.namedCallParameterIndexes() != null) {
            return compatibleParametersWithNamed(candidateFunction,
                    callParametersResolver.callParameterTypes(),
                    callParametersResolver.namedCallParameterIndexes());
        }
        // no named call parameter, resolve parameters in order
        return compatiblePositionalParameters(candidateFunction, callParametersResolver.callParameterTypes());
    }

    private static @Nullable MatchingFunction compatiblePositionalParameters(
            final @NonNull Function candidateFunction,
            final @NonNull List<@NonNull ActualType> callParamTypes
    ) {
        assert candidateFunction != null;
        assert callParamTypes != null;

        for (var i = 0; i < candidateFunction.parameters.size(); i++) {
            if (!candidateFunction.parameters.get(i).type().isAssignableFrom(callParamTypes.get(i))) {
                return null;
            }
        }
        // function is compatible and does not need any reordering
        return new MatchingFunction(candidateFunction, null);
    }

    private static @Nullable MatchingFunction compatibleParametersWithNamed(
            final @NonNull Function candidateFunction,
            final @NonNull List<@NonNull ActualType> callParamTypes,
            final @NonNull Map<@NonNull String, @NonNull Integer> namedCallParamIndexes
    ) {
        assert candidateFunction != null;
        assert callParamTypes != null;
        assert namedCallParamIndexes != null;
        assert !namedCallParamIndexes.isEmpty();

        final var usedIndexes = new ArrayList<@NonNull Integer>();
        var needsReorder = false;
        for (var i = 0; i < candidateFunction.parameters.size(); i++) {
            final var parameter = candidateFunction.parameters.get(i);
            if (parameter.name == null) {
                return null; // no name in candidate function parameter = no named parameter resolution !
            }

            // if named call, resolve its index, else use positional
            final var resolvedNamedCallIndex = namedCallParamIndexes.get(parameter.name);
            final var callIndex = (resolvedNamedCallIndex != null) ? resolvedNamedCallIndex : i;
            if (usedIndexes.contains(callIndex)) {
                return null;
            }

            if (!parameter.type().isAssignableFrom(callParamTypes.get(callIndex))) {
                return null;
            }
            if (callIndex != i) {
                needsReorder = true;
            }
            usedIndexes.add(callIndex);
        }
        return new MatchingFunction(candidateFunction, needsReorder ? usedIndexes : null);
    }

    public static boolean hasAssignableParent(final @NonNull Collection<@NonNull ActualType> parents,
                                              final @NonNull Klass otherKlass) {
        assert parents != null;
        assert otherKlass != null;

        return parents.stream()
                .map(TypeResolver::getKlassFromType)
                .anyMatch(superType -> superType.descriptorString().equals(otherKlass.descriptorString()));
    }

    public static @NonNull RealStatement propAssignment(final @NonNull String name) {
        assert name != null;

        final var variableChainableExpression = new RealExpression(CHAINABLE);
        final var variableExpression = new RealExpression(VARIABLE_OR_PROP_ACCESS);
        variableExpression.identifiers.add(new Identifier.SimpleIdentifier(name));
        addExpressionToChain(variableChainableExpression, variableExpression);
        return propAssignment(name, variableChainableExpression);
    }

    public static @NonNull RealStatement propAssignment(final @NonNull String name,
                                                        final @NonNull Expression valueExpression) {
        assert name != null;
        assert valueExpression != null;

        final var assignmentChainableExpression = new RealExpression(CHAINABLE);
        final var assignmentExpression = new RealExpression(VARIABLE_OR_PROP_ASSIGNMENT);
        assignmentExpression.identifiers.add(THIS_IDENTIFIER);
        assignmentExpression.identifiers.add(new Identifier.SimpleIdentifier(name));
        addExpressionToChain(assignmentChainableExpression, assignmentExpression);

        assignmentExpression.children.add(valueExpression);

        final var assignment = new RealStatement(ASSIGNMENT);
        assignment.children.add(assignmentChainableExpression);
        return assignment;
    }
}
