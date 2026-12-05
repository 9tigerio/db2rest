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

    private static DbWhere createDbWhere(Map<String, Object> paramMap, boolean autoWrapLikeWildcards) {
        DbTable table = filmTable();
        return new DbWhere("film", table, table.dbColumns(), paramMap, "read", List.of(table), autoWrapLikeWildcards);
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
    @DisplayName("=like= wraps value with % by default (autoWrapLikeWildcards = true)")
    void likeWrapsValueByDefault() {
        Map<String, Object> paramMap = new HashMap<>();
        Node node = RSQLParserBuilder.newRSQLParser().parse("title=like=ACADEMY");

        String sql = node.accept(new BaseRSQLVisitor(createDbWhere(paramMap), new StubDialect(true)));

        assertThat(sql).isEqualTo("film.title like :film_title");
        assertThat(paramMap).containsEntry("film_title", "%ACADEMY%");
    }

    @Test
    @DisplayName("=notlike= and =nk= wrap value with % by default (autoWrapLikeWildcards = true)")
    void notLikeWrapsValueByDefault() {
        for (String filter : List.of("title=notlike=ACADEMY", "title=nk=ACADEMY")) {
            Map<String, Object> paramMap = new HashMap<>();
            Node node = RSQLParserBuilder.newRSQLParser().parse(filter);

            String sql = node.accept(new BaseRSQLVisitor(createDbWhere(paramMap), new StubDialect(true)));

            assertThat(sql).isEqualTo("film.title not like :film_title");
            assertThat(paramMap).containsEntry("film_title", "%ACADEMY%");
        }
    }

    @Test
    @DisplayName("=like=, =notlike=, and =nk= do not wrap values when autoWrapLikeWildcards is false")
    void likeAndNotLikeDoNotWrapWhenDisabled() {
        for (String pattern : List.of("ACADEMY", "ACAD%", "%DINOSAUR", "ACAD%DINOSAUR", "%ACAD%")) {
            Map<String, Object> likeParams = new HashMap<>();
            Node likeNode = RSQLParserBuilder.newRSQLParser().parse("title=like=" + pattern);
            String likeSql = likeNode.accept(new BaseRSQLVisitor(createDbWhere(likeParams, false), new StubDialect(true)));

            assertThat(likeSql).isEqualTo("film.title like :film_title");
            assertThat(likeParams).containsEntry("film_title", pattern);

            for (String op : List.of("=notlike=", "=nk=")) {
                Map<String, Object> notLikeParams = new HashMap<>();
                Node notLikeNode = RSQLParserBuilder.newRSQLParser().parse("title" + op + pattern);
                String notLikeSql = notLikeNode.accept(new BaseRSQLVisitor(createDbWhere(notLikeParams, false), new StubDialect(true)));

                assertThat(notLikeSql).isEqualTo("film.title not like :film_title");
                assertThat(notLikeParams).containsEntry("film_title", pattern);
            }
        }
    }

    @Test
    @DisplayName("Quoted RSQL argument with spaces and % wildcard is passed unchanged when autoWrapLikeWildcards is false")
    void likePreservesQuotedWildcardPatternWhenDisabled() {
        Map<String, Object> paramMap = new HashMap<>();
        Node node = RSQLParserBuilder.newRSQLParser().parse("title=like='ACADEMY %'");

        String sql = node.accept(new BaseRSQLVisitor(createDbWhere(paramMap, false), new StubDialect(false)));

        assertThat(sql).isEqualTo("title like :title");
        assertThat(paramMap).containsEntry("title", "ACADEMY %");
    }
}
