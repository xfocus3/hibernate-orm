package org.hibernate.orm.test.type;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.testing.orm.junit.DialectFeatureChecks;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.RequiresDialectFeature;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DomainModel(annotatedClasses = BasicCollectionFlushTest.CollectionEntity.class)
@SessionFactory
@RequiresDialectFeature(feature = DialectFeatureChecks.SupportsStandardArrays.class)
@JiraKey("HHH-21149")
class BasicCollectionFlushTest {
	@AfterEach
	void tearDown(SessionFactoryScope scope) {
		scope.dropData();
	}

	@Test
	void bagMultiplicityChangeIsStoredOnFlush(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var entity = new CollectionEntity();
			entity.id = 2;
			entity.bag = new ArrayList<>( List.of( 1L, 1L, 2L ) );
			session.persist( entity );
		} );

		scope.inTransaction( session -> {
			final var entity = session.find( CollectionEntity.class, 2 );
			entity.bag.clear();
			entity.bag.addAll( List.of( 1L, 2L, 2L ) );
			session.flush();
		} );

		scope.inTransaction( session -> assertThat( session.find( CollectionEntity.class, 2 ).bag )
				.containsExactlyInAnyOrder( 1L, 2L, 2L ) );
	}

	@Entity(name = "BasicCollectionEqualityEntity")
	@Table(name = "basic_collection_equality")
	static class CollectionEntity {
		@Id
		Integer id;

		@Column(name = "bag_values")
		Collection<Long> bag;
	}
}
