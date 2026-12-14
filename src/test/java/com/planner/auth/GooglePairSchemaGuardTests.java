package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

import com.planner.user.User;

class GooglePairSchemaGuardTests {
    private final SingleConnectionDataSource dataSource = new SingleConnectionDataSource("jdbc:h2:mem:", true);
    private final JdbcTemplate sql = new JdbcTemplate(dataSource);
    private final GooglePairSchemaGuard guard = new GooglePairSchemaGuard(dataSource);

    @AfterEach
    void closeDatabase() {
        dataSource.destroy();
    }

    private static void createSchema(JdbcTemplate db) {
        db.execute("create table users (id bigint primary key, other_id bigint unique)");
        db.execute("""
                create table google_account_pairs (
                    id bigint primary key,
                    primary_user_id bigint not null,
                    alternate_user_id bigint not null,
                    constraint uq_first unique (primary_user_id),
                    constraint uq_second unique (alternate_user_id),
                    constraint fk_first foreign key (primary_user_id) references users(id),
                    constraint fk_second foreign key (alternate_user_id) references users(id)
                )
                """);
    }

    @ParameterizedTest
    @ValueSource(strings = {"jdbc:h2:mem:", "jdbc:h2:mem:;MODE=MySQL;DATABASE_TO_LOWER=TRUE"})
    void acceptsBothIdentifierCasesAndArbitraryConstraintNames(String url) {
        try (var db = new SingleConnectionDataSource(url, true)) {
            createSchema(new JdbcTemplate(db));
            new GooglePairSchemaGuard(db).afterPropertiesSet();
        }
    }

    @Test
    void rejectsLookalikeTableAndAnExactMatchInAnotherSchema() {
        sql.execute("create schema elsewhere");
        sql.execute("set schema elsewhere");
        createSchema(sql);
        sql.execute("set schema public");
        sql.execute("create table googleXaccountXpairs (id bigint)");
        assertThatIllegalStateException().isThrownBy(guard::afterPropertiesSet)
                .withMessageContaining("google_account_pairs 테이블");
    }

    @Test
    void compositeUniqueAndOrdinaryIndexesCannotReplaceEitherSingleColumnUnique() {
        sql.execute("create table users (id bigint primary key)");
        sql.execute("""
                create table google_account_pairs (
                    primary_user_id bigint references users(id),
                    alternate_user_id bigint references users(id),
                    unique (primary_user_id, alternate_user_id)
                )
                """);
        sql.execute("create index ordinary on google_account_pairs (alternate_user_id)");
        assertThatIllegalStateException().isThrownBy(guard::afterPropertiesSet)
                .withMessageContaining("UNIQUE (primary_user_id)")
                .withMessageContaining("UNIQUE (alternate_user_id)")
                .withMessageNotContaining("FOREIGN KEY");
    }

    @Test
    void rejectsDuplicateForeignKeysForTheSameColumn() {
        createSchema(sql);
        sql.execute("alter table google_account_pairs add foreign key (primary_user_id) references users(id)");
        assertThatIllegalStateException().isThrownBy(guard::afterPropertiesSet)
                .withMessageContaining("FOREIGN KEY (primary_user_id)");
    }

    @Test
    void rejectsMissingForeignKeyEvenWithBothUniqueIndexes() {
        createSchema(sql);
        sql.execute("alter table google_account_pairs drop constraint fk_second");
        assertThatIllegalStateException().isThrownBy(guard::afterPropertiesSet)
                .withMessageContaining("FOREIGN KEY (alternate_user_id) REFERENCES users(id)")
                .withMessageNotContaining("primary_user_id").withMessageNotContaining("UNIQUE");
    }

    @ParameterizedTest
    @ValueSource(strings = {"users(other_id)", "other_users(id)", "elsewhere.users(id)"})
    void rejectsWrongReferenceColumnTableOrSchema(String target) {
        createSchema(sql);
        sql.execute("create table other_users (id bigint primary key)");
        sql.execute("create schema elsewhere");
        sql.execute("create table elsewhere.users (id bigint primary key)");
        sql.execute("alter table google_account_pairs drop constraint fk_first");
        sql.execute("alter table google_account_pairs add foreign key (primary_user_id) references " + target);
        assertThatIllegalStateException().isThrownBy(guard::afterPropertiesSet)
                .withMessageContaining("FOREIGN KEY (primary_user_id) REFERENCES users(id)");
    }

    @Test
    void compositeForeignKeyCannotReplaceSingleColumnForeignKeys() {
        createSchema(sql);
        sql.execute("alter table google_account_pairs drop constraint fk_first");
        sql.execute("alter table google_account_pairs drop constraint fk_second");
        sql.execute("alter table users add unique (id, other_id)");
        sql.execute("alter table google_account_pairs add foreign key (primary_user_id, alternate_user_id) "
                + "references users(id, other_id)");
        assertThatIllegalStateException().isThrownBy(guard::afterPropertiesSet)
                .withMessageContaining("FOREIGN KEY (primary_user_id)")
                .withMessageContaining("FOREIGN KEY (alternate_user_id)");
    }

    @Test
    void nonProductionContextDoesNotNeedDatabaseOrEntityManagerFactory() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(GooglePairSchemaGuard.class);
            context.refresh();
            assertThat(context.getBeansOfType(GooglePairSchemaGuard.class)).isEmpty();
        }
    }

    @Test
    void productionWaitsForEntityManagerFactoryToCreateSchema() {
        try (var context = productionContext()) {
            context.registerBean("entityManagerFactory", LocalContainerEntityManagerFactoryBean.class, () -> {
                var factory = new LocalContainerEntityManagerFactoryBean();
                factory.setDataSource(dataSource);
                factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
                factory.setManagedTypes(PersistenceManagedTypes.of(User.class.getName(), GoogleAccountPair.class.getName()));
                factory.getJpaPropertyMap().put("hibernate.hbm2ddl.auto", "update");
                return factory;
            }, bean -> bean.setLazyInit(true));
            context.refresh();
            assertThat(context.getBeansOfType(GooglePairSchemaGuard.class)).hasSize(1);
        }
    }

    @Test
    void missingTableAbortsProductionContextRefresh() {
        try (var context = productionContext()) {
            context.registerBean("entityManagerFactory", Object.class, Object::new);
            assertThatThrownBy(context::refresh).isInstanceOf(BeanCreationException.class)
                    .hasRootCauseInstanceOf(IllegalStateException.class).hasStackTraceContaining("google_account_pairs");
        }
    }

    private AnnotationConfigApplicationContext productionContext() {
        var context = new AnnotationConfigApplicationContext();
        context.getEnvironment().setActiveProfiles("prod");
        context.register(GooglePairSchemaGuard.class);
        context.registerBean(DataSource.class, () -> dataSource);
        return context;
    }
}
