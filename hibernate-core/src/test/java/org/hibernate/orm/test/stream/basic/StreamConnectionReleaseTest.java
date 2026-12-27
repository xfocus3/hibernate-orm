package org.hibernate.orm.test.stream.basic;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.NoResultException;

import org.hibernate.cfg.AvailableSettings;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;

import org.hibernate.testing.orm.junit.Setting;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hibernate.jpa.HibernateHints.HINT_FETCH_SIZE;

/// Streams must retain their JDBC resources until closed, including outside a transaction.
///
/// @author Steve Ebersole
@DomainModel(
		annotatedClasses = {StreamConnectionReleaseTest.MyEntity.class})
@SessionFactory
@ServiceRegistry(settings = {
		// We want to make sure that the release mode is set to "after transaction"
		// but at the same time we are running things without an actual transaction.
		// Resources should be still released in this case ...
		@Setting(name = AvailableSettings.CONNECTION_HANDLING,
				value = "DELAYED_ACQUISITION_AND_RELEASE_AFTER_TRANSACTION")
})
public class StreamConnectionReleaseTest {

	@BeforeEach
	void createTestData(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			for ( int i = 0; i < 5; i++ ) {
				MyEntity e = new MyEntity();
				e.id = i;
				e.name = "Entity #" + i;
				session.persist( e );
			}
		} );
	}

	@AfterEach
	void dropTestData(SessionFactoryScope scope) {
		scope.dropData();
	}

	@Test
	void testConnectionReleasedAfterStreamCloseOutsideTransaction(SessionFactoryScope scope) {
		scope.inSession( session -> {
			assertThat( session.getJdbcCoordinator().getLogicalConnection().isPhysicallyConnected() )
					.as( "connection should not be acquired before the query" )
					.isFalse();

			try (Stream<MyEntity> stream = session.createQuery( "from MyEntity", MyEntity.class ).getResultStream()) {
				stream.forEach( e -> assertThat( e.name ).isNotNull() );
				assertThat( session.getJdbcCoordinator().getLogicalConnection().isPhysicallyConnected() )
						.as( "we are still holding the connection because the stream is opened" )
						.isTrue();
			}

			assertThat(
					session.getJdbcCoordinator().getLogicalConnection().getResourceRegistry().hasRegisteredResources() )
					.as( "resources should be released after stream close" )
					.isFalse();

			assertThat( session.getJdbcCoordinator().getLogicalConnection().isPhysicallyConnected() )
					.as( "connection should be released after stream close outside a transaction" )
					.isFalse();
		} );
	}

	@Test
	@JiraKey( "HHH-14721" )
	void testFetchSizeStreamOutsideTransaction(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			for ( int i = 5; i < 405; i++ ) {
				final MyEntity entity = new MyEntity();
				entity.id = i;
				entity.name = "Entity #" + i;
				session.persist( entity );
			}
		} );

		scope.inSession( session -> {
			assertThat( session.getTransaction().isActive() ).isFalse();
			final List<Integer> ids = new ArrayList<>();
			try (Stream<MyEntity> stream = session.createQuery( "from MyEntity order by id", MyEntity.class )
					.setHint( HINT_FETCH_SIZE, 200 ).getResultStream()) {
				stream.forEach( entity -> {
					assertThat( entity.name ).isEqualTo( "Entity #" + entity.id );
					ids.add( entity.id );
				} );
				assertThat( ids ).containsExactlyElementsOf( java.util.stream.IntStream.range( 0, 405 ).boxed().toList() );
				assertThat( session.getJdbcCoordinator().getLogicalConnection().isPhysicallyConnected() ).isTrue();
			}
			assertThat( session.getJdbcCoordinator().getLogicalConnection().getResourceRegistry().hasRegisteredResources() )
					.isFalse();
			assertThat( session.getJdbcCoordinator().getLogicalConnection().isPhysicallyConnected() ).isFalse();
		} );
	}

	@Test
	void testConnectionReleasedAfterStatementOutsideTransaction(SessionFactoryScope scope) {
		scope.inSession( session -> {
			assertThat( session.getJdbcCoordinator().getLogicalConnection().isPhysicallyConnected() )
					.as( "connection should not be acquired before the query" )
					.isFalse();

			List<MyEntity> list = session.createQuery( "from MyEntity", MyEntity.class ).getResultList();
			list.forEach( e -> assertThat( e.name ).isNotNull() );

			assertThat(
					session.getJdbcCoordinator().getLogicalConnection().getResourceRegistry()
							.hasRegisteredResources() )
					.as( "no resources were requested by this query" )
					.isFalse();

			assertThat( session.getJdbcCoordinator().getLogicalConnection().isPhysicallyConnected() )
					.as( "connection should be released after the statement" )
					.isFalse();
		} );
	}

	@Test
	@JiraKey( "HHH-14138" )
	void nestedQueryDuringStreamOutsideTransaction(SessionFactoryScope scope) {
		scope.inSession( session -> {
			assertThat( session.getTransaction().isActive() ).isFalse();
			final List<Integer> ids = new ArrayList<>();
			try (Stream<MyEntity> stream = session.createQuery( "from MyEntity order by id", MyEntity.class ).getResultStream()) {
				stream.forEach( entity -> {
					assertThat( session.createQuery( "select count(e) from MyEntity e", Long.class ).getSingleResult() )
							.isEqualTo( 5L );
					ids.add( entity.id );
				} );
				assertThat( ids ).containsExactly( 0, 1, 2, 3, 4 );
			}
			assertThat( session.getJdbcCoordinator().getLogicalConnection().getResourceRegistry().hasRegisteredResources() )
					.isFalse();
			assertThat( session.getJdbcCoordinator().getLogicalConnection().isPhysicallyConnected() ).isFalse();
		} );
	}

	@Test
	@JiraKey( "HHH-14138" )
	void nestedNativeQueryDuringScrollOutsideTransaction(SessionFactoryScope scope) {
		scope.inSession( session -> {
			assertThat( session.getTransaction().isActive() ).isFalse();
			final List<Integer> ids = new ArrayList<>();
			try (var results = session.createQuery( "from MyEntity order by id", MyEntity.class ).scroll()) {
				while ( results.next() ) {
					assertThat( session.createNativeQuery( "select id from MyEntity where id = 0", Integer.class )
							.getSingleResult() ).isZero();
					ids.add( results.get().id );
				}
				assertThat( ids ).containsExactly( 0, 1, 2, 3, 4 );
			}
			assertThat( session.getJdbcCoordinator().getLogicalConnection().getResourceRegistry().hasRegisteredResources() )
					.isFalse();
			assertThat( session.getJdbcCoordinator().getLogicalConnection().isPhysicallyConnected() ).isFalse();
		} );
	}

	@Test
	@JiraKey( "HHH-14138" )
	void nestedQueryDuringScrollInTransaction(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final List<Integer> ids = new ArrayList<>();
			try (var results = session.createQuery( "from MyEntity order by id", MyEntity.class ).scroll()) {
				while ( results.next() ) {
					assertThat( session.createQuery( "select count(e) from MyEntity e", Long.class ).getSingleResult() )
							.isEqualTo( 5L );
					ids.add( results.get().id );
				}
				assertThat( ids ).containsExactly( 0, 1, 2, 3, 4 );
			}
			assertThat( session.getJdbcCoordinator().getLogicalConnection().getResourceRegistry().hasRegisteredResources() )
					.isFalse();
			assertThat( session.getJdbcCoordinator().getLogicalConnection().isPhysicallyConnected() ).isTrue();
		} );
	}

	@Test
	@JiraKey( "HHH-14138" )
	void closingOneOfTwoScrollsKeepsOtherOpen(SessionFactoryScope scope) {
		scope.inSession( session -> {
			final var connection = session.getJdbcCoordinator().getLogicalConnection();
			try (var outer = session.createQuery( "from MyEntity order by id", MyEntity.class ).scroll()) {
				assertThat( outer.next() ).isTrue();
				assertThat( outer.get().id ).isZero();
				try (var inner = session.createQuery( "from MyEntity order by id desc", MyEntity.class ).scroll()) {
					assertThat( inner.next() ).isTrue();
					assertThat( inner.get().id ).isEqualTo( 4 );
					assertThat( session.createQuery( "select count(e) from MyEntity e", Long.class ).getSingleResult() )
							.isEqualTo( 5L );
					assertThat( inner.next() ).isTrue();
					assertThat( inner.get().id ).isEqualTo( 3 );
				}
				assertThat( connection.getResourceRegistry().hasRegisteredResources() ).isTrue();
				assertThat( connection.isPhysicallyConnected() ).isTrue();
				assertThat( outer.next() ).isTrue();
				assertThat( outer.get().id ).isEqualTo( 1 );
			}
			assertThat( connection.getResourceRegistry().hasRegisteredResources() ).isFalse();
			assertThat( connection.isPhysicallyConnected() ).isFalse();
		} );
	}

	@Test
	@JiraKey( "HHH-14138" )
	void transactionCompletionReleasesOpenScroll(SessionFactoryScope scope) {
		scope.inSession( session -> {
			final var connection = session.getJdbcCoordinator().getLogicalConnection();
			final var transaction = session.beginTransaction();
			try (var scroll = session.createQuery( "from MyEntity order by id", MyEntity.class ).scroll()) {
				assertThat( scroll.next() ).isTrue();
				assertThat( connection.getResourceRegistry().hasRegisteredResources() ).isTrue();
				transaction.commit();
				assertThat( connection.getResourceRegistry().hasRegisteredResources() ).isFalse();
				assertThat( connection.isPhysicallyConnected() ).isFalse();
			}
		} );
	}

	@Test
	@JiraKey( "HHH-14138" )
	void nestedQueryWithoutResultKeepsScrollOpen(SessionFactoryScope scope) {
		scope.inSession( session -> {
			final var connection = session.getJdbcCoordinator().getLogicalConnection();
			try (var scroll = session.createQuery( "from MyEntity order by id", MyEntity.class ).scroll()) {
				assertThat( scroll.next() ).isTrue();
				assertThatThrownBy( () -> session.createQuery(
						"from MyEntity where id = -1", MyEntity.class ).getSingleResult() )
						.isInstanceOf( NoResultException.class );
				assertThat( scroll.next() ).isTrue();
				assertThat( scroll.get().id ).isEqualTo( 1 );
			}
			assertThat( connection.getResourceRegistry().hasRegisteredResources() ).isFalse();
			assertThat( connection.isPhysicallyConnected() ).isFalse();
		} );
	}

	@Entity(name = "MyEntity")
	public static class MyEntity {
		@Id
		public Integer id;
		public String name;
	}
}
