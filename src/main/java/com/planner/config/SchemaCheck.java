// ====================================================================================
// 이 파일 한눈에 보기: SchemaCheck.java
// ====================================================================================
// [한마디로]
// 서버가 켜진 뒤 한 번, DB 안의 표(table)가 자바 쪽 엔티티(장부 한 줄을 옮긴 카드)가
// 기대하는 모양과 같은지 점검하는 파일이에요. 식당으로 치면, 문을 연 직후에 창고 담당이
// "장부 칸이 설계도대로 다 있나" 하고 한 바퀴 훑어보는 일이에요. 독립 리뷰 B4 에서 나온 일이에요.
//
// [왜 필요한가요]
// 우리 서버는 켜질 때 없는 표나 열을 스스로 만들어요(ddl-auto=update 설정). 그런데 만들다
// 실패해도 서버는 아무 말 없이 그냥 켜져요. 이 점검이 없으면 "표가 덜 만들어졌다"는 사실을
// 아무도 모른 채 기능이 조용히 깨질 수 있어요.
//
// [사이트에서 언제 실행되나요]
// 사용자가 무엇을 눌러서 도는 코드가 아니에요. 서버가 다 켜진 직후에 한 번만 돌고,
// 결과는 서버 기록(로그)에만 남아요. 화면에는 아무것도 나오지 않아요.
//
// [앞뒤로 이어지는 파일]
// 스프링(서버를 켜는 쪽) → 이 파일 → DB. 이 파일은 다른 우리 파일을 부르지 않아요.
// 자동 테스트는 src/test/java 의 config/SchemaCheckTests 가 이 파일을 확인해요.
//
// [이 파일에 나오는 낯선 말]
// - DB(데이터베이스): 데이터를 오래 보관하는 프로그램이에요. 서버를 껐다 켜도 내용이 남아요.
// - 표(table): DB 안의 엑셀 시트 한 장 같은 거예요.
// - 열(column)과 줄(row): 표의 세로 칸과 가로 한 줄이에요.
// - 색인(index): 책 뒤의 찾아보기처럼, 표에서 원하는 줄을 빨리 찾게 해 주는 목록이에요.
// - 중복 금지 키(unique key): 같은 값이 두 줄 들어가지 못하게 막는 장치예요.
// - 로그(log): 서버가 일하면서 남기는 기록이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.config 폴더(패키지)에 있어요. 서버의 설정과 준비 작업을 모아 둔 곳이에요.
package com.planner.config;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - java.sql.*, javax.sql.DataSource: DB 에 연결하고 표 정보를 읽는 자바 기본 도구
// - org.hibernate.*: 자바 객체와 DB 표를 이어 주는 도구(JPA 의 하이버네이트)의 부품들
// - org.slf4j: 로그를 남기는 도구
// - org.springframework.*: 스프링(서버의 뼈대 도구)의 이름표와 설정 부품들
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

// Hibernate validate가 확인하지 않는 색인과 중복 금지 키도 검사한다.
// 서버가 켜진 뒤 한 번, DB 의 실제 표 모양이 자바 엔티티가 기대하는 모양과 같은지 확인한다
// (독립 리뷰 B4).
//
// 운영 서버도 ddl-auto=update 로 없는 표·열·색인·중복 금지 키를 스스로 만든다. 그런데 만들다
// 실패해도 서버는 그냥 켜진다.
// 예: 이미 같은 값이 두 줄 있는 표에 "중복 금지 키"를 거는 일은 MySQL 이 거절하는데,
// Hibernate 는 이 실패를 로그에 남기지도 않는다.
// 그러면 그 키에 기대던 코드(한 사람이 두 팀에 들어가지 못하게 막기 등)가 아무도 모르게 무너진다.
// 쉽게 말하면, 창고에 선반을 새로 달다가 못 달았는데 아무도 알려 주지 않는 상황이에요.
// 그래서 켜진 뒤 DB 가 스스로 알려 주는 표 정보(MySQL 은 information_schema,
// JDBC 의 DatabaseMetaData 로 읽는다)를 읽어서,
// 엔티티가 기대하는 표, 열, 색인, 중복 금지 키가 모두 있는지 본다.
// - 빠진 것이 있으면 ERROR 한 줄에 모두 적는다 ("DB 모양 확인:" 으로 시작).
//   배포 뒤 로그에서 이 줄을 찾으면 된다
// - 모두 있으면 INFO 한 줄
// - 확인 자체를 못 하면(DB 연결 실패 등) WARN 한 줄
// 어느 경우에도 서버를 멈추지 않는다. 빠진 것이 있어도 나머지 기능은 쓸 수 있고,
// 사람이 DB 를 백업한 뒤 고치는 것이 안전하다.
// 엔티티가 기대하는 모양은 손으로 적어 두지 않고 Hibernate 가 표를 만들 때 쓰는 정보에서
// 그대로 받는다 (새 엔티티·열도 저절로 확인된다).
// 열의 종류나 길이(varchar(50) → 100 등)는 보지 않는다
//
// (문법) @Component 는 "이 클래스의 객체를 스프링이 하나 만들어서 보관해 달라"는 이름표예요.
// implements HibernatePropertiesCustomizer 는 "하이버네이트 설정을 손볼 수 있게 해 주는
// 약속(인터페이스)을 지키겠다"는 뜻이에요. 그래서 스프링이 아래 customize 메서드를 불러 줘요.
@Component
public class SchemaCheck implements HibernatePropertiesCustomizer {

