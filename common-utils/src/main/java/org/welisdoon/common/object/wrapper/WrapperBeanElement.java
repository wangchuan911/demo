package org.welisdoon.common.object.wrapper;

import com.google.common.base.Throwables;

import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.*;
import javax.tools.Diagnostic;
import javax.tools.FileObject;
import java.io.Writer;
import java.lang.annotation.Annotation;
import java.text.MessageFormat;
import java.util.List;
import java.util.stream.Collectors;

/**
 * @Classname WrapperBeanElement
 * @Description TODO
 * @Author Septem
 * @Date 10:53
 */
public abstract class WrapperBeanElement {
    final protected TypeElement target;
    protected ProcessingEnvironment processingEnv;
    final protected String implClassPath;
    final protected String implClassName;

    public WrapperBeanElement setProcessingEnv(ProcessingEnvironment processingEnv) {
        this.processingEnv = processingEnv;
        return this;
    }


    public TypeElement getTarget() {
        return target;
    }

    public abstract String naming(TypeElement typeElement);

    public String getImplClassName(TypeElement typeElement) {
        String s = naming(typeElement);
        return s.substring(s.lastIndexOf(".") + 1);
    }

    public ProcessingEnvironment getProcessingEnv() {
        return processingEnv;
    }

    public List<AnnotationMirror> findAnnotations(Class<? extends Annotation> annotationClass) {
        return getAnnotations(target, annotationClass);
    }

    public static List<AnnotationMirror> getAnnotations(TypeElement target, Class<? extends Annotation> annotationClass) {
        String annotationClassName = annotationClass.getName().replace("$", ".");
        return target.getAnnotationMirrors().stream().filter(annotationMirror -> annotationClassName.equals(annotationMirror.getAnnotationType().toString())).collect(Collectors.toList());
    }

    public static <T> T getAnnotationValue(AnnotationMirror annotationMirror, String value) {
        return (T) annotationMirror.getElementValues().entrySet().stream().filter(entry -> entry.getKey().getSimpleName().toString().equals(value)).findFirst().map(entry -> {
            return entry.getValue().getValue();
        }).orElseThrow(() -> new IllegalStateException("没这个值:" + value));
    }

    public static boolean isAbstractOrInterface(ExecutableElement ee) {
        boolean isAbstractMethod = ee.getModifiers().contains(Modifier.ABSTRACT);
        if (isAbstractMethod) return true;
        if (ee.getEnclosingElement().getKind().isInterface() && !ee.isDefault()) return true;
        return false;
    }

    public WrapperBeanElement(TypeElement typeElement) {
        this.target = typeElement;
        this.implClassPath = naming(typeElement);
        this.implClassName = this.implClassPath.substring(this.implClassPath.lastIndexOf(".") + 1);
    }

    public static List<ExecutableElement> getMethods(TypeElement target) {
        return target.getEnclosedElements()
                .stream().filter(element -> element instanceof ExecutableElement && !element.getModifiers().contains(Modifier.STATIC))
                .map(element -> (ExecutableElement) element).collect(Collectors.toList());
    }

    public void log(Diagnostic.Kind kind, String template, Object... objects) {
        processingEnv.getMessager().printMessage(kind, MessageFormat.format("{0} {1}", this.getClass().getName(), MessageFormat.format(template, objects)));
    }

    protected void append(StringBuilder builder, int level, String template, Object... args) {
        builder.append("\n");
        for (int i = 0; i < level; i++) {
            builder.append("    ");
        }
        builder.append(MessageFormat.format(template, args));
    }

    protected abstract String getRaw();


    public String getTargetWrapperPath() {
        return implClassPath;
    }

    public void write() {
        try {
            log(Diagnostic.Kind.NOTE, "!!!!!!!!!!!!!{0}\n{1}", getTargetWrapperPath(), getRaw());
            FileObject fileObject = processingEnv.getFiler().createSourceFile(getTargetWrapperPath());
            try (Writer writer = fileObject.openWriter()) {
                writer.write(getRaw());
            }
            log(Diagnostic.Kind.NOTE, "!!!!!!!!!!!!!{0}", fileObject.toUri().getPath());
        } catch (Throwable e) {
            processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, Throwables.getStackTraceAsString(e));
        }
    }

    public String getPath() {
        Element element = target;
        StringBuilder s = new StringBuilder(implClassName);
        while ((element = element.getEnclosingElement()) instanceof TypeElement) {
            s.insert(0, ".").insert(0, getImplClassName((TypeElement) element));
        }
        s.insert(0, ".");
        s.insert(0, element.toString());
        return s.toString();
    }
}
