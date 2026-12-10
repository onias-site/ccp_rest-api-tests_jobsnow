package com.vis.business.resume;

import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;

import com.ccp.business.CcpBusiness;
import com.ccp.decorators.CcpJsonRepresentation;

/** Business of {@link ResumeJobPostingTotalsTest} run after the start signal, so that every thread runs it at the same moment. */
class ExecuteAfterTheStart implements Callable<CcpJsonRepresentation> {

	/** The start signal. */
	private final CountDownLatch start;

	/** The business run. */
	private final CcpBusiness business;

	/** The input of the business. */
	private final CcpJsonRepresentation json;

	ExecuteAfterTheStart(CountDownLatch start, CcpBusiness business, CcpJsonRepresentation json) {
		this.start = start;
		this.business = business;
		this.json = json;
	}

	public CcpJsonRepresentation call() throws InterruptedException {
		this.start.await();
		return this.business.execute(this.json);
	}
}
