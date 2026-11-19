package org.welisdoon.common.object.wrapper.dao.base;

import com.alibaba.fastjson.JSONObject;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.MapUtils;
import org.welisdoon.common.JsonUtils;
import org.welisdoon.common.MyBatisUtils;
import org.welisdoon.common.object.PageList;
import org.welisdoon.common.object.wrapper.dao.annotation.Database;
import org.welisdoon.common.object.wrapper.dao.demo.IDemoLinkEntity;
import org.welisdoon.common.object.wrapper.dao.demo.IDemoRfsEntity;
import org.welisdoon.common.object.wrapper.database.DataSourceUtils;
import org.welisdoon.common.object.wrapper.database.PageFormat;
import org.welisdoon.common.object.wrapper.database.SqlBuilder;

import java.io.IOException;
import java.io.InputStream;
import java.text.MessageFormat;
import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * @Classname AnnotationBuildInfo
 * @Description TODO
 * @Author Septem
 * @Date 17:00
 */
public class AnnotationEntityBuilder implements IEntity.BuildInfo {
    static final Pattern COLUMN = Pattern.compile("(\\w+)\\.(\\w+)");
    static final Pattern TABLE = Pattern.compile("(\\w+\\.\\w+)\\s+(\\w+)");
    static final Map<Class<? extends IEntity>, List<AnnotationEntityBuilder>> cache = new HashMap<>();

    public final Class<? extends IEntity> type;
    Class<? extends IEntity> wrapType;
    final String name;
    final AnnotationEntityBuilder parent;
    final List<AnnotationEntityBuilder> children = new LinkedList<>();
    final Database.Part[] parts;
    final Database.Feature feature;
    final Map<String, List<Database.Relation>> relations;
    final SqlBuilder.SelectGroup selectGroup;
    final String id;
    final static Properties properties;

