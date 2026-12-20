package nosi.base.ActiveRecord;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.Transaction;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.engine.spi.SessionImplementor;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.EventType;
import org.hibernate.event.spi.PostDeleteEvent;
import org.hibernate.event.spi.PostDeleteEventListener;
import org.hibernate.event.spi.PostInsertEvent;
import org.hibernate.event.spi.PostInsertEventListener;
import org.hibernate.event.spi.PostUpdateEvent;
import org.hibernate.event.spi.PostUpdateEventListener;
import org.hibernate.persister.entity.EntityPersister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tells whether a session has database changes that are not committed yet, so that
 * HibernateUtils.closeCurrentSessions() can warn when it rolls them back.
 * <p>
 * session.isDirty() alone is not enough: entities with IDENTITY keys are inserted as soon as they
 * are persisted, and a flush sends the other changes, so the session looks clean while the
 * transaction still holds the changes. This listener remembers, per thread, the sessions that
 * inserted, updated or deleted an entity, until their transaction ends.
 * Bulk HQL or native executeUpdate() calls do not fire these events and are not seen here.
 */
final class PendingWorkTracker implements PostInsertEventListener, PostUpdateEventListener, PostDeleteEventListener {

   private static final long serialVersionUID = 1L;
   private static final Logger LOG = LoggerFactory.getLogger(PendingWorkTracker.class);
   private static final PendingWorkTracker INSTANCE = new PendingWorkTracker();

   // Weak, so that a session closed without ending its transaction is not kept in memory.
   private static final ThreadLocal<Set<SessionImplementor>> WRITTEN =
           ThreadLocal.withInitial(() -> Collections.newSetFromMap(new WeakHashMap<>()));

   private PendingWorkTracker() {}

   /** Never throws: without the listener, only changes not yet flushed are seen. */
   static void register(SessionFactory factory) {
      try {
         final EventListenerRegistry registry = ((SessionFactoryImplementor) factory).getServiceRegistry()
                 .getService(EventListenerRegistry.class);
         registry.appendListeners(EventType.POST_INSERT, INSTANCE);
         registry.appendListeners(EventType.POST_UPDATE, INSTANCE);
         registry.appendListeners(EventType.POST_DELETE, INSTANCE);
      } catch (RuntimeException e) {
         LOG.warn("Could not watch for uncommitted changes in SessionFactory {}", factory, e);
      }
   }

   /**
    * True if the session has an open transaction with inserts, updates or deletes, sent or not.
    * A session that only read data returns false. Never throws: returns false if it cannot tell.
    */
   static boolean hasPendingWork(Session session) {
      try {
         final Transaction transaction = session.getTransaction();
         if (transaction == null || !transaction.getStatus().canRollback())
            return false;
         if (WRITTEN.get().contains(session.unwrap(SessionImplementor.class)))
            return true;
         return session.isDirty();
      } catch (RuntimeException e) {
         LOG.debug("Could not tell whether the session has uncommitted changes", e);
         return false;
      }
   }

   /** Forgets the sessions of this thread; called at the end of each request. */
   static void clear() {
      WRITTEN.remove();
   }

   private static void written(SessionImplementor session) {
      if (WRITTEN.get().add(session))
         session.getActionQueue().registerProcess((success, s) -> WRITTEN.get().remove(session));
   }

   @Override
   public void onPostInsert(PostInsertEvent event) {
      written(event.getSession());
   }

   @Override
   public void onPostUpdate(PostUpdateEvent event) {
      written(event.getSession());
   }

   @Override
   public void onPostDelete(PostDeleteEvent event) {
      written(event.getSession());
   }

   public boolean requiresPostCommitHanding(EntityPersister persister) {
      return false;
   }
}
