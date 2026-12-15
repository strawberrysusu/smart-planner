package com.planner.config;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import javax.sql.DataSource;

import org.hibernate.boot.Metadata;
import org.hibernate.boot.model.relational.Namespace;
import org.hibernate.boot.spi.BootstrapContext;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.integrator.spi.Integrator;
import org.hibernate.jpa.boot.spi.IntegratorProvider;
import org.hibernate.mapping.Column;
import org.hibernate.mapping.Index;
import org.hibernate.mapping.Table;
import org.hibernate.mapping.UniqueKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// 운영 서버도 ddl-auto=update 로 없는 표·열·색인·중복 금지 키를 스스로 만든다. 그런데 만들다
// 실패해도 서버는 그냥 켜진다.
// 예: 이미 같은 값이 두 줄 있는 표에 "중복 금지 키"를 거는 일은 MySQL 이 거절하는데,
// Hibernate 는 이 실패를 로그에 남기지도 않는다.
@Component
public class SchemaCheck implements HibernatePropertiesCustomizer {

    private static final Logger log = LoggerFactory.getLogger(SchemaCheck.class);

    record ExpectedTable(String name, Set<String> columns, List<ExpectedIndex> indexes, List<Set<String>> uniqueKeys) {
    }

    record ExpectedIndex(String name, List<String> columns) {
    }

    record FoundIndex(String name, boolean unique, List<String> columns) {
    }

    private final DataSource dataSource;
    private volatile List<ExpectedTable> expected;

