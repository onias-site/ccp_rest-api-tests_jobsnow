package com.vis.entities.decorators.entities;

import org.junit.Test;

import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.especifications.db.utils.entity.CcpEntity;
import com.ccp.especifications.db.utils.entity.decorators.EntityDecoratorTestTemplate;
import com.ccp.especifications.db.utils.entity.decorators.enums.CcpEntityExpurgableOptions;
import com.vis.entities.VisEntityResumeFilterDescription;

/**
 * vis_resume_filter_description: asynchronous writing through the queue (since 2026-11-30), {@code @CcpEntityCache(3600)},
 * weekly disposable (since 2026-11-30; daily before), transformer and validator. Disposable since 2026-11-28, its save goes through the bulk, which the
 * vis API does not have since 2026-11-15: saved there synchronously, the text shared with the link of a search of
 * resumes failed with the missing {@code CcpBulkExecutor} (500 in production on 2026-11-30), so the save goes to the queue.
 */
public class VisEntityResumeFilterDescriptionDecoratorsTest extends EntityDecoratorTestTemplate {

	private static final String DESCRIPTION = "Vaga de desenvolvedor Java com Spring Boot, Elasticsearch e mensageria; trabalho remoto, contratação imediata e salário compatível.";

	protected CcpEntity entityUnderTest() {
		return VisEntityResumeFilterDescription.ENTITY;
	}

	protected CcpJsonRepresentation validRecord() {
		String filterId = Long.toHexString(this.unique);
		return this.com(VisEntityResumeFilterDescription.Fields.filterId, filterId)
				.put(VisEntityResumeFilterDescription.Fields.email, this.email)
				.put(VisEntityResumeFilterDescription.Fields.description, DESCRIPTION);
	}

	@Test
	public void chain() {
		this.shouldHaveChain("DecoratorFieldsValidatorEntity", "JnAsyncWriterEntity", "DecoratorFieldsTransformerEntity", "DecoratorCacheEntity", "JnDisposableEntity", "DefaultImplementationEntity");
	}

	@Test
	public void saveReadAndDelete() {
		this.shouldSaveReadAndDelete();
	}

	@Test
	public void validator() {
		this.shouldRefuseInvalidRecord(this.validRecord().put(VisEntityResumeFilterDescription.Fields.description, "curta"));
	}

	@Test
	public void asyncWrite() {
		this.shouldSaveThroughQueue();
	}

	@Test
	public void cache() {
		this.shouldServeReadFromCacheAndInvalidateOnWrite();
	}

	@Test
	public void disposable() {
		this.shouldKeepDisposableCopyUntilDeadline(CcpEntityExpurgableOptions.weekly);
	}
}
