package org.welisdoon.common.object.wrapper.dao.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * @Classname Implement
 * @Description TODO
 * @Author Septem
 * @Date 15:32
 */

@Target({ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface Implement {
    Class<?>[] value() default {};
}
