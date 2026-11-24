package org.welisdoon.common.object.wrapper.dao.annotation;

import org.apache.commons.lang3.ArrayUtils;
import org.welisdoon.common.object.wrapper.dao.base.AnnotationEntityAttrBuilder;
import org.welisdoon.common.object.wrapper.dao.base.IEntity;

import java.lang.annotation.*;
import java.lang.reflect.Method;
import java.util.*;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;

/**
 * @Classname Define
 * @Description TODO
 * @Author Septem
 * @Date 20:19
 */
public interface Define {

    @Target({ElementType.TYPE})
    @Retention(RetentionPolicy.RUNTIME)
    @interface SelectAttr {
        String name();

        Relation[] relations();

        boolean isSearchView() default false;
    }

    @Target({ElementType.TYPE})
    @Retention(RetentionPolicy.RUNTIME)
    @interface Relation {

        Class<? extends IEntity> target();

        Database.AttrToAttr[] rel();

        Database.Express[] filter() default {};
    }


//    @Target({ElementType.TYPE})
//    @Retention(RetentionPolicy.RUNTIME)
//    @interface InputAttr {
//        String name();
//
//        String[] listenAttrs() default {};
//
//        Class<? extends ChangeHandler> event();
//
//        int weight() default 0;
//    }

    @Target({ElementType.TYPE})
    @Retention(RetentionPolicy.RUNTIME)
    @interface InputChangeEvent {
        Class<? extends InputChangeHandler> event();
    }

    @Target({ElementType.TYPE})
    @Retention(RetentionPolicy.RUNTIME)
    @interface ListenInputChangeEvent {

        String[] listenAttrs() default {};

        Class<? extends ListenChangeHandler> event();

        int weight() default 0;
    }


    @Target({ElementType.TYPE})
    @Retention(RetentionPolicy.RUNTIME)
    @interface Editable {
        Class<? extends IEditableHandler> value() default EditableHandler.class;
    }

    @Target({ElementType.TYPE})
    @Retention(RetentionPolicy.RUNTIME)
    @interface Enables {
        Enable[] value();
    }

    class EditableHandler implements IEditableHandler {
        @Override
        public boolean test(Content content, AttrInfo attrInfo) {
            return false;
        }
    }

    class ReadonlyHandler implements IEditableHandler {

        @Override
        public boolean test(Content content, AttrInfo attrInfo) {
            return true;
        }
    }

    @Target({ElementType.TYPE})
    @Retention(RetentionPolicy.RUNTIME)
    @Repeatable(Enables.class)
    @interface Enable {
        Database.Express[] value();
    }

    interface IEditableHandler {
        boolean test(Content content, AttrInfo attrInfo);
    }

    interface InputChangeHandler {
        void trigger(Content content, Collection<AttrInfo> event);
    }

    interface ListenChangeHandler {

        void trigger(Content content, Collection<AttrInfo> event, AttrInfo attrInfo);

    }

    enum State {
        NoChange, WaitingCommit, Committed, Rollback, Dismiss
    }

    class Content {
        public static class Val {
            protected String newVal;
            protected String value;
            protected State state = State.NoChange;
            public String unChangeReason;
            boolean trigger = false;

            public Val(String value) {
                this.value = value;
            }

            public void commit() {
                modify(this.newVal);
                this.state = State.Committed;
            }

            public void rollback(String unChangeReason) {
                this.unChangeReason = unChangeReason;
                state = State.Dismiss;
            }

            public void modify(String newVal) {
                if (state == State.Committed)
                    throw new IllegalStateException("字段已修改,不允许二次修改");
                this.value = newVal;
                this.state = State.WaitingCommit;
            }

            public String getNewVal() {
                return newVal;
            }

            public String getValue() {
                return value;
            }

            public State getState() {
                return state;
            }
        }

        public final Map<AttrInfo, Val> form;
        public final AnnotationEntityAttrBuilder builder;

        public Content(Map<String, Val> form, AnnotationEntityAttrBuilder builder) {
            this.form = form.entrySet().stream().collect(Collectors.toMap(entry -> builder.getAttr(entry.getKey()), entry -> entry.getValue()));
            this.builder = builder;
        }

        protected Val getVal(AttrInfo attrInfo) {
            return this.form.get(attrInfo);
        }

