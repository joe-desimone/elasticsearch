/*
 * Copyright Elasticsearch B.V. and/or licensed to Elasticsearch B.V. under one
 * or more contributor license agreements. Licensed under the Elastic License
 * 2.0; you may not use this file except in compliance with the Elastic License
 * 2.0.
 */

package org.elasticsearch.xpack.esql.expression.function.scalar.convert;

import org.apache.lucene.util.BytesRef;
import org.apache.lucene.util.RamUsageEstimator;
import org.elasticsearch.common.lucene.BytesRefs;
import org.elasticsearch.compute.data.Block;
import org.elasticsearch.compute.data.BlockFactory;
import org.elasticsearch.compute.data.BytesRefBlock;
import org.elasticsearch.compute.data.Page;
import org.elasticsearch.compute.operator.DriverContext;
import org.elasticsearch.compute.operator.EvalOperator;
import org.elasticsearch.core.Releasables;
import org.elasticsearch.search.lookup.Source;
import org.elasticsearch.xpack.esql.core.type.DataType;
import org.elasticsearch.xpack.esql.type.EsqlDataTypeConverter;

import java.io.IOException;

/**
 * Expression evaluator that extracts field values from _source.
 * Takes the _source BytesRef, parses it, extracts a specific field path,
 * and converts it to the target data type.
 * 
 * This is a placeholder implementation. A complete implementation requires:
 * 1. Integration with the physical planner to pass _source metadata
 * 2. Proper handling of the METADATA directive
 * 3. Block-based processing for performance
 */
public class FromSourceEvaluator implements EvalOperator.ExpressionEvaluator {
    private static final long BASE_RAM_BYTES_USED = RamUsageEstimator.shallowSizeOfInstance(FromSourceEvaluator.class);
    
    private final org.elasticsearch.xpack.esql.core.tree.Source source;
    private final EvalOperator.ExpressionEvaluator sourceEvaluator;
    private final String fieldPath;
    private final DataType targetType;
    private final DriverContext driverContext;

    public FromSourceEvaluator(
        org.elasticsearch.xpack.esql.core.tree.Source source,
        EvalOperator.ExpressionEvaluator sourceEvaluator,
        String fieldPath,
        DataType targetType,
        DriverContext driverContext
    ) {
        this.source = source;
        this.sourceEvaluator = sourceEvaluator;
        this.fieldPath = fieldPath;
        this.targetType = targetType;
        this.driverContext = driverContext;
    }

    @Override
    public Block eval(Page page) {
        try (Block sourceBlock = sourceEvaluator.eval(page)) {
            if (sourceBlock instanceof BytesRefBlock bytesRefBlock) {
                return evalFromSource(bytesRefBlock);
            }
            // If source is not available, return nulls
            return driverContext.blockFactory().newConstantNullBlock(page.getPositionCount());
        }
    }

    private Block evalFromSource(BytesRefBlock sourceBlock) {
        int positionCount = sourceBlock.getPositionCount();
        BlockFactory blockFactory = driverContext.blockFactory();
        
        // Build appropriate block type based on target data type
        return switch (targetType) {
            case KEYWORD, TEXT, IP, VERSION -> buildBytesRefBlock(sourceBlock, positionCount, blockFactory);
            case BOOLEAN -> buildBooleanBlock(sourceBlock, positionCount, blockFactory);
            case INTEGER -> buildIntBlock(sourceBlock, positionCount, blockFactory);
            case LONG, DATETIME, UNSIGNED_LONG -> buildLongBlock(sourceBlock, positionCount, blockFactory);
            case DOUBLE -> buildDoubleBlock(sourceBlock, positionCount, blockFactory);
            case GEO_POINT, CARTESIAN_POINT -> buildSpatialBlock(sourceBlock, positionCount, blockFactory);
            default -> blockFactory.newConstantNullBlock(positionCount);
        };
    }

    private Block buildBytesRefBlock(BytesRefBlock sourceBlock, int positionCount, BlockFactory blockFactory) {
        try (var builder = blockFactory.newBytesRefBlockBuilder(positionCount)) {
            BytesRef scratch = new BytesRef();
            for (int p = 0; p < positionCount; p++) {
                if (sourceBlock.isNull(p)) {
                    builder.appendNull();
                    continue;
                }
                
                BytesRef sourceBytes = sourceBlock.getBytesRef(sourceBlock.getFirstValueIndex(p), scratch);
                Object extractedValue = extractFieldFromSource(sourceBytes);
                
                if (extractedValue != null) {
                    BytesRef converted = convertToBytesRef(extractedValue);
                    if (converted != null) {
                        builder.appendBytesRef(converted);
                    } else {
                        builder.appendNull();
                    }
                } else {
                    builder.appendNull();
                }
            }
            return builder.build();
        }
    }

