package org.welisdoon.common.object.wrapper.dao.base;

import com.google.auto.service.AutoService;
import com.google.common.base.Supplier;
import com.google.common.base.Throwables;
import org.welisdoon.common.object.wrapper.WrapperBeanElement;
import org.welisdoon.common.object.wrapper.dao.annotation.Database;
import org.welisdoon.common.object.wrapper.dao.annotation.Implement;
import org.welisdoon.common.object.wrapper.execute.BaseProxyProcessor;

import javax.annotation.processing.*;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.NestingKind;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.tools.Diagnostic;
import javax.tools.FileObject;
import javax.tools.StandardLocation;
import java.io.IOException;
import java.io.Writer;
import java.text.MessageFormat;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * @Classname CodeWrapper
 * @Description TODO
 * @Author Septem
 * @Date 20:59
 */
@AutoService(Processor.class)
@SupportedAnnotationTypes({"org.welisdoon.common.object.wrapper.dao.annotation.Database.Main", "org.welisdoon.common.object.wrapper.dao.annotation.Database.Extra"})
@SupportedSourceVersion(SourceVersion.RELEASE_11)
public class EntityWrapperProcessor extends AbstractProcessor {

    FileObject fileObject;

    public void log(Diagnostic.Kind kind, String template, Object... objects) {
        processingEnv.getMessager().printMessage(kind, MessageFormat.format("{0} {1}", this.getClass().getName(), MessageFormat.format(template, objects)));
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        try {
            roundEnv.getElementsAnnotatedWith(Database.Main.class).forEach(element -> {
                if (((TypeElement) element).getNestingKind() != NestingKind.TOP_LEVEL) return;
                MainBean mainBean = MainBean.find((TypeElement) element, () -> new MainBean((TypeElement) element));
                mainBean.build(processingEnv, 0);
                mainBean.write();
            });

            roundEnv.getElementsAnnotatedWith(Database.Extra.class).forEach(element -> {
                if (((TypeElement) element).getNestingKind() != NestingKind.TOP_LEVEL) return;
                MainBean mainBean = MainBean.find((TypeElement) element, () -> new ExtraBean((TypeElement) element));
                mainBean.build(processingEnv, 0);
                mainBean.write();
            });
            writeProperties();

        } catch (Throwable e) {
            processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, Throwables.getStackTraceAsString(e));
        }
        return true;
    }

    public void writeProperties() throws IOException {
        if (MainBean.CACHE.isEmpty()) return;
        boolean append = false;
        if (fileObject == null)
            fileObject = processingEnv.getFiler().createResource(StandardLocation.CLASS_OUTPUT, "config", "entity-mapper.properties");
        else append = true;

        try (Writer writer = fileObject.openWriter()) {
            String text = MainBean.CACHE.values().stream().map(mainBean -> mainBean.getTarget().toString() + "=" + mainBean.getPath()).collect(Collectors.joining("\n"));
            if (append)
                writer.append("\n").append(text);
            else
                writer.write(text);
        } finally {
            MainBean.CACHE.clear();
        }
    }


    public static class MainBean extends WrapperBeanElement {
        static Map<String, MainBean> CACHE = new HashMap<>();
        String raw;

        public static MainBean find(TypeElement typeElement, Supplier<MainBean> supplier) {
            return CACHE.compute(typeElement.toString(), (s, mainBean) -> {
                if (mainBean == null) mainBean = supplier.get();
                return mainBean;
            });
        }

        @Override
        public String naming(TypeElement typeElement) {
            return typeElement + "Impl";
        }


        public MainBean(TypeElement typeElement) {
            super(typeElement);
        }

        boolean isInnerClass() {
            return target.getNestingKind() != NestingKind.TOP_LEVEL;
        }

        @Override
        protected String getRaw() {
            return raw;
        }


        protected void build(StringBuilder raw, int level, StringBuilder implInterface) {
            append(raw, level, "public{0}class {1} implements {2}{3} '{' \n",
                    isInnerClass() ? " static " : " ",
                    implClassName,
                    target.getQualifiedName().toString(),
                    implInterface.toString());
            append(raw, level + 1, "final java.util.Map<String, Object> params;\n");
            append(raw, level + 1, "public {0}(java.util.Map<java.lang.String, java.lang.Object> map) '{'", implClassName);
            append(raw, level + 2, "this.params = map;");
            append(raw, level + 1, "'}'\n");
            append(raw, level + 1, "final public java.util.Map<String, Object> data() '{'");
            append(raw, level + 2, "return params;");
            append(raw, level + 1, "'}'\n");
            String delayType = "org.welisdoon.common.object.wrapper.dao.base.AnnotationEntityBuilder.DelayLoadEntity";
            String baseType = "org.welisdoon.common.object.wrapper.dao.base.IEntity";
            append(raw, level + 1, "public final boolean equals(Object o) '{'");
            append(raw, level + 1, "    if (this == o) return true;");
            append(raw, level + 1, "    if (o instanceof {0})", delayType);
            append(raw, level + 1, "        return (({0}) o).equals(this);", delayType);
            append(raw, level + 1, "    if (o instanceof {0})", target.getQualifiedName().toString());
            append(raw, level + 1, "        return java.util.Objects.equals(this.id(), (({0}) o).id());", baseType);
            append(raw, level + 1, "    return false;");
            append(raw, level + 1, "'}'\n");
            append(raw, level + 1, "public final int hashCode() '{'");
            append(raw, level + 1, "    return java.util.Objects.hash({0}.class, id());", target.getQualifiedName().toString());
            append(raw, level + 1, "'}'\n");

            getAnnotations(target, Database.Main.class).stream().findFirst().ifPresent(annotationMirror -> {
                append(raw, level + 1, "public final String id() '{'");
                append(raw, level + 1, "    return data().get(\"{0}\").toString();", (String) getAnnotationValue(annotationMirror, "id"));
                append(raw, level + 1, "'}'\n");
            });
        }

        public MainBean build(ProcessingEnvironment processingEnv, int level) {
            setProcessingEnv(processingEnv);
            if (this.raw != null) return this;
            StringBuilder raw = new StringBuilder("");
            if (!isInnerClass() && implClassPath.contains("."))
                append(raw, level, "package {0};\n", implClassPath.substring(0, implClassPath.lastIndexOf(".")));
            StringBuilder implInterface, implMethodBody;
            appendRefAnnotations(implInterface = new StringBuilder(), implMethodBody = new StringBuilder(), level + 1);
            build(raw, level, implInterface);
            append(raw, level + 1, "{0}", implMethodBody.toString());
            StringBuilder innerType = new StringBuilder("");
            findInnerType(target, innerType, level + 1);
            if (innerType.length() > 0)
                raw.append(innerType);
            append(raw, level, "'}'\n");
            log(Diagnostic.Kind.NOTE, "!!!!!!!!!!!!!build->target:{0}", target);
            this.raw = raw.toString();
            return this;
        }

        public ExecutableElement findRealExecuteTypeElement(List<ExecutableElement> list) {
            for (ExecutableElement element : list) {
                if (!isAbstractOrInterface(element)) return element;
            }
            return list.get(0);
        }

        public void generateMethod(ExecutableElement method, StringBuilder methodBody, int level) {
            List<String> parameters = method.getParameters().stream().map(BaseProxyProcessor::getTypeFullName).collect(Collectors.toList());
            AtomicInteger atomicInteger = new AtomicInteger(0);
            String returnType = BaseProxyProcessor.getReturnFullType(method);
            append(methodBody, level, "public {0} {1}({2}) '{'",
                    returnType,
                    method.getSimpleName().toString(),
                    parameters.stream().map(s -> s + " arg" + atomicInteger.getAndIncrement()).collect(Collectors.joining(", ")));
            atomicInteger.set(0);
            append(methodBody, level + 1, "{0}{1}.super.{2}({3});",
                    returnType.equalsIgnoreCase("void") ? "" : "return ",
                    method.getEnclosingElement().toString(),
                    method.getSimpleName().toString(),
                    parameters.stream().map(s -> "arg" + atomicInteger.getAndIncrement()).collect(Collectors.joining(", "))
            );
            append(methodBody, level, "'}'");
        }

        public void findRefAnnotations(Map<String, List<ExecutableElement>> methods, StringBuilder annotation) {
            getMethods(target).forEach(element -> {
                methods.compute(element.toString(), (s, executableElements) -> {
                    if (executableElements == null) executableElements = new LinkedList<>();
                    executableElements.add(element);
                    return executableElements;
                });
            });
            findAnnotations(Implement.class).stream().findFirst().ifPresent(annotationMirror -> {
                List<AnnotationValue> list = getAnnotationValue(annotationMirror, "value");
                log(Diagnostic.Kind.NOTE, "!!!!!!!!!!!!!findRefAnnotations->list:{0}", list);
                for (AnnotationValue annotationValue : list) {
                    TypeElement typeElement = (TypeElement) ((DeclaredType) annotationValue.getValue()).asElement();
                    log(Diagnostic.Kind.NOTE, "!!!!!!!!!!!!!findRefAnnotations->typeElement:{0}", typeElement);
                    annotation.append(", ").append(typeElement.toString());
                    for (ExecutableElement method : getMethods(typeElement)) {
                        log(Diagnostic.Kind.NOTE, "!!!!!!!!!!!!!findRefAnnotations->method:{0}", method);
                        methods.compute(method.toString(), (s, executableElements) -> {
                            if (executableElements == null) executableElements = new LinkedList<>();
                            executableElements.add(method);
                            return executableElements;
                        });
                    }
                }
            });
            log(Diagnostic.Kind.NOTE, "!!!!!!!!!!!!!findRefAnnotations->methods:{0}", methods);
        }

        public void appendRefAnnotations(StringBuilder annotation, StringBuilder methodBody, int level) {
            Map<String, List<ExecutableElement>> methods = new HashMap<>();
            findRefAnnotations(methods, annotation);
            methods.forEach((element, executableElements) -> {
                if (executableElements.size() <= 1) return;
                ExecutableElement element1 = findRealExecuteTypeElement(executableElements);
                generateMethod(element1, methodBody, level);
            });
        }


        public void findInnerType(TypeElement aClass, StringBuilder builder, int level) {
            aClass.getEnclosedElements().stream().filter(element -> element instanceof TypeElement).map(element -> (TypeElement) element).forEach(typeElement -> {
                log(Diagnostic.Kind.NOTE, "!!!!!!!!!!!!!findInnerType->找内部类{0} --> {1}", aClass, typeElement);
                MainBean bean;
                if (!getAnnotations(typeElement, Database.Main.class).isEmpty())
                    bean = MainBean.find(typeElement, () -> new MainBean(typeElement));
                else if (!getAnnotations(typeElement, Database.Extra.class).isEmpty())
                    bean = MainBean.find(typeElement, () -> new ExtraBean(typeElement));
                else return;
                builder.append(bean.build(processingEnv, level).raw);
            });
        }


    }


    public static class ExtraBean extends MainBean {
        protected MainBean parentTarget;

        public ExtraBean(TypeElement typeElement) {
            super(typeElement);
            TypeElement typeElement1 = (TypeElement) ((DeclaredType) typeElement.getSuperclass()).asElement();
            if (getAnnotations(typeElement1, Database.Main.class).isEmpty()) {
                parentTarget = new MainBean(typeElement1);
            } else if (getAnnotations(typeElement1, Database.Extra.class).isEmpty()) {
                parentTarget = new ExtraBean(typeElement1);
            } else {
                throw new IllegalStateException("父类没有实现  Database.Main/Database.Extra");
            }
        }

        protected void build(StringBuilder raw, int level, StringBuilder implInterface) {
            append(raw, level, "public{0}class {1} extend {2} implements {3}{4} '{' \n",
                    isInnerClass() ? " static " : " ",
                    implClassName,
                    parentTarget.getTargetWrapperPath(),
                    target.getQualifiedName().toString(),
                    implInterface.toString());
            append(raw, level + 1, "public {0}(java.util.Map<java.lang.String, java.lang.Object> map) '{'", implClassName);
            append(raw, level + 2, "super(map);");
            append(raw, level + 1, "'}'\n");
        }

        public void findRefAnnotations(Map<String, List<ExecutableElement>> methods, StringBuilder annotation) {
            super.findRefAnnotations(methods, annotation);
            for (ExecutableElement method : getMethods(parentTarget.getTarget())) {
                methods.compute(method.toString(), (s, executableElements) -> {
                    if (executableElements == null) executableElements = new LinkedList<>();
                    executableElements.add(method);
                    return executableElements;
                });
            }
        }
    }
}
