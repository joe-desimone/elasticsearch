/*
 * Copyright Elasticsearch B.V. and/or licensed to Elasticsearch B.V. under one
 * or more contributor license agreements. Licensed under the Elastic License
 * 2.0; you may not use this file except in compliance with the Elastic License
 * 2.0.
 */

package org.elasticsearch.xpack.esql.expression.function.scalar.convert;

import org.apache.lucene.util.BytesRef;
import org.elasticsearch.common.io.stream.NamedWriteableRegistry;
import org.elasticsearch.common.io.stream.StreamInput;
import org.elasticsearch.common.io.stream.StreamOutput;
import org.elasticsearch.compute.operator.EvalOperator.ExpressionEvaluator;
import org.elasticsearch.xpack.esql.core.expression.Expression;
import org.elasticsearch.xpack.esql.core.expression.FoldContext;
import org.elasticsearch.xpack.esql.core.expression.Literal;
import org.elasticsearch.xpack.esql.core.expression.TypeResolutions;
import org.elasticsearch.xpack.esql.core.expression.UnresolvedAttribute;
import org.elasticsearch.xpack.esql.core.tree.NodeInfo;
import org.elasticsearch.xpack.esql.core.tree.Source;
import org.elasticsearch.xpack.esql.core.type.DataType;
import org.elasticsearch.xpack.esql.expression.SurrogateExpression;
import org.elasticsearch.xpack.esql.expression.function.Example;
import org.elasticsearch.xpack.esql.expression.function.FunctionInfo;
import org.elasticsearch.xpack.esql.expression.function.Param;
import org.elasticsearch.xpack.esql.expression.function.scalar.EsqlScalarFunction;
import org.elasticsearch.xpack.esql.io.stream.PlanStreamInput;

import java.io.IOException;
import java.util.List;

import static org.elasticsearch.xpack.esql.core.expression.TypeResolutions.ParamOrdinal.FIRST;
import static org.elasticsearch.xpack.esql.core.expression.TypeResolutions.ParamOrdinal.SECOND;
import static org.elasticsearch.xpack.esql.core.expression.TypeResolutions.isString;

/**
 * Function that extracts a field value from _source without requiring a mapped field.
 * Syntax: FROM index METADATA _source | EVAL field = FROM_SOURCE(_source, "field_name", "data_type")
 *
 * This function extracts values directly from _source and converts them to the specified type.
 * The _source metadata field must be explicitly requested using the METADATA directive and passed as the first parameter.
 *
 * This function is particularly useful for querying rarely-used fields that aren't mapped
 * to save on storage costs while maintaining query flexibility.
 */
public class FromSource extends EsqlScalarFunction {
    public static final NamedWriteableRegistry.Entry ENTRY = new NamedWriteableRegistry.Entry(
        Expression.class,
        "FromSource",
        FromSource::new
    );

    private final Expression source;
    private final Expression fieldName;
    private final Expression dataTypeName;
    private DataType targetDataType;

    @FunctionInfo(
        returnType = {
            "keyword",
            "text",
            "boolean",
            "integer",
            "long",
            "double",
            "date",
            "ip",
            "version",
            "unsigned_long",
            "geo_point",
            "cartesian_point" },
        description = """
            Extracts a field value from _source without requiring runtime field mapping.
            Supports extracting nested objects as JSON strings.""",
        examples = {
            @Example(file = "from_source", tag = "basic", description = "Extract an unmapped keyword field"),
            @Example(file = "from_source", tag = "nested", description = "Extract a nested object as JSON")
        }
    )
    public FromSource(
        Source source,
        @Param(name = "_source", type = { "_source" }, description = "The _source metadata field") Expression sourceField,
        @Param(name = "field", type = { "keyword", "text" }, description = "Name of the field to extract from _source") Expression fieldName,
        @Param(
            name = "type",
            type = { "keyword", "text" },
            description = "Target data type (e.g., 'keyword', 'integer', 'boolean')"
        ) Expression dataTypeName
    ) {
        super(source, List.of(sourceField, fieldName, dataTypeName));
        this.source = sourceField;
        this.fieldName = fieldName;
        this.dataTypeName = dataTypeName;
    }