    public SchemaCheck(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void customize(Map<String, Object> properties) {
        Integrator catcher = new Integrator() {
            @Override
            public void integrate(Metadata metadata, BootstrapContext bootstrapContext,
                    SessionFactoryImplementor sessionFactory) {
                expected = describe(metadata);
            }
        };
        properties.put("hibernate.integrator_provider", (IntegratorProvider) () -> List.of(catcher));
    }

    @EventListener(ApplicationReadyEvent.class)
    public void checkOnStartup() {
        report(dataSource);
    }

    List<String> report(DataSource target) {
        try {
            List<String> missing = findMissing(target);
            if (missing == null) {
                log.warn("DB 모양 확인: 엔티티 정보를 받지 못해서 확인하지 못했습니다. (서버는 그대로 켭니다)");
            } else if (missing.isEmpty()) {
                log.info("DB 모양 확인: 엔티티가 기대하는 표 {}개와 그 열·색인·중복 금지 키가 모두 있습니다.", expected.size());
            } else {
                log.error("DB 모양 확인: 엔티티가 기대하는 것 중 DB 에 없는 것 {}개 - {}. 서버는 그대로 켜지만 이것을 쓰는 기능이 오류를 내거나 "
                        + "중복을 막지 못할 수 있습니다. DB 를 백업한 뒤 빠진 것을 만들어 주세요 (중복 금지 키는 먼저 겹친 줄을 정리해야 걸립니다).",
                        missing.size(), String.join(", ", missing));
            }
            return missing;
        } catch (Exception e) {
            log.warn("DB 모양 확인을 하지 못했습니다. (서버는 그대로 켭니다) 까닭: {}", e.toString());
            return null;
        }
    }

    List<String> findMissing(DataSource target) throws SQLException {
        List<ExpectedTable> tables = expected;
        if (tables == null) {
            return null;
        }
        try (Connection connection = target.getConnection()) {
            DatabaseMetaData meta = connection.getMetaData();
            String catalog = connection.getCatalog();
            String schema = connection.getSchema();
            Map<String, String> tableNames = new HashMap<>();
            Map<String, Set<String>> columns = new HashMap<>();
            try (ResultSet rows = meta.getColumns(catalog, schema, "%", "%")) {
                while (rows.next()) {
                    String table = rows.getString("TABLE_NAME");
                    tableNames.putIfAbsent(lower(table), table);
                    columns.computeIfAbsent(lower(table), key -> new HashSet<>()).add(lower(rows.getString("COLUMN_NAME")));
                }
            }

            List<String> missing = new ArrayList<>();
            for (ExpectedTable table : tables) {
                Set<String> found = columns.get(table.name());
                if (found == null) {
                    missing.add("표 " + table.name());
                    continue;
                }
                for (String column : table.columns()) {
                    if (!found.contains(column)) {
                        missing.add("열 " + table.name() + "." + column);
                    }
                }
                List<FoundIndex> indexes = readIndexes(meta, catalog, schema, tableNames.get(table.name()));
                for (ExpectedIndex index : table.indexes()) {
                    boolean present = indexes.stream()
                            .anyMatch(f -> f.name().equals(index.name()) || f.columns().equals(index.columns()));
                    if (!present) {
                        missing.add("색인 " + table.name() + "." + index.name() + "(" + String.join(", ", index.columns()) + ")");
                    }
                }
                for (Set<String> key : table.uniqueKeys()) {
                    boolean present = indexes.stream().anyMatch(f -> f.unique() && new HashSet<>(f.columns()).equals(key));
                    if (!present) {
                        missing.add("중복 금지 키 " + table.name() + "(" + String.join(", ", key) + ")");
                    }
                }
            }
            return missing;
        }
    }

    private static List<FoundIndex> readIndexes(DatabaseMetaData meta, String catalog, String schema, String table)
            throws SQLException {
        Map<String, Boolean> unique = new LinkedHashMap<>();
        Map<String, TreeMap<Short, String>> columns = new LinkedHashMap<>();
        try (ResultSet rows = meta.getIndexInfo(catalog, schema, table, false, true)) {
            while (rows.next()) {
                String name = rows.getString("INDEX_NAME");
                String column = rows.getString("COLUMN_NAME");
                if (name == null || column == null) {
                    continue;
                }
                unique.put(lower(name), !rows.getBoolean("NON_UNIQUE"));
                columns.computeIfAbsent(lower(name), key -> new TreeMap<>()).put(rows.getShort("ORDINAL_POSITION"), lower(column));
            }
        }
        List<FoundIndex> found = new ArrayList<>();
        for (Map.Entry<String, TreeMap<Short, String>> entry : columns.entrySet()) {
            found.add(new FoundIndex(entry.getKey(), unique.get(entry.getKey()), new ArrayList<>(entry.getValue().values())));
        }
        return found;
    }

    static List<ExpectedTable> describe(Metadata metadata) {
        List<ExpectedTable> tables = new ArrayList<>();
        for (Namespace namespace : metadata.getDatabase().getNamespaces()) {
            for (Table table : namespace.getTables()) {
                if (!table.isPhysicalTable()) {
                    continue;
                }
                Set<String> columns = new LinkedHashSet<>();
                List<Set<String>> uniqueKeys = new ArrayList<>();
                for (Column column : table.getColumns()) {
                    columns.add(lower(column.getName()));
                    if (column.isUnique()) {
                        addOnce(uniqueKeys, Set.of(lower(column.getName())));
                    }
                }
                List<ExpectedIndex> indexes = new ArrayList<>();
                for (Index index : table.getIndexes().values()) {
                    List<String> indexColumns = new ArrayList<>();
                    for (Column column : index.getColumns()) {
                        indexColumns.add(lower(column.getName()));
                    }
                    indexes.add(new ExpectedIndex(lower(index.getName()), indexColumns));
                }
                for (UniqueKey key : table.getUniqueKeys().values()) {
                    Set<String> keyColumns = new LinkedHashSet<>();
                    for (Column column : key.getColumns()) {
                        keyColumns.add(lower(column.getName()));
                    }
                    if (!keyColumns.isEmpty()) {
                        addOnce(uniqueKeys, keyColumns);
                    }
                }
                tables.add(new ExpectedTable(lower(table.getName()), columns, indexes, uniqueKeys));
            }
        }
        return tables;
    }

    List<ExpectedTable> expectedTables() {
        return expected;
    }

    private static void addOnce(List<Set<String>> keys, Set<String> key) {
        if (!keys.contains(key)) {
            keys.add(key);
        }
    }

    private static String lower(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }

}
