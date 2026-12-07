package com.homihq.db2rest.jdbc.rsql.operator.handler;

import com.db2rest.jdbc.dialect.Dialect;
import com.db2rest.jdbc.dialect.model.DbColumn;
import com.db2rest.jdbc.dialect.model.DbTable;
import com.db2rest.jdbc.dialect.model.DbWhere;
import com.homihq.db2rest.jdbc.rsql.parser.RSQLParserBuilder;
import com.homihq.db2rest.jdbc.rsql.visitor.BaseRSQLVisitor;
import cz.jirutka.rsql.parser.ast.Node;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ILikeOperatorHandlerTest {

    private static DbColumn titleColumn() {
        return new DbColumn("film", "title", "", "film", false, "varchar", false, false, String.class, "\"", "");
    }

    private static DbColumn idColumn() {
        return new DbColumn("film", "film_id", "", "film", true, "int4", false, false, Integer.class, "\"", "");
    }

    private static DbTable filmTable() {
        return new DbTable("public", "film", "film", "film", List.of(idColumn(), titleColumn()), "TABLE", "\"");
    }

    private static DbWhere createDbWhere(Map<String, Object> paramMap, String op) {
        return createDbWhere(paramMap, op, true);
    }

    private static DbWhere createDbWhere(Map<String, Object> paramMap, String op, boolean autoWrapLikeWildcards) {
        DbTable table = filmTable();
        return new DbWhere("film", table, table.dbColumns(), paramMap, op, List.of(table), autoWrapLikeWildcards);
    }

    private static class StubDefaultDialect extends Dialect {
        private final boolean aliasSupported;
        private final boolean dropAliasOnDelete;

        StubDefaultDialect(boolean aliasSupported, boolean dropAliasOnDelete) {
            super(null, "\"");
            this.aliasSupported = aliasSupported;
            this.dropAliasOnDelete = dropAliasOnDelete;
        }

        @Override
        public boolean isSupportedDb(String productName, int majorVersion) {
            return true;
        }

        @Override
        public void processTypes(DbTable table, List<String> insertableColumns, Map<String, Object> data) {
        }

        @Override
        public String renderTableName(DbTable table, boolean containsWhere, boolean deleteOp) {
            return table.name();
        }

        @Override
        public String renderTableNameWithoutAlias(DbTable table) {
            return table.name();
        }

        @Override
        public boolean supportAlias() {
            return aliasSupported;
        }

        @Override
        public String getAliasedName(DbColumn dbColumn, boolean deleteOp) {
            if (dropAliasOnDelete && deleteOp) {
                return dbColumn.name();
            }
            return super.getAliasedName(dbColumn, deleteOp);
        }
    }

    private static class StubNativeILikeDialect extends StubDefaultDialect {
        StubNativeILikeDialect() {
            super(true, false);
        }

        @Override
        public boolean supportsNativeILike() {
            return true;
        }

        @Override
        public String renderILikeExpression(String columnExpression, String paramPlaceholder, boolean negated) {
            String operator = negated ? " not ilike " : " ilike ";
            return columnExpression + operator + paramPlaceholder;
        }
    }

    @Test
    @DisplayName("Native ILIKE dialect renders native ilike and preserves parameter case")
    void ilikeWithNativeDialect() {
        Map<String, Object> paramMap = new HashMap<>();
        DbWhere dbWhere = createDbWhere(paramMap, "read");
        Node node = RSQLParserBuilder.newRSQLParser().parse("title=ilike=AcAdEmY");

        String sql = node.accept(new BaseRSQLVisitor(dbWhere, new StubNativeILikeDialect()));

        assertThat(sql).isEqualTo("film.title ilike :film_title");
        assertThat(paramMap).containsEntry("film_title", "%AcAdEmY%");
    }

    @Test
    @DisplayName("Native ILIKE dialect renders native not ilike for =notilike= and =nik=")
    void notILikeAndNikWithNativeDialect() {
        for (String filter : List.of("title=notilike=AcAdEmY", "title=nik=AcAdEmY")) {
            Map<String, Object> paramMap = new HashMap<>();
            DbWhere dbWhere = createDbWhere(paramMap, "read");
            Node node = RSQLParserBuilder.newRSQLParser().parse(filter);

            String sql = node.accept(new BaseRSQLVisitor(dbWhere, new StubNativeILikeDialect()));

            assertThat(sql).isEqualTo("film.title not ilike :film_title");
            assertThat(paramMap).containsEntry("film_title", "%AcAdEmY%");
        }
    }

    @Test
    @DisplayName("Default dialect renders LOWER(col) like :param with lowercased value")
    void ilikeWithDefaultAliasedDialect() {
        Map<String, Object> paramMap = new HashMap<>();
        DbWhere dbWhere = createDbWhere(paramMap, "read");
        Node node = RSQLParserBuilder.newRSQLParser().parse("title=ilike=AcAdEmY");

        String sql = node.accept(new BaseRSQLVisitor(dbWhere, new StubDefaultDialect(true, false)));

        assertThat(sql).isEqualTo("LOWER(film.title) like :film_title");
        assertThat(paramMap).containsEntry("film_title", "%academy%");
    }

    @Test
    @DisplayName("Default dialect renders LOWER(col) not like :param for =notilike= and =nik=")
    void notILikeAndNikWithDefaultAliasedDialect() {
        for (String filter : List.of("title=notilike=AcAdEmY", "title=nik=AcAdEmY")) {
            Map<String, Object> paramMap = new HashMap<>();
            DbWhere dbWhere = createDbWhere(paramMap, "read");
            Node node = RSQLParserBuilder.newRSQLParser().parse(filter);

            String sql = node.accept(new BaseRSQLVisitor(dbWhere, new StubDefaultDialect(true, false)));

            assertThat(sql).isEqualTo("LOWER(film.title) not like :film_title");
            assertThat(paramMap).containsEntry("film_title", "%academy%");
        }
    }

    @Test
    @DisplayName("Non-alias dialect (SQLite) omits table alias in LOWER expression")
    void ilikeAndNotILikeWithNonAliasDialect() {
        Map<String, Object> paramMap = new HashMap<>();
        DbWhere dbWhere = createDbWhere(paramMap, "read");
        Node node = RSQLParserBuilder.newRSQLParser().parse("title=ilike=AcAdEmY");

        String sql = node.accept(new BaseRSQLVisitor(dbWhere, new StubDefaultDialect(false, false)));

        assertThat(sql).isEqualTo("LOWER(title) like :title");
        assertThat(paramMap).containsEntry("title", "%academy%");

        Map<String, Object> negatedParamMap = new HashMap<>();
        DbWhere negatedWhere = createDbWhere(negatedParamMap, "read");
        Node negatedNode = RSQLParserBuilder.newRSQLParser().parse("title=nik=AcAdEmY");

        String negatedSql = negatedNode.accept(new BaseRSQLVisitor(negatedWhere, new StubDefaultDialect(false, false)));

        assertThat(negatedSql).isEqualTo("LOWER(title) not like :title");
        assertThat(negatedParamMap).containsEntry("title", "%academy%");
    }

    @Test
    @DisplayName("Delete operation respects dialect getAliasedName delete flag (MariaDB)")
    void ilikeWithDeleteDroppingAlias() {
        Map<String, Object> paramMap = new HashMap<>();
        DbWhere dbWhere = createDbWhere(paramMap, "delete");
        Node node = RSQLParserBuilder.newRSQLParser().parse("title=ilike=ACADEMY");

        String sql = node.accept(new BaseRSQLVisitor(dbWhere, new StubDefaultDialect(true, true)));

        assertThat(sql).isEqualTo("LOWER(title) like :film_title");
        assertThat(paramMap).containsEntry("film_title", "%academy%");
    }

    @Test
    @DisplayName("Combinational AND/OR RSQL expressions with =ilike= and =nik=")
    void combinationalFilterWithILike() {
        Map<String, Object> paramMap = new HashMap<>();
        DbWhere dbWhere = createDbWhere(paramMap, "read");
        Node node = RSQLParserBuilder.newRSQLParser().parse("film_id==1;title=ilike=academy,title=nik=goldfinger");

        String sql = node.accept(new BaseRSQLVisitor(dbWhere, new StubNativeILikeDialect()));

        assertThat(sql).contains("film.film_id = :film_film_id");
        assertThat(sql).contains("film.title ilike :film_title");
        assertThat(sql).contains("film.title not ilike :film_title");
        assertThat(paramMap).hasSize(3);
    }

    @Test
    @DisplayName("Native ILIKE dialect does not wrap parameter when autoWrapLikeWildcards is false")
    void ilikeAndNotILikeDisableWrappingWithNativeDialect() {
        for (String pattern : List.of("AcAdEmY", "AcAd%", "%DiNoSaUr", "AcAd%DiNoSaUr", "%AcAd%")) {
            Map<String, Object> ilikeParams = new HashMap<>();
            Node ilikeNode = RSQLParserBuilder.newRSQLParser().parse("title=ilike=" + pattern);
            String ilikeSql = ilikeNode.accept(new BaseRSQLVisitor(createDbWhere(ilikeParams, "read", false), new StubNativeILikeDialect()));

            assertThat(ilikeSql).isEqualTo("film.title ilike :film_title");
            assertThat(ilikeParams).containsEntry("film_title", pattern);

            for (String op : List.of("=notilike=", "=nik=")) {
                Map<String, Object> notILikeParams = new HashMap<>();
                Node notILikeNode = RSQLParserBuilder.newRSQLParser().parse("title" + op + pattern);
                String notILikeSql = notILikeNode.accept(new BaseRSQLVisitor(createDbWhere(notILikeParams, "read", false), new StubNativeILikeDialect()));

                assertThat(notILikeSql).isEqualTo("film.title not ilike :film_title");
                assertThat(notILikeParams).containsEntry("film_title", pattern);
            }
        }
    }

    @Test
    @DisplayName("Default dialect does not wrap parameter when autoWrapLikeWildcards is false and still lowercases value")
    void ilikeAndNotILikeDisableWrappingWithDefaultDialect() {
        Map<String, String> patterns = Map.of(
                "AcAdEmY", "academy",
                "AcAd%", "acad%",
                "%DiNoSaUr", "%dinosaur",
                "AcAd%DiNoSaUr", "acad%dinosaur",
                "%AcAd%", "%acad%"
        );

        for (Map.Entry<String, String> entry : patterns.entrySet()) {
            Map<String, Object> ilikeParams = new HashMap<>();
            Node ilikeNode = RSQLParserBuilder.newRSQLParser().parse("title=ilike=" + entry.getKey());
            String ilikeSql = ilikeNode.accept(new BaseRSQLVisitor(createDbWhere(ilikeParams, "read", false), new StubDefaultDialect(true, false)));

            assertThat(ilikeSql).isEqualTo("LOWER(film.title) like :film_title");
            assertThat(ilikeParams).containsEntry("film_title", entry.getValue());

            Map<String, Object> notILikeParams = new HashMap<>();
            Node notILikeNode = RSQLParserBuilder.newRSQLParser().parse("title=notilike=" + entry.getKey());
            String notILikeSql = notILikeNode.accept(new BaseRSQLVisitor(createDbWhere(notILikeParams, "read", false), new StubDefaultDialect(true, false)));

            assertThat(notILikeSql).isEqualTo("LOWER(film.title) not like :film_title");
            assertThat(notILikeParams).containsEntry("film_title", entry.getValue());
        }
    }
}

