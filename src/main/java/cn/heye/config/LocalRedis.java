package cn.heye.config;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** 仅由本机启动脚本启用；已有 Redis 和外部配置由用户管理。 */
@Component
@ConditionalOnProperty(name = "heye.local-redis", havingValue = "true")
class LocalRedis {
    private static final Logger log = LoggerFactory.getLogger(LocalRedis.class);
    private final RedisProperties redis;
    private final RedisConnectionFactory connections;
    private final boolean cacheEnabled;
    private Process child;

    LocalRedis(RedisProperties redis, RedisConnectionFactory connections,
               @Value("${heye.cache.enabled}") boolean cacheEnabled) {
        this.redis = redis;
        this.connections = connections;
        this.cacheEnabled = cacheEnabled;
    }

    @PostConstruct
    void start() throws InterruptedException {
        if (!cacheEnabled || !"127.0.0.1".equals(redis.getHost())
                || StringUtils.hasText(redis.getUrl()) || StringUtils.hasText(redis.getPassword())
                || StringUtils.hasText(redis.getUsername()) || redis.getPort() <= 0) {
            return;
        }
        if (ready()) {
            log.info("复用 Redis 127.0.0.1:{}", redis.getPort());
            return;
        }
        Process started = null;
        try {
            started = startServer();
            for (int attempt = 0; attempt < 20 && started.isAlive(); attempt++) {
                Thread.sleep(100);
                if (ready()) {
                    log.info("本机 Redis 已就绪，端口 {}", redis.getPort());
                    child = started;
                    return;
                }
            }
            log.warn("Redis 未就绪，请检查端口 {}。商城将继续使用 SQLite。", redis.getPort());
        } catch (IOException e) {
            log.warn("无法启动 redis-server，请安装并加入 PATH。商城将继续使用 SQLite。{}", e.getMessage());
        } finally {
            if (started != null && child == null) started.destroy();
        }
    }

    Process startServer() throws IOException {
        return new ProcessBuilder("redis-server", "--bind", "127.0.0.1",
                "--port", Integer.toString(redis.getPort()), "--save", "", "--appendonly", "no",
                "--dbfilename", "heye-" + UUID.randomUUID() + ".rdb")
                .inheritIO().start();
    }

    private boolean ready() {
        try (var connection = connections.getConnection()) {
            return "PONG".equals(connection.ping());
        } catch (DataAccessException unavailable) {
            return false;
        }
    }

    @PreDestroy
    void stop() {
        if (child != null) child.destroy();
    }
}
