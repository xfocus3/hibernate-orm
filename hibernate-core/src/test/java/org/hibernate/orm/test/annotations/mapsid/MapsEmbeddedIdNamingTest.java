package org.hibernate.orm.test.annotations.mapsid;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinColumns;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Adapted from the reproducer in pull request #9658, with writable referring FK columns.
@JiraKey("HHH-9407")
@DomainModel(annotatedClasses = {
		MapsEmbeddedIdNamingTest.BaseEntity.class,
		MapsEmbeddedIdNamingTest.BaseExtensionEntity.class,
		MapsEmbeddedIdNamingTest.ReferringEntity.class
})
@SessionFactory
class MapsEmbeddedIdNamingTest {
	@Test
	void useExplicitEmbeddedIdColumnInCompositeReference(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var base = new BaseEntity();
			base.id = 1;
			session.persist( base );

			final var extension = new BaseExtensionEntity();
			extension.id = new BaseExtensionId( base.id, 2 );
			extension.base = base;
			session.persist( extension );

			final var referring = new ReferringEntity();
			referring.id = 3;
			referring.extension = extension;
			session.persist( referring );
		} );
		scope.inTransaction( session -> {
			final var referring = session.find( ReferringEntity.class, 3 );
			assertEquals( new BaseExtensionId( 1, 2 ), referring.extension.id );
			assertEquals( 1, referring.extension.base.id );
		} );
	}

	@Entity(name = "NamingBaseEntity")
	public static class BaseEntity {
		@Id
		@Column(name = "base_id")
		Integer id;
	}

	@Entity(name = "NamingBaseExtensionEntity")
	public static class BaseExtensionEntity {
		@EmbeddedId
		BaseExtensionId id;

		@ManyToOne(optional = false)
		@MapsId("baseId")
		@JoinColumn(name = "base_id")
		BaseEntity base;
	}

	@Embeddable
	public record BaseExtensionId(
			@Column(name = "base_id") Integer baseId,
			@Column(name = "ext_number") int extensionNumber) {
	}

	@Entity(name = "NamingReferringEntity")
	public static class ReferringEntity {
		@Id
		Integer id;

		@ManyToOne(optional = false)
		@JoinColumns({
				@JoinColumn(name = "base_id", referencedColumnName = "base_id"),
				@JoinColumn(name = "ext_number", referencedColumnName = "ext_number")
		})
		BaseExtensionEntity extension;
	}
}
