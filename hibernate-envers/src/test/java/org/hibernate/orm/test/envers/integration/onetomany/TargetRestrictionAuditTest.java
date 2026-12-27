package org.hibernate.orm.test.envers.integration.onetomany;

import java.util.HashSet;
import java.util.Set;

import org.hibernate.annotations.SQLRestriction;
import org.hibernate.envers.AuditJoinTable;
import org.hibernate.envers.AuditReaderFactory;
import org.hibernate.envers.Audited;
import org.hibernate.testing.envers.junit.EnversTest;
import org.hibernate.testing.orm.junit.EntityManagerFactoryScope;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.Jpa;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@JiraKey("HHH-20018")
@EnversTest
@Jpa(annotatedClasses = { TargetRestrictionAuditTest.Account.class, TargetRestrictionAuditTest.Letter.class })
class TargetRestrictionAuditTest {
	@Test
	void targetRestrictionDoesNotApplyToMiddleAuditTable(EntityManagerFactoryScope scope) {
		final Long accountId = scope.fromTransaction( em -> {
			final var account = new Account();
			em.persist( account );
			final var letter = new Letter();
			letter.content = "Hello";
			em.persist( letter );
			account.letters.add( letter );
			return account.id;
		} );

		scope.inTransaction( em -> {
			final var account = em.find( Account.class, accountId );
			assertEquals( 1, account.letters.size() );
			account.letters.clear();
		} );

		scope.inEntityManager( em -> {
			final var reader = AuditReaderFactory.get( em );
			final var revisions = reader.getRevisions( Account.class, accountId );
			assertEquals( 2, revisions.size() );
			final var added = reader.find( Account.class, accountId, revisions.get( 0 ) );
			assertEquals( 1, added.letters.size() );
			assertEquals( "Hello", added.letters.iterator().next().content );
			final var removed = reader.find( Account.class, accountId, revisions.get( 1 ) );
			assertTrue( removed.letters.isEmpty() );
		} );
	}

	@Test
	void liveCollectionStillAppliesTargetRestriction(EntityManagerFactoryScope scope) {
		final Long accountId = scope.fromTransaction( em -> {
			final var account = new Account();
			em.persist( account );
			final var visible = new Letter();
			visible.content = "Visible";
			em.persist( visible );
			final var deleted = new Letter();
			deleted.content = "Deleted";
			deleted.deleted = 1;
			em.persist( deleted );
			account.letters.add( visible );
			account.letters.add( deleted );
			return account.id;
		} );

		scope.inTransaction( em -> {
			final var account = em.find( Account.class, accountId );
			assertEquals( 1, account.letters.size() );
			assertEquals( "Visible", account.letters.iterator().next().content );
		} );
	}

	@Entity(name = "RestrictedLetterAccount")
	@Table(name = "restricted_letter_account")
	@Audited
	public static class Account {
		@Id
		@GeneratedValue(strategy = GenerationType.IDENTITY)
		Long id;
		@OneToMany
		@JoinColumn(name = "account_id")
		@AuditJoinTable(name = "restricted_account_letter_AUD")
		Set<Letter> letters = new HashSet<>();
	}

	@Entity(name = "RestrictedLetter")
	@Table(name = "restricted_letter")
	@Audited
	@SQLRestriction("deleted = 0")
	public static class Letter {
		@Id
		@GeneratedValue(strategy = GenerationType.IDENTITY)
		Long id;
		String content;
		int deleted;
	}
}
