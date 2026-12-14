package com.planner.auth;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.sql.DataSource;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("prod")
@Lazy(false)
@DependsOn("entityManagerFactory")
class GooglePairSchemaGuard implements InitializingBean {
    private static final String TABLE = "google_account_pairs";
    private static final List<String> COLUMNS = List.of("primary_user_id", "alternate_user_id");
    private final DataSource dataSource;

    GooglePairSchemaGuard(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void afterPropertiesSet() {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData meta = connection.getMetaData();
            Namespace current = new Namespace(connection.getCatalog(), connection.getSchema());
            String table = identifier(meta, TABLE);
            if (!current.hasTable(meta, table)) {
                throw new IllegalStateException("현재 데이터베이스에 " + TABLE + " 테이블이 없습니다.");
            }
            var indexes = current.uniqueIndexes(meta, table);
            var keys = current.foreignKeys(meta, table);
            List<String> problems = new ArrayList<>();
            for (String column : COLUMNS) {
                if (!indexes.containsValue(List.of(column))) {
                    problems.add("UNIQUE (" + column + ") 누락");
                }
                var expected = List.of(new ForeignKeyColumn(column, true));
                if (keys.values().stream().filter(expected::equals).count() != 1) {
                    problems.add("FOREIGN KEY (" + column + ") REFERENCES users(id) 1개 필요");
                }
            }
            if (!problems.isEmpty()) {
                throw new IllegalStateException(TABLE + " 제약 조건 오류: " + String.join(", ", problems));
            }
        } catch (SQLException e) {
            throw new IllegalStateException(TABLE + " 스키마를 검증하지 못했습니다.", e);
        }
    }

    private static String identifier(DatabaseMetaData meta, String name) throws SQLException {
        return meta.storesUpperCaseIdentifiers() ? name.toUpperCase(Locale.ROOT) : name;
    }

    private record ForeignKeyColumn(String column, boolean referencesUserId) {}

    private record Namespace(String catalog, String schema) {
        Namespace {
            if (catalog == null && schema == null) {
                throw new IllegalStateException(TABLE + "의 현재 데이터베이스를 확인할 수 없습니다.");
            }
        }

        boolean matches(ResultSet rows, String prefix, String table) throws SQLException {
            return table.equals(rows.getString(prefix + "TABLE_NAME"))
                    && (catalog == null || catalog.equals(rows.getString(prefix + "TABLE_CAT")))
                    && (schema == null || schema.equals(rows.getString(prefix + "TABLE_SCHEM")));
        }

        boolean hasTable(DatabaseMetaData meta, String table) throws SQLException {
            try (ResultSet rows = meta.getTables(catalog, schema, table, new String[]{"TABLE", "BASE TABLE"})) {
                while (rows.next()) {
                    if (matches(rows, "", table)) {
                        return true;
                    }
                }
            }
            return false;
        }

        Map<String, List<String>> uniqueIndexes(DatabaseMetaData meta, String table) throws SQLException {
            Map<String, List<String>> indexes = new HashMap<>();
            try (ResultSet rows = meta.getIndexInfo(catalog, schema, table, true, false)) {
                while (rows.next()) {
                    String name = rows.getString("INDEX_NAME");
                    if (name == null || rows.getBoolean("NON_UNIQUE") || !matches(rows, "", table)) {
                        continue;
                    }
                    String column = rows.getString("COLUMN_NAME");
                    indexes.computeIfAbsent(name, key -> new ArrayList<>())
                            .add(column == null ? null : column.toLowerCase(Locale.ROOT));
                }
            }
            return indexes;
        }

        Map<String, List<ForeignKeyColumn>> foreignKeys(DatabaseMetaData meta, String table) throws SQLException {
            Map<String, List<ForeignKeyColumn>> keys = new HashMap<>();
            String users = identifier(meta, "users");
            try (ResultSet rows = meta.getImportedKeys(catalog, schema, table)) {
                while (rows.next()) {
                    String name = rows.getString("FK_NAME");
                    if (name == null || !matches(rows, "FK", table)) {
                        continue;
                    }
                    boolean userId = matches(rows, "PK", users) && "id".equalsIgnoreCase(rows.getString("PKCOLUMN_NAME"));
                    String column = rows.getString("FKCOLUMN_NAME").toLowerCase(Locale.ROOT);
                    keys.computeIfAbsent(name, key -> new ArrayList<>()).add(new ForeignKeyColumn(column, userId));
                }
            }
            return keys;
        }
    }
}
