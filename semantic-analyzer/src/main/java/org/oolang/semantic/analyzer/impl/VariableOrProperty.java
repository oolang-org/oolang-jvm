/*
 * Copyright (c) 2026-present, Oolang contributors. Use of this source code is governed by the Apache 2.0 license.
 */

package org.oolang.semantic.analyzer.impl;

import org.oolang.symbol.table.Property;
import org.oolang.symbol.table.ScopeElement;

public sealed interface VariableOrProperty extends ScopeElement permits Property, Variable {
}
