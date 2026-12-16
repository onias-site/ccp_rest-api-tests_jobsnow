package com.vis.business.job.posting;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.After;
import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.flow.CcpErrorFlowDisturb;
import com.ccp.implementations.db.bulk.elasticsearch.CcpElasticSerchDbBulk;
import com.ccp.implementations.db.crud.elasticsearch.CcpElasticSearchCrud;
import com.ccp.implementations.db.query.elasticsearch.CcpElasticSearchQueryExecutor;
import com.ccp.implementations.db.utils.elasticsearch.CcpElasticSearchDbRequest;
import com.ccp.implementations.http.apache.mime.CcpApacheMimeHttp;
import com.ccp.implementations.json.gson.CcpGsonJsonHandler;
import com.ccp.implementations.password.mindrot.CcpMindrotPasswordHandler;
import com.ccp.local.testings.implementations.CcpLocalInstances;
import com.ccp.local.testings.implementations.cache.CcpLocalCacheInstances;
import com.jn.json.fields.validation.JnJsonCommonsFields;
import com.vis.entities.VisEntityJobPostingApiKey;

/**
 * The API key of the endpoint that saves job postings (since 2026-12-16), in place of the session of a login: accepted
 * only when it is in {@code vis_job_posting_api_key}, was issued to the e-mail of the path and has not expired; every
 * other case is the same 401, {@code invalidApiKey}.
 */
public class JobPostingApiKeyTest {

	static {
		CcpDependencyInjection.removeAllDependencies();
		CcpDependencyInjection.loadAllDependencies(
				CcpLocalInstances.syncMensageriaListener,
				CcpElasticSearchQueryExecutor.INSTANCE,
				CcpElasticSearchDbRequest.INSTANCE,
				CcpMindrotPasswordHandler.INSTANCE,
				CcpLocalCacheInstances.mock,
				CcpElasticSerchDbBulk.INSTANCE,
				CcpElasticSearchCrud.INSTANCE,
				CcpGsonJsonHandler.INSTANCE,
				CcpApacheMimeHttp.INSTANCE
		);
	}

	private static final long ONE_YEAR = 365L * 24 * 60 * 60 * 1000;

	private final long run = System.currentTimeMillis();

	private final String email = "robo.vagas." + this.run + "@teste.com";

	private final List<CcpJsonRepresentation> savedKeys = new ArrayList<>();

	@After
	public void deleteWhatTheTestCreated() {
		for (CcpJsonRepresentation key : this.savedKeys) {
			VisEntityJobPostingApiKey.ENTITY.delete(key);
		}
	}

	private String issue(String apiKey, String emailOfTheKey, long expiresAt) {
		CcpJsonRepresentation record = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityJobPostingApiKey.Fields.apiKeyHash, VisBusinessValidateTheJobPostingApiKey.hashOf(apiKey))
				.put(VisEntityJobPostingApiKey.Fields.posterEmail, VisJobPostingLocks.hashOf(emailOfTheKey))
				.put(VisEntityJobPostingApiKey.Fields.expiresAt, expiresAt);
		VisEntityJobPostingApiKey.ENTITY.save(record);
		this.savedKeys.add(record);
		return apiKey;
	}

	private CcpJsonRepresentation requestOf(String emailOfThePath) {
		return CcpOtherConstants.EMPTY_JSON
				.put(JnJsonCommonsFields.email, emailOfThePath)
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.description, "texto");
	}

	private void assertRefused(String apiKey, String emailOfThePath) {
		try {
			new VisBusinessValidateTheJobPostingApiKey(apiKey).execute(this.requestOf(emailOfThePath));
			fail("the key was accepted");
		} catch (CcpErrorFlowDisturb e) {
			assertEquals(401, e.status.asNumber());
		}
	}

	@Test
	public void aKeyOfTheEmailOfThePathNotExpiredIsAccepted() {
		String apiKey = this.issue("chave-valida-" + this.run, this.email, this.run + ONE_YEAR);
		CcpJsonRepresentation request = this.requestOf(this.email);

		CcpJsonRepresentation accepted = new VisBusinessValidateTheJobPostingApiKey(apiKey).execute(request);

		assertEquals(request, accepted);
	}

	@Test
	public void anUnknownKeyIsRefused() {
		this.assertRefused("chave-que-nao-existe-" + this.run, this.email);
	}

	@Test
	public void aKeyOfAnotherEmailIsRefused() {
		String apiKey = this.issue("chave-de-outro-" + this.run, this.email, this.run + ONE_YEAR);
		this.assertRefused(apiKey, "outro." + this.run + "@teste.com");
	}

	@Test
	public void anExpiredKeyIsRefused() {
		String apiKey = this.issue("chave-vencida-" + this.run, this.email, this.run - 1);
		this.assertRefused(apiKey, this.email);
	}

	@Test
	public void theHashIsTheSignedHexadecimalOfTheSha256() {
		// the issuing script computes the same hash in Python: format(int.from_bytes(sha256(key).digest(), "big", signed=True), "x")
		assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", VisBusinessValidateTheJobPostingApiKey.hashOf("hello"));
	}
}
