package org.hibernate.orm.test.batch;

import org.hibernate.StaleObjectStateException;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.engine.jdbc.JdbcLogging;

import org.hibernate.testing.logger.LogInspectionHelper;
import org.hibernate.testing.logger.TriggerOnPrefixLogListener;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.hibernate.testing.orm.junit.Setting;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SessionFactory
@DomainModel(annotatedClasses = {
		LegacyJoinedBatchRowCountTest.RootEntity.class,
		LegacyJoinedBatchRowCountTest.MiddleEntity.class,
		LegacyJoinedBatchRowCountTest.LeafEntity.class
})
@ServiceRegistry(settings = {
		@Setting(name = AvailableSettings.STATEMENT_BATCH_SIZE, value = "3"),
		@Setting(name = "hibernate.flush.queue.type", value = "legacy")
})
@JiraKey("HHH-19051")
public class LegacyJoinedBatchRowCountTest {
	private TriggerOnPrefixLogListener trigger;

	@BeforeEach
	void setUp(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			session.persist( new LeafEntity( 1L ) );
			session.persist( new LeafEntity( 2L ) );
		} );
		trigger = new TriggerOnPrefixLogListener( "HHH100001" );
		LogInspectionHelper.registerListener( trigger, JdbcLogging.JDBC_LOGGER );
	}

	@AfterEach
	void tearDown(SessionFactoryScope scope) {
		LogInspectionHelper.clearAllListeners( JdbcLogging.JDBC_LOGGER );
		scope.dropData();
	}

	@Test
	void updateLeafThenRoot(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			session.find( LeafEntity.class, 1L ).nickname = "leaf changed";
			session.find( LeafEntity.class, 2L ).baseName = "root changed";
		} );
		scope.inTransaction( session -> {
			assertThat( session.find( LeafEntity.class, 1L ).nickname ).isEqualTo( "leaf changed" );
			assertThat( session.find( LeafEntity.class, 2L ).baseName ).isEqualTo( "root changed" );
		} );
		assertThat( trigger.wasTriggered() ).as( "Unexpected row count warning" ).isFalse();
	}

	@Test
	void updateRootThenLeaf(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			session.find( LeafEntity.class, 1L ).baseName = "root changed";
			session.find( LeafEntity.class, 2L ).nickname = "leaf changed";
		} );
		scope.inTransaction( session -> {
			assertThat( session.find( LeafEntity.class, 1L ).baseName ).isEqualTo( "root changed" );
			assertThat( session.find( LeafEntity.class, 2L ).nickname ).isEqualTo( "leaf changed" );
		} );
		assertThat( trigger.wasTriggered() ).as( "Unexpected row count warning" ).isFalse();
	}

	@Test
	void updateSameTable(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			session.find( LeafEntity.class, 1L ).nickname = "first changed";
			session.find( LeafEntity.class, 2L ).nickname = "second changed";
		} );
		scope.inTransaction( session -> {
			assertThat( session.find( LeafEntity.class, 1L ).nickname ).isEqualTo( "first changed" );
			assertThat( session.find( LeafEntity.class, 2L ).nickname ).isEqualTo( "second changed" );
		} );
		assertThat( trigger.wasTriggered() ).as( "Unexpected row count warning" ).isFalse();
	}

	@Test
	void sparseBatchThenHomogeneousBatch(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			for ( long id = 3; id <= 5; id++ ) {
				session.persist( new LeafEntity( id ) );
			}
		} );
		scope.inTransaction( session -> {
			session.find( LeafEntity.class, 1L ).nickname = "leaf one";
			session.find( LeafEntity.class, 2L ).baseName = "root two";
			session.find( LeafEntity.class, 3L ).nickname = "leaf three";
			session.find( LeafEntity.class, 4L ).nickname = "leaf four";
			session.find( LeafEntity.class, 5L ).nickname = "leaf five";
		} );
		scope.inTransaction( session -> {
			assertThat( session.find( LeafEntity.class, 1L ).nickname ).isEqualTo( "leaf one" );
			assertThat( session.find( LeafEntity.class, 2L ).baseName ).isEqualTo( "root two" );
			assertThat( session.find( LeafEntity.class, 3L ).nickname ).isEqualTo( "leaf three" );
			assertThat( session.find( LeafEntity.class, 4L ).nickname ).isEqualTo( "leaf four" );
			assertThat( session.find( LeafEntity.class, 5L ).nickname ).isEqualTo( "leaf five" );
		} );
		assertThat( trigger.wasTriggered() ).as( "Unexpected row count warning across batch boundaries" ).isFalse();
	}

	@Test
	void staleRowUsesTheEntityAtTheActualStatementPosition(SessionFactoryScope scope) {
		scope.inSession( session -> {
			final var transaction = session.beginTransaction();
			try {
				final var first = session.find( LeafEntity.class, 1L );
				final var second = session.find( LeafEntity.class, 2L );
				session.doWork( connection -> {
					try (var statement = connection.prepareStatement( "delete from BatchCountLeaf where id = ?" )) {
						statement.setLong( 1, 2L );
						assertThat( statement.executeUpdate() ).isEqualTo( 1 );
					}
				} );
				first.baseName = "root changed";
				second.nickname = "leaf changed";
				assertThatThrownBy( session::flush ).satisfies( exception -> {
					Throwable cause = exception;
					while ( cause != null && !(cause instanceof StaleObjectStateException) ) {
						cause = cause.getCause();
					}
					assertThat( cause ).isInstanceOfSatisfying( StaleObjectStateException.class,
							stale -> assertThat( stale.getIdentifier() ).isEqualTo( 2L ) );
				} );
			}
			finally {
				transaction.rollback();
			}
		} );
	}

	@Entity(name = "BatchCountRoot")
	@Inheritance(strategy = InheritanceType.JOINED)
	public static class RootEntity {
		@Id
		Long id;
		String baseName;
	}

	@Entity(name = "BatchCountMiddle")
	public static class MiddleEntity extends RootEntity {
		String name;
	}

	@Entity(name = "BatchCountLeaf")
	public static class LeafEntity extends MiddleEntity {
		String nickname;

		public LeafEntity() {
		}

		LeafEntity(Long id) {
			this.id = id;
			this.baseName = "root";
			this.name = "middle";
			this.nickname = "leaf";
		}
	}
}
