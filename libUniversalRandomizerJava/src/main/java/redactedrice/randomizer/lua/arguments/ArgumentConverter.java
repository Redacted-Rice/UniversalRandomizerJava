package redactedrice.randomizer.lua.arguments;

import java.util.*;

import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import redactedrice.randomizer.context.EnumDefinition;
import redactedrice.randomizer.context.EnumRegistry;
import redactedrice.randomizer.utils.LuaJavaConverter;

/**
 * Converts and validates argument values based on their type definitions. Handles type conversion from Lua or Java for
 * parsing and passing arguments
 */
public class ArgumentConverter {
    public static Object convertAndValidate(Object value, TypeDefinition typeDef,
            EnumRegistry enumRegistry) {
        if (value == null) {
            throw new IllegalArgumentException("Value cannot be null");
        }

        // convert the value to the right type
        Object converted = convertToType(value, typeDef, enumRegistry);

        // check constraints for primitives and for named enums (allow/exclude filters)
        if (typeDef.isPrimitive() || typeDef.isEnum()) {
            ArgumentConstraint constraint = typeDef.getEnforcedConstraint();
            if (constraint != null) {
                EnumDefinition enumDef = null;
                if (typeDef.isEnum() && enumRegistry != null) {
                    enumDef = enumRegistry.getEnum(typeDef.getEnumName());
                }
                if (!constraint.validate(converted, typeDef.getBaseType(), enumDef)) {
                    throw new IllegalArgumentException(
                            String.format("Value '%s' does not satisfy constraint: %s", value,
                                    constraint.getDescription()));
                }
            }
        }

        return converted;
    }

    private static Object convertToType(Object value, TypeDefinition typeDef,
            EnumRegistry enumRegistry) {
        // call the right converter based on type
        switch (typeDef.getBaseType()) {
            case STRING :
                return convertToString(value);

            case INTEGER :
                return convertToInteger(value);

            case DOUBLE :
                return convertToDouble(value);

            case BOOLEAN :
                return convertToBoolean(value);

            case ENUM :
                // need enum registry to look up valid enum values
                return convertToEnum(value, typeDef.getEnumName(), enumRegistry);

            case LIST :
                // recursively convert each element
                return convertToList(value, typeDef.getElementType(), enumRegistry);

            case TABLE :
                // recursively convert keys and values
                return convertToTable(value, typeDef, enumRegistry);

            case TUPLE :
                return convertToTuple(value, typeDef.getTupleFields(), enumRegistry);

            default :
                throw new IllegalArgumentException("Unknown type: " + typeDef.getBaseType());
        }
    }

    private static String convertToString(Object value) {
        return value.toString();
    }

    private static Integer convertToInteger(Object value) {
        if (value instanceof Integer) {
            return (Integer) value;
        } else if (value instanceof Number) {
            return ((Number) value).intValue();
        } else if (value instanceof String) {
            try {
                return Integer.parseInt((String) value);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Cannot convert '" + value + "' to integer");
            }
        } else if (value instanceof LuaValue) {
            return ((LuaValue) value).toint();
        }
        throw new IllegalArgumentException(
                "Cannot convert " + value.getClass().getSimpleName() + " to integer");
    }

    private static Double convertToDouble(Object value) {
        if (value instanceof Double) {
            return (Double) value;
        } else if (value instanceof Number) {
            return ((Number) value).doubleValue();
        } else if (value instanceof String) {
            try {
                return Double.parseDouble((String) value);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Cannot convert '" + value + "' to double");
            }
        } else if (value instanceof LuaValue) {
            return ((LuaValue) value).todouble();
        }
        throw new IllegalArgumentException(
                "Cannot convert " + value.getClass().getSimpleName() + " to double");
    }

