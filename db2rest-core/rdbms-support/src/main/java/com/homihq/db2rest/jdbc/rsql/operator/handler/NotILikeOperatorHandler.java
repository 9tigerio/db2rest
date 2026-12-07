package com.homihq.db2rest.jdbc.rsql.operator.handler;

import com.db2rest.jdbc.dialect.Dialect;
import com.db2rest.jdbc.dialect.model.DbColumn;
import com.db2rest.jdbc.dialect.model.DbWhere;
import com.homihq.db2rest.jdbc.rsql.operator.OperatorHandler;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public class NotILikeOperatorHandler implements OperatorHandler {

    @Override
    public String handle(Dialect dialect, DbColumn column, DbWhere dbWhere, String value, Class type, Map<String, Object> paramMap) {
        String rawValue = Objects.toString(value, "");
        String patternValue = dialect.supportsNativeILike()
                ? rawValue
                : rawValue.toLowerCase(Locale.ROOT);
        String vo = dbWhere.autoWrapLikeWildcards() ? "%" + patternValue + "%" : patternValue;

        String columnExpr;
        String key;
        if (dialect.supportAlias()) {
            key = reviewAndSetParam(dialect.getAliasedNameParam(column, dbWhere.isDelete()), vo, paramMap);
            columnExpr = dialect.getAliasedName(column, dbWhere.isDelete());
        } else {
            key = reviewAndSetParam(column.name(), vo, paramMap);
            columnExpr = column.name();
        }

        return dialect.renderILikeExpression(columnExpr, PREFIX + key, true);
    }

}

