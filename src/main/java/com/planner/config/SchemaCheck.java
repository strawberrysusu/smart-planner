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

// 서버가 켜진 뒤 한 번, DB 의 실제 표 모양이 자바 엔티티가 기대하는 모양과 같은지 확인한다 (독립 리뷰 B4).
//
// 운영 서버도 ddl-auto=update 로 없는 표·열·색인·중복 금지 키를 스스로 만든다. 그런데 만들다 실패해도 서버는 그냥 켜진다.
// 예: 이미 같은 값이 두 줄 있는 표에 "중복 금지 키"를 거는 일은 MySQL 이 거절하는데, Hibernate 는 이 실패를 로그에 남기지도 않는다.
// 그러면 그 키에 기대던 코드(한 사람이 두 팀에 들어가지 못하게 막기 등)가 아무도 모르게 무너진다.
// 그래서 켜진 뒤 DB 가 스스로 알려 주는 표 정보(MySQL 은 information_schema, JDBC 의 DatabaseMetaData 로 읽는다)를 읽어서,
// 엔티티가 기대하는 표, 열, 색인, 중복 금지 키가 모두 있는지 본다.
// - 빠진 것이 있으면 ERROR 한 줄에 모두 적는다 ("DB 모양 확인:" 으로 시작). 배포 뒤 로그에서 이 줄을 찾으면 된다
// - 모두 있으면 INFO 한 줄
// - 확인 자체를 못 하면(DB 연결 실패 등) WARN 한 줄
// 어느 경우에도 서버를 멈추지 않는다. 빠진 것이 있어도 나머지 기능은 쓸 수 있고, 사람이 DB 를 백업한 뒤 고치는 것이 안전하다.
// 엔티티가 기대하는 모양은 손으로 적어 두지 않고 Hibernate 가 표를 만들 때 쓰는 정보에서 그대로 받는다 (새 엔티티·열도 저절로 확인된다).
// 열의 종류나 길이(varchar(50) → 100 등)는 보지 않는다
@Component
public class SchemaCheck implements HibernatePropertiesCustomizer {

    private static final Logger log = LoggerFactory.getLogger(SchemaCheck.class);

    // 엔티티가 기대하는 표 하나. 이름은 모두 소문자 (MySQL 은 소문자, 테스트용 H2 는 대문자로 적어서 소문자로 맞춰 비교한다)
    record ExpectedTable(String name, Set<String> columns, List<ExpectedIndex> indexes, List<Set<String>> uniqueKeys) {
    }

    // 엔티티가 기대하는 색인 하나 (예: idx_schedules_user_date (user_id, schedule_date))
    record ExpectedIndex(String name, List<String> columns) {
    }

    // DB 에 실제로 있는 색인 하나
    record FoundIndex(String name, boolean unique, List<String> columns) {
    }

    private final DataSource dataSource;
    // Hibernate 가 표를 만들 때 쓴 정보에서 뽑은, 엔티티가 기대하는 표들 (서버가 켜지는 도중에 채워진다)
    private volatile List<ExpectedTable> expected;

    public SchemaCheck(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    // 스프링이 Hibernate 를 준비할 때 부른다. Hibernate 가 표 정보를 다 만든 뒤 그 정보를 받아 두는 장치(Integrator)를 끼워 넣는다
    @Override
    public void customize(Map<String, Object> properties) {
        Integrator catcher = new Integrator() {
            @Override
            public void integrate(Metadata metadata, BootstrapContext bootstrapContext,
                    SessionFactoryImplementor sessionFactory) {
                expected = describe(metadata);
            }
        };
        // "hibernate.integrator_provider" = Hibernate 에 장치를 더하는 설정 이름 (EntityManagerFactoryBuilderImpl.INTEGRATOR_PROVIDER)
        properties.put("hibernate.integrator_provider", (IntegratorProvider) () -> List.of(catcher));
    }

    // 서버가 다 켜진 뒤 한 번 확인하고 로그를 남긴다
    @EventListener(ApplicationReadyEvent.class)
    public void checkOnStartup() {
        report(dataSource);
    }

    // 확인하고 로그를 남긴다. 무슨 일이 있어도 예외를 밖으로 던지지 않는다. 빠진 것들(없으면 빈 목록, 확인하지 못했으면 null)을 돌려준다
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

    // 엔티티가 기대하는 것 중 이 DB 에 없는 것들을 사람이 읽을 글자로 돌려준다. 예: "열 schedules.revision", "표 goals".
    // 엔티티 정보를 아직 받지 못했으면 null
    List<String> findMissing(DataSource target) throws SQLException {
        List<ExpectedTable> tables = expected;
        if (tables == null) {
            return null;
        }
        try (Connection connection = target.getConnection()) {
            DatabaseMetaData meta = connection.getMetaData();
            String catalog = connection.getCatalog();
            String schema = connection.getSchema();
            // 표 이름(소문자) → DB 에 적힌 표 이름 그대로, 그 표의 열들(소문자). 이 DB(스키마)의 열을 한 번에 읽는다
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
                    // 이름이 같거나, 이름은 달라도 같은 열을 같은 차례로 묶은 색인이 있으면 있는 것으로 본다
                    boolean present = indexes.stream()
                            .anyMatch(f -> f.name().equals(index.name()) || f.columns().equals(index.columns()));
                    if (!present) {
                        missing.add("색인 " + table.name() + "." + index.name() + "(" + String.join(", ", index.columns()) + ")");
                    }
                }
                for (Set<String> key : table.uniqueKeys()) {
                    // 중복 금지 키는 이름이 Hibernate 버전마다 달라질 수 있어서, 같은 열들을 묶은 "중복 금지" 색인이 있는지로 본다
                    boolean present = indexes.stream().anyMatch(f -> f.unique() && new HashSet<>(f.columns()).equals(key));
                    if (!present) {
                        missing.add("중복 금지 키 " + table.name() + "(" + String.join(", ", key) + ")");
                    }
                }
            }
            return missing;
        }
    }

    // 한 표의 색인들. MySQL 은 information_schema.STATISTICS(SHOW INDEX)의 내용이다
    private static List<FoundIndex> readIndexes(DatabaseMetaData meta, String catalog, String schema, String table)
            throws SQLException {
        Map<String, Boolean> unique = new LinkedHashMap<>();
        Map<String, TreeMap<Short, String>> columns = new LinkedHashMap<>();
        // 마지막 true = 정확한 통계는 필요 없다 (빨리 읽기)
        try (ResultSet rows = meta.getIndexInfo(catalog, schema, table, false, true)) {
            while (rows.next()) {
                String name = rows.getString("INDEX_NAME");
                String column = rows.getString("COLUMN_NAME");
                if (name == null || column == null) {
                    // 표 전체의 통계 줄 (색인이 아님)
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

    // Hibernate 가 표를 만들 때 쓰는 정보에서 표, 열, 색인, 중복 금지 키를 뽑는다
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
                    // @Column(unique = true) 인 열 (users.email, teams.invite_code, team_members.user_id)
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
                // @Table(uniqueConstraints = ...) 로 건 중복 금지 키 (labels(user_id, name) 등)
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

    // 엔티티가 기대하는 표들 (자동 테스트가 확인할 때 쓴다). 아직 받지 못했으면 null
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