    private FromSource(StreamInput in) throws IOException {
        this(
            Source.readFrom((PlanStreamInput) in),
            in.readNamedWriteable(Expression.class),
            in.readNamedWriteable(Expression.class),
            in.readNamedWriteable(Expression.class)
        );
    }

    @Override
    public void writeTo(StreamOutput out) throws IOException {
        source().writeTo(out);
        out.writeNamedWriteable(source);
        out.writeNamedWriteable(fieldName);
        out.writeNamedWriteable(dataTypeName);
    }

    @Override
    public String getWriteableName() {
        return ENTRY.name;
    }

    @Override
    protected TypeResolution resolveType() {
        if (childrenResolved() == false) {
            return new TypeResolution("Unresolved children");
        }

        // First parameter must be a string literal (field name)
        TypeResolution resolution = isString(fieldName, sourceText(), FIRST);
        if (resolution.unresolved()) {
            return resolution;
        }

        if (fieldName.foldable() == false) {
            return new TypeResolution("Field name must be a constant string literal");
        }

        // Second parameter must be a string literal (data type name)
        resolution = isString(dataTypeName, sourceText(), SECOND);
        if (resolution.unresolved()) {
            return resolution;
        }

        if (dataTypeName.foldable() == false) {
            return new TypeResolution("Data type name must be a constant string literal");
        }

        // Validate and parse the data type
        try {
            Object typeNameObj = dataTypeName.fold(FoldContext.small());
            if (typeNameObj == null) {
                return new TypeResolution("Data type name cannot be null");
            }

            String typeName;
            if (typeNameObj instanceof BytesRef) {
                typeName = ((BytesRef) typeNameObj).utf8ToString();
            } else {
                typeName = typeNameObj.toString();
            }
            
            DataType requestedType = DataType.fromTypeName(typeName);
            if (requestedType == null || requestedType == DataType.UNSUPPORTED) {
                return new TypeResolution(
                    "Unknown or unsupported data type [" + typeName + "]. Supported types are: " + getSupportedTypesList()
                );
            }

            this.targetDataType = requestedType;
        } catch (Exception e) {
            return new TypeResolution("Cannot evaluate data type parameter: " + e.getMessage());
        }
        return TypeResolution.TYPE_RESOLVED;
    }

    private String getSupportedTypesList() {
        return "keyword, text, boolean, integer, long, double, date, ip, version, unsigned_long, geo_point, cartesian_point";
    }

    @Override
    public DataType dataType() {
        if (targetDataType == null) {
            resolveType();
        }
        return targetDataType != null ? targetDataType : DataType.KEYWORD;
    }

    @Override
    public Expression replaceChildren(List<Expression> newChildren) {
        return new FromSource(source(), newChildren.get(0), newChildren.get(1), newChildren.get(2));
    }

    @Override
    protected NodeInfo<? extends Expression> info() {
        return NodeInfo.create(this, FromSource::new, source, fieldName, dataTypeName);
    }

    @Override
    public ExpressionEvaluator.Factory toEvaluator(ToEvaluator toEvaluator) {
        // Get the field path and target type
        String path = getFieldName();
        if (path == null) {
            throw new IllegalArgumentException("Field name must be a constant string");
        }
        
        if (targetDataType == null) {
            resolveType();
        }
        
        // Get evaluator for the _source field
        ExpressionEvaluator.Factory sourceEvaluator = toEvaluator.apply(source);
        
        // Return the FROM_SOURCE evaluator
        return new FromSourceEvaluator.Factory(source(), sourceEvaluator, path, targetDataType);
    }

    public Expression fieldName() {
        return fieldName;
    }

    public Expression dataTypeName() {
        return dataTypeName;
    }

    public String getFieldName() {
        if (fieldName.foldable()) {
            try {
                Object val = fieldName.fold(FoldContext.small());
                if (val instanceof BytesRef) {
                    return ((BytesRef) val).utf8ToString();
                }
                return val != null ? val.toString() : null;
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

    public String getDataTypeName() {
        if (dataTypeName.foldable()) {
            try {
                Object val = dataTypeName.fold(FoldContext.small());
                if (val instanceof BytesRef) {
                    return ((BytesRef) val).utf8ToString();
                }
                return val != null ? val.toString() : null;
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }
}

