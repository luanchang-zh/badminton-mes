package com.badminton.mes.module.wage.service;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 计件核算 RMI 调用方动态代理监控器（基于 JDK {@link Proxy#newProxyInstance}）。
 *
 * <p>横切关注点位于消费侧：记录方法名、参数数量、调用耗时与异常，同时输出至 {@code app.log} 与 {@code perf.log}。
 */
public class RmiInvocationMonitor implements InvocationHandler {

    private static final Logger log = LoggerFactory.getLogger(RmiInvocationMonitor.class);
    private static final Logger perfLog = LoggerFactory.getLogger("com.badminton.mes.perf");

    private final Object targetStub;

    private RmiInvocationMonitor(Object targetStub) {
        this.targetStub = targetStub;
    }

    @SuppressWarnings("unchecked")
    public static <T> T wrap(Class<T> interfaceType, T stub) {
        return (T) Proxy.newProxyInstance(
                interfaceType.getClassLoader(),
                new Class<?>[]{interfaceType},
                new RmiInvocationMonitor(stub));
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if (method.getDeclaringClass() == Object.class) {
            return method.invoke(targetStub, args);
        }
        int argCount = args == null ? 0 : args.length;
        String ifaceName = method.getDeclaringClass().getSimpleName();
        long startNanos = System.nanoTime();
        try {
            Object result = method.invoke(targetStub, args);
            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
            log.info("[RMI 调用] {}#{} 参数数={} 耗时={} ms 状态=OK", ifaceName, method.getName(), argCount, elapsedMs);
            perfLog.info("RMI|{}|{}|OK|{}ms", ifaceName, method.getName(), elapsedMs);
            return result;
        } catch (InvocationTargetException ex) {
            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
            Throwable cause = ex.getTargetException();
            log.error("[RMI 调用] {}#{} 参数数={} 耗时={} ms 状态=ERR message={}",
                    ifaceName, method.getName(), argCount, elapsedMs, cause.getMessage());
            perfLog.info("RMI|{}|{}|ERR|{}ms", ifaceName, method.getName(), elapsedMs);
            throw cause;
        }
    }
}
