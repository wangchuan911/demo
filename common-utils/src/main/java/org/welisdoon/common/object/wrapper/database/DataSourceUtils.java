package org.welisdoon.common.object.wrapper.database;

import org.welisdoon.common.JsonUtils;
import org.welisdoon.common.MyBatisUtils;
import org.welisdoon.common.ObjectUtils;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

/**
 * @Classname DataSourceUtils
 * @Description TODO
 * @Author Septem
 * @Date 10:46
 */
public interface DataSourceUtils {
    Map<String, String> ALIAS_TO_SCHEMA = new HashMap<>();

    static List<Map<String, Object>> query(SqlBuilder.Select select, Map<String, Object> map) throws SQLException, NoSuchFieldException {
        QueryHandler queryHandler = DefaultQueryHandler.INSTANCE;
        return queryHandler.query(select, map);
    }

    static String toSchema(String alias) {
        return ALIAS_TO_SCHEMA.getOrDefault(alias, alias);
    }

    interface QueryHandler {
        List<Map<String, Object>> query(SqlBuilder.Select select, Map<String, Object> map);

        void close();
    }

    final class DefaultQueryHandler implements QueryHandler {
        public static final DefaultQueryHandler INSTANCE = new DefaultQueryHandler();
        Map<String, DataSource> MAP = new HashMap<>();
        ThreadLocal<Map<String, ConnectionLocal>> LOCAL2 = new InheritableThreadLocal<>();

        private DefaultQueryHandler() {

        }

        public void add(String alias, String schema, DataSource dataSource) {
            MAP.put(alias, dataSource);
            ALIAS_TO_SCHEMA.put(alias, schema);
        }

        public static class ConnectionLocal {
            Connection connection;
            Map<String, PreparedStatement> statementMap;

            public ConnectionLocal(Connection connection) {
                this.connection = connection;
            }

            public boolean isClosed() {
                try {
                    return connection == null || connection.isClosed();
                } catch (SQLException throwables) {
                    throwables.printStackTrace();
                    return true;
                }
            }

            public void close() {
                statementMap.forEach((s, preparedStatement) -> {
                    try {
                        if (preparedStatement == null || preparedStatement.isClosed()) return;
                        preparedStatement.close();
                    } catch (SQLException throwables) {
                        throwables.printStackTrace();
                    }
                });
                try {
                    if (connection == null || connection.isClosed()) return;
                    connection.close();
                } catch (SQLException throwables) {
                    throwables.printStackTrace();
                }
            }
        }

        public Connection getConnect(String name) throws SQLException {
            Map<String, ConnectionLocal> connectionMap = ObjectUtils.getValueOrNewSafe(LOCAL2, HashMap::new);
            return ObjectUtils.getMapValueOrNewSafe(connectionMap, name, () -> {
                if (!MAP.containsKey(name)) throw new IllegalStateException(String.format("没有找到[%s]的数据库", name));
                return new ConnectionLocal(MAP.get(name).getConnection());
            }).connection;
        }

        public void close() {
            Optional.ofNullable(LOCAL2.get()).ifPresent(map -> map.forEach((s, connection) -> {
                connection.close();
            }));
        }

        @Override
        public List<Map<String, Object>> query(SqlBuilder.Select select, Map<String, Object> map) {
            try {
                String sql = select.toString();
                String sqlShow = select.toString();
                List<MyBatisUtils.InputKey> inputKeys = new LinkedList<>();
                for (MyBatisUtils.InputKey inputKey : MyBatisUtils.readSql(select.toString())) {
                    sql = sql.replace(inputKey.fullName, inputKey.valueChangeSqlInput());
                    inputKey.value = JsonUtils.getValue(map, inputKey.name);
                    inputKeys.add(inputKey);
                    sqlShow = sqlShow.replace(inputKey.fullName, inputKey.valueChangeSqlValue());
                }
                System.out.println(sqlShow);
                Connection connection = getConnect(select.toSchema());
                PreparedStatement preparedStatement = connection.prepareStatement(sql);
                int index = 1;
                for (MyBatisUtils.InputKey inputKey : inputKeys) {
                    Iterator<Object> valueIterator = inputKey.getValueIterator();
                    while (valueIterator.hasNext()) {
                        MyBatisUtils.setVal(preparedStatement, index++, inputKey.type, valueIterator.next());
                    }
                }
                preparedStatement.setQueryTimeout(60);
                ResultSet resultSet = preparedStatement.executeQuery();
                List<Map<String, Object>> list = new LinkedList<>();
                Map<String, Object> row;
                while (resultSet.next()) {
                    row = new HashMap<>();
                    list.add(row);
                    for (SqlBuilder.Property column : select.columns) {
                        if (!select.propertyFilter.test(column)) continue;
                        row.put(column.name, resultSet.getObject(column.name));
                    }
                    for (SqlBuilder.Join join : select.joins) {
                        for (SqlBuilder.Property column : join.columns) {
                            if (!select.propertyFilter.test(column)) continue;
                            row.put(column.name, resultSet.getObject(column.name));
                        }
                    }
                }
                return list;
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new SqlExecuteException(e);
            }
        }
    }

    class SqlExecuteException extends RuntimeException {
        SqlExecuteException(Throwable e) {
            super(e.getMessage(), e);
        }
    }
}