    private Block buildBooleanBlock(BytesRefBlock sourceBlock, int positionCount, BlockFactory blockFactory) {
        try (var builder = blockFactory.newBooleanBlockBuilder(positionCount)) {
            BytesRef scratch = new BytesRef();
            for (int p = 0; p < positionCount; p++) {
                if (sourceBlock.isNull(p)) {
                    builder.appendNull();
                    continue;
                }
                
                BytesRef sourceBytes = sourceBlock.getBytesRef(sourceBlock.getFirstValueIndex(p), scratch);
                Object extractedValue = extractFieldFromSource(sourceBytes);
                
                if (extractedValue != null) {
                    Boolean converted = convertToBoolean(extractedValue);
                    if (converted != null) {
                        builder.appendBoolean(converted);
                    } else {
                        builder.appendNull();
                    }
                } else {
                    builder.appendNull();
                }
            }
            return builder.build();
        }
    }

    private Block buildIntBlock(BytesRefBlock sourceBlock, int positionCount, BlockFactory blockFactory) {
        try (var builder = blockFactory.newIntBlockBuilder(positionCount)) {
            BytesRef scratch = new BytesRef();
            for (int p = 0; p < positionCount; p++) {
                if (sourceBlock.isNull(p)) {
                    builder.appendNull();
                    continue;
                }
                
                BytesRef sourceBytes = sourceBlock.getBytesRef(sourceBlock.getFirstValueIndex(p), scratch);
                Object extractedValue = extractFieldFromSource(sourceBytes);
                
                if (extractedValue != null) {
                    Integer converted = convertToInt(extractedValue);
                    if (converted != null) {
                        builder.appendInt(converted);
                    } else {
                        builder.appendNull();
                    }
                } else {
                    builder.appendNull();
                }
            }
            return builder.build();
        }
    }

    private Block buildLongBlock(BytesRefBlock sourceBlock, int positionCount, BlockFactory blockFactory) {
        try (var builder = blockFactory.newLongBlockBuilder(positionCount)) {
            BytesRef scratch = new BytesRef();
            for (int p = 0; p < positionCount; p++) {
                if (sourceBlock.isNull(p)) {
                    builder.appendNull();
                    continue;
                }
                
                BytesRef sourceBytes = sourceBlock.getBytesRef(sourceBlock.getFirstValueIndex(p), scratch);
                Object extractedValue = extractFieldFromSource(sourceBytes);
                
                if (extractedValue != null) {
                    Long converted = convertToLong(extractedValue);
                    if (converted != null) {
                        builder.appendLong(converted);
                    } else {
                        builder.appendNull();
                    }
                } else {
                    builder.appendNull();
                }
            }
            return builder.build();
        }
    }

    private Block buildDoubleBlock(BytesRefBlock sourceBlock, int positionCount, BlockFactory blockFactory) {
        try (var builder = blockFactory.newDoubleBlockBuilder(positionCount)) {
            BytesRef scratch = new BytesRef();
            for (int p = 0; p < positionCount; p++) {
                if (sourceBlock.isNull(p)) {
                    builder.appendNull();
                    continue;
                }
                
                BytesRef sourceBytes = sourceBlock.getBytesRef(sourceBlock.getFirstValueIndex(p), scratch);
                Object extractedValue = extractFieldFromSource(sourceBytes);
                
                if (extractedValue != null) {
                    Double converted = convertToDouble(extractedValue);
                    if (converted != null) {
                        builder.appendDouble(converted);
                    } else {
                        builder.appendNull();
                    }
                } else {
                    builder.appendNull();
                }
            }
            return builder.build();
        }
    }

    private Block buildSpatialBlock(BytesRefBlock sourceBlock, int positionCount, BlockFactory blockFactory) {
        // For spatial types, we expect WKB-encoded BytesRef
        try (var builder = blockFactory.newBytesRefBlockBuilder(positionCount)) {
            BytesRef scratch = new BytesRef();
            for (int p = 0; p < positionCount; p++) {
                if (sourceBlock.isNull(p)) {
                    builder.appendNull();
                    continue;
                }
                
                BytesRef sourceBytes = sourceBlock.getBytesRef(sourceBlock.getFirstValueIndex(p), scratch);
                Object extractedValue = extractFieldFromSource(sourceBytes);
                
                if (extractedValue != null) {
                    // Convert spatial value to WKB
                    BytesRef converted = convertToSpatial(extractedValue);
                    if (converted != null) {
                        builder.appendBytesRef(converted);
                    } else {
                        builder.appendNull();
                    }
                } else {
                    builder.appendNull();
                }
            }
            return builder.build();
        }
    }

