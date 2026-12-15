package com.ccp.especifications.cache;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.ccp.business.CcpBusiness;
import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonFieldName;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.implementations.json.gson.CcpGsonJsonHandler;
import com.ccp.local.testings.implementations.cache.CcpLocalCacheInstances;

/**
 * Proves {@link CcpCacheFailureTolerant} (since 2026-12-15): a cache out of reach never fails the flow, its failures are
 * handed to the failure handler once per kind and interval, reads and writes skip the cache for a while after a failure
 * and the removals are still tried.
 */
public class CacheFailureToleranceTest {

	enum Fields implements CcpJsonFieldName {
		key, value, skipTheCacheUntil, lastReportOfTheFailure, type, cause
	}

	static {
		CcpDependencyInjection.loadAllDependencies(CcpGsonJsonHandler.INSTANCE, CcpLocalCacheInstances.map);
	}

	private final List<CcpJsonRepresentation> reports = new ArrayList<>();

	private CacheThatFails failingCache;

	private CcpCacheFailureTolerant cache;

	@Before
	public void setUp() throws Exception {
		this.resetTheFailures();
		CcpCacheFailureTolerant.failureHandler = json -> { this.reports.add(json); return json; };
		this.failingCache = new CacheThatFails();
		this.cache = new CcpCacheFailureTolerant(this.failingCache);
	}

	@After
	public void tearDown() throws Exception {
		CcpCacheFailureTolerant.failureHandler = CcpCachePrintFailure.INSTANCE;
		this.resetTheFailures();
	}

	@SuppressWarnings("unchecked")
	private void resetTheFailures() throws Exception {
		Field skipField = CcpCacheFailureTolerant.class.getDeclaredField(Fields.skipTheCacheUntil.name());
		skipField.setAccessible(true);
		AtomicLong skipTheCacheUntil = (AtomicLong) skipField.get(null);
		skipTheCacheUntil.set(0);
		Field reportsField = CcpCacheFailureTolerant.class.getDeclaredField(Fields.lastReportOfTheFailure.name());
		reportsField.setAccessible(true);
		Map<String, Long> lastReportOfTheFailure = (Map<String, Long>) reportsField.get(null);
		lastReportOfTheFailure.clear();
	}

	@Test
	public void aFailedReadIsAMissAndIsReported() {
		Object value = this.cache.get(Fields.key.name());
		assertNull(value);
		assertEquals(1, this.reports.size());
		CcpJsonRepresentation report = this.reports.get(0);
		String type = report.getAsString(Fields.type);
		assertEquals(CcpErrorCacheFailed.class.getName(), type);
		String cause = report.getAsString(Fields.cause);
		assertTrue(cause, cause.contains("Failed to connect to any host resolved for DNS name"));
	}

	@Test
	public void theReadThroughRunsTheFallbackWhenTheCacheFails() {
		Function<CcpJsonRepresentation, String> fallback = json -> Fields.value.name();
		String value = this.cache.get(Fields.key.name(), CcpOtherConstants.EMPTY_JSON, fallback, 60);
		assertEquals(Fields.value.name(), value);
	}

	@Test
	public void aFailedWriteOrRemovalDoesNotFailTheFlow() {
		this.cache.put(Fields.key.name(), Fields.value.name(), 60);
		this.cache.delete(Fields.key.name());
		List<String> keys = Arrays.asList(Fields.key.name());
		this.cache.deleteAll(keys);
		assertEquals(3, this.failingCache.commands.get());
		assertEquals(3, this.reports.size());
	}

	@Test
	public void readsAndWritesSkipTheCacheAfterAFailureButRemovalsAreTried() {
		this.cache.get(Fields.key.name());
		this.cache.get(Fields.key.name());
		this.cache.put(Fields.key.name(), Fields.value.name(), 60);
		assertEquals(1, this.failingCache.commands.get());
		this.cache.delete(Fields.key.name());
		assertEquals(2, this.failingCache.commands.get());
	}

	@Test
	public void theSameKindOfFailureIsReportedOncePerInterval() {
		this.cache.delete(Fields.key.name());
		this.cache.delete(Fields.key.name());
		this.cache.delete(Fields.key.name());
		assertEquals(3, this.failingCache.commands.get());
		assertEquals(1, this.reports.size());
	}

	@Test
	public void aFailureOfTheCacheWhileReportingIsNotReportedAgain() {
		CcpBusiness reportThatUsesTheCache = json -> { this.reports.add(json); this.cache.delete(Fields.value.name()); return json; };
		CcpCacheFailureTolerant.failureHandler = reportThatUsesTheCache;
		this.cache.delete(Fields.key.name());
		assertEquals(2, this.failingCache.commands.get());
		assertEquals(1, this.reports.size());
	}

	@Test
	public void aFailureOfTheHandlerDoesNotFailTheFlow() {
		CcpCacheFailureTolerant.failureHandler = json -> { throw new IllegalStateException(); };
		Object value = this.cache.get(Fields.key.name());
		assertNull(value);
	}
}
