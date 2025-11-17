/*
 * Copyright Elasticsearch B.V. and/or licensed to Elasticsearch B.V. under one
 * or more contributor license agreements. Licensed under the Elastic License
 * 2.0; you may not use this file except in compliance with the Elastic License
 * 2.0.
 */

package org.elasticsearch.xpack.esql.expression.function.scalar.convert;

import org.apache.lucene.util.BytesRef;
import org.elasticsearch.xpack.esql.core.expression.Expression;
import org.elasticsearch.xpack.esql.core.expression.Literal;
import org.elasticsearch.xpack.esql.core.tree.Source;
import org.elasticsearch.xpack.esql.core.type.DataType;
import org.elasticsearch.xpack.esql.expression.AbstractExpressionSerializationTests;

import java.io.IOException;

public class FromSourceSerializationTests extends AbstractExpressionSerializationTests<FromSource> {
    private Expression randomFieldName(Source source) {
        return new Literal(source, new BytesRef(randomAlphaOfLength(10)), DataType.KEYWORD);
    }

    private Expression randomDataType(Source source) {
        String dataType = randomFrom("keyword", "text", "integer", "long", "double", "boolean", "date", "ip", "version");
        return new Literal(source, new BytesRef(dataType), DataType.KEYWORD);
    }

    @Override
    protected FromSource createTestInstance() {
        Source source = randomSource();
        return new FromSource(source, randomFieldName(source), randomDataType(source));
    }

    @Override
    protected FromSource mutateInstance(FromSource instance) throws IOException {
        Source source = instance.source();
        Expression fieldName = instance.fieldName();
        Expression dataType = instance.dataTypeName();
        
        if (randomBoolean()) {
            fieldName = new Literal(source, new BytesRef(randomAlphaOfLengthBetween(11, 20)), DataType.KEYWORD);
        } else {
            String currentType = ((BytesRef) ((Literal) dataType).value()).utf8ToString();
            String newType = randomValueOtherThanMany(
                type -> type.equals(currentType),
                () -> randomFrom("keyword", "text", "integer", "long", "double", "boolean", "date", "ip", "version")
            );
            dataType = new Literal(source, new BytesRef(newType), DataType.KEYWORD);
        }
        
        return new FromSource(source, fieldName, dataType);
    }
}

