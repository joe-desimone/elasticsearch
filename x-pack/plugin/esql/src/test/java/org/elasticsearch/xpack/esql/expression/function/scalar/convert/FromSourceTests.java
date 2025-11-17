/*
 * Copyright Elasticsearch B.V. and/or licensed to Elasticsearch B.V. under one
 * or more contributor license agreements. Licensed under the Elastic License
 * 2.0; you may not use this file except in compliance with the Elastic License
 * 2.0.
 */

package org.elasticsearch.xpack.esql.expression.function.scalar.convert;

import org.apache.lucene.util.BytesRef;
import org.elasticsearch.test.ESTestCase;
import org.elasticsearch.xpack.esql.core.expression.Expression;
import org.elasticsearch.xpack.esql.core.expression.FieldAttribute;
import org.elasticsearch.xpack.esql.core.expression.Literal;
import org.elasticsearch.xpack.esql.core.tree.Source;
import org.elasticsearch.xpack.esql.core.type.DataType;
import org.elasticsearch.xpack.esql.core.type.EsField;

import java.util.Map;

/**
 * Tests for the FROM_SOURCE function.
 *
 * Note: These tests are limited to validation and structure because the function's
 * evaluator implementation is not yet complete. Once the source extraction logic is
 * implemented, additional functional tests extending AbstractScalarFunctionTestCase should be added.
 */
public class FromSourceTests extends ESTestCase {
    
    /**
     * Helper to create a field attribute for testing.
     */
    private FieldAttribute field(String name, DataType type) {
        return new FieldAttribute(
            Source.EMPTY,
            name,
            new EsField(name, type, Map.of(), true, EsField.TimeSeriesFieldType.NONE)
        );
    }

    /**
     * Test that FROM_SOURCE requires constant field name parameter.
     */
    public void testFieldNameMustBeConstant() {
        Source source = Source.EMPTY;
        Expression fieldNameVariable = field("field_name", DataType.KEYWORD);
        Expression dataTypeLiteral = new Literal(source, new BytesRef("keyword"), DataType.KEYWORD);
        
        FromSource function = new FromSource(source, fieldNameVariable, dataTypeLiteral);
        
        assertFalse("Field name parameter should not be foldable", fieldNameVariable.foldable());
        assertEquals(
            "Field name must be a constant string literal",
            function.resolveType().message()
        );
    }

    /**
     * Test that FROM_SOURCE requires constant data type parameter.
     */
    public void testDataTypeMustBeConstant() {
        Source source = Source.EMPTY;
        Expression fieldNameLiteral = new Literal(source, new BytesRef("my_field"), DataType.KEYWORD);
        Expression dataTypeVariable = field("data_type", DataType.KEYWORD);
        
        FromSource function = new FromSource(source, fieldNameLiteral, dataTypeVariable);
        
        assertFalse("Data type parameter should not be foldable", dataTypeVariable.foldable());
        assertEquals(
            "Data type name must be a constant string literal",
            function.resolveType().message()
        );
    }

    /**
     * Test that FROM_SOURCE validates data type names.
     */
    public void testInvalidDataType() {
        Source source = Source.EMPTY;
        Expression fieldNameLiteral = new Literal(source, new BytesRef("my_field"), DataType.KEYWORD);
        Expression invalidType = new Literal(source, new BytesRef("invalid_type"), DataType.KEYWORD);
        
        FromSource function = new FromSource(source, fieldNameLiteral, invalidType);
        
        String errorMessage = function.resolveType().message();
        assertTrue(
            "Should reject invalid data type",
            errorMessage.contains("Unknown or unsupported data type")
        );
    }

    /**
     * Test that FROM_SOURCE accepts valid data types.
     */
    public void testValidDataTypes() {
        Source source = Source.EMPTY;
        Expression fieldNameLiteral = new Literal(source, new BytesRef("my_field"), DataType.KEYWORD);
        
        String[] validTypes = {
            "keyword", "text", "boolean", "integer", "long", "double",
            "date", "ip", "version", "unsigned_long", "geo_point", "cartesian_point"
        };
        
        for (String typeName : validTypes) {
            Expression dataTypeLiteral = new Literal(source, new BytesRef(typeName), DataType.KEYWORD);
            FromSource function = new FromSource(source, fieldNameLiteral, dataTypeLiteral);
            
            assertTrue(
                "Should accept valid data type: " + typeName,
                function.resolveType().resolved()
            );
            
            DataType expectedType = DataType.fromTypeName(typeName);
            assertEquals(
                "Should resolve to correct data type: " + typeName,
                expectedType,
                function.dataType()
            );
        }
    }

