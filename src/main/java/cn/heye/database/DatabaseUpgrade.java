package cn.heye.database;

import cn.heye.config.PaymentConfig;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import javax.sql.DataSource;

/** SQLite 的 CREATE TABLE IF NOT EXISTS 不会给旧表增加列，按实际表结构增量升级。 */
@Component
public class DatabaseUpgrade implements ApplicationRunner {
    private final JdbcTemplate db;
    private final PaymentConfig payment;
    private final DataSource dataSource;

    public DatabaseUpgrade(DataSource dataSource, PaymentConfig payment) {
        this.db = new JdbcTemplate(dataSource);
        this.payment = payment;
        this.dataSource = dataSource;
    }

    @Override
    @Transactional(rollbackFor = IOException.class)
    public void run(ApplicationArguments args) throws IOException {
        var columns =
                PropertiesLoaderUtils.loadProperties(
                        new ClassPathResource("db/migration/columns.properties"));
        for (String key : columns.stringPropertyNames()) {
            String[] parts = key.split("\\.", 2);
            addColumn(parts[0], parts[1], columns.getProperty(key));
        }

        var deadlines = new ClassPathResource("db/migration/payment-deadlines.sql");
        db.update(deadlines.getContentAsString(StandardCharsets.UTF_8), payment.millis);

        var script =
                new ResourceDatabasePopulator(new ClassPathResource("db/migration/backfill.sql"));
        script.setSqlScriptEncoding(StandardCharsets.UTF_8.name());
        script.execute(dataSource);
    }

    private void addColumn(String table, String column, String definition) {
        String sql = "SELECT count(*) FROM pragma_table_info(?) WHERE name=?";
        if (db.queryForObject(sql, Integer.class, table, column) == 0) {
            db.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
    }
}