    /**
     * Extracts a field value from the _source BytesRef.
     * Uses the Source API to parse JSON and navigate the field path.
     */
    private Object extractFieldFromSource(BytesRef sourceBytes) {
        try {
            // Convert BytesRef to BytesArray
            org.elasticsearch.common.bytes.BytesArray bytesArray = 
                new org.elasticsearch.common.bytes.BytesArray(sourceBytes);
            
            // Parse source and extract field value
            Source source = Source.fromBytes(bytesArray);
            return source.extractValue(fieldPath, null);
        } catch (Exception e) {
            // If source parsing fails, return null (field not found or invalid source)
            return null;
        }
    }

    private BytesRef convertToBytesRef(Object value) {
        if (value == null) {
            return null;
        }
        
        if (value instanceof String str) {
            return new BytesRef(str);
        } else if (value instanceof BytesRef br) {
            return br;
        } else if (value instanceof java.util.Map || value instanceof java.util.List) {
            // For complex objects (nested), convert to JSON string using XContent
            try {
                var builder = org.elasticsearch.xcontent.json.JsonXContent.contentBuilder();
                builder.value(value);
                return new BytesRef(org.elasticsearch.common.Strings.toString(builder));
            } catch (Exception e) {
                return new BytesRef(value.toString());
            }
        } else {
            // For simple types, use toString
            return new BytesRef(value.toString());
        }
    }

    private Boolean convertToBoolean(Object value) {
        try {
            String stringValue = BytesRefs.toString(value);
            return EsqlDataTypeConverter.stringToBoolean(stringValue);
        } catch (Exception e) {
            return null;
        }
    }

    private Integer convertToInt(Object value) {
        try {
            if (value instanceof Number num) {
                return num.intValue();
            }
            String stringValue = BytesRefs.toString(value);
            return EsqlDataTypeConverter.stringToInt(stringValue);
        } catch (Exception e) {
            return null;
        }
    }

    private Long convertToLong(Object value) {
        try {
            if (value instanceof Number num) {
                return num.longValue();
            }
            String stringValue = BytesRefs.toString(value);
            return EsqlDataTypeConverter.stringToLong(stringValue);
        } catch (Exception e) {
            return null;
        }
    }

    private Double convertToDouble(Object value) {
        try {
            if (value instanceof Number num) {
                return num.doubleValue();
            }
            String stringValue = BytesRefs.toString(value);
            return EsqlDataTypeConverter.stringToDouble(stringValue);
        } catch (Exception e) {
            return null;
        }
    }

    private BytesRef convertToSpatial(Object value) {
        try {
            // Simplified spatial conversion - full implementation would parse WKT/GeoJSON
            String stringValue = BytesRefs.toString(value);
            return EsqlDataTypeConverter.stringToSpatial(stringValue);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public void close() {
        Releasables.closeExpectNoException(sourceEvaluator);
    }

    @Override
    public long baseRamBytesUsed() {
        return BASE_RAM_BYTES_USED + sourceEvaluator.baseRamBytesUsed();
    }

    @Override
    public String toString() {
        return "FromSourceEvaluator[field=" + fieldPath + ", type=" + targetType + "]";
    }

    /**
     * Factory for creating FromSourceEvaluator instances.
     */
    public static class Factory implements EvalOperator.ExpressionEvaluator.Factory {
        private final org.elasticsearch.xpack.esql.core.tree.Source source;
        private final EvalOperator.ExpressionEvaluator.Factory sourceFactory;
        private final String fieldPath;
        private final DataType targetType;

        public Factory(
            org.elasticsearch.xpack.esql.core.tree.Source source,
            EvalOperator.ExpressionEvaluator.Factory sourceFactory,
            String fieldPath,
            DataType targetType
        ) {
            this.source = source;
            this.sourceFactory = sourceFactory;
            this.fieldPath = fieldPath;
            this.targetType = targetType;
        }

        @Override
        public FromSourceEvaluator get(DriverContext context) {
            return new FromSourceEvaluator(source, sourceFactory.get(context), fieldPath, targetType, context);
        }

        @Override
        public String toString() {
            return "FromSourceEvaluator[field=" + fieldPath + ", type=" + targetType + "]";
        }
    }
}
