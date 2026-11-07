package org.welisdoon.common.object.wrapper.dao.annotation;

/**
 * @Classname Implement
 * @Description TODO
 * @Author Septem
 * @Date 15:32
 */
public @interface Implement {
    Class<?>[] value() default {};
}