    private static Boolean convertToBoolean(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        } else if (value instanceof String) {
            String str = ((String) value).toLowerCase();
            if (str.equals("true") || str.equals("yes") || str.equals("1")) {
                return true;
            } else if (str.equals("false") || str.equals("no") || str.equals("0")) {
                return false;
            }
            throw new IllegalArgumentException("Cannot convert '" + value + "' to boolean");
        } else if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        } else if (value instanceof LuaValue) {
            return ((LuaValue) value).toboolean();
        }
        throw new IllegalArgumentException(
                "Cannot convert " + value.getClass().getSimpleName() + " to boolean");
    }

    private static String convertToEnum(Object value, String enumName, EnumRegistry enumRegistry) {
        if (enumRegistry == null) {
            throw new IllegalArgumentException("EnumRegistry required for enum type validation. "
                    + "This typically means the context was not properly initialized or passed to validation.");
        }

        // lookup the enum definition
        EnumDefinition enumDef = enumRegistry.getEnum(enumName);
        if (enumDef == null) {
            // build helpful error message with available enums
            Set<String> availableEnumsSet = enumRegistry.getEnumNames();
            List<String> availableEnums = new ArrayList<>(availableEnumsSet);
            Collections.sort(availableEnums);

            StringBuilder errorMsg = new StringBuilder();
            errorMsg.append("Enum '").append(enumName).append("' not found in registry");
            if (!availableEnums.isEmpty()) {
                errorMsg.append(". Available enums: ").append(availableEnums);
            } else {
                errorMsg.append(". No enums are registered in the registry");
            }
            errorMsg.append(". This is likely due to misspelling enum name or not correctly ");
            errorMsg.append("registering the enum with context.registerEnum() in the onLoad() ");
            errorMsg.append("function of the module");
            throw new IllegalArgumentException(errorMsg.toString());
        }

        // check if the value is valid for this enum
        String strValue = value.toString();
        String canonicalValue = enumDef.resolveCanonicalValue(strValue);
        if (canonicalValue == null) {
            throw new IllegalArgumentException(
                    String.format("Value '%s' is not valid for enum '%s'. Valid values: %s",
                            strValue, enumName, enumDef.getValues()));
        }

        return canonicalValue;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> convertToList(Object value, TypeDefinition elementType,
            EnumRegistry enumRegistry) {
        List<Object> result = new ArrayList<>();

        // Recurse through convertAndValidate so nested enum/primitive constraints still apply
        if (value instanceof List) {
            List<?> sourceList = (List<?>) value;
            for (Object element : sourceList) {
                result.add(convertAndValidate(element, elementType, enumRegistry));
            }
        } else if (value instanceof LuaTable) {
            // handle lua tables as lists
            LuaTable table = (LuaTable) value;
            int len = table.length();
            // lua arrays are 1indexed
            for (int i = 1; i <= len; i++) {
                LuaValue element = table.get(i);
                if (!element.isnil()) {
                    result.add(convertAndValidate(LuaJavaConverter.luaToJava(element, true),
                            elementType, enumRegistry));
                }
            }
        } else if (value instanceof Map<?, ?> map && map.isEmpty()) {
            // Lua {} has no array part so luaToJava treats it as a map
            return result;
        } else if (value.getClass().isArray()) {
            // handle java arrays
            Object[] array = (Object[]) value;
            for (Object element : array) {
                result.add(convertAndValidate(element, elementType, enumRegistry));
            }
        } else {
            throw new IllegalArgumentException(
                    "Cannot convert " + value.getClass().getSimpleName() + " to List");
        }

        return result;
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> convertToTable(Object value, TypeDefinition tableType,
            EnumRegistry enumRegistry) {
        TypeDefinition keyType = tableType.getKeyType();
        TypeDefinition valueType = tableType.getValueType();
        List<Map.Entry<Object, Object>> entries = new ArrayList<>();

        if (value instanceof Map) {
            // convert java maps
            Map<?, ?> sourceMap = (Map<?, ?>) value;
            for (Map.Entry<?, ?> entry : sourceMap.entrySet()) {
                Object convertedKey = convertAndValidate(entry.getKey(), keyType, enumRegistry);
                Object convertedValue = convertAndValidate(entry.getValue(), valueType, enumRegistry);
                entries.add(Map.entry(convertedKey, convertedValue));
            }
        } else if (value instanceof LuaTable) {
            // convert lua tables to maps
            // LuaJ hash key iteration order is not insertion order, so enum keyed tables get
            // sorted below by the registered enum declaration order
            LuaTable table = (LuaTable) value;
            LuaValue[] keys = table.keys();
            for (LuaValue key : keys) {
                LuaValue val = table.get(key);
                Object convertedKey = convertAndValidate(LuaJavaConverter.luaToJava(key, true),
                        keyType, enumRegistry);
                Object convertedValue = convertAndValidate(LuaJavaConverter.luaToJava(val, true),
                        valueType, enumRegistry);
                entries.add(Map.entry(convertedKey, convertedValue));
            }
        } else {
            throw new IllegalArgumentException(
                    "Cannot convert " + value.getClass().getSimpleName() + " to table");
        }

        sortTableEntriesByKey(entries, keyType, enumRegistry);

        Map<Object, Object> result = new LinkedHashMap<>();
        for (Map.Entry<Object, Object> entry : entries) {
            result.put(entry.getKey(), entry.getValue());
        }

        if (tableType.hasFixedKeys()) {
            LinkedHashMap<Object, Object> ordered = new LinkedHashMap<>();
            for (String fixedKey : tableType.getFixedKeys()) {
                Object key = convertAndValidate(fixedKey, keyType, enumRegistry);
                Object fixedValue;
                if (tableType.isFixedValue(fixedKey)) {
                    fixedValue = convertAndValidate(tableType.getFixedValues().get(fixedKey),
                            valueType, enumRegistry);
                } else {
                    Object existing = result.get(key);
                    if (existing != null) {
                        fixedValue = existing;
                    } else {
                        fixedValue = defaultTableValue(valueType, enumRegistry);
                        if (fixedValue == null) {
                            throw new IllegalArgumentException(
                                    "Table with fixedKeys missing value for key '" + fixedKey
                                            + "' (type " + valueType + " has no default)");
                        }
                    }
                }
                ordered.put(key, fixedValue);
            }
            return ordered;
        }
        return result;
    }

    private static Object defaultTableValue(TypeDefinition valueType, EnumRegistry enumRegistry) {
        return switch (valueType.getBaseType()) {
            case STRING -> "";
            case INTEGER -> 0;
            case DOUBLE -> 0.0;
            case BOOLEAN -> Boolean.FALSE;
            default -> null;
        };
    }

    private static Map<String, Object> convertToTuple(Object value,
            List<TupleFieldDefinition> fields, EnumRegistry enumRegistry) {
        if (fields.size() != 2) {
            throw new IllegalArgumentException("Tuple must have exactly two fields");
        }
        TupleFieldDefinition field0 = fields.get(0);
        TupleFieldDefinition field1 = fields.get(1);
        Object field0Raw;
        Object field1Raw;

        if (value instanceof Map<?, ?> entryMap) {
            field0Raw = entryMap.get(field0.name());
            field1Raw = entryMap.get(field1.name());
        } else if (value instanceof LuaTable entryTable) {
            field0Raw = LuaJavaConverter.luaToJava(entryTable.get(field0.name()), true);
            field1Raw = LuaJavaConverter.luaToJava(entryTable.get(field1.name()), true);
        } else {
            throw new IllegalArgumentException("Tuple value must be a table with named fields");
        }

        if (field0Raw == null) {
            throw new IllegalArgumentException("Tuple missing '" + field0.name() + "' field");
        }

        Object converted0 = convertAndValidate(field0Raw, field0.type(), enumRegistry);
        Object converted1 = field1Raw == null
                ? null
                : convertAndValidate(field1Raw, field1.type(), enumRegistry);
        return TupleEntry.of(fields, converted0, converted1);
    }

    // Enum keys follow the registered enum's declaration order. Other keys keep encounter order
    // which is hash based and not necessarily aligned with the map sort order
    private static void sortTableEntriesByKey(List<Map.Entry<Object, Object>> entries,
            TypeDefinition keyType, EnumRegistry enumRegistry) {
        if (!keyType.isEnum() || enumRegistry == null || entries.size() < 2) {
            return;
        }
        EnumDefinition enumDef = enumRegistry.getEnum(keyType.getEnumName());
        if (enumDef == null) {
            return;
        }

        Map<String, Integer> orderIndex = new HashMap<>();
        List<String> values = enumDef.getValues();
        for (int i = 0; i < values.size(); i++) {
            orderIndex.put(values.get(i), i);
        }

        entries.sort(Comparator.comparingInt(entry -> {
            String canonical = enumDef.resolveCanonicalValue(String.valueOf(entry.getKey()));
            if (canonical == null) {
                return Integer.MAX_VALUE;
            }
            return orderIndex.getOrDefault(canonical, Integer.MAX_VALUE);
        }));
    }
}
