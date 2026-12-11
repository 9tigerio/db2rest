package com.homihq.db2rest.config;

import com.db2rest.jdbc.dialect.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homihq.db2rest.bulk.DataProcessor;
import com.homihq.db2rest.bulk.FileSubject;
import com.homihq.db2rest.jdbc.JdbcManager;
import com.homihq.db2rest.jdbc.JdbcOperationService;
import com.homihq.db2rest.config.jinjava.DisabledExpressionTokenScannerSymbols;
import com.homihq.db2rest.jdbc.core.DbOperationService;
import com.homihq.db2rest.jdbc.core.service.*;
import com.homihq.db2rest.jdbc.multidb.RoutingDataSource;
import com.homihq.db2rest.jdbc.processor.*;
import com.homihq.db2rest.jdbc.sql.SqlCreatorTemplate;
import com.homihq.db2rest.jdbc.template.SqlTemplateLimits;
import com.homihq.db2rest.jdbc.tsid.TSIDProcessor;
import com.homihq.db2rest.jdbc.validator.CustomPlaceholderValidators;
import com.homihq.db2rest.multidb.DatabaseConnectionDetail;
import com.homihq.db2rest.multidb.DatabaseProperties;
import com.hubspot.jinjava.Jinjava;
import com.hubspot.jinjava.JinjavaConfig;
import com.zaxxer.hikari.HikariConfig;
import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import com.zaxxer.hikari.HikariDataSource;
import gg.jte.CodeResolver;
import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.resolve.ResourceCodeResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class DbServiceConfiguration {

    private final DatabaseProperties databaseProperties;
    private final ObjectMapper objectMapper;

    @Bean
    @ConditionalOnMissingBean(DataSource.class)
    public DataSource dataSource() {

        final Map<Object, Object> dataSources = this.buildDataSources();

        final RoutingDataSource routingDataSource = new RoutingDataSource();
        routingDataSource.setTargetDataSources(dataSources);

        return routingDataSource;
    }

    private Map<Object, Object> buildDataSources() {
        final Map<Object, Object> result = new HashMap<>();

        log.debug("Databases - {}", databaseProperties.getDatabases());

        if (!databaseProperties.isRdbmsConfigured()) {
            log.info("*** No RDBMS configured.");
            return result;
        }


        for (DatabaseConnectionDetail connectionDetail : databaseProperties.getDatabases()) {

            if (connectionDetail.isJdbcPresent())
                result.put(connectionDetail.id(), this.buildDataSource(connectionDetail));
        }

        return result;
    }


    private DataSource buildDataSource(DatabaseConnectionDetail connectionDetail) {
        final HikariConfig config = new HikariConfig();

        config.setJdbcUrl(connectionDetail.url());
        config.setUsername(connectionDetail.username());
        config.setPassword(connectionDetail.password());
        config.setMaximumPoolSize(connectionDetail.maxConnections());

        config.setAutoCommit(false);
        return new HikariDataSource(config);
    }

    @Bean
    public JdbcManager jdbcManager() {

        List<Dialect> dialects = List.of(
                new PostGreSQLDialect(objectMapper),
                new DB2RestMySQLDialect(objectMapper),
                new MariaDBDialect(objectMapper),
                new OracleDialect(objectMapper),
                new MsSQLServerDialect(objectMapper),
                new SQLiteDialect(objectMapper),
                new DB2RestDB2Dialect(objectMapper)
        );

        return new JdbcManager(dataSource(), dialects, databaseProperties);
    }

    @Bean
    public JdbcOperationService operationService() {
        return new JdbcOperationService();
    }


    @Bean
    public SqlCreatorTemplate sqlCreatorTemplate(TemplateEngine templateEngine, JdbcManager jdbcManager) {
        return new SqlCreatorTemplate(templateEngine, jdbcManager);
    }

    @Bean
    public TemplateEngine templateEngine() {
        CodeResolver codeResolver =
                new ResourceCodeResolver("sql-templates");
        return TemplateEngine
                .createPrecompiled(ContentType.Plain);
    }

    @Bean
    public Jinjava jinjava() {
        JinjavaConfig config = JinjavaConfig
                .newBuilder()
                .withTokenScannerSymbols(new DisabledExpressionTokenScannerSymbols())
                .withMaxOutputSize(SqlTemplateLimits.DEFAULTS.maxRenderedChars())
                .build();

        return new Jinjava(config);
    }

    //START ::: Processors
    @Bean
    public TSIDProcessor tsidProcessor() {
        return new TSIDProcessor();
    }

    @Bean
    public JoinProcessor joinProcessor(JdbcManager jdbcManager, Db2RestConfigProperties db2RestConfigProperties) {
        return new JoinProcessor(jdbcManager, db2RestConfigProperties);
    }

    @Bean
    public OrderByProcessor orderByProcessor() {
        return new OrderByProcessor();
    }

    @Bean
    public RootTableFieldProcessor rootTableFieldProcessor() {
        return new RootTableFieldProcessor();
    }

    @Bean
    public RootTableProcessor rootTableProcessor(JdbcManager jdbcManager) {
        return new RootTableProcessor(jdbcManager);
    }

    @Bean
    public RootWhereProcessor rootWhereProcessor(JdbcManager jdbcManager, Db2RestConfigProperties db2RestConfigProperties) {
        return new RootWhereProcessor(jdbcManager, db2RestConfigProperties);
    }

    @Bean
    public PrimaryKeyProcessor primaryKeyProcessor() {
        return new PrimaryKeyProcessor();
    }

    //END ::: Processors

    //START ::: Validator
    @Bean
    public CustomPlaceholderValidators customPlaceholderValidators() {
        return new CustomPlaceholderValidators();
    }

    //END ::: Validator

    //START ::: Service
    //CREATE SERVICE

    @Bean
    public BulkCreateService bulkCreateService(TSIDProcessor tsidProcessor,
                                               SqlCreatorTemplate sqlCreatorTemplate,
                                               JdbcManager jdbcManager,
                                               DbOperationService dbOperationService,
                                               List<DataProcessor> dataProcessors,
                                               FileSubject fileSubject) {
        return new JdbcBulkCreateService(tsidProcessor, sqlCreatorTemplate, jdbcManager, dbOperationService, fileSubject);
    }

    @Bean
    public CreateService createService(TSIDProcessor tsidProcessor,
                                       SqlCreatorTemplate sqlCreatorTemplate,
                                       JdbcManager jdbcManager,
                                       DbOperationService dbOperationService) {
        return new JdbcCreateService(tsidProcessor, sqlCreatorTemplate, jdbcManager, dbOperationService);
    }

    //QUERY SERVICE
    @Bean
    public CountQueryService countQueryService(
            JdbcManager jdbcManager,
            SqlCreatorTemplate sqlCreatorTemplate,
            List<ReadProcessor> processorList,
            DbOperationService dbOperationService) {
        return new JdbcCountQueryService(
                jdbcManager,
                dbOperationService, processorList, sqlCreatorTemplate);
    }

    @Bean
    public ExistsQueryService existsQueryService(
            JdbcManager jdbcManager,
            SqlCreatorTemplate sqlCreatorTemplate,
            List<ReadProcessor> processorList,
            DbOperationService dbOperationService) {
        return new JdbcExistsQueryService(jdbcManager, dbOperationService, processorList, sqlCreatorTemplate);
    }

    @Bean
    public FindOneService findOneService(
            JdbcManager jdbcManager,
            SqlCreatorTemplate sqlCreatorTemplate,
            List<ReadProcessor> processorList,
            DbOperationService dbOperationService) {
        return new JdbcFindOneService(jdbcManager, sqlCreatorTemplate, processorList, dbOperationService);
    }

    @Bean
    public ReadService readService(
            JdbcManager jdbcManager,
            SqlCreatorTemplate sqlCreatorTemplate,
            List<ReadProcessor> processorList,
            DbOperationService dbOperationService) {
        return new JdbcReadService(jdbcManager, dbOperationService, processorList, sqlCreatorTemplate);
    }

    //UPDATE SERVICE
    @Bean
    public UpdateService updateService(
            JdbcManager jdbcManager,
            SqlCreatorTemplate sqlCreatorTemplate,
            DbOperationService dbOperationService,
            Db2RestConfigProperties db2RestConfigProperties) {
        return new JdbcUpdateService(jdbcManager, sqlCreatorTemplate, dbOperationService, db2RestConfigProperties);
    }


    //DELETE SERVICE
    @Bean
    public DeleteService deleteService(
            JdbcManager jdbcManager,
            SqlCreatorTemplate sqlCreatorTemplate,
            DbOperationService dbOperationService,
            Db2RestConfigProperties db2RestConfigProperties) {
        return new JdbcDeleteService(jdbcManager, sqlCreatorTemplate, dbOperationService, db2RestConfigProperties);
    }

    //RPC
    @Bean
    public FunctionService functionService(JdbcManager jdbcManager) {
        return new JdbcFunctionService(jdbcManager);
    }

    @Bean
    public ProcedureService procedureService(JdbcManager jdbcManager) {
        return new JdbcProcedureService(jdbcManager);
    }

    @Bean
    public SQLTemplateExecutorService templateService(
            Jinjava jinjava,
            Db2RestConfigProperties db2RestConfigProperties,
            DbOperationService dbOperationService,
            JdbcManager jdbcManager,
            CustomPlaceholderValidators customPlaceholderValidators
    ) {
        return new JinJavaTemplateExecutorService(
                jinjava,
                db2RestConfigProperties,
                dbOperationService,
                jdbcManager,
                customPlaceholderValidators
        );
    }

    /**
     * Publishes the SQL template cache counters: db2rest.sql.template.cache.size (gauge) and
     * db2rest.sql.template.cache.lookups tagged result=hit|miss|reload, plus
     * db2rest.sql.template.cache.evictions.
     */
    @Bean
    public MeterBinder sqlTemplateCacheMetrics(SQLTemplateExecutorService templateService) {
        return registry -> {
            if (!(templateService instanceof JinJavaTemplateExecutorService service)) {
                return;
            }
            Gauge.builder("db2rest.sql.template.cache.size", service, s -> s.templateCacheStats().size())
                    .description("SQL templates held in the cache")
                    .register(registry);
            FunctionCounter.builder("db2rest.sql.template.cache.lookups", service, s -> s.templateCacheStats().hits())
                    .tag("result", "hit").register(registry);
            FunctionCounter.builder("db2rest.sql.template.cache.lookups", service, s -> s.templateCacheStats().misses())
                    .tag("result", "miss").register(registry);
            FunctionCounter.builder("db2rest.sql.template.cache.lookups", service, s -> s.templateCacheStats().reloads())
                    .tag("result", "reload").register(registry);
            FunctionCounter.builder("db2rest.sql.template.cache.evictions", service,
                    s -> s.templateCacheStats().evictions()).register(registry);
        };
    }

    //END ::: Services


}
