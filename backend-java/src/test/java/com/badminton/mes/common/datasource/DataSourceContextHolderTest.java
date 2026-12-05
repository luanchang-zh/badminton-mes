package com.badminton.mes.common.datasource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link DataSourceContextHolder} 的线程隔离与嵌套还原行为验证。
 *
 * @author 成员 B
 * @date 2026/11/29
 */
@DisplayName("数据源路由上下文")
class DataSourceContextHolderTest {

    @AfterEach
    void clearContext() {
        DataSourceContextHolder.clear();
    }

    @Test
    @DisplayName("未设置时读取为空")
    void returnsNullWhenNotSet() {
        assertThat(DataSourceContextHolder.get()).isNull();
    }

    @Test
    @DisplayName("设置后可以读回，清空后恢复为空")
    void setThenClear() {
        DataSourceContextHolder.set(DataSourceRouteKey.SLAVE);

        assertThat(DataSourceContextHolder.get()).isEqualTo(DataSourceRouteKey.SLAVE);

        DataSourceContextHolder.clear();

        assertThat(DataSourceContextHolder.get()).isNull();
    }

    @Test
    @DisplayName("嵌套设置后还原到外层值")
    void restoreToPreviousRoute() {
        DataSourceRouteKey outerPrevious = DataSourceContextHolder.set(DataSourceRouteKey.MASTER);
        DataSourceRouteKey innerPrevious = DataSourceContextHolder.set(DataSourceRouteKey.SLAVE);

        assertThat(innerPrevious).isEqualTo(DataSourceRouteKey.MASTER);

        DataSourceContextHolder.restore(innerPrevious);

        assertThat(DataSourceContextHolder.get()).isEqualTo(DataSourceRouteKey.MASTER);
        assertThat(outerPrevious).isNull();
    }

    @Test
    @DisplayName("还原到 null 等同于清空，不会残留空条目")
    void restoreNullClearsEntry() {
        DataSourceContextHolder.set(DataSourceRouteKey.SLAVE);

        DataSourceContextHolder.restore(null);

        assertThat(DataSourceContextHolder.get()).isNull();
    }

    @Test
    @DisplayName("不同线程的路由键互不影响")
    void isThreadIsolated() throws InterruptedException {
        DataSourceContextHolder.set(DataSourceRouteKey.SLAVE);

        String[] otherThreadRoute = new String[1];
        Thread worker = new Thread(() -> {
            DataSourceRouteKey route = DataSourceContextHolder.get();
            otherThreadRoute[0] = route == null ? "NULL" : route.name();
        });
        worker.start();
        worker.join();

        assertThat(otherThreadRoute[0]).isEqualTo("NULL");
        assertThat(DataSourceContextHolder.get()).isEqualTo(DataSourceRouteKey.SLAVE);
    }
}
