package org.hibernate.orm.test.stream.basic;

import org.hibernate.cfg.AvailableSettings;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.Setting;

@DomainModel( annotatedClasses = StreamConnectionReleaseTest.MyEntity.class )
@SessionFactory
@ServiceRegistry( settings = @Setting(
		name = AvailableSettings.CONNECTION_HANDLING,
		value = "DELAYED_ACQUISITION_AND_RELEASE_BEFORE_TRANSACTION_COMPLETION"
) )
public class StreamBeforeTransactionCompletionReleaseTest extends StreamConnectionReleaseTest {
}
