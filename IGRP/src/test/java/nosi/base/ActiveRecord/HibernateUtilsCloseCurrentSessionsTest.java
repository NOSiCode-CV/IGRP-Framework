package nosi.base.ActiveRecord;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.zaxxer.hikari.HikariDataSource;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.context.internal.ThreadLocalSessionContext;
import org.hibernate.engine.jdbc.connections.spi.ConnectionProvider;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import nosi.core.config.ConfigApp;
import nosi.core.filter.ThreadLocalFilter;
import nosi.core.webapp.Igrp;
import nosi.core.webapp.security.Permission;

/**
 * Runs on in-memory H2 databases with a HikariCP pool of 2 connections (see src/test/resources).
 * The H2 version of the pom needs Java 11, so on Java 8 these tests are skipped unless
 * an older H2 is given: mvn -Dh2.version=2.1.214 -Dtest=HibernateUtilsCloseCurrentSessionsTest test
 */
class HibernateUtilsCloseCurrentSessionsTest {

    private static final String FAILING = "failing-factory";
    private static final int POOL_SIZE = 2;

    private SessionFactory igrp;
    private SessionFactory app;

    @BeforeAll
    static void requireH2() {
        try {
            Class.forName("org.h2.Driver");
        } catch (ClassNotFoundException | UnsupportedClassVersionError e) {
            assumeTrue(false, "H2 does not run on this Java version: " + e.getMessage());
        }
    }

    @BeforeEach
    void openFactories() {
        igrp = HibernateUtils.getSessionFactory(ConfigApp.getInstance().getBaseConnection(), null);
        app = HibernateUtils.getSessionFactory("session-leak-app", null);
    }

    @AfterEach
    void unbindAll() throws Exception {
        SessionFactory failing = factories().remove(FAILING);
        if (failing != null)
            ThreadLocalSessionContext.unbind(failing);
        for (SessionFactory factory : new SessionFactory[]{igrp, app}) {
            Session session = ThreadLocalSessionContext.unbind(factory);
            if (session != null && session.isOpen())
                session.close();
        }
        Igrp.remove();
    }

    @Test
    void rollsBackTheSessionLeftByKeepConnectionAndReturnsItsConnection() {
        SessionLeakRecord record = new SessionLeakRecord(1);
        record.keepConnection().insert();
        assertFalse(record.hasError(), () -> String.valueOf(record.getError()));
        assertEquals(1, activeConnections(igrp), "keepConnection() keeps the connection out of the pool");
        Session session = igrp.getCurrentSession();
        session.flush();
        assertEquals(1, count(session));

        HibernateUtils.closeCurrentSessions();

        assertFalse(session.isOpen());
        assertEquals(0, activeConnections(igrp));
        assertNull(ThreadLocalSessionContext.unbind(igrp));
        assertEquals(0, committedRecords(igrp), "work that was not committed is rolled back");
    }

    @Test
    void closesSessionsWithoutAnActiveTransaction() {
        Session session = app.getCurrentSession();

        HibernateUtils.closeCurrentSessions();

        assertFalse(session.isOpen());
        assertNull(ThreadLocalSessionContext.unbind(app));
    }

    @Test
    void doesNotOpenASessionWhenThereIsNone() {
        long igrpOpened = igrp.getStatistics().getSessionOpenCount();
        long appOpened = app.getStatistics().getSessionOpenCount();

        HibernateUtils.closeCurrentSessions();

        assertEquals(igrpOpened, igrp.getStatistics().getSessionOpenCount());
        assertEquals(appOpened, app.getStatistics().getSessionOpenCount());
        assertNull(ThreadLocalSessionContext.unbind(igrp));
        assertNull(ThreadLocalSessionContext.unbind(app));
    }

    @Test
    void aFailingFactoryDoesNotStopTheOthersAndItsSessionIsStillClosed() throws Exception {
        AtomicInteger closeCalls = new AtomicInteger();
        SessionFactory failing = bindSessionThatFailsOnRollback(closeCalls);
        factories().put(FAILING, failing);
        igrp.getCurrentSession().beginTransaction();
        count(igrp.getCurrentSession());
        app.getCurrentSession().beginTransaction();
        count(app.getCurrentSession());
        assertEquals(1, activeConnections(igrp));
        assertEquals(1, activeConnections(app));

        assertDoesNotThrow(HibernateUtils::closeCurrentSessions);

        assertEquals(1, closeCalls.get());
        assertNull(ThreadLocalSessionContext.unbind(failing));
        assertEquals(0, activeConnections(igrp));
        assertEquals(0, activeConnections(app));
    }

