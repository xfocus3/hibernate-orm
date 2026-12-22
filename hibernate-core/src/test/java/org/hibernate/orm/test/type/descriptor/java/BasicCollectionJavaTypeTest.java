package org.hibernate.orm.test.type.descriptor.java;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.LongStream;

import org.hibernate.collection.internal.StandardBagSemantics;
import org.hibernate.collection.internal.StandardListSemantics;
import org.hibernate.collection.internal.StandardSetSemantics;
import org.hibernate.collection.spi.CollectionSemantics;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.type.descriptor.java.JavaType;
import org.hibernate.type.descriptor.java.LongJavaType;
import org.hibernate.type.descriptor.java.spi.BasicCollectionJavaType;
import org.hibernate.type.internal.ParameterizedTypeImpl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@JiraKey("HHH-21149")
class BasicCollectionJavaTypeTest {
	@Test
	void equalListsAreComparedLinearly() {
		final var elementType = new CountingLongJavaType();
		final BasicCollectionJavaType<List<Long>, Long> javaType = descriptor(
				StandardListSemantics.INSTANCE, elementType );
		final var values = LongStream.range( 0, 1_000 ).boxed().toList();

		assertTrue( javaType.areEqual( values, new ArrayList<>( values ) ) );
		assertEquals( values.size(), elementType.comparisons );
	}

	@Test
	void equalSetsAreComparedLinearly() {
		final var elementType = new CountingLongJavaType();
		final BasicCollectionJavaType<Collection<Long>, Long> javaType = descriptor(
				StandardSetSemantics.INSTANCE, elementType );
		final var values = new LinkedHashSet<>( LongStream.range( 0, 1_000 ).boxed().toList() );

		assertTrue( javaType.areEqual( values, new LinkedHashSet<>( values ) ) );
		assertEquals( values.size(), elementType.comparisons );
	}

	@Test
	void bagsWithDifferentMultiplicitiesAreNotEqual() {
		final BasicCollectionJavaType<Collection<Long>, Long> javaType = descriptor(
				StandardBagSemantics.INSTANCE, LongJavaType.INSTANCE );

		assertFalse( javaType.areEqual( List.of( 1L, 1L, 2L ), List.of( 1L, 2L, 2L ) ) );
	}

	@Test
	void reorderedBagsWithDuplicatesAreEqual() {
		final BasicCollectionJavaType<Collection<Long>, Long> javaType = descriptor(
				StandardBagSemantics.INSTANCE, LongJavaType.INSTANCE );

		assertTrue( javaType.areEqual( List.of( 1L, 1L, 2L ), List.of( 2L, 1L, 1L ) ) );
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private static <C extends Collection<E>, E> BasicCollectionJavaType<C, E> descriptor(
			CollectionSemantics<?, ?> semantics, JavaType<E> elementType) {
		return new BasicCollectionJavaType<>(
				new ParameterizedTypeImpl( semantics.getCollectionJavaType(), new Type[] { elementType.getJavaType() }, null ),
				elementType,
				(CollectionSemantics) semantics
		);
	}

	private static class CountingLongJavaType extends LongJavaType {
		private int comparisons;

		@Override
		public boolean areEqual(Long one, Long another) {
			comparisons++;
			return super.areEqual( one, another );
		}
	}
}
