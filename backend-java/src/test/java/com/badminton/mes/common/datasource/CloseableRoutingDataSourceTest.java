package com.badminton.mes.common.datasource;

import java.io.Closeable;
import java.sql.Connection;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link CloseableRoutingDataSource} 的资源释放行为验证。
 *
 * <p>为什么必须测这个：{@code LazyConnectionDataSourceProxy} 不实现 {@code Closeable}，
 * 若不转发 close，应用关闭时主库与从库两个 Hikari 池都不会释放，会残留线程与物理连接。
 * 这条缺陷在功能测试里完全看不出来，只能通过断言 close 被调用来锁定。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
@DisplayName("可关闭的路由数据源")
class CloseableRoutingDataSourceTest {

    @Test
    @DisplayName("close 会关闭主库与从库两个连接池")
    void closeClosesBothPools() {
        CountingDataSource master = new CountingDataSource();
        CountingDataSource slave = new CountingDataSource();
        ReadWriteRoutingDataSource routing = new ReadWriteRoutingDataSource(master, slave);
        CloseableRoutingDataSource dataSource =
                new CloseableRoutingDataSource(routing, master, slave);

        dataSource.close();

        assertThat(master.closeCount.get()).isEqualTo(1);
        assertThat(slave.closeCount.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("重复 close 不抛异常")
    void closeIsIdempotentFromCallerPerspective() {
        CountingDataSource master = new CountingDataSource();
        CountingDataSource slave = new CountingDataSource();
        ReadWriteRoutingDataSource routing = new ReadWriteRoutingDataSource(master, slave);
        CloseableRoutingDataSource dataSource =
                new CloseableRoutingDataSource(routing, master, slave);

        dataSource.close();
        dataSource.close();

        assertThat(master.closeCount.get()).isEqualTo(2);
        assertThat(slave.closeCount.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("底层池关闭抛异常时不影响另一个池释放")
    void closingOnePoolFailureDoesNotBlockTheOther() {
        CountingDataSource master = CountingDataSource.failingOnClose();
        CountingDataSource slave = new CountingDataSource();
        ReadWriteRoutingDataSource routing = new ReadWriteRoutingDataSource(master, slave);
        CloseableRoutingDataSource dataSource =
                new CloseableRoutingDataSource(routing, master, slave);

        dataSource.close();

        assertThat(master.closeCount.get()).isEqualTo(1);
        assertThat(slave.closeCount.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("仍实现 DataSource 且可关闭")
    void isBothDataSourceAndCloseable() {
        CountingDataSource master = new CountingDataSource();
        CountingDataSource slave = new CountingDataSource();
        ReadWriteRoutingDataSource routing = new ReadWriteRoutingDataSource(master, slave);
        DataSource dataSource = new CloseableRoutingDataSource(routing, master, slave);

        assertThat(dataSource).isInstanceOf(Closeable.class);
    }

    /**
     * 可统计 close 调用次数的测试数据源。
     *
     * <p>只实现 {@link DataSource#getConnection()}，其余方法抛
     * {@link UnsupportedOperationException}——本测试只关心 close 转发。
     */
    private static final class CountingDataSource implements DataSource, Closeable {

        /** close 被调用的次数。 */
        private final AtomicInteger closeCount = new AtomicInteger();

        /** 是否在 close 时抛异常，用于验证异常隔离。 */
        private final boolean failOnClose;

        private CountingDataSource() {
            this(false);
        }

        private CountingDataSource(boolean failOnClose) {
            this.failOnClose = failOnClose;
        }

        /**
         * 构造一个 close 时抛异常的测试数据源。
         *
         * @return 会在 close 时抛异常的数据源
         */
        private static CountingDataSource failingOnClose() {
            return new CountingDataSource(true);
        }

        @Override
        public void close() throws java.io.IOException {
            closeCount.incrementAndGet();
            if (failOnClose) {
                throw new java.io.IOException("模拟连接池关闭失败");
            }
        }

        @Override
        public Connection getConnection() {
            throw new UnsupportedOperationException("测试桩不提供连接");
        }

        @Override
        public Connection getConnection(String username, String password) {
            throw new UnsupportedOperationException("测试桩不提供连接");
        }

        @Override
        public java.io.PrintWriter getLogWriter() {
            throw new UnsupportedOperationException("测试桩不支持");
        }

        @Override
        public void setLogWriter(java.io.PrintWriter out) {
            throw new UnsupportedOperationException("测试桩不支持");
        }

        @Override
        public void setLoginTimeout(int seconds) {
            throw new UnsupportedOperationException("测试桩不支持");
        }

        @Override
        public int getLoginTimeout() {
            throw new UnsupportedOperationException("测试桩不支持");
        }

        @Override
        public java.util.logging.Logger getParentLogger() {
            throw new UnsupportedOperationException("测试桩不支持");
        }

        @Override
        public <T> T unwrap(Class<T> iface) {
            throw new UnsupportedOperationException("测试桩不支持");
        }

        @Override
        public boolean isWrapperFor(Class<?> iface) {
            return false;
        }
    }
}
