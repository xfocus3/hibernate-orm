package org.hibernate.orm.test.event.collection;

import java.util.HashSet;

import org.hibernate.event.spi.PostCollectionRemoveEvent;
import org.hibernate.event.spi.PreCollectionRemoveEvent;
import org.hibernate.orm.test.event.collection.association.unidirectional.ParentWithCollectionOfEntities;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@DomainModel(xmlMappings = "org/hibernate/orm/test/event/collection/association/unidirectional/onetomany/UnidirectionalOneToManySetMapping.orm.xml")
@SessionFactory
class DetachedRemoveCollectionEventTest {
	@AfterEach
	void cleanUp(SessionFactoryScope scope) {
		scope.inTransaction( session -> session.getSessionFactory().getSchemaManager().truncate() );
	}

	@Test
	void detachedOwnerWithNullCollection(SessionFactoryScope scope) {
		assertDetachedRemove( scope, true );
	}

	@Test
	void detachedOwnerWithPreviouslyEmptyCollection(SessionFactoryScope scope) {
		assertDetachedRemove( scope, false );
	}

	@Test
	void managedOwnerWithCollection(SessionFactoryScope scope) {
		final EventSink sink = new EventSink( scope.getSessionFactory() );
		final ParentWithCollection parent = create( scope, true );
		sink.clear();
		scope.inTransaction( session -> session.remove( session.find( ParentWithCollectionOfEntities.class, parent.getId() ) ) );
		assertEvents( sink, parent.getId() );
	}

	private static void assertDetachedRemove(SessionFactoryScope scope, boolean withChild) {
		final EventSink sink = new EventSink( scope.getSessionFactory() );
		final ParentWithCollection parent = create( scope, withChild );
		sink.clear();
		parent.newChildren( null );
		scope.inTransaction( session -> session.remove( parent ) );
		scope.inTransaction( session -> assertNull( session.find( ParentWithCollectionOfEntities.class, parent.getId() ) ) );
		assertEvents( sink, parent.getId() );
	}

	private static ParentWithCollection create(SessionFactoryScope scope, boolean withChild) {
		return scope.fromTransaction( session -> {
			final ParentWithCollection parent = new ParentWithCollectionOfEntities( "parent" );
			parent.setChildren( new HashSet<>() );
			if ( withChild ) {
				parent.addChild( "child" );
			}
			session.persist( parent );
			return parent;
		} );
	}

	private static void assertEvents(EventSink sink, Long ownerId) {
		final var posts = sink.getEvents().stream().filter( PostCollectionRemoveEvent.class::isInstance ).toList();
		final var pres = sink.getEvents().stream().filter( PreCollectionRemoveEvent.class::isInstance ).toList();
		assertAll(
				() -> {
					assertEquals( 1, posts.size(), "PostCollectionRemoveEvent count: " + sink.getEvents() );
					assertEquals( ownerId, posts.get( 0 ).getAffectedOwnerIdOrNull() );
					assertNotNull( posts.get( 0 ).getCollection(), "PostCollectionRemoveEvent collection" );
				},
				() -> {
					assertEquals( 1, pres.size(), "PreCollectionRemoveEvent count: " + sink.getEvents() );
					assertEquals( ownerId, pres.get( 0 ).getAffectedOwnerIdOrNull() );
					assertNotNull( pres.get( 0 ).getCollection(), "PreCollectionRemoveEvent collection" );
				}
		);
	}
}