    @Test
    void requestsThatKeepTheConnectionDoNotExhaustThePool() throws Exception {
        // Each request runs on its own live thread, as in the container's thread pool.
        Thread[] threads = new Thread[POOL_SIZE * 3];
        CountDownLatch end = new CountDownLatch(1);
        try {
            for (int i = 0; i < threads.length; i++) {
                CompletableFuture<Boolean> ok = new CompletableFuture<>();
                threads[i] = new Thread(() -> {
                    try {
                        new ThreadLocalFilter().doFilter(null, null, (req, res) -> {
                            SessionLeakRecord query = new SessionLeakRecord();
                            query.find().keepConnection().all();
                            ok.complete(!query.hasError());
                        });
                        end.await();
                    } catch (Throwable e) {
                        ok.completeExceptionally(e);
                    }
                });
                threads[i].setDaemon(true);
                threads[i].start();
                assertTrue(ok.get(20, TimeUnit.SECONDS), "request " + (i + 1) + " got no connection");
            }
        } finally {
            end.countDown();
        }
        for (Thread thread : threads)
            thread.join(5000);
        assertEquals(0, activeConnections(igrp));
    }

    @Test
    void filterAlwaysClearsTheThreadAndKeepsTheOriginalException() throws Exception {
        factories().put(FAILING, bindSessionThatFailsOnRollback(new AtomicInteger()));
        Field cacheField = Permission.class.getDeclaredField("permissionCache");
        cacheField.setAccessible(true);
        @SuppressWarnings("unchecked")
        ThreadLocal<Map<String, Boolean>> cache = (ThreadLocal<Map<String, Boolean>>) cacheField.get(null);
        Igrp[] during = new Igrp[1];
        IllegalStateException failure = new IllegalStateException("request failed");

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> new ThreadLocalFilter().doFilter(null, null, (req, res) -> {
                    during[0] = Igrp.getInstance();
                    cache.get().put("page", true);
                    new SessionLeakRecord().find().keepConnection().all();
                    throw failure;
                }));

        assertSame(failure, thrown);
        assertNotNull(during[0]);
        assertNull(Igrp.getInstance());
        assertTrue(cache.get().isEmpty());
        assertEquals(0, activeConnections(igrp));
    }

    private static long count(Session session) {
        return ((Number) session.createNativeQuery("select count(*) from session_leak_record").getSingleResult()).longValue();
    }

    private static long committedRecords(SessionFactory factory) {
        try (Session session = factory.openSession()) {
            return count(session);
        }
    }

    private static int activeConnections(SessionFactory factory) {
        return ((SessionFactoryImplementor) factory).getServiceRegistry().getService(ConnectionProvider.class)
                .unwrap(HikariDataSource.class).getHikariPoolMXBean().getActiveConnections();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, SessionFactory> factories() throws Exception {
        Field field = HibernateUtils.class.getDeclaredField("SESSION_FACTORY");
        field.setAccessible(true);
        return (Map<String, SessionFactory>) field.get(null);
    }

    private static SessionFactory bindSessionThatFailsOnRollback(AtomicInteger closeCalls) {
        SessionFactory factory = proxy(SessionFactory.class, (proxy, method, args) -> null);
        ThreadLocalSessionContext.bind(proxy(Session.class, (proxy, method, args) -> {
            switch (method.getName()) {
                case "getSessionFactory":
                    return factory;
                case "isOpen":
                    return closeCalls.get() == 0;
                case "close":
                    closeCalls.incrementAndGet();
                    return null;
                default:
                    throw new IllegalStateException("rollback failed");
            }
        }));
        return factory;
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                case "toString":
                    return type.getSimpleName() + " (test)";
                default:
                    return handler.invoke(proxy, method, args);
            }
        }));
    }
}
