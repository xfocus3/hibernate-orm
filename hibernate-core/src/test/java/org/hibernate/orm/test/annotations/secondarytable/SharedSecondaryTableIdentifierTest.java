package org.hibernate.orm.test.annotations.secondarytable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.SecondaryTable;
import jakarta.persistence.Table;

import org.hibernate.testing.orm.junit.EntityManagerFactoryScope;
import org.hibernate.testing.orm.junit.Jpa;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@Jpa(annotatedClasses = { SharedSecondaryTableIdentifierTest.Parent.class, SharedSecondaryTableIdentifierTest.Related.class, SharedSecondaryTableIdentifierTest.Child.class })
class SharedSecondaryTableIdentifierTest {
	@Test
	void explicitReferenceToIdentifier(EntityManagerFactoryScope scope) {
		final Long childId = scope.fromTransaction( em -> {
			final Related related = new Related();
			em.persist( related );
			final Parent parent = new Parent();
			parent.id = 1L;
			parent.related = related;
			em.persist( parent );
			final Child child = new Child();
			child.parent = parent;
			em.persist( child );
			em.flush();
			return child.id;
		} );
		scope.inTransaction( em -> {
			final Child child = em.find( Child.class, childId );
			assertNotNull( child );
			assertEquals( 1L, em.getEntityManagerFactory().getPersistenceUnitUtil().getIdentifier( child.parent ) );
		} );
	}

	@Entity(name = "SharedSecondaryParent")
	@Table(name = "shared_secondary_parent")
	static class Parent {
		@Id
		@Column(name = "ID")
		Long id;

		@ManyToOne(fetch = FetchType.LAZY)
		@JoinColumn(name = "RELATED_ID")
		Related related;
	}

	@Entity(name = "SharedSecondaryRelated")
	@Table(name = "shared_secondary_related")
	@SecondaryTable(name = "shared_secondary_parent", pkJoinColumns = @PrimaryKeyJoinColumn(name = "RELATED_ID"))
	static class Related {
		@Id
		@GeneratedValue(strategy = GenerationType.IDENTITY)
		Long id;

		@Column(name = "NOTE", table = "shared_secondary_parent")
		String note;
	}

	@Entity(name = "SharedSecondaryChild")
	@Table(name = "shared_secondary_child")
	static class Child {
		@Id
		@GeneratedValue(strategy = GenerationType.IDENTITY)
		Long id;

		@ManyToOne(fetch = FetchType.LAZY)
		@JoinColumn(name = "PARENT_ID", referencedColumnName = "ID")
		Parent parent;
	}
}
