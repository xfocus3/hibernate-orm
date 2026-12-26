package org.hibernate.orm.test.envers.integration;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.LockModeType;
import jakarta.persistence.Version;

import org.hibernate.envers.AuditReaderFactory;
import org.hibernate.envers.Audited;

import org.hibernate.testing.envers.junit.EnversTest;
import org.hibernate.testing.orm.junit.EntityManagerFactoryScope;
import org.hibernate.testing.orm.junit.Jpa;
import org.hibernate.testing.orm.junit.Setting;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnversTest
@Jpa(
		annotatedClasses = ForceIncrementAuditRevisionTest.Item.class,
		integrationSettings = @Setting(name = "org.hibernate.envers.do_not_audit_optimistic_locking_field", value = "false")
)
class ForceIncrementAuditRevisionTest {
	@Test
	void forceIncrementWithoutPropertyChange(EntityManagerFactoryScope scope) {
		persist( scope, 1L );
		scope.inTransaction( em -> {
			final var item = em.find( Item.class, 1L );
			em.lock( item, LockModeType.OPTIMISTIC_FORCE_INCREMENT );
		} );
		scope.inTransaction( em -> {
			final var current = em.find( Item.class, 1L );
			assertEquals( 1, current.version );
			final var reader = AuditReaderFactory.get( em );
			final var revisions = reader.getRevisions( Item.class, 1L );
			assertEquals( 2, revisions.size() );
			final var audited = reader.find( Item.class, 1L, revisions.get( 1 ) );
			assertEquals( current.version, audited.version );
			assertEquals( current.label, audited.label );
		} );
	}

	@Test
	void regularUpdateProducesOneRevision(EntityManagerFactoryScope scope) {
		persist( scope, 2L );
		scope.inTransaction( em -> em.find( Item.class, 2L ).label = "updated" );
		scope.inTransaction( em -> {
			final var reader = AuditReaderFactory.get( em );
			final var revisions = reader.getRevisions( Item.class, 2L );
			assertEquals( 2, revisions.size() );
			final var audited = reader.find( Item.class, 2L, revisions.get( 1 ) );
			assertEquals( "updated", audited.label );
			assertEquals( 1, audited.version );
		} );
	}

	private static void persist(EntityManagerFactoryScope scope, Long id) {
		scope.inTransaction( em -> {
			final var item = new Item();
			item.id = id;
			item.label = "initial";
			em.persist( item );
		} );
	}

	@Entity(name = "ForceIncrementAuditItem")
	@Audited
	public static class Item {
		@Id
		Long id;
		@Version
		int version;
		String label;
	}
}