    // 로그를 남기는 도구예요. log.info, log.warn, log.error 로 기록을 써요.
    // static final 은 "모두가 하나를 같이 쓰고, 한 번 정하면 바꾸지 않는다"는 표시예요.
    private static final Logger log = LoggerFactory.getLogger(SchemaCheck.class);

    // 엔티티가 기대하는 표 하나. 이름은 모두 소문자
    // (MySQL 은 소문자, 테스트용 H2 는 대문자로 적어서 소문자로 맞춰 비교한다)
    // (문법) record 는 데이터를 담기만 하는 간단한 클래스예요. 괄호 안이 담는 칸이에요.
    // 칸: 표 이름, 열 이름들, 색인들, 중복 금지 키들(열 이름 묶음의 목록)
    record ExpectedTable(String name, Set<String> columns, List<ExpectedIndex> indexes, List<Set<String>> uniqueKeys) {
    }

    // 엔티티가 기대하는 색인 하나 (예: idx_schedules_user_date (user_id, schedule_date))
    record ExpectedIndex(String name, List<String> columns) {
    }

    // DB 에 실제로 있는 색인 하나. unique 가 true 면 중복 금지 색인이에요.
    record FoundIndex(String name, boolean unique, List<String> columns) {
    }

    // DB 에 연결하는 길이에요. 스프링이 생성자에 넣어 줘요. 표 정보를 읽을 때 써요.
    private final DataSource dataSource;
    // Hibernate 가 표를 만들 때 쓴 정보에서 뽑은, 엔티티가 기대하는 표들
    // (서버가 켜지는 도중에 채워진다)
    // volatile 은 서버가 켜지는 쪽과 점검하는 쪽이 이 값을 바꾸고 읽어도 최신 값이 보이게 하는 표시예요.
    private volatile List<ExpectedTable> expected;