    static {
        properties = new Properties();
        try (InputStream resourceAsStream = AnnotationEntityBuilder.class.getResourceAsStream("/config/entity-mapper.properties")) {
            properties.load(resourceAsStream);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    protected AnnotationEntityBuilder(Class<? extends IEntity> aClass) {
        AnnotationEntityBuilder parent = null;
        type = aClass;
        if (!aClass.isInterface()) throw new IllegalStateException("只支持interface");
        for (Class<?> anInterface : aClass.getInterfaces()) {
            if (IEntity.class.isAssignableFrom(anInterface) && IEntity.class != anInterface) {
                parent = AnnotationEntityBuilder.get((Class<? extends IEntity>) anInterface);
                parent.children.add(this);
                break;
            }
        }
        cache.compute(getMain(aClass), (aClass1, buildInfos) -> {
            buildInfos = buildInfos != null ? buildInfos : new LinkedList<>();
            buildInfos.add(this);
            return buildInfos;
        });
        if (parent == null) {
            Database.Main main = aClass.getAnnotation(Database.Main.class);
            this.name = main.feature().alias();
            this.parts = main.parts();
            this.feature = main.feature();
            this.id = main.id();
        } else {
            Database.Extra extra = aClass.getAnnotation(Database.Extra.class);
            this.name = extra.feature().alias();
            this.parts = extra.parts();
            this.feature = extra.feature();
            this.id = parent.id;
        }
        this.parent = parent;
        this.relations = Arrays.stream(type.getAnnotationsByType(Database.Relation.class)).collect(Collectors.groupingBy(Database.Relation::alias));
        this.selectGroup = new SqlBuilder.SelectGroup();
    }


    static Matcher readTableInfo(String express) {
        Matcher tableMatcher = TABLE.matcher(express);
        tableMatcher.find();
        return tableMatcher;
    }

    static Matcher readColumnInfo(String express) {
        Matcher tableMatcher = COLUMN.matcher(express);
        tableMatcher.find();
        return tableMatcher;
    }

    public class DelayLoadEntity implements IEntity {
        IEntity wrapper;
        boolean loaded = false;
        public final AnnotationEntityBuilder builder;
        final Map<String, Object> params;

        DelayLoadEntity(AnnotationEntityBuilder buildInfo, Map<String, Object> map) {
            this.builder = buildInfo;
            this.params = map;
        }


        @Override
        public Map<String, Object> data() {
            return params;
        }

        @Override
        public String id() {
            return data().get(builder.id).toString();
        }

        public <T> T build() {
            if (!loaded) {
                loaded = true;
                wrapper = this.builder.toEntity(this);
            }
            return (T) wrapper;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o instanceof IEntity && Objects.equals(this.id(), ((IEntity) o).id())) {
                if (o instanceof DelayLoadEntity)
                    return this.builder.type.isAssignableFrom(((DelayLoadEntity) o).builder.type) || ((DelayLoadEntity) o).builder.type.isAssignableFrom(this.builder.type);
                return this.builder.type.isAssignableFrom(o.getClass());
            }
            return false;
        }

        @Override
        public int hashCode() {
            AnnotationEntityBuilder builder1 = this.builder;
            while (builder1.parent != null) {
                builder1 = builder1.parent;
            }
            return Objects.hash(builder1.type, id());
        }
    }

    public IEntity toEntity(DelayLoadEntity entity) {
        Set<String> keys = new HashSet<>();
        String key;
        for (SqlBuilder.SelectGroup.Member member : this.selectGroup) {
            if (member.query instanceof AnnotationEntityBuilder.SimpleQuery) {
                for (SqlBuilder.Property column : ((AnnotationEntityBuilder.SimpleQuery) member.query).select.columns) {
                    key = column.name;
                    if (entity.data().containsKey(key)) continue;
                    entity.data().put(key, member.query);
                    keys.add(key);
                }
            } else if (member.query instanceof AnnotationEntityBuilder.LazyQuery) {
                key = ((AnnotationEntityBuilder.LazyQuery) member.query).name;
                if (entity.data().containsKey(key)) continue;
                entity.data().put(key, member.query);
                keys.add(key);
            }
        }
        if (this.feature.express().length == 0 || Arrays.stream(this.feature.express()).allMatch(express -> {
            if (express.value().length == 0) return false;
            switch (express.operation()) {
                case Equal:
                    String value = Objects.toString(entity.value(express.attr()));
                    return Arrays.stream(express.value()).anyMatch(value::equals);
            }
            return false;
        })) {
            for (AnnotationEntityBuilder child : children) {
                IEntity entity1 = child.toEntity(entity);
                if (entity1 != null) {
                    return entity1;
                }
            }
            try {
                if (wrapType == null)
                    wrapType = (Class) Class.forName(properties.getProperty(this.type.getName().replace("$", ".")));
                return wrapType.getConstructor(Map.class).newInstance(entity.data());
            } catch (Throwable e) {
                throw new IllegalStateException(e.getMessage(), e);
            }
        }
        for (String s : keys) {
            entity.data().remove(s);
        }
        return null;
    }

    public static class QueryParameter {
        public boolean noExists = false;
        SqlBuilder.Select main;
        final String prefix;
        final Map<String, SqlBuilder.Column> colsRelMapper = new HashMap<>();
        SqlBuilder.Select exists;
        final Map<String, Object> condition;

        public QueryParameter(String prefix, Map<String, Object> condition) {
            this.condition = condition;
            this.prefix = prefix == null || prefix.isEmpty() ? "" : prefix.endsWith(".") ? prefix : prefix + '.';
        }

        public QueryParameter(Map<String, Object> condition) {
            this("", condition);
        }

        public QueryParameter subParameter(String prefix) {
            Map<String, Object> map = new HashMap();
            String key = prefix + ".";
            for (Map.Entry<String, Object> entry : condition.entrySet()) {
                if (entry.getKey().startsWith(key)) {
                    map.put(entry.getKey().substring(key.length()), entry.getValue());
                }
            }
            QueryParameter queryParameter = new QueryParameter(this.prefix + prefix, map);
            queryParameter.noExists = true;
            return queryParameter;
        }

        void addAttrToMapper(Database.Part part, SqlBuilder.Join join) {
            for (Database.Attr attr1 : part.attrs()) {
                for (SqlBuilder.Property property : join.columns) {
                    if (property.name.equals(attr1.alias())) {
                        colsRelMapper.put(attr1.alias(), property.column);
                    }
                }
            }
        }


    }

    protected List<Database.Attr> getRelAttr(Database.Part part, QueryParameter cache) {
        String alias = null;
        List<Database.Attr> relAttrs = null;
        for (Database.Attr attr : part.attrs()) {
            if (attr.relAttr().isEmpty()) continue;
            if (!cache.colsRelMapper.containsKey(attr.relAttr())) continue;
            alias = alias != null ? alias : readTableInfo(part.name()).group(2);
            relAttrs = relAttrs != null ? relAttrs : new LinkedList<>();
            relAttrs.add(attr);
        }
        if (CollectionUtils.isEmpty(relAttrs)) throw new IllegalStateException("存在未关联的对象" + part.name());
        return relAttrs;
    }

    protected void setExists(SqlBuilder.Select select, QueryParameter cache, Iterator<Database.Part> parts) {
        List<Database.Attr> relAttrs;
        Database.Part part;
        if (cache.exists != null) {
            return;
        }
        if (cache.noExists) {
            cache.exists = cache.main;
            return;
        } else if (parts.hasNext()) {
            part = parts.next();
            SqlBuilder.Exists exists = toExists(part, false);
            cache.exists = exists;
            //添加入参,更新strong
            initParameter(exists, cache, part);
            relAttrs = getRelAttr(part, cache);
            initCondition(exists, relAttrs, cache.colsRelMapper);
            select.conditions.add(exists);
        }
    }

    //
    // 生成 脚本
    //  select t1.col1
    //    from ta t1
    //   where exists (
    //         select 1
    //          from tb t2
    //          join tc t3 on t2.col1=t3.col1
    //          .....
    //         where t1.col1=t2.col1
    //   )
    // 只返回id
    protected void setFeatureCondition(SqlBuilder.Select select) {
        if (feature.express().length == 0) return;
        SqlBuilder.Property property;
        for (Database.Express express : feature.express()) {
            property = select.findProperty(express.attr());
            if (property != null) break;
            for (SqlBuilder.Join join : select.joins) {
                property = join.findProperty(express.attr());
                if (property != null) break;
            }
            if (property != null) break;
            for (SqlBuilder.Condition condition : select.conditions) {
                if (!(condition instanceof SqlBuilder.Exists)) continue;
                property = ((SqlBuilder.Exists) condition).findProperty(express.attr());
                if (property != null) break;
            }
            if (property == null) throw new IllegalStateException("没有找到对应的字段" + express.attr());
            property.column.join.conditions.add(new SqlBuilder.ConstCondition(property.column, "=", express.value()));
        }

    }

    protected void buildQuerySelect(QueryParameter cache) {
        final SqlBuilder.Select select;
        Database.Part part;
        Iterator<Database.Part> parts = Arrays.stream(this.parts).filter(Database.Part::required).iterator();

        initCondition(cache);
        if (parent == null) {
            part = parts.next();
            select = toSelect(part);
            String idKey = type.getAnnotation(Database.Main.class).id();
            select.propertyFilter = property -> idKey.equals(property.name);
            //添加入参,更新strong
            initParameter(select, cache, part);
            cache.main = select;
        } else {
            parent.buildQuerySelect(cache);
            select = cache.main;
        }
        setExists(select, cache, parts);
        for (; parts.hasNext(); ) {
            part = parts.next();
            toJoin(part, cache, cache.exists);
        }
        if (parts.hasNext()) throw new IllegalStateException("存在未关联的对象" + parts.next().name());

        parts = Arrays.stream(this.parts).filter(part1 -> !part1.required()).iterator();
        for (; parts.hasNext(); ) {
            part = parts.next();
            if (!hasParams(part, cache.condition)) continue;
            toJoin(part, cache, cache.exists);
        }

        if (parts.hasNext()) throw new IllegalStateException("存在未关联的对象" + parts.next().name());

        ;
        for (Map.Entry<String, List<Database.Relation>> stringListEntry : relations.entrySet()) {
            if (stringListEntry.getValue().size() == 1) {
                Database.Relation relation = stringListEntry.getValue().get(0);
                if (!hasParams(relation, cache.condition)) continue;
                AnnotationEntityBuilder annotationBuildInfo = AnnotationEntityBuilder.get(relation.target());
                QueryParameter cache1 = cache.subParameter(relation.alias());
                annotationBuildInfo.buildQuerySelect(cache1);
                SqlBuilder.Select select1 = cache1.main;
                SqlBuilder.WithAs.SelectAs as = select.addWithAs(cache.prefix, select1);
                Map<Database.AttrToAttr, SqlBuilder.Property> attrToAttrPropertyMap = new HashMap<>();
                SqlBuilder.Join join1 = withAsFindJoin(select, relation, attrToAttrPropertyMap);
                if (join1 == null) throw new IllegalStateException(as + "没有跟当前表有关联");
                attrToAttrPropertyMap.forEach((attrToAttr, property) -> {
                    initWithAsCondition(attrToAttr, property, as, join1);
                });
            } else {
                Set<String> selfAttr = getSelfAttr(stringListEntry.getValue());
                SqlBuilder.UnionExists exists = new SqlBuilder.UnionExists(false);
                SqlBuilder.Join join1 = Stream.of(Stream.of(cache.main), cache.main.joins.stream()).flatMap(stream -> stream).filter(join -> join.columns.stream().anyMatch(property -> selfAttr.contains(property.name))).reduce((join, join2) -> join2).orElseThrow(() -> new IllegalStateException("没有找到对应的属性:" + selfAttr));
                for (Database.Relation relation : stringListEntry.getValue()) {
                    AnnotationEntityBuilder annotationBuildInfo = AnnotationEntityBuilder.get(relation.target());
                    QueryParameter cache1 = cache.subParameter(relation.alias());
                    annotationBuildInfo.buildQuerySelect(cache1);
                    SqlBuilder.Select select1 = cache1.main;
                    exists.add(select1);
                    for (Database.AttrToAttr attrToAttr : relation.rel()) {
                        select1.conditions.add(new SqlBuilder.EqualCondition(select1.findProperty(attrToAttr.target()).column, join1.findProperty(attrToAttr.self()).column));
                    }
                }
                join1.conditions.add(exists);
            }

        }
        setFeatureCondition(select);
        /*System.out.println(type.getAnnotationsByType(Database.Relations2.class));
        Iterator<Database.Relation2> iterator2 = Arrays.stream(type.getAnnotationsByType(Database.Relation2.class)).iterator();
        while (iterator2.hasNext()) {
            Database.Relation2 relation2 = iterator2.next();
            if (!hasParams(relation2, cache.condition)) continue;
            SqlBuilder.UnionExists exists = new SqlBuilder.UnionExists(false);
            SqlBuilder.Join join1 = Stream.of(Stream.of(cache.main), cache.main.joins.stream()).flatMap(stream -> stream).filter(join -> join.columns.stream().anyMatch(property -> property.name.equals(relation2.selfAttr()))).findFirst().orElseThrow(() -> new IllegalStateException("没有找到对应的属性:" + relation2.selfAttr()));
            for (Database.AttrToAttr2 attrToAttr2 : relation2.rel()) {
                AnnotationBuildInfo annotationBuildInfo = AnnotationBuildInfo.get(attrToAttr2.targetType());
                QueryParameter cache1 = cache.subParameter(relation2.alias());
                annotationBuildInfo.buildQuerySelect(cache1);
                SqlBuilder.Select select1 = cache1.main;
                exists.add(select1);
                select1.conditions.add(new SqlBuilder.EqualCondition(select1.findProperty(attrToAttr2.targetAttr()).column, join1.findProperty(relation2.selfAttr()).column));
            }
            join1.conditions.add(exists);
        }*/
    }

    public Set<String> getSelfAttr(List<Database.Relation> value) {
        Iterator<String[]> iterator = value.stream().map(relation -> Arrays.stream(relation.rel()).map(Database.AttrToAttr::self).toArray(String[]::new)).iterator();
        String[] strings = iterator.next();
        while (iterator.hasNext()) {
            if (Arrays.equals(strings, iterator.next())) continue;
            throw new IllegalStateException("组合的方式的 Relation self要一致");
        }
        return Arrays.stream(strings).collect(Collectors.toSet());
    }


    void initCondition(QueryParameter queryParameter) {
        Map<String, Object> condition = queryParameter.condition;
        for (Database.Relation relation : type.getAnnotationsByType(Database.Relation.class)) {
            for (Database.AttrToAttr attrToAttr : relation.rel()) {
                String key = relation.alias() + "." + attrToAttr.target();
                if (condition.containsKey(key)) {
                    String key2 = attrToAttr.self();
//                    System.out.println(String.format("%s==>%s", key, key2));
                    condition.put(key2, condition.remove(key));
                }
            }
        }
        /*for (Database.Relation2 relation : type.getAnnotationsByType(Database.Relation2.class)) {
            for (Database.AttrToAttr2 attrToAttr2 : relation.rel()) {
                String key = relation.alias() + "." + attrToAttr2.targetAttr();
                if (condition.containsKey(key)) {
                    String key2 = relation.selfAttr();
                    System.out.println(String.format("%s==>%s", key, key2));
                    condition.put(key2, condition.remove(key));
                }
            }
        }*/
    }

    protected SqlBuilder.Join withAsFindJoin(SqlBuilder.Select select, Database.Relation relation, Map<Database.AttrToAttr, SqlBuilder.Property> attrToAttrPropertyMap) {
        SqlBuilder.Join join1 = null;
        for (Database.AttrToAttr attrToAttr : relation.rel()) {
            for (SqlBuilder.Condition condition : select.conditions) {
                if (condition instanceof SqlBuilder.Exists) {
                    withAsFindJoin((SqlBuilder.Exists) condition, relation, attrToAttrPropertyMap);
                }
            }
            for (SqlBuilder.Property property : select.columns) {
                if (attrToAttr.self().equals(property.name)) {
                    join1 = select;
                    attrToAttrPropertyMap.put(attrToAttr, property);
                }
            }
            for (SqlBuilder.Join join : select.joins) {
                for (SqlBuilder.Property property : join.columns) {
                    if (attrToAttr.self().equals(property.name)) {
                        join1 = join;
                        attrToAttrPropertyMap.put(attrToAttr, property);
                    }
                }
            }
        }
        return join1;
    }

    protected void initWithAsCondition(Database.AttrToAttr attrToAttr, SqlBuilder.Property property, SqlBuilder.WithAs.SelectAs as, SqlBuilder.Join join) {
        SqlBuilder.Exists exists = as.toExists(as.name, false);
        exists.conditions.add(new SqlBuilder.EqualCondition(property.column, Optional.ofNullable(exists.findProperty(attrToAttr.target())).orElseThrow(() -> new IllegalStateException("没有找到字段:" + attrToAttr.target())).column));
        join.conditions.add(exists);
    }

    protected boolean hasParams(Map<String, Object> params) {
        for (Database.Part part : parts) {
            for (Database.Attr attr : part.attrs()) {
                if (params.containsKey(attr.alias())) {
                    return true;
                }
            }
        }
        return false;
    }

    protected void buildQuerySelect(SqlBuilder.SelectGroup selectGroup) {
        Iterator<Database.Part> parts = Arrays.stream(this.parts).iterator();
        Database.Part part;
        if (parent == null) {
            part = parts.next();
            SqlBuilder.SelectGroup.Member member = new SqlBuilder.SelectGroup.Member();
            String idKey = type.getAnnotation(Database.Main.class).id();
            SimpleQuery query = new SimpleQuery(toSelect(part), idKey);
            member.level = SqlBuilder.SelectGroup.Level.Strong;
            member.query = query;
            selectGroup.add(member);

        }
        while (parts.hasNext()) {
            part = parts.next();
            SqlBuilder.SelectGroup.Member member = new SqlBuilder.SelectGroup.Member();
            SimpleQuery query = new SimpleQuery(toSelect(part), part.attrs());
            member.level = SqlBuilder.SelectGroup.Level.Strong;
            member.query = query;
            selectGroup.add(member);
        }
        Iterator<Database.Relation> iterator = Arrays.stream(type.getAnnotationsByType(Database.Relation.class)).iterator();
        while (iterator.hasNext()) {
            Database.Relation relation = iterator.next();
            AnnotationEntityBuilder annotationBuildInfo = get(relation.target());
            SqlBuilder.SelectGroup.Member member = new SqlBuilder.SelectGroup.Member();
            SqlBuilder.SelectGroup.Query query = relation.one2More() ? new LazyQuery2(annotationBuildInfo, relation) : new LazyQuery(annotationBuildInfo, relation);
            member.level = relation.one2More() ? SqlBuilder.SelectGroup.Level.Multi : SqlBuilder.SelectGroup.Level.Weak;
            member.query = query;
            selectGroup.add(member);
        }
    }


    public static <T extends IEntity> List<T> query(Class<T> type, Map<String, Object> params) {
        AnnotationEntityBuilder annotationBuildInfo = AnnotationEntityBuilder.get(type);
        return annotationBuildInfo.query(params);
    }

    public static <T extends IEntity> int count(Class<T> type, Map<String, Object> params) {
        AnnotationEntityBuilder annotationBuildInfo = AnnotationEntityBuilder.get(type);
        return annotationBuildInfo.count(params);
    }

    public static <T extends IEntity> T get(Class<T> type, Object id) {
        AnnotationEntityBuilder annotationBuildInfo = AnnotationEntityBuilder.get(type);
        return annotationBuildInfo.get(id);
    }

    public <T extends IEntity> T get(Object id) {
        Map<String, Object> map = new HashMap<>();
        map.put(this.id, id);
        return new DelayLoadEntity(this, map).build();
    }

    protected void toJoin(Database.Part part, QueryParameter cache, SqlBuilder.Select select) {
        List<Database.Attr> relAttrs = getRelAttr(part, cache);
        if (CollectionUtils.isEmpty(relAttrs)) throw new IllegalStateException("存在未关联的对象" + part.name());
        SqlBuilder.Join join = toJoin(part);
        //添加入参,更新strong
        initParameter(join, cache, part);
        //添加条件
        initCondition(join, relAttrs, cache.colsRelMapper);
        select.joins.add(join);
    }

    protected void initParameter(SqlBuilder.Join join, QueryParameter cache, Database.Part part) {
        join.addInputCondition(cache.condition, cache.prefix);
        cache.addAttrToMapper(part, join);
    }

    protected boolean hasParams(Database.Part part, Map<String, Object> params) {
        for (Database.Attr attr : part.attrs()) {
            if (attr.relAttr().isEmpty()) continue;
            if (params.containsKey(attr.alias())) return true;
        }
        return false;
    }

    protected boolean hasParams(Database.Relation relation, Map<String, Object> params) {
        String key = relation.alias() + ".";
        for (String s : params.keySet()) {
            if (s.startsWith(key)) {
                return true;
            }
        }
        return false;
    }

    /*protected boolean hasParams(Database.Relation2 relation, Map<String, Object> params) {
        String key = relation.alias() + ".";
        for (String s : params.keySet()) {
            if (s.startsWith(key)) {
                return true;
            }
        }
        return false;
    }*/


    protected void initCondition(SqlBuilder.Join join, List<Database.Attr> attrs, Map<String, SqlBuilder.Column> rel) {
        for (Database.Attr attr : attrs) {
            if (rel.containsKey(attr.relAttr())) {
                join.conditions.add(new SqlBuilder.EqualCondition(join.columns.stream().filter(property -> property.name.equals(attr.alias())).findFirst().orElseThrow(() -> new IllegalStateException("没有摘到字段：" + attr.alias())).column, rel.get(attr.relAttr())));
            }
        }
    }

    protected void initProperties(Database.Part part, SqlBuilder.Join join) {
        for (Database.Attr column : part.attrs()) {
            join.columns.add(new SqlBuilder.Property(new SqlBuilder.BaseColumn(join, column.name()), column.alias(), column.classType()));
        }
    }

    protected SqlBuilder.Join toJoin(Database.Part part) {
        Matcher matcher = readTableInfo(part.name());
        SqlBuilder.Join join = new SqlBuilder.Join(matcher.group(1), matcher.group(2));
        initProperties(part, join);
        return join;
    }

    protected SqlBuilder.Exists toExists(Database.Part part, boolean isNot) {
        Matcher matcher = readTableInfo(part.name());
        SqlBuilder.Exists select = new SqlBuilder.Exists(matcher.group(1), matcher.group(2), isNot);
        initProperties(part, select);
        return select;
    }

    protected SqlBuilder.Select toSelect(Database.Part part) {
        Matcher matcher = readTableInfo(part.name());
        SqlBuilder.Select select = new SqlBuilder.Select(matcher.group(1), matcher.group(2));
        initProperties(part, select);
        return select;
    }


    static Class<? extends IEntity> getMain(Class<? extends IEntity> aClass) {
        if (aClass.getAnnotation(Database.Main.class) != null) {
            return aClass;
        }
        for (Class<?> anInterface : aClass.getInterfaces()) {
            if (IEntity.class.isAssignableFrom(anInterface)) {
                return getMain((Class) anInterface);
            }
        }
        throw new IllegalStateException(aClass + "未定义Database.Main注解");
    }

    static AnnotationEntityBuilder get(Class<? extends IEntity> anInterface) {
        Class<? extends IEntity> aClass = getMain(anInterface);
        for (AnnotationEntityBuilder info : cache.getOrDefault(aClass, Collections.emptyList())) {
            if (info.type == anInterface) {
                return info;
            }
        }
        synchronized (cache) {
            for (AnnotationEntityBuilder info : cache.getOrDefault(aClass, Collections.emptyList())) {
                if (info.type == anInterface) {
                    return info;
                }
            }
            return new AnnotationEntityBuilder(anInterface);
        }
    }

    public static class SimpleQuery implements SqlBuilder.SelectGroup.Query {
        public SqlBuilder.Select select;
        public Set<String> relCols = new HashSet<>();

        protected SimpleQuery(SqlBuilder.Select select, String idKey) {
            this.select = select;
            SqlBuilder.Property property = Optional.ofNullable(select.findProperty(idKey)).orElseThrow(() -> new IllegalStateException("没有找到对应的属性:" + idKey));
            this.select.conditions.add(new SqlBuilder.EqualCondition(property.column, new SqlBuilder.Input(property.name, property.type)));
            relCols.add(idKey);
        }

        protected SimpleQuery(SqlBuilder.Select select, Database.Attr[] attrs) {
            this.select = select;
            for (Database.Attr attr : attrs) {
                if (attr.relAttr().isEmpty()) continue;
                SqlBuilder.Property property = Optional.ofNullable(select.findProperty(attr.alias())).orElseThrow(() -> new IllegalStateException("没有找到对应的属性:" + attr.alias()));
                this.select.conditions.add(new SqlBuilder.EqualCondition(property.column, new SqlBuilder.Input(attr.relAttr(), property.type)));
                relCols.add(attr.relAttr());
            }
        }


        @Override
        public void load(Map<String, Object> map) {

            relCols.forEach(s1 -> {
                if (map.get(s1) instanceof SqlBuilder.SelectGroup.Query)
                    ((SqlBuilder.SelectGroup.Query) map.get(s1)).load(map);
            });
            try {
                Optional<Map<String, Object>> first = DataSourceUtils.query(select, map).stream().findFirst();
                if (first.isPresent()) {
                    Map<String, Object> map2 = first.get();
                    map2.forEach((s1, o) -> {
                        map.compute(s1, (s2, o1) -> o1 instanceof SqlBuilder.SelectGroup.Query ? o : o1);
                    });
                } else {
                    Iterator<Map.Entry<String, Object>> iterator = map.entrySet().iterator();
                    while (iterator.hasNext()) {
                        Map.Entry<String, Object> next = iterator.next();
                        if (next.getValue() == this) next.setValue(null);
                    }
                }
            } catch (Throwable e) {
                throw new DataSourceUtils.SqlExecuteException(e);
            }
        }

        @Override
        public String toString() {
            return "\n简单加载:" + select + "\n";
        }
    }

    public static class LazyQuery implements SqlBuilder.SelectGroup.Query {
        final public String name;
        final public AnnotationEntityBuilder builder;
        final public Map<String, String> relCols = new HashMap<>();

        protected LazyQuery(AnnotationEntityBuilder buildInfo, Database.Relation relation) {
            this.builder = buildInfo;
            this.name = relation.alias();
            for (Database.AttrToAttr attrToAttr : relation.rel()) {
                relCols.put(attrToAttr.self(), attrToAttr.target());
            }
        }

        protected Map<String, Object> toMap(Map<String, Object> map) {
            Map<String, Object> map1 = new HashMap<>();
            relCols.forEach((s1, s2) -> {
                map1.put(s2, map.get(s1));
            });
            return map1;
        }

        @Override
        public void load(Map<String, Object> map) {
            Map<String, Object> map1 = toMap(map);
            map.put(name, builder.query(map1).stream().findFirst().orElse(null));
        }

        @Override
        public String toString() {
            return "\n懒加载[" + name + "]==>" + builder.type + "\n";
        }
    }

    public static class LazyQuery2 extends LazyQuery {

        protected LazyQuery2(AnnotationEntityBuilder buildInfo, Database.Relation relation) {
            super(buildInfo, relation);
        }

        @Override
        public void load(Map<String, Object> map) {
            Map<String, Object> map1 = toMap(map);
            map.put(name, builder.query(map1));
        }
    }

    protected void initSelectGroup() {
        if (selectGroup.size() == 0) {
            synchronized (this) {
                if (selectGroup.size() == 0) {
                    buildQuerySelect(selectGroup);
//                    System.out.println(selectGroup);
                }
            }
        }
    }

    protected <T extends IEntity> List<T> queryWithSql(String sql, Object... objects) {
        final String key = "\"" + this.id + "\"";
        if (!sql.contains(key))
            throw new IllegalStateException("入参不正确sql要返回 对象的id属性 xxxx AS " + key + "!");
        initSelectGroup();
        String s = selectGroup.stream().filter(member -> member.query instanceof SimpleQuery).findFirst().map(member -> ((SimpleQuery) member.query).select.toSchema()).orElse("default");
        JSONObject pageJson = new JSONObject();
        PageList.Prepare<DelayLoadEntity> prepare = new PageList.Prepare();
        prepare.queryFunction = page -> {
            try {
                pageJson.put("_page", page);
                PageFormat format = PageFormat.getFormat(null);
                String sqlNew = format.pageBody(sql);
                Object[] params = Arrays.copyOf(objects, objects.length + 2);
                for (MyBatisUtils.InputKey inputKey : MyBatisUtils.readSql(sqlNew)) {
                    sqlNew.replace(inputKey.name, "?");
                    params[params.length - 2] = JsonUtils.getKeyValueToBean(pageJson, inputKey.name, Long.class);
                }
                List<DelayLoadEntity> query = DataSourceUtils.query(s, sqlNew, params).stream().map(map -> new DelayLoadEntity(this, map)).collect(Collectors.toList());
                return query;
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                throw new DataSourceUtils.SqlExecuteException(e);
            }
        };
        prepare.countSupplier = () -> {
            try {
                List<Map<String, Object>> query = DataSourceUtils.query(s, MessageFormat.format("SELECT {0}\n  FROM (\n{1}\n) a", SqlBuilder.Select.count, sql), objects);
                if (!query.isEmpty())
                    return MapUtils.getIntValue(query.get(0), SqlBuilder.Select.count.name, 0);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                throw new DataSourceUtils.SqlExecuteException(e);
            }

            return 0;
        };
        prepare.containPredicate = collection -> {
            try {
                Object[] params = Arrays.copyOf(objects, objects.length + collection.size());
                StringJoiner joiner = new StringJoiner(",");
                Iterator<?> iterator = collection.iterator();
                int i = objects.length;
                while (iterator.hasNext() && i <= collection.size()) {
                    joiner.add("?");
                    params[i++] = iterator.next();
                }
                List<Map<String, Object>> query = DataSourceUtils.query(s, MessageFormat.format("SELECT {0}\n  FROM (\n{1}\n) a \n WHERE {2} IN ({3})", SqlBuilder.Select.count, sql, this.id, joiner.toString()), params);
                if (!query.isEmpty())
                    return MapUtils.getIntValue(query.get(0), SqlBuilder.Select.count.name, 0) == collection.size();
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                throw new DataSourceUtils.SqlExecuteException(e);
            }
            return false;
        };

        return new LazyEntityPageList<T>(new PageList<DelayLoadEntity>(prepare));
    }

    protected <T extends IEntity> List<T> query(final Map<String, Object> map2) {
        Map<String, Object> map1 = new HashMap<>(map2);
        QueryParameter queryParameter = new QueryParameter(map1);
        buildQuerySelect(queryParameter);
        SqlBuilder.Select select = queryParameter.main;
        System.out.print("sql:" + select + ";");
        initSelectGroup();
        final Predicate<SqlBuilder.Property>
                COUNT_FILTER = property -> property == SqlBuilder.Select.count,
                ID_FILTER = property -> Objects.equals(property.name, this.id);
        PageList.Prepare<DelayLoadEntity> prepare = new PageList.Prepare();
        prepare.queryFunction = page -> {
            try {
                map1.put("_page", page);
                select.page = page;
                select.propertyFilter = ID_FILTER;
                List<DelayLoadEntity> query = DataSourceUtils.query(select, map1).stream().map(map -> new DelayLoadEntity(this, map)).collect(Collectors.toList());
                return query;
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                throw new DataSourceUtils.SqlExecuteException(e);
            }
        };
        prepare.countSupplier = () -> {
            select.propertyFilter = COUNT_FILTER;
            select.page = null;
            try {
                List<Map<String, Object>> query = DataSourceUtils.query(select, map1);
                if (!query.isEmpty())
                    return MapUtils.getIntValue(query.get(0), SqlBuilder.Select.count.name, 0);
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                throw new DataSourceUtils.SqlExecuteException(e);
            }

            return 0;
        };

        final SqlBuilder.Property property = select.columns.stream().filter(ID_FILTER).findFirst().orElseThrow(() -> new IllegalStateException("不存在id键"));
        final String key = "contain_" + property.name;
        final SqlBuilder.InputCondition inputCondition = new SqlBuilder.InputCondition(property.column, key, property.type, List.of());
        prepare.containPredicate = collection -> {
            synchronized (select) {
                select.conditions.add(inputCondition);
                map1.put(key, collection);
                try {
                    return prepare.countSupplier.get() == collection.size();
                } finally {
                    map1.remove(key);
                    select.conditions.remove(inputCondition);
                }
            }

        };
        return new LazyEntityPageList<T>(new PageList<DelayLoadEntity>(prepare));
    }

    protected int count(Map<String, Object> map1) {
        QueryParameter queryParameter = new QueryParameter(map1);
        buildQuerySelect(queryParameter);
        SqlBuilder.Select select = queryParameter.main;
        select.propertyFilter = property -> property == SqlBuilder.Select.count;
        select.page = null;
//        System.out.println(select);
        try {
            List<Map<String, Object>> query = DataSourceUtils.query(select, map1);
            if (query.isEmpty()) return 0;
            return MapUtils.getIntValue(query.get(0), SqlBuilder.Select.count.name, 0);
        } catch (Throwable e) {
            e.printStackTrace();
            return 0;
        }
    }

    public static void main(String[] args) {
        query(IDemoLinkEntity.class, Map.of("id", 1, "link2Parent.link.code", 3, "link2Children.link.code", 4));
        query(IDemoRfsEntity.class, Map.of("id", 1, "res.entity.code", 3));
        count(IDemoLinkEntity.class, Map.of("id", 1, "link2Parent.link.code", 3, "link2Children.link.code", 4));
        count(IDemoRfsEntity.class, Map.of("id", 1, "res.entity.code", 3));
    }
}
