package org.welisdoon.common.object.wrapper.database;

import javax.sql.DataSource;
import java.lang.reflect.Field;
import java.text.MessageFormat;
import java.util.function.Function;

/**
 * @Classname PageFormat
 * @Description TODO
 * @Author Septem
 * @Date 11:34
 */
public enum PageFormat {
    mysql(s -> MessageFormat.format("{0} limit '{'_page.pageSize,jdbcType=NUMERIC'}' offset #'{'_page.start,jdbcType=NUMERIC'}'-1", s)),

    oracle((s) -> MessageFormat.format("select * from (select rownum as rn_1,* from ( \n{0} \n) where rownum<='{'_page.end,jdbcType=NUMERIC'}' ) and rn_1 > '{'_page.start,jdbcType=NUMERIC'}'", s)),

    postgresql((s) -> MessageFormat.format("{0} limit #'{'_page.pageSize,jdbcType=NUMERIC'}' offset #'{'_page.start,jdbcType=NUMERIC'}'-1", s));

    PageFormat(Function<String, String> body) {
        this.bodyChanger = body;
    }

    static String PAGE = "_page.";
    final Function<String, String> bodyChanger;


    public String pageBody(String s) {
        return bodyChanger.apply(s);
    }

    static Field druidField;

    public static PageFormat getFormat(DataSource dataSource) {
        if (dataSource != null)
            try {
                String className = dataSource.getClass().getName();
                if (className.startsWith("com.alibaba.druid")) {
                    if (druidField == null) {
                        druidField = dataSource.getClass().getDeclaredField("driverClass");
                        druidField.setAccessible(true);
                    }
                    className = (String) druidField.get(dataSource);
                }
                for (PageFormat value : values()) {
                    if (className.contains(value.name())) {
                        return value;
                    }
                }
            } catch (Throwable throwables) {
                throwables.printStackTrace();
            }
        return postgresql;
    }

}
