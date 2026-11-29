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

class LikeOperatorHandlerTest {

    private static DbColumn titleColumn() {
        return new DbColumn("film", "title", "", "film", false, "varchar", false, false, String.class, "\"", "");
    }

    private static DbTable filmTable() {
        return new DbTable("public", "film", "film", "film", List.of(titleColumn()), "TABLE", "\"");
    }

    private static DbWhere createDbWhere(Map<String, Object> paramMap) {
        DbTable table = filmTable();
        return new DbWhere("film", table, table.dbColumns(), paramMap, "read", List.of(table));
    }

    private static class StubDialect extends Dialect {
        private final boolean aliasSupported;

        StubDialect(boolean aliasSupported) {
            super(null, "\"");
            this.aliasSupported = aliasSupported;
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
    }

    @Test
    @DisplayName("=like= wraps value with % when no % is present")
    void likeWrapsValueWithoutWildcard() {
        Map<String, Object> paramMap = new HashMap<>();
        Node node = RSQLParserBuilder.newRSQLParser().parse("title=like=ACADEMY");

        String sql = node.accept(new BaseRSQLVisitor(createDbWhere(paramMap), new StubDialect(true)));

        assertThat(sql).isEqualTo("film.title like :film_title");
        assertThat(paramMap).containsEntry("film_title", "%ACADEMY%");
    }

    @Test
    @DisplayName("=notlike= and =nk= wrap value with % when no % is present")
    void notLikeWrapsValueWithoutWildcard() {
        for (String filter : List.of("title=notlike=ACADEMY", "title=nk=ACADEMY")) {
            Map<String, Object> paramMap = new HashMap<>();
            Node node = RSQLParserBuilder.newRSQLParser().parse(filter);

            String sql = node.accept(new BaseRSQLVisitor(createDbWhere(paramMap), new StubDialect(true)));

            assertThat(sql).isEqualTo("film.title not like :film_title");
            assertThat(paramMap).containsEntry("film_title", "%ACADEMY%");
        }
    }

    @Test
    @DisplayName("=like=, =notlike=, and =nk= preserve explicit % wildcards as-is")
    void likeAndNotLikePreserveExplicitWildcards() {
        for (String pattern : List.of("ACAD%", "%DINOSAUR", "ACAD%DINOSAUR", "%ACAD%")) {
            Map<String, Object> likeParams = new HashMap<>();
            Node likeNode = RSQLParserBuilder.newRSQLParser().parse("title=like=" + pattern);
            String likeSql = likeNode.accept(new BaseRSQLVisitor(createDbWhere(likeParams), new StubDialect(true)));

            assertThat(likeSql).isEqualTo("film.title like :film_title");
            assertThat(likeParams).containsEntry("film_title", pattern);

            for (String op : List.of("=notlike=", "=nk=")) {
                Map<String, Object> notLikeParams = new HashMap<>();
                Node notLikeNode = RSQLParserBuilder.newRSQLParser().parse("title" + op + pattern);
                String notLikeSql = notLikeNode.accept(new BaseRSQLVisitor(createDbWhere(notLikeParams), new StubDialect(true)));

                assertThat(notLikeSql).isEqualTo("film.title not like :film_title");
                assertThat(notLikeParams).containsEntry("film_title", pattern);
            }
        }
    }

    @Test
    @DisplayName("Quoted RSQL argument with spaces and % wildcard is preserved")
    void likePreservesQuotedWildcardPattern() {
        Map<String, Object> paramMap = new HashMap<>();
        Node node = RSQLParserBuilder.newRSQLParser().parse("title=like='ACADEMY %'");

        String sql = node.accept(new BaseRSQLVisitor(createDbWhere(paramMap), new StubDialect(false)));

        assertThat(sql).isEqualTo("title like :title");
        assertThat(paramMap).containsEntry("title", "ACADEMY %");
    }
}

