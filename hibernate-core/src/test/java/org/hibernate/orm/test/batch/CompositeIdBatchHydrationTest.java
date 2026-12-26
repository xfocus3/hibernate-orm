package org.hibernate.orm.test.batch;

import java.util.Objects;

import org.hibernate.Session;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.hibernate.testing.orm.junit.Setting;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinColumns;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ServiceRegistry(settings = {
		@Setting(name = AvailableSettings.DEFAULT_BATCH_FETCH_SIZE, value = "16"),
		@Setting(name = AvailableSettings.USE_SECOND_LEVEL_CACHE, value = "false"),
		@Setting(name = AvailableSettings.USE_QUERY_CACHE, value = "false")
})
@DomainModel(annotatedClasses = {
		CompositeIdBatchHydrationTest.Target.class,
		CompositeIdBatchHydrationTest.DualMapped.class,
		CompositeIdBatchHydrationTest.DualMappedOwner.class,
		CompositeIdBatchHydrationTest.AssociationId.class,
		CompositeIdBatchHydrationTest.AssociationIdOwner.class
})
@SessionFactory
class CompositeIdBatchHydrationTest {
	@Test
	void dualMappedIdentifier(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final Target[] targets = createTargets( session );
			for ( int i = 0; i < 4; i++ ) {
				final Target target = targets[i % 2];
				final DualMapped value = new DualMapped();
				value.targetId = target.id;
				value.scopeId = scopeId( i );
				value.target = target;
				value.payload = "value-" + i;
				session.persist( value );
				final DualMappedOwner owner = new DualMappedOwner();
				owner.id = 1000L + i;
				owner.value = value;
				session.persist( owner );
			}
		} );
		for ( String fetch : new String[] { "", " join fetch o.value" } ) {
			scope.inTransaction( session -> {
				final var owners = session.createQuery(
						"select o from DualMappedOwner o" + fetch + " order by o.id", DualMappedOwner.class ).getResultList();
				assertEquals( 4, owners.size() );
				for ( int i = 0; i < owners.size(); i++ ) {
					final var owner = owners.get( i );
					assertEquals( 1000L + i, owner.id.longValue() );
					assertEquals( targetId( i ), owner.value.targetId.longValue() );
					assertEquals( scopeId( i ), owner.value.scopeId.longValue() );
					assertEquals( targetId( i ), owner.value.target.getId().longValue() );
					assertEquals( "value-" + i, owner.value.payload );
				}
			} );
		}
	}

	@Test
	void associationValuedIdentifier(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final Target[] targets = createTargets( session );
			for ( int i = 0; i < 4; i++ ) {
				final AssociationId value = new AssociationId();
				value.target = targets[i % 2];
				value.scopeId = scopeId( i );
				value.payload = "value-" + i;
				session.persist( value );
				final AssociationIdOwner owner = new AssociationIdOwner();
				owner.id = 1000L + i;
				owner.value = value;
				session.persist( owner );
			}
		} );
		for ( String fetch : new String[] { "", " join fetch o.value" } ) {
			scope.inTransaction( session -> {
				final var owners = session.createQuery(
						"select o from AssociationIdOwner o" + fetch + " order by o.id", AssociationIdOwner.class ).getResultList();
				assertEquals( 4, owners.size() );
				for ( int i = 0; i < owners.size(); i++ ) {
					final var owner = owners.get( i );
					assertEquals( 1000L + i, owner.id.longValue() );
					assertEquals( scopeId( i ), owner.value.scopeId.longValue() );
					assertEquals( targetId( i ), owner.value.target.getId().longValue() );
					assertEquals( "value-" + i, owner.value.payload );
				}
			} );
		}
	}

	private static Target[] createTargets(Session session) {
		final Target[] targets = new Target[2];
		for ( int i = 0; i < targets.length; i++ ) {
			final Target target = new Target();
			target.id = 1L + i;
			target.name = "target-" + target.id;
			session.persist( target );
			targets[i] = target;
		}
		return targets;
	}

	private static long targetId(int i) {
		return 1L + i % 2;
	}

	private static long scopeId(int i) {
		return 10L * ( 1 + i / 2 );
	}

	@AfterEach
	void cleanUp(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			session.createMutationQuery( "delete from DualMappedOwner" ).executeUpdate();
			session.createMutationQuery( "delete from AssociationIdOwner" ).executeUpdate();
			session.createMutationQuery( "delete from DualMapped" ).executeUpdate();
			session.createMutationQuery( "delete from AssociationId" ).executeUpdate();
			session.createMutationQuery( "delete from BatchTarget" ).executeUpdate();
		} );
	}

	@Entity(name = "BatchTarget")
	@Table(name = "batch_target")
	static class Target {
		@Id
		Long id;
		String name;

		public Long getId() {
			return id;
		}
	}

	@Entity(name = "DualMapped")
	@Table(name = "batch_dual_mapped")
	static class DualMapped {
		@Id
		@Column(name = "TARGET_ID")
		Long targetId;
		@Id
		@Column(name = "SCOPE_ID")
		Long scopeId;
		@ManyToOne(optional = false)
		@Fetch(FetchMode.SELECT)
		@JoinColumn(name = "TARGET_ID", nullable = false, insertable = false, updatable = false)
		Target target;
		String payload;

		@Override
		public boolean equals(Object other) {
			return other instanceof DualMapped that
					&& Objects.equals( targetId, that.targetId )
					&& Objects.equals( scopeId, that.scopeId );
		}

		@Override
		public int hashCode() {
			return Objects.hash( targetId, scopeId );
		}
	}

	@Entity(name = "DualMappedOwner")
	@Table(name = "batch_dual_owner")
	static class DualMappedOwner {
		@Id
		Long id;
		@ManyToOne(optional = false, fetch = FetchType.EAGER)
		@JoinColumns({
				@JoinColumn(name = "TARGET_ID", referencedColumnName = "TARGET_ID"),
				@JoinColumn(name = "SCOPE_ID", referencedColumnName = "SCOPE_ID")
		})
		DualMapped value;
	}

	@Entity(name = "AssociationId")
	@Table(name = "batch_association_id")
	static class AssociationId {
		@Id
		@ManyToOne(optional = false)
		@Fetch(FetchMode.SELECT)
		@JoinColumn(name = "TARGET_ID", nullable = false)
		Target target;
		@Id
		@Column(name = "SCOPE_ID")
		Long scopeId;
		String payload;

		@Override
		public boolean equals(Object other) {
			return other instanceof AssociationId that
					&& Objects.equals( target == null ? null : target.getId(), that.target == null ? null : that.target.getId() )
					&& Objects.equals( scopeId, that.scopeId );
		}

		@Override
		public int hashCode() {
			return Objects.hash( target == null ? null : target.getId(), scopeId );
		}
	}

	@Entity(name = "AssociationIdOwner")
	@Table(name = "batch_association_owner")
	static class AssociationIdOwner {
		@Id
		Long id;
		@ManyToOne(optional = false, fetch = FetchType.EAGER)
		@JoinColumns({
				@JoinColumn(name = "TARGET_ID", referencedColumnName = "TARGET_ID"),
				@JoinColumn(name = "SCOPE_ID", referencedColumnName = "SCOPE_ID")
		})
		AssociationId value;
	}
}
