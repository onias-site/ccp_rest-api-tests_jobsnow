package com.vis.entities.decorators.entities;

import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.especifications.db.utils.entity.CcpEntity;
import com.ccp.especifications.db.utils.entity.decorators.EntityDecoratorTestTemplate;
import com.ccp.especifications.db.utils.entity.decorators.enums.CcpEntityExpurgableOptions;
import com.vis.entities.VisEntityJobPostingEmailRecipient;

/**
 * vis_job_posting_email_recipient: {@code @CcpEntityCache(3600)}, daily disposable, transformer and validator. The
 * recipients of the e-mail of resumes of a job posting that went, since 2026-11-30.
 */
public class VisEntityJobPostingEmailRecipientDecoratorsTest extends EntityDecoratorTestTemplate {

	protected CcpEntity entityUnderTest() {
		return VisEntityJobPostingEmailRecipient.ENTITY;
	}

	protected CcpJsonRepresentation validRecord() {
		CcpJsonRepresentation record = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPostingEmailRecipient.Fields.email, this.email);
		return record;
	}

	@Test
	public void saveReadAndDelete() {
		this.shouldSaveReadAndDelete();
	}

	@Test
	public void disposable() {
		this.shouldKeepDisposableCopyUntilDeadline(CcpEntityExpurgableOptions.daily);
	}
}