    /**
     * Test that FROM_SOURCE properly extracts field name.
     */
    public void testGetFieldName() {
        Source source = Source.EMPTY;
        String fieldName = "nested.field.path";
        Expression fieldNameLiteral = new Literal(source, new BytesRef(fieldName), DataType.KEYWORD);
        Expression dataTypeLiteral = new Literal(source, new BytesRef("keyword"), DataType.KEYWORD);
        
        FromSource function = new FromSource(source, fieldNameLiteral, dataTypeLiteral);
        
        assertEquals(fieldName, function.getFieldName());
    }

    /**
     * Test that FROM_SOURCE properly extracts data type name.
     */
    public void testGetDataTypeName() {
        Source source = Source.EMPTY;
        String dataTypeName = "integer";
        Expression fieldNameLiteral = new Literal(source, new BytesRef("my_field"), DataType.KEYWORD);
        Expression dataTypeLiteral = new Literal(source, new BytesRef(dataTypeName), DataType.KEYWORD);
        
        FromSource function = new FromSource(source, fieldNameLiteral, dataTypeLiteral);
        
        assertEquals(dataTypeName, function.getDataTypeName());
    }

    /**
     * Test that FROM_SOURCE handles null field name gracefully.
     */
    public void testNullFieldName() {
        Source source = Source.EMPTY;
        Expression nullFieldName = new Literal(source, null, DataType.NULL);
        Expression dataTypeLiteral = new Literal(source, new BytesRef("keyword"), DataType.KEYWORD);
        
        FromSource function = new FromSource(source, nullFieldName, dataTypeLiteral);
        
        // Should handle null gracefully
        assertNull(function.getFieldName());
    }

    /**
     * Test that FROM_SOURCE handles null data type gracefully.
     */
    public void testNullDataType() {
        Source source = Source.EMPTY;
        Expression fieldNameLiteral = new Literal(source, new BytesRef("my_field"), DataType.KEYWORD);
        Expression nullDataType = new Literal(source, null, DataType.NULL);
        
        FromSource function = new FromSource(source, fieldNameLiteral, nullDataType);
        
        String errorMessage = function.resolveType().message();
        assertTrue(
            "Should handle null data type",
            errorMessage.contains("Data type name cannot be null")
        );
    }

    /**
     * Test function name and structure.
     */
    public void testFunctionStructure() {
        Source source = Source.EMPTY;
        Expression fieldNameLiteral = new Literal(source, new BytesRef("test_field"), DataType.KEYWORD);
        Expression dataTypeLiteral = new Literal(source, new BytesRef("keyword"), DataType.KEYWORD);
        
        FromSource function = new FromSource(source, fieldNameLiteral, dataTypeLiteral);
        
        assertEquals("FromSource", function.getWriteableName());
        assertEquals(2, function.children().size());
        assertEquals(fieldNameLiteral, function.fieldName());
        assertEquals(dataTypeLiteral, function.dataTypeName());
    }

    /**
     * Test that FROM_SOURCE is marked as a SurrogateExpression.
     */
    public void testSurrogateExpression() {
        Source source = Source.EMPTY;
        Expression fieldNameLiteral = new Literal(source, new BytesRef("test_field"), DataType.KEYWORD);
        Expression dataTypeLiteral = new Literal(source, new BytesRef("keyword"), DataType.KEYWORD);
        
        FromSource function = new FromSource(source, fieldNameLiteral, dataTypeLiteral);
        
        // Surrogate should return a FromSourceExpression that references _source
        Expression surrogate = function.surrogate();
        assertNotNull("Surrogate should be created", surrogate);
        assertTrue("Surrogate should be a FromSourceExpression", surrogate instanceof FromSourceExpression);
        
        FromSourceExpression fromSourceExpr = (FromSourceExpression) surrogate;
        assertEquals(DataType.KEYWORD, fromSourceExpr.dataType());
        assertEquals("test_field", fromSourceExpr.fieldPath());
    }

    /**
     * Test that calling toEvaluator throws appropriate exception.
     * This test documents the current incomplete state of the implementation.
     */
    public void testToEvaluatorThrowsException() {
        Source source = Source.EMPTY;
        Expression fieldNameLiteral = new Literal(source, new BytesRef("test_field"), DataType.KEYWORD);
        Expression dataTypeLiteral = new Literal(source, new BytesRef("keyword"), DataType.KEYWORD);
        
        FromSource function = new FromSource(source, fieldNameLiteral, dataTypeLiteral);
        
        UnsupportedOperationException exception = expectThrows(
            UnsupportedOperationException.class,
            () -> function.toEvaluator(null)
        );
        
        assertTrue(
            "Should indicate incomplete implementation",
            exception.getMessage().contains("FROM_SOURCE should have been replaced during analysis")
        );
    }

    // Note: Once the evaluator is implemented, add functional tests like:
    // - testExtractKeywordField()
    // - testExtractIntegerField()
    // - testExtractNestedField()
    // - testExtractMissingField()
    // - testExtractArrayField()
    // - testExtractNestedObjectAsJson()
}

