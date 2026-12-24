package org.hibernate.orm.test.jpa.mapping;

import java.util.ArrayList;
import java.util.List;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import org.hibernate.testing.orm.junit.EntityManagerFactoryScope;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.Jpa;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@JiraKey(value = "HHH-1268")
@Jpa(annotatedClasses = {
		UnidirectionalOneToManyUniqueConstraintOrderColumnTest.ParentData.class,
		UnidirectionalOneToManyUniqueConstraintOrderColumnTest.ChildData.class
})
public class UnidirectionalOneToManyUniqueConstraintOrderColumnTest {

	private void init(EntityManagerFactoryScope scope, long parentId) {
		scope.inTransaction( entityManager -> {
			ParentData parent = new ParentData();
			parent.id = parentId;
			entityManager.persist( parent );
			for ( String name : List.of( "One", "Two", "Three" ) ) {
				parent.getChildren().add( new ChildData( name ) );
			}
		} );
	}

	@Test
	public void testRemovingAnElement(EntityManagerFactoryScope scope) {
		init( scope, 1L );
		final long[] removedId = new long[1];
		scope.inTransaction( entityManager -> {
			ParentData parent = entityManager.find( ParentData.class, 1L );
			removedId[0] = parent.getChildren().remove( 0 ).id;
		} );
		assertChildren( scope, 1L, List.of( "Two", "Three" ) );
		scope.inTransaction( entityManager -> assertNull( entityManager.find( ChildData.class, removedId[0] ) ) );
	}

	@Test
	public void testAddingAnElement(EntityManagerFactoryScope scope) {
		init( scope, 2L );
		scope.inTransaction( entityManager -> {
			ParentData parent = entityManager.find( ParentData.class, 2L );
			parent.getChildren().add( 1, new ChildData( "Another" ) );
		} );
		assertChildren( scope, 2L, List.of( "One", "Another", "Two", "Three" ) );
	}

	@Test
	public void testRemovingAndAddingAnElement(EntityManagerFactoryScope scope) {
		init( scope, 3L );
		scope.inTransaction( entityManager -> {
			ParentData parent = entityManager.find( ParentData.class, 3L );
			List<ChildData> children = parent.getChildren();
			children.remove( 0 );
			children.add( 1, new ChildData( "Another" ) );
		} );
		assertChildren( scope, 3L, List.of( "Two", "Another", "Three" ) );
	}

	@Test
	public void testRemovingOneAndAddingTwoElements(EntityManagerFactoryScope scope) {
		init( scope, 4L );
		scope.inTransaction( entityManager -> {
			ParentData parent = entityManager.find( ParentData.class, 4L );
			List<ChildData> children = parent.getChildren();
			children.remove( 0 );
			children.add( 1, new ChildData( "Another" ) );
			children.add( new ChildData( "Another Another" ) );
		} );
		assertChildren( scope, 4L, List.of( "Two", "Another", "Three", "Another Another" ) );
	}

	@Test
	public void testAppendingAnElement(EntityManagerFactoryScope scope) {
		init( scope, 5L );
		scope.inTransaction( entityManager -> {
			ParentData parent = entityManager.find( ParentData.class, 5L );
			parent.getChildren().add( new ChildData( "Four" ) );
		} );
		assertChildren( scope, 5L, List.of( "One", "Two", "Three", "Four" ) );
	}

	private void assertChildren(EntityManagerFactoryScope scope, long parentId, List<String> expected) {
		scope.inTransaction( entityManager -> {
			ParentData parent = entityManager.find( ParentData.class, parentId );
			assertEquals( expected, parent.getChildren().stream().map( ChildData::toString ).toList() );
		} );
	}

	@Entity(name = "ParentData")
	public static class ParentData {
		@Id
		long id;

		@OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
		@JoinColumn(name = "parentId", nullable = false)
		@OrderColumn(name = "listOrder", nullable = false)
		private List<ChildData> children = new ArrayList<>();

		public List<ChildData> getChildren() {
			return children;
		}
	}

	@Entity(name = "ChildData")
	@Table(uniqueConstraints = { @UniqueConstraint(columnNames = { "parentId", "listOrder" }) })
	public static class ChildData {
		@Id
		@GeneratedValue
		long id;

		String childId;

		public ChildData() {
		}

		public ChildData(String id) {
			childId = id;
		}

		@Override
		public String toString() {
			return childId;
		}
	}

}
