package com.badminton.mes.rmi.client;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * 基于 JDK 动态代理与反射机制的 RMI 调用监控拦截器。
 */
public class RmiInvocationMonitor implements InvocationHandler {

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
        long startNanos = System.nanoTime();
        try {
            Object result = method.invoke(targetStub, args);
            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
            System.out.printf("[RMI 调用] %s#%s 参数数=%d 耗时=%d ms 状态=OK%n",
                    method.getDeclaringClass().getSimpleName(), method.getName(), argCount, elapsedMs);
            return result;
        } catch (InvocationTargetException ex) {
            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
            Throwable cause = ex.getTargetException();
            System.err.printf("[RMI 调用] %s#%s 参数数=%d 耗时=%d ms 状态=ERR (%s)%n",
                    method.getDeclaringClass().getSimpleName(), method.getName(), argCount, elapsedMs,
                    cause.getMessage());
            throw cause;
        }
    }
}
