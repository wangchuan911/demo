package org.welisdoon.common.object.wrapper.dao.base;

import org.welisdoon.common.object.wrapper.dao.annotation.Database;
import org.welisdoon.common.object.wrapper.database.SqlBuilder;

import java.lang.annotation.Annotation;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * @Classname BaseEntity
 * @Description TODO
 * @Author Septem
 * @Date 15:48
 */
public interface IEntity {
    Map<String, Object> data();

    String id();

    default <T> T value(String key) {
        if (key == null || key.isEmpty()) return (T) this;
        String prefix;
        String suffix;
        if (key.contains(".")) {
            int idx = key.indexOf(".");
            prefix = key.substring(0, idx);
            suffix = key.substring(idx + 1);
        } else {
            prefix = key;
            suffix = "";
        }
        Object o = data().get(prefix);
        if (o instanceof SqlBuilder.SelectGroup.Query) {
            ((SqlBuilder.SelectGroup.Query) o).load(data());
            o = data().get(prefix);
        }
        if (o == null) return null;
        if (suffix.isEmpty()) return (T) (o instanceof Value ? ((Value) o).current : o);
        if (o instanceof IEntity) return ((IEntity) o).value(suffix);
        if (o instanceof Collection) {
            return (T) ((Collection<?>) o).stream().map(o1 -> ((IEntity) o1).value(suffix)).flatMap(o1 -> o1 instanceof Collection ? ((Collection<?>) o1).stream() : Stream.of(o1)).collect(Collectors.toList());
        }

        throw new IllegalStateException(String.format("不能获取%s的值，上级对象%s", key, o));
    }

    default void set(Object... objects) {
        for (int i = 0; i < objects.length; i += 2) {
            set(objects[i].toString(), objects[i + 1]);
        }
    }

    default void set(String key, Object val) {
        data().compute(key, (s, o) -> {
            final Value value;
            if (o instanceof Value) {
                value = (Value) o;
            } else {
                value = new Value();
                value.old = o;
            }
            value.current = val;
            if (o instanceof SqlBuilder.SelectGroup.Query) {
                ((SqlBuilder.SelectGroup.Query) o).load(data());
                value.old = data().get(s);
            } else if (o instanceof IEntity || val instanceof IEntity) {
                if (val != null) {
                    Class<?> aClass = getClass().getInterfaces()[0];
                    for (Annotation annotation : aClass.getAnnotations()) {
                        if (annotation instanceof Database.Relation && ((Database.Relation) annotation).alias().equals(key)) {
                            if (val == null) {
                                for (Database.AttrToAttr attrToAttr : ((Database.Relation) annotation).rel())
                                    set(attrToAttr.self(), null);
                                break;
                            } else if (((Database.Relation) annotation).target().isAssignableFrom(val.getClass())) {
                                for (Database.AttrToAttr attrToAttr : ((Database.Relation) annotation).rel()) {
                                    set(attrToAttr.self(), ((IEntity) val).value(attrToAttr.target()));
                                }
                            }
                        }
                    }
                }
            }
            return value;
        });
    }

    default String getDescription() {
        return "";
    }

    interface BuildInfo {

    }

    class Value {
        Object current;
        Object old;
    }
}
