package org.hibernate.orm.test.entitygraph;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;

import org.hibernate.Hibernate;

import org.hibernate.testing.orm.junit.EntityManagerFactoryScope;
import org.hibernate.testing.orm.junit.Jpa;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Jpa(annotatedClasses = { ManagedEntityGraphFindTest.Product.class, ManagedEntityGraphFindTest.Item.class, ManagedEntityGraphFindTest.Category.class })
class ManagedEntityGraphFindTest {
	@BeforeEach
	void setUp(EntityManagerFactoryScope scope) {
		scope.inTransaction( em -> {
			em.createQuery( "delete GraphFindItem" ).executeUpdate();
			em.createQuery( "delete GraphFindProduct" ).executeUpdate();
			em.createQuery( "delete GraphFindCategory" ).executeUpdate();
			final Category category = new Category();
			category.id = 1L;
			em.persist( category );
			final Category secondCategory = new Category();
			secondCategory.id = 2L;
			em.persist( secondCategory );
			final Product product = new Product();
			product.id = 1L;
			product.label = "original";
			product.category = category;
			em.persist( product );
			final Item item = new Item();
			item.id = 1L;
			item.product = product;
			em.persist( item );
		} );
	}

	@Test
	void freshLoadGraph(EntityManagerFactoryScope scope) {
		scope.inTransaction( em -> {
			final var graph = em.createEntityGraph( Product.class );
			graph.addAttributeNodes( "items", "category" );
			final Product product = em.find( Product.class, 1L, Map.of( "jakarta.persistence.loadgraph", graph ) );
			assertTrue( Hibernate.isInitialized( product.items ) );
			assertTrue( Hibernate.isInitialized( product.category ) );
			assertEquals( 1, product.items.size() );
		} );
	}

	@Test
	void managedLoadGraphCollection(EntityManagerFactoryScope scope) {
		scope.inTransaction( em -> {
			final Product managed = em.find( Product.class, 1L );
			assertFalse( Hibernate.isInitialized( managed.items ) );
			final var graph = em.createEntityGraph( Product.class );
			graph.addAttributeNodes( "items" );
			final Product result = em.find( Product.class, 1L, Map.of( "jakarta.persistence.loadgraph", graph ) );
			assertSame( managed, result );
			assertTrue( Hibernate.isInitialized( result.items ) );
			assertEquals( 1, result.items.size() );
		} );
	}

	@Test
	void managedFetchGraphToOne(EntityManagerFactoryScope scope) {
		scope.inTransaction( em -> {
			final Product managed = em.find( Product.class, 1L );
			assertFalse( Hibernate.isInitialized( managed.category ) );
			final var graph = em.createEntityGraph( Product.class );
			graph.addAttributeNodes( "category" );
			final Product result = em.find( Product.class, 1L, Map.of( "jakarta.persistence.fetchgraph", graph ) );
			assertSame( managed, result );
			assertTrue( Hibernate.isInitialized( result.category ) );
		} );
	}

	@Test
	void dirtyManagedScalar(EntityManagerFactoryScope scope) {
		scope.inTransaction( em -> {
			final Product managed = em.find( Product.class, 1L );
			managed.label = "changed";
			final var graph = em.createEntityGraph( Product.class );
			graph.addAttributeNodes( "items" );
			final Product result = em.find( Product.class, 1L, Map.of( "jakarta.persistence.loadgraph", graph ) );
			assertSame( managed, result );
			assertEquals( "changed", result.label );
			assertTrue( Hibernate.isInitialized( result.items ) );
		} );
	}

	@Test
	void reassignedManagedToOne(EntityManagerFactoryScope scope) {
		scope.inTransaction( em -> {
			final Product managed = em.find( Product.class, 1L );
			final Category reassigned = em.getReference( Category.class, 2L );
			managed.category = reassigned;
			final var graph = em.createEntityGraph( Product.class );
			graph.addAttributeNodes( "category" );
			final Product result = em.find( Product.class, 1L, Map.of( "jakarta.persistence.fetchgraph", graph ) );
			assertSame( managed, result );
			assertSame( reassigned, result.category );
			assertTrue( Hibernate.isInitialized( result.category ) );
		} );
	}

	@Test
	void managedFindWithoutGraph(EntityManagerFactoryScope scope) {
		scope.inTransaction( em -> {
			final Product managed = em.find( Product.class, 1L );
			assertSame( managed, em.find( Product.class, 1L ) );
			assertFalse( Hibernate.isInitialized( managed.items ) );
			assertFalse( Hibernate.isInitialized( managed.category ) );
		} );
	}

	@Test
	void newlyPersistedManagedEntity(EntityManagerFactoryScope scope) {
		scope.inTransaction( em -> {
			final Product managed = new Product();
			managed.id = 2L;
			managed.label = "unflushed";
			em.persist( managed );
			final var graph = em.createEntityGraph( Product.class );
			graph.addAttributeNodes( "items" );
			assertSame( managed, em.find( Product.class, 2L, Map.of( "jakarta.persistence.loadgraph", graph ) ) );
			assertEquals( "unflushed", managed.label );
		} );
	}

	@Entity(name = "GraphFindProduct")
	public static class Product {
		@Id
		Long id;
		String label;
		@OneToMany(mappedBy = "product")
		Set<Item> items = new HashSet<>();
		@ManyToOne(fetch = FetchType.LAZY)
		Category category;
	}

	@Entity(name = "GraphFindItem")
	public static class Item {
		@Id
		Long id;
		@ManyToOne(fetch = FetchType.LAZY)
		Product product;
	}

	@Entity(name = "GraphFindCategory")
	public static class Category {
		@Id
		Long id;
	}
}