        protected void done(AttrInfo attr) {
            if (getVal(attr).state == State.WaitingCommit)
                getVal(attr).commit();
            getVal(attr).trigger = true;
        }

        public Set<AttrInfo> getAttrs(State... states) {
            return this.form.entrySet()
                    .stream()
                    .filter(entry -> {
                        return !entry.getValue().trigger && ArrayUtils.contains(states, entry.getValue().state);
                    })
                    .map(Map.Entry::getKey).collect(Collectors.toSet());
        }

        public void change() {
            Set<AttrInfo> noTriggerAttr = getAttrs();
            if (noTriggerAttr.isEmpty()) return;
            try {
                // 出发本身的修改 InputChangeEvent 事件
                for (AttrInfo attr : noTriggerAttr) {
                    InputChangeEvent annotation = attr.method.getAnnotation(InputChangeEvent.class);
                    if (annotation != null) getInstance(annotation.event()).trigger(this, List.of(attr));
                }
                changeWithListen();
            } catch (Throwable e) {
                throw new IllegalStateException(e.getMessage(), e);
            }
        }

        public void changeWithListen() {
            Set<AttrInfo> noTriggerAttr = getAttrs(State.Committed, State.WaitingCommit);
            if (noTriggerAttr.isEmpty()) return;
            for (AttrInfo attrInfo : noTriggerAttr) {
                this.done(attrInfo);
            }

            //本身关联的其他 ListenInputChangeEvent 出发 先找监听资源全部匹配的
            List<AttrInfo> listenInputAttr = getListenInputAttr(
                    noTriggerAttr,
                    (annotation, attrNames) -> Arrays
                            .stream(annotation.listenAttrs())
                            .allMatch(attrNames::contains));
            //本身关联的其他 ListenInputChangeEvent 出发 找监听资源不完全匹配的
            if (listenInputAttr.isEmpty())
                listenInputAttr = getListenInputAttr(
                        noTriggerAttr,
                        (annotation, attrNames) -> Arrays
                                .stream(annotation.listenAttrs())
                                .anyMatch(attrNames::contains));
            listenInputAttr
                    .forEach(attrInfo -> {
                        ListenInputChangeEvent annotation = attrInfo.method.getAnnotation(ListenInputChangeEvent.class);
                        this.getInstance(annotation.event()).trigger(this, Arrays.stream(annotation.listenAttrs()).map(builder::getAttr).collect(Collectors.toSet()), attrInfo);
                    });

            changeWithListen();
        }


        protected List<AttrInfo> getListenInputAttr(Set<AttrInfo> events, BiPredicate<ListenInputChangeEvent, Set<String>> predicate) {
            List<AttrInfo> allAttrs = builder.getAttrs().stream().filter(attrInfo -> {
                ListenInputChangeEvent annotation = attrInfo.method.getAnnotation(ListenInputChangeEvent.class);
                return annotation != null && annotation.listenAttrs().length > 0;
            }).collect(Collectors.toList());

            Set<String> attrNames = events.stream().map(attrInfo -> attrInfo.attrName).collect(Collectors.toSet());
            List<AttrInfo> collect = events.stream()
                    .flatMap(event -> {
                        return allAttrs.stream()
                                .map(attrInfo -> {
                                    ListenInputChangeEvent annotation = attrInfo.method.getAnnotation(ListenInputChangeEvent.class);
                                    return predicate.test(annotation, attrNames) ? attrInfo : null;
                                })
                                .filter(Objects::nonNull);
                    })
                    //监听有优先级
                    .sorted(Comparator.comparingInt(attrInfo -> attrInfo.method.getAnnotation(ListenInputChangeEvent.class).weight()))
                    .collect(Collectors.toList());
            return collect;
        }

        public static <T> T getInstance(Class<T> aClass) {
            try {
                return aClass.getConstructor().newInstance();
            } catch (Throwable e) {
                throw new IllegalCallerException(e);
            }
        }

    }

    class AttrInfo {
        public final String attrName;
        public final Class<?> valueType;
        public final Method method;

        public AttrInfo(String attrName, Class<?> valueType, Method method) {
            this.attrName = attrName;
            this.valueType = valueType;
            this.method = method;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            AttrInfo attrInfo = (AttrInfo) o;
            return method.equals(attrInfo.method);
        }

        @Override
        public int hashCode() {
            return Objects.hash(method);
        }
    }


}
