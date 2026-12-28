package cn.heye.config;

import static org.mockito.Mockito.*;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;

class LocalRedisTests {
    private final RedisProperties redis = new RedisProperties();
    private final RedisConnectionFactory connections = mock(RedisConnectionFactory.class);
    private final RedisConnection connection = mock(RedisConnection.class);

    LocalRedisTests() {
        redis.setHost("127.0.0.1");
        redis.setPort(6380);
        when(connection.ping()).thenReturn("PONG");
    }

    @Test
    void reusesRunningRedisWithoutStartingAnotherProcess() throws Exception {
        var local = spy(new LocalRedis(redis, connections, true));
        when(connections.getConnection()).thenReturn(connection);
        local.start();
        local.stop();
        verify(connection).ping();
        verify(connection).close();
        verify(local, never()).startServer();
    }

    @Test
    void stopsTheServerItStarted() throws Exception {
        var local = spy(new LocalRedis(redis, connections, true));
        var child = mock(Process.class);
        doReturn(child).when(local).startServer();
        when(child.isAlive()).thenReturn(true);
        when(connections.getConnection())
                .thenThrow(new RedisConnectionFailureException("offline")).thenReturn(connection);
        local.start();
        verify(connection).ping();
        verify(child, never()).destroy();
        local.stop();
        verify(child).destroy();
    }

    @Test
    void missingExecutableDoesNotPreventStartup() throws Exception {
        var local = spy(new LocalRedis(redis, connections, true));
        when(connections.getConnection()).thenThrow(new RedisConnectionFailureException("offline"));
        doThrow(new IOException("redis-server unavailable")).when(local).startServer();
        local.start();
        verify(local).startServer();
        local.stop();
    }

    @Test
    void disabledCacheOrExternalConfigurationSkipsLocalStartup() throws Exception {
        new LocalRedis(redis, connections, false).start();
        var local = new LocalRedis(redis, connections, true);
        redis.setHost("redis");
        local.start();
        redis.setHost("127.0.0.1");
        redis.setPassword("configured");
        local.start();
        verifyNoInteractions(connections);
    }
}
