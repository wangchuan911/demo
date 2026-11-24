package org.welisdoon.common.object.wrapper.dao.base;

import org.welisdoon.common.object.wrapper.dao.annotation.Database;
import org.welisdoon.common.object.wrapper.dao.annotation.Define;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.*;

/**
 * @Classname AnnotaionEntityAttrBuilder
 * @Description TODO
 * @Author Septem
 * @Date 20:31
 */
public class AnnotationEntityAttrBuilder implements IEntity.BuildInfo {
    static final Map<Class<? extends IEntity>, AnnotationEntityAttrBuilder> cache = new HashMap<>();
    final public AnnotationEntityAttrBuilder parent;
    final public List<Define.AttrInfo> attrs;
    public final Class<? extends IEntity> type;

    static AnnotationEntityAttrBuilder get(Class<? extends IEntity> anInterface) {
        anInterface = anInterface.isInterface() ? anInterface : (Class<? extends IEntity>) anInterface.getInterfaces()[0];
        return cache.computeIfAbsent(anInterface, AnnotationEntityAttrBuilder::new);
    }

    public AnnotationEntityAttrBuilder(Class<? extends IEntity> aClass1) {
        type = aClass1.isInterface() ? aClass1 : (Class<? extends IEntity>) aClass1.getInterfaces()[0];
        if (aClass1.getAnnotation(Database.Main.class) == null) {
            parent = cache.computeIfAbsent((Class<? extends IEntity>) type.getSuperclass(), AnnotationEntityAttrBuilder::new);
        } else {
            parent = null;
        }
        List<Define.AttrInfo> attrInfos = new LinkedList<>();
        for (Method method : type.getMethods()) {
            if (method.getAnnotation(Define.InputChangeEvent.class) != null || method.getAnnotation(Define.ListenInputChangeEvent.class) != null)
                attrInfos.add(new AnnotationsAttrInfo(AnnotationEntityBuilder.get(type), method));
        }
        this.attrs = List.of(attrInfos.toArray(Define.AttrInfo[]::new));
    }

    public Define.AttrInfo getAttr(String name) {
        for (Define.AttrInfo attr : attrs) {
            if (attr.equals(name)) return attr;
        }
        if (parent != null) return parent.getAttr(name);
        return null;
    }

    public List<Define.AttrInfo> getAttrs() {
        List<Define.AttrInfo> list = new LinkedList<>(attrs);
        if (parent != null) list.addAll(parent.getAttrs());
        return list;
    }

    public void inputChange(Map<String, Change> form) throws NoSuchMethodException, IllegalAccessException, InvocationTargetException, InstantiationException {
        Define.Content content = new Define.Content((Map) form, this);
        content.change();


    }

    public void selectChange(Map<String, String> form, String attrName) {

    }

    public static class Change extends Define.Content.Val {
        public Change() {
            super(null);
        }

        public void setNewVal(String newVal) {
            this.newVal = newVal;
        }

        public void setValue(String value) {
            this.value = value;
        }

        public void setState(Define.State state) {
            this.state = state;
        }

        public String getUnChangeReason() {
            return this.unChangeReason;
        }
    }

    public static class AnnotationsAttrInfo extends Define.AttrInfo {
        public AnnotationsAttrInfo(AnnotationEntityBuilder builder, Method attrMethod) {
            super(attrMethod.getName(),
                    Arrays.stream(builder.parts).flatMap(part -> Arrays.stream(part.attrs())).filter(attr -> attr.alias().equals(attrMethod.getName())).map(Database.Attr::classType).findFirst().orElse(Void.class),
                    attrMethod);
        }
    }
}
