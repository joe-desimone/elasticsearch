/*
 * Copyright Elasticsearch B.V. and/or licensed to Elasticsearch B.V. under one
 * or more contributor license agreements. Licensed under the Elastic License
 * 2.0; you may not use this file except in compliance with the Elastic License
 * 2.0.
 */

package org.elasticsearch.xpack.esql.expression.function.scalar.convert;

import org.elasticsearch.common.io.stream.NamedWriteableRegistry;
import org.elasticsearch.common.io.stream.StreamInput;
import org.elasticsearch.common.io.stream.StreamOutput;
import org.elasticsearch.compute.operator.EvalOperator;
import org.elasticsearch.xpack.esql.core.expression.Expression;
import org.elasticsearch.xpack.esql.core.tree.NodeInfo;
import org.elasticsearch.xpack.esql.core.tree.Source;
import org.elasticsearch.xpack.esql.core.type.DataType;
import org.elasticsearch.xpack.esql.expression.function.scalar.UnaryScalarFunction;
import org.elasticsearch.xpack.esql.io.stream.PlanStreamInput;

import java.io.IOException;

/**
 * Internal expression that extracts a field from _source and converts it to a target type.
 * This is created by FROM_SOURCE's surrogate() method and bridges the function to the evaluator.
 */
public class FromSourceExpression extends UnaryScalarFunction {
    public static final NamedWriteableRegistry.Entry ENTRY = new NamedWriteableRegistry.Entry(
        Expression.class,
        "FromSourceExpression",
        FromSourceExpression::new
    );

    private final String fieldPath;
    private final DataType targetType;

    public FromSourceExpression(Source source, Expression sourceField, String fieldPath, DataType targetType) {
        super(source, sourceField);
        this.fieldPath = fieldPath;
        this.targetType = targetType;
    }

    private FromSourceExpression(StreamInput in) throws IOException {
        super(
            Source.readFrom((PlanStreamInput) in),
            in.readNamedWriteable(Expression.class)
        );
        this.fieldPath = in.readString();
        this.targetType = DataType.readFrom(in);
    }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        source().writeTo(out);
        out.writeNamedWriteable(field());
        out.writeString(fieldPath);
        targetType.writeTo(out);
    }

    @Override
    public String getWriteableName() {
        return ENTRY.name;
    }

    @Override
    public DataType dataType() {
        return targetType;
    }

    @Override
    public Expression replaceChildren(java.util.List<Expression> newChildren) {
        return new FromSourceExpression(source(), newChildren.get(0), fieldPath, targetType);
    }

    @Override
    protected NodeInfo<? extends Expression> info() {
        return NodeInfo.create(this, FromSourceExpression::new, field(), fieldPath, targetType);
    }

    @Override
    public EvalOperator.ExpressionEvaluator.Factory toEvaluator(
        org.elasticsearch.xpack.esql.evaluator.mapper.EvaluatorMapper.ToEvaluator toEvaluator
    ) {
        EvalOperator.ExpressionEvaluator.Factory sourceEvaluator = toEvaluator.apply(field());
        return new FromSourceEvaluator.Factory(source(), sourceEvaluator, fieldPath, targetType);
    }

    public String fieldPath() {
        return fieldPath;
    }

    public DataType targetType() {
        return targetType;
    }
}

