package com.ccp.especifications.cache;

import java.util.Collection;
import java.util.concurrent.atomic.AtomicInteger;

import com.ccp.aop.CcpAllowNullReturn;

import redis.clients.jedis.exceptions.JedisConnectionException;

/**
 * A cache whose server is out of reach, as the Memorystore was for an instance of Cloud Run that had just started on
 * 2026-12-15: every command fails with the error of the client, and the commands are counted.
 */
class CacheThatFails implements CcpCache {

	/** How many commands reached this cache. */
	final AtomicInteger commands = new AtomicInteger();

	/** The failure of the client of the Memorystore. */
	private JedisConnectionException fail() {
		this.commands.incrementAndGet();
		JedisConnectionException failure = new JedisConnectionException("Failed to connect to any host resolved for DNS name.");
		return failure;
	}

	@CcpAllowNullReturn
	public Object get(String key) {
		throw this.fail();
	}

	public CcpCache put(String key, Object value, int secondsDelay) {
		throw this.fail();
	}

	public void delete(String key) {
		throw this.fail();
	}

	public void deleteAll(Collection<String> keys) {
		throw this.fail();
	}
}