    // 생성자예요. 스프링이 이 객체를 만들 때 DB 연결 길(dataSource)을 넣어 줘요.
    public SchemaCheck(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    // ------------------------------------------------------------------------------
    // customize: 엔티티 정보를 받아 둘 장치 끼우기
    // ------------------------------------------------------------------------------
    // [하는 일] 하이버네이트가 표 정보를 다 만들었을 때 그 정보를 이 클래스가 받아 두게 해요.
    // [언제 불리나요] 서버가 켜지는 도중, 스프링이 하이버네이트를 준비할 때 한 번이에요.
    // [받는 것] properties = 하이버네이트에 넘길 설정 이름과 값의 묶음
    // [돌려주는 것] 없음. 설정 묶음에 장치를 하나 더해 넣어요.
    // 스프링이 Hibernate 를 준비할 때 부른다. Hibernate 가 표 정보를 다 만든 뒤 그 정보를 받아 두는
    // 장치(Integrator)를 끼워 넣는다
    @Override
    public void customize(Map<String, Object> properties) {
        // 1단계. "표 정보가 준비됐을 때 알려 주는" 장치를 만들어요.
        // (문법) new Integrator() { ... } 는 이름 없이 그 자리에서 바로 만든 작은 클래스예요.
        Integrator catcher = new Integrator() {
            @Override
            public void integrate(Metadata metadata, BootstrapContext bootstrapContext,
                    SessionFactoryImplementor sessionFactory) {
                // 표 정보(metadata)가 준비되면 기대하는 표 목록으로 바꿔 expected 에 넣어 둬요.
                expected = describe(metadata);
            }
        };
        // 2단계. 그 장치를 하이버네이트 설정에 끼워 넣어요.
        // "hibernate.integrator_provider" = Hibernate 에 장치를 더하는 설정 이름
        // (EntityManagerFactoryBuilderImpl.INTEGRATOR_PROVIDER)
        // (문법) () -> List.of(catcher) 는 람다예요. 이름 없이 짧게 쓴 메서드로, "catcher 하나가
        // 든 목록을 돌려준다"는 뜻이에요.
        properties.put("hibernate.integrator_provider", (IntegratorProvider) () -> List.of(catcher));
    }

    // ------------------------------------------------------------------------------
    // checkOnStartup: 서버가 켜진 직후 점검 시작
    // ------------------------------------------------------------------------------
    // [하는 일] 실제 점검(report)을 한 번 시작해요.
    // [언제 불리나요] 스프링이 "서버가 다 켜졌다"(ApplicationReadyEvent)는 신호를 보낼 때예요.
    // 서버가 다 켜진 뒤 한 번 확인하고 로그를 남긴다
    // (문법) @EventListener 는 "이 신호가 오면 이 메서드를 불러 달라"는 이름표예요.
    @EventListener(ApplicationReadyEvent.class)
    public void checkOnStartup() {
        report(dataSource);
    }

    // ------------------------------------------------------------------------------
    // report: 점검하고 결과를 로그에 남기기
    // ------------------------------------------------------------------------------
    // [하는 일] findMissing 으로 빠진 것을 찾고, 결과에 맞는 글을 로그에 써요.
    // [언제 불리나요] checkOnStartup 이 불러요. 테스트도 다른 DB 로 직접 불러요.
    // [받는 것] target = 점검할 DB 의 연결 길
    // [돌려주는 것] 빠진 것들의 목록. 빠진 게 없으면 빈 목록, 확인하지 못했으면 null
    // 확인하고 로그를 남긴다. 무슨 일이 있어도 예외를 밖으로 던지지 않는다.
    // 빠진 것들(없으면 빈 목록, 확인하지 못했으면 null)을 돌려준다
    // (예외를 밖으로 던지지 않는 까닭: 점검이 실패했다고 서버가 꺼지면 안 되기 때문이에요.)
    List<String> report(DataSource target) {
        try {
            // 1단계. DB 와 기대하는 모양을 견줘서 빠진 것의 목록을 받아요.
            List<String> missing = findMissing(target);
            // 2단계. 결과가 세 가지 중 무엇인지 보고 알맞은 글을 남겨요.
            if (missing == null) {
                // 기대하는 표 정보를 아직 못 받았어요. 확인하지 못했다는 경고(WARN)만 남겨요.
                log.warn("DB 모양 확인: 엔티티 정보를 받지 못해서 확인하지 못했습니다. (서버는 그대로 켭니다)");
            } else if (missing.isEmpty()) {
                // 빠진 것이 없어요. 정보(INFO) 한 줄만 남겨요. {} 자리에는 뒤의 값이 들어가요.
                log.info("DB 모양 확인: 엔티티가 기대하는 표 {}개와 그 열·색인·중복 금지 키가 모두 있습니다.", expected.size());
            } else {
                // 빠진 것이 있어요. 눈에 띄는 오류(ERROR) 한 줄에 빠진 것을 모두 적어요.
                log.error("DB 모양 확인: 엔티티가 기대하는 것 중 DB 에 없는 것 {}개 - {}. 서버는 그대로 켜지만 이것을 쓰는 기능이 오류를 내거나 "
                        + "중복을 막지 못할 수 있습니다. DB 를 백업한 뒤 빠진 것을 만들어 주세요 (중복 금지 키는 먼저 겹친 줄을 정리해야 걸립니다).",
                        missing.size(), String.join(", ", missing));
            }
            // 어느 경우든 찾은 결과를 부른 쪽에 그대로 돌려줘요.
            return missing;
        } catch (Exception e) {
            // DB 연결 실패 같은 어떤 문제가 생겨도 여기서 받아서 경고만 남기고 서버는 계속 켜 둬요.
            log.warn("DB 모양 확인을 하지 못했습니다. (서버는 그대로 켭니다) 까닭: {}", e.toString());
            return null;
        }
    }

    // ------------------------------------------------------------------------------
    // findMissing: 빠진 것 찾기
    // ------------------------------------------------------------------------------
    // [하는 일] 기대하는 표, 열, 색인, 중복 금지 키를 하나씩 DB 에서 찾아보고 없는 것을 모아요.
    // [언제 불리나요] report 가 불러요.
    // [받는 것] target = 점검할 DB 의 연결 길
    // [돌려주는 것] 없는 것들을 사람이 읽을 글자로 모은 목록. 기대하는 정보를 아직 못 받았으면 null
    // 엔티티가 기대하는 것 중 이 DB 에 없는 것들을 사람이 읽을 글자로 돌려준다.
    // 예: "열 schedules.revision", "표 goals".
    // 엔티티 정보를 아직 받지 못했으면 null
    List<String> findMissing(DataSource target) throws SQLException {
        // 기대하는 표 목록을 꺼내요. 아직 못 받았으면(null) 비교할 수 없으니 null 로 알려요.
        List<ExpectedTable> tables = expected;
        if (tables == null) {
            return null;
        }
        // (문법) try (...) 는 괄호 안에서 연 것(여기서는 DB 연결)을 일이 끝나면 자동으로 닫아 줘요.
        try (Connection connection = target.getConnection()) {
            // DB 가 자기 표 정보를 알려 주는 창구(meta)와, 어느 DB 의 어느 구역을 볼지 정하는 이름들이에요.
            DatabaseMetaData meta = connection.getMetaData();
            String catalog = connection.getCatalog();
            String schema = connection.getSchema();
            // 1단계. 이 DB 에 실제로 있는 열을 한 번에 모두 읽어요.
            // 표 이름(소문자) → DB 에 적힌 표 이름 그대로, 그 표의 열들(소문자).
            // 이 DB(스키마)의 열을 한 번에 읽는다
            // (문법) Map 은 이름표와 값을 짝지어 담는 상자, Set 은 겹치지 않는 값들의 모음이에요.
            Map<String, String> tableNames = new HashMap<>();
            Map<String, Set<String>> columns = new HashMap<>();
            // "%" 는 "아무거나 다"라는 뜻이라 모든 표의 모든 열이 줄 단위로 나와요.
            try (ResultSet rows = meta.getColumns(catalog, schema, "%", "%")) {
                // rows.next() 는 다음 줄로 넘어가요. 더 없으면 false 라서 반복이 끝나요.
                while (rows.next()) {
                    String table = rows.getString("TABLE_NAME");
                    // 소문자 이름으로 찾아도 DB 에 적힌 원래 이름을 알 수 있게 처음 한 번만 적어 둬요.
                    tableNames.putIfAbsent(lower(table), table);
                    // 표 이름 아래의 열 모음에 이 열의 소문자 이름을 더해요. 모음이 없으면 새로 만들어요.
                    columns.computeIfAbsent(lower(table), key -> new HashSet<>()).add(lower(rows.getString("COLUMN_NAME")));
                }
            }

            // 2단계. 기대하는 표를 하나씩 보면서 없는 것을 missing 에 모아요.
            List<String> missing = new ArrayList<>();
            for (ExpectedTable table : tables) {
                // DB 에서 읽은 이 표의 열들이에요. null 이면 표 자체가 없어요.
                Set<String> found = columns.get(table.name());
                if (found == null) {
                    missing.add("표 " + table.name());
                    // 표가 없으니 이 표의 열·색인은 볼 필요가 없어요. 다음 표로 넘어가요.
                    continue;
                }
                // 기대하는 열이 하나라도 DB 에 없으면 적어 둬요.
                for (String column : table.columns()) {
                    if (!found.contains(column)) {
                        missing.add("열 " + table.name() + "." + column);
                    }
                }
                // 이 표의 색인들을 DB 에서 읽어 와요.
                List<FoundIndex> indexes = readIndexes(meta, catalog, schema, tableNames.get(table.name()));
                for (ExpectedIndex index : table.indexes()) {
                    // 이름이 같거나, 이름은 달라도 같은 열을 같은 차례로 묶은 색인이 있으면 있는 것으로 본다
                    // (문법) f -> ... 는 람다예요. 목록의 색인 f 를 하나씩 받아 조건을 확인하고,
                    // anyMatch 는 하나라도 맞으면 true 를 줘요.
                    boolean present = indexes.stream()
                            .anyMatch(f -> f.name().equals(index.name()) || f.columns().equals(index.columns()));
                    if (!present) {
                        missing.add("색인 " + table.name() + "." + index.name() + "(" + String.join(", ", index.columns()) + ")");
                    }
                }
                for (Set<String> key : table.uniqueKeys()) {
                    // 중복 금지 키는 이름이 Hibernate 버전마다 달라질 수 있어서,
                    // 같은 열들을 묶은 "중복 금지" 색인이 있는지로 본다
                    // (열 순서는 상관없게 HashSet 으로 바꿔서 견줘요.)
                    boolean present = indexes.stream().anyMatch(f -> f.unique() && new HashSet<>(f.columns()).equals(key));
                    if (!present) {
                        missing.add("중복 금지 키 " + table.name() + "(" + String.join(", ", key) + ")");
                    }
                }
            }
            // 모든 표를 다 본 뒤, 빠진 것의 목록을 돌려줘요. (빈 목록이면 다 있다는 뜻이에요.)
            return missing;
        }
    }

    // ------------------------------------------------------------------------------
    // readIndexes: 한 표의 색인 읽기
    // ------------------------------------------------------------------------------
    // [하는 일] DB 에 실제로 있는 색인들을 이름, 중복 금지 여부, 열 순서와 함께 읽어요.
    // [언제 불리나요] findMissing 이 표마다 불러요.
    // [받는 것] meta 와 catalog, schema = DB 에 물어볼 창구와 구역, table = 읽을 표 이름
    // [돌려주는 것] DB 에 있는 색인들의 목록(FoundIndex)
    // 한 표의 색인들. MySQL 은 information_schema.STATISTICS(SHOW INDEX)의 내용이다
    private static List<FoundIndex> readIndexes(DatabaseMetaData meta, String catalog, String schema, String table)
            throws SQLException {
        // unique: 색인 이름 → 중복 금지 색인인가. columns: 색인 이름 → (열 순번 → 열 이름).
        // TreeMap 은 순번 순서대로 정리해 주는 상자라서, 여러 열을 묶은 색인의 열 순서가 보존돼요.
        Map<String, Boolean> unique = new LinkedHashMap<>();
        Map<String, TreeMap<Short, String>> columns = new LinkedHashMap<>();
        // 마지막 true = 정확한 통계는 필요 없다 (빨리 읽기)
        // 앞의 false 는 "중복 금지 색인만이 아니라 모든 색인을 달라"는 뜻이에요.
        try (ResultSet rows = meta.getIndexInfo(catalog, schema, table, false, true)) {
            while (rows.next()) {
                // 이 줄이 가리키는 색인 이름과 열 이름이에요.
                String name = rows.getString("INDEX_NAME");
                String column = rows.getString("COLUMN_NAME");
                if (name == null || column == null) {
                    // 표 전체의 통계 줄 (색인이 아님)
                    continue;
                }
                // NON_UNIQUE 는 "중복을 허용하는가"라서, 뒤집으면(!) "중복 금지인가"가 돼요.
                unique.put(lower(name), !rows.getBoolean("NON_UNIQUE"));
                // 색인 이름 아래에 (몇 번째 열인지 → 열 이름)을 적어요.
                columns.computeIfAbsent(lower(name), key -> new TreeMap<>()).put(rows.getShort("ORDINAL_POSITION"), lower(column));
            }
        }
        // 모은 것을 색인 하나당 FoundIndex 하나로 바꿔서 목록에 담아요.
        List<FoundIndex> found = new ArrayList<>();
        for (Map.Entry<String, TreeMap<Short, String>> entry : columns.entrySet()) {
            found.add(new FoundIndex(entry.getKey(), unique.get(entry.getKey()), new ArrayList<>(entry.getValue().values())));
        }
        return found;
    }

    // ------------------------------------------------------------------------------
    // describe: 엔티티가 기대하는 표 목록 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 하이버네이트가 표를 만들 때 쓰는 정보(metadata)에서 표, 열, 색인, 중복 금지 키를
    // 뽑아 ExpectedTable 목록으로 바꿔요. 사람이 목록을 손으로 적지 않아도 되는 까닭이에요.
    // [언제 불리나요] customize 에서 끼워 둔 장치가 표 정보를 받았을 때예요.
    // [받는 것] metadata = 하이버네이트가 엔티티들을 읽어서 만든 표 설계 정보
    // [돌려주는 것] 기대하는 표들의 목록
    // Hibernate 가 표를 만들 때 쓰는 정보에서 표, 열, 색인, 중복 금지 키를 뽑는다
    static List<ExpectedTable> describe(Metadata metadata) {
        List<ExpectedTable> tables = new ArrayList<>();
        // 표 설계 정보는 구역(Namespace)별로 나뉘어 있어서 구역마다 그 안의 표를 하나씩 봐요.
        for (Namespace namespace : metadata.getDatabase().getNamespaces()) {
            for (Table table : namespace.getTables()) {
                // 실제 표가 아닌 것(조회용 가짜 표 같은 것)은 건너뛰어요.
                if (!table.isPhysicalTable()) {
                    continue;
                }
                // 이 표의 열 이름들과, 중복 금지 키들을 모을 상자예요.
                Set<String> columns = new LinkedHashSet<>();
                List<Set<String>> uniqueKeys = new ArrayList<>();
                for (Column column : table.getColumns()) {
                    columns.add(lower(column.getName()));
                    // @Column(unique = true) 인 열 (users.email, teams.invite_code, team_members.user_id)
                    // 열 하나만으로 된 중복 금지 키예요.
                    if (column.isUnique()) {
                        addOnce(uniqueKeys, Set.of(lower(column.getName())));
                    }
                }
                // 이 표에 걸어 두기로 한 색인들을 이름과 열 목록으로 바꿔요.
                List<ExpectedIndex> indexes = new ArrayList<>();
                for (Index index : table.getIndexes().values()) {
                    // 이 색인에 묶인 열 이름들을 차례대로 모아요.
                    List<String> indexColumns = new ArrayList<>();
                    for (Column column : index.getColumns()) {
                        indexColumns.add(lower(column.getName()));
                    }
                    // 색인 이름과 열 목록을 ExpectedIndex 로 묶어서 더해요.
                    indexes.add(new ExpectedIndex(lower(index.getName()), indexColumns));
                }
                // @Table(uniqueConstraints = ...) 로 건 중복 금지 키 (labels(user_id, name) 등)
                // 여러 열을 묶은 중복 금지 키예요.
                for (UniqueKey key : table.getUniqueKeys().values()) {
                    // 이 키에 묶인 열 이름들을 모아요.
                    Set<String> keyColumns = new LinkedHashSet<>();
                    for (Column column : key.getColumns()) {
                        keyColumns.add(lower(column.getName()));
                    }
                    // 열이 하나도 없는 키는 의미가 없어서 빼고, 있으면 겹치지 않게 더해요.
                    if (!keyColumns.isEmpty()) {
                        addOnce(uniqueKeys, keyColumns);
                    }
                }
                // 모은 것을 기대하는 표 하나로 묶어서 목록에 더해요.
                tables.add(new ExpectedTable(lower(table.getName()), columns, indexes, uniqueKeys));
            }
        }
        return tables;
    }

    // 엔티티가 기대하는 표들 (자동 테스트가 확인할 때 쓴다). 아직 받지 못했으면 null
    List<ExpectedTable> expectedTables() {
        return expected;
    }

    // 같은 중복 금지 키가 이미 목록에 있으면 또 넣지 않고, 없을 때만 넣어요.
    private static void addOnce(List<Set<String>> keys, Set<String> key) {
        if (!keys.contains(key)) {
            keys.add(key);
        }
    }

    // 이름을 소문자로 바꿔요. null 이면(이름이 없으면) 빈 글자를 돌려줘요.
    // Locale.ROOT 는 나라마다 다른 소문자 규칙을 쓰지 않고 항상 같은 규칙으로 바꾸게 해요.
    private static String lower(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }

}
