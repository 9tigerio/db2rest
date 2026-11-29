package com.db2rest.jdbc.dialect;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PostGreSQLDialectTest {

    private final PostGreSQLDialect dialect = new PostGreSQLDialect(new ObjectMapper());

    @Test
    @DisplayName("PostGreSQLDialect advertises native ILIKE support")
    void supportsNativeILike() {
        assertThat(dialect.supportsNativeILike()).isTrue();
    }

    @Test
    @DisplayName("PostGreSQLDialect renders native ilike and not ilike expressions")
    void renderILikeExpression() {
        assertThat(dialect.renderILikeExpression("film.title", ":film_title", false))
                .isEqualTo("film.title ilike :film_title");
        assertThat(dialect.renderILikeExpression("film.title", ":film_title", true))
                .isEqualTo("film.title not ilike :film_title");
    }
}

