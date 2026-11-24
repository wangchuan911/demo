package org.welisdoon.common;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.util.TypeUtils;
import com.sun.istack.NotNull;
import org.apache.commons.lang3.StringUtils;

import java.util.*;
import java.util.concurrent.Callable;

public interface JsonUtils {

    List<String> DEFAULT_READ_PACKAGE = List.of("java.util.stream", "java.io", "java.nio", "java.net");
    List<Class<?>> DEFAULT_READ_CLASS = List.of(Runtime.class, Runnable.class, Callable.class);
    List<Object> CUSTOMER_READ_OBJECTS = new LinkedList<>();


    static Object getKeyValue(JSON json, String longKey) {
        if (StringUtils.isEmpty(longKey)) {
            return json;
        }
        Object val = json;
        for (String s : longKey.split("[\\.\\[\\]]+")) {
            if (val == null) return null;
            if (org.apache.commons.lang3.StringUtils.isEmpty(s)) continue;
            if (val instanceof JSONObject) {
                val = ((JSONObject) val).get(s);
            } else if (val instanceof JSONArray) {
                val = ((JSONArray) val).get(Integer.valueOf(s));
            } else {
                val = null;
            }
        }
        return val;
    }

    static <T> T getKeyValueToBean(JSON json, String longKey, Class<T> type) {
        Object val = getKeyValue(json, longKey);
        return val == null ? null : TypeUtils.castToJavaBean(val, type);
    }

    static <T> T toBean(@NotNull JSON json, Class<T> type) {
        return TypeUtils.castToJavaBean(json, type);
    }

    static <T> T toBean(@NotNull String json, Class<T> type) {
        return toBean((JSON) JSON.parse(json), type);
    }

    static String asJsonString(@NotNull Object json) {
        return JSON.toJSONString(json);
    }

    static Object getValue(Map<String, Object> map, String longKey) {
        if (StringUtils.isEmpty(longKey)) {
            return map;
        }
        if (map.containsKey(longKey)) return map.get(longKey);
        if (!longKey.contains(".")) return null;
        int offset = longKey.indexOf(".");
        String prefix = longKey.substring(0, offset);
        String suffix = longKey.substring(offset + 1);
        if (!map.containsKey(prefix)) return null;
        Object val = map.get(prefix);
        if (val == null || org.apache.commons.lang3.StringUtils.isEmpty(suffix)) return val;
        if (val instanceof Map) {
            val = getValue((Map) val, suffix);
        } else if (val instanceof Collection) {
            val = getValue((Collection<Object>) val, suffix);
        } else if (val instanceof String) {
            val = getValue((String) val, suffix);
        } else if (noReadType(val.getClass())) {
            val = null;
        } else if (!val.getClass().isPrimitive())
            val = getKeyValue((JSON) JSON.toJSON(val), suffix);
        return val;
    }

    static boolean noReadType(Class<?> val) {
        return DEFAULT_READ_PACKAGE.stream().anyMatch(val.getName()::startsWith) || DEFAULT_READ_CLASS.stream().anyMatch(aClass -> aClass.isAssignableFrom(val)) || CUSTOMER_READ_OBJECTS.stream().anyMatch(o -> {
            if (o == Class.class) {
                return ((Class<?>) o).isAssignableFrom(val);
            } else if (o instanceof String) {
                return val.getName().startsWith((String) o);
            } else {
                return o.getClass().isAssignableFrom(val);
            }
        });
    }

    static Object getValue(String val, String longKey) {
        if (!maybeJson(val)) return null;
        try {
            Object o = JSON.parse(val);
            if (o instanceof Map) return getValue((Map) o, longKey);
            if (o instanceof Collection) return getValue((Collection) o, longKey);
        } catch (Throwable e) {
            e.printStackTrace();
        }
        return null;
    }

    static boolean maybeJson(String s) {
        if (s == null) return false;
        if (s.startsWith(" ") || s.endsWith(" ")) s = s.trim();
        if (s.startsWith("{") && s.endsWith("}")) return true;
        if (s.startsWith("[") && s.endsWith("]")) return true;

        return false;
    }

    static Object getValue(Collection<Object> collection, String longKey) {
        if (StringUtils.isEmpty(longKey)) {
            return collection;
        }
        if (longKey.startsWith(" ")) longKey = longKey.trim();
        if (!longKey.startsWith("[")) return null;
        int offset = longKey.indexOf("]");
        if (offset < 0) return null;
        String suffix = subKey(longKey, "[", "]");
        if (!StringUtils.isNumeric(suffix)) return null;
        int index = Integer.parseInt(suffix);

        Iterator<?> iterator = collection.iterator();
        Object val;
        do {
            if (!iterator.hasNext()) return null;
            val = iterator.next();
        } while (index-- > 0);
        return val;
    }

    static String subKey(String string, String start, String end) {
        if (string == null) return "";
        int offset1 = string.indexOf(start),
                offset2 = string.indexOf(end);
        if (offset1 > 0 && offset2 > 0)
            return string.substring(offset1 + 1, offset2);
        if (offset1 > 0) return string.substring(offset1 + 1);
        if (offset2 > 0) return string.substring(0, offset2);
        return string;
    }
}
