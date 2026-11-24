package org.welisdoon.common.vertx;

import com.google.auto.service.AutoService;
import com.google.common.base.Supplier;
import com.google.common.base.Throwables;
import org.welisdoon.common.object.wrapper.WrapperBeanElement;
import org.welisdoon.common.object.wrapper.execute.BaseProxyProcessor;

import javax.annotation.processing.*;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.NestingKind;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.tools.Diagnostic;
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
@SupportedAnnotationTypes({"org.welisdoon.common.vertx.VertxServiceWrapper"})
@SupportedSourceVersion(SourceVersion.RELEASE_11)
public class VertxServiceWrapperProcessor extends AbstractProcessor {


    public void log(Diagnostic.Kind kind, String template, Object... objects) {
        processingEnv.getMessager().printMessage(kind, MessageFormat.format("{0} {1}", this.getClass().getName(), MessageFormat.format(template, objects)));
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        try {
            roundEnv.getElementsAnnotatedWith(VertxServiceWrapper.class).forEach(element -> {
                if (((TypeElement) element).getNestingKind() != NestingKind.TOP_LEVEL) return;
                if (((TypeElement) element).toString().contains("$")) return;
                VertxServiceWrapperBean mainBean = VertxServiceWrapperBean.find((TypeElement) element, () -> new VertxServiceWrapperBean((TypeElement) element));
                mainBean.build(processingEnv, 0);
                mainBean.write();
            });


        } catch (Throwable e) {
            processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, Throwables.getStackTraceAsString(e));
        }
        return true;
    }


    public static class VertxServiceWrapperBean extends WrapperBeanElement {
        static Map<String, VertxServiceWrapperBean> CACHE = new HashMap<>();
        String raw;

        public static VertxServiceWrapperBean find(TypeElement typeElement, Supplier<VertxServiceWrapperBean> supplier) {
            return CACHE.compute(typeElement.toString(), (s, mainBean) -> {
                if (mainBean == null) mainBean = supplier.get();
                return mainBean;
            });
        }

        @Override
        public String naming(TypeElement typeElement) {
            StringBuilder name = new StringBuilder(typeElement.toString());
            name = name.insert(name.lastIndexOf(".") + 1, "I");
            return name.toString();
        }


        public VertxServiceWrapperBean(TypeElement typeElement) {
            super(typeElement);
        }

        boolean isInnerClass() {
            return target.getNestingKind() != NestingKind.TOP_LEVEL;
        }

        @Override
        protected String getRaw() {
            return raw;
        }


        protected void build(StringBuilder raw, int level) {
            String value = getAnnotationValue(getAnnotations(target, VertxServiceWrapper.class).get(0), "address");
            append(raw, level, "@org.welisdoon.web.vertx.annotation.VertxServiceProxy(targetClass = \"{0}\", address = \"{1}\")", target.getQualifiedName().toString(), value);
            append(raw, level, "public interface {0}'{' \n", implClassName);
            for (ExecutableElement method : getMethods(target)) {
                if (method.getKind() != ElementKind.METHOD) continue;
                if (!method.getModifiers().contains(javax.lang.model.element.Modifier.PUBLIC)) continue;
                AtomicInteger atomicInteger = new AtomicInteger(0);
                append(raw, level + 1, "io.vertx.core.Future<{0}>{1}({2});",
                        Optional.of(method).map(executable -> {
                            TypeMirror returnType = executable.getReturnType();
                            TypeKind kind = returnType.getKind();
                            // void 直接返回
                            switch (kind) {
                                case VOID:
                                case BOOLEAN:
                                case BYTE:
                                case SHORT:
                                case FLOAT:
                                case DOUBLE:
                                case LONG:
                                    return returnType.toString().substring(0, 1).toUpperCase(Locale.ROOT) + returnType.toString().substring(1).toLowerCase(Locale.ROOT);
                                case INT:
                                    return "Integer";
                                case CHAR:
                                    return "Character";

                                // 引用类型
                                case DECLARED: {
                                    DeclaredType dt = (DeclaredType) returnType;
                                    TypeElement te = (TypeElement) dt.asElement();
                                    return te.getQualifiedName().toString();
                                }

                                // 数组
                                case ARRAY: {
                                    ArrayType at = (ArrayType) returnType;
                                    return at.getComponentType() + "[]";
                                }
                                // 基本类型 / 其他
                                default:
                                    return returnType.toString();
                            }
                        }).get(),
                        method.getSimpleName().toString(),
                        method.getParameters().stream().map(BaseProxyProcessor::getTypeFullName).map(s -> s + " arg" + atomicInteger.getAndIncrement()).collect(Collectors.joining(", ")));
            }
            append(raw, level, "'}'\n");
        }

        public VertxServiceWrapperBean build(ProcessingEnvironment processingEnv, int level) {
            setProcessingEnv(processingEnv);
            if (this.raw != null) return this;
            StringBuilder raw = new StringBuilder("");
            build(raw, level);
            log(Diagnostic.Kind.NOTE, "!!!!!!!!!!!!!build->target:{0}", target);
            this.raw = raw.toString();
            return this;
        }
    }
}
