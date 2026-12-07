package com.vis.business.recruiter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.After;
import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.especifications.db.utils.entity.CcpEntity;
import com.ccp.especifications.email.CcpEmailSuppressionList;
import com.ccp.implementations.db.bulk.elasticsearch.CcpElasticSerchDbBulk;
import com.ccp.implementations.db.crud.elasticsearch.CcpElasticSearchCrud;
import com.ccp.implementations.db.query.elasticsearch.CcpElasticSearchQueryExecutor;
import com.ccp.implementations.db.utils.elasticsearch.CcpElasticSearchDbRequest;
import com.ccp.implementations.http.apache.mime.CcpApacheMimeHttp;
import com.ccp.implementations.json.gson.CcpGsonJsonHandler;
import com.ccp.implementations.password.mindrot.CcpMindrotPasswordHandler;
import com.ccp.local.testings.implementations.CcpLocalInstances;
import com.ccp.local.testings.implementations.cache.CcpLocalCacheInstances;
import com.ccp.especifications.db.utils.entity.decorators.ElasticsearchLocal;
import com.jn.entities.JnEntityEmailSuppressed;
import com.vis.entities.VisEntityRecruiter;
import com.vis.entities.VisEntityRecruiterUnsubscribed;

/**
 * The reactivation of the recruiters of the 8th, the 18th and the 28th ({@link VisBusinessReactivateRecruitersNotUnsubscribedNorSuppressed}):
 * an inactive recruiter goes back to {@code vis_recruiter}, unless unsubscribed or suppressed. The run is restricted to the
 * recruiters of the test.
 */
public class ReactivationOfTheRecruitersTest {

	static {
		CcpDependencyInjection.removeAllDependencies();
		CcpDependencyInjection.loadAllDependencies(
				CcpLocalInstances.syncMensageriaListener,
				CcpLocalInstances.bucket,
				CcpLocalInstances.email,
				CcpLocalInstances.instantMessenger,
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

	private final long run = System.currentTimeMillis();

	private final CcpEntity twin = VisEntityRecruiter.ENTITY.getTwinEntity();

	private final List<String> createdRecruiters = new ArrayList<>();

	@After
	public void deleteWhatTheTestCreated() {
		for (String email : this.createdRecruiters) {
			CcpJsonRepresentation key = this.key(email);
			VisEntityRecruiter.ENTITY.deleteAnyWhere(key);
			VisEntityRecruiterUnsubscribed.ENTITY.delete(key);
			JnEntityEmailSuppressed.ENTITY.delete(key);
		}
	}

	private String email(String who) {
		return "reativacao" + who + this.run + "@recrutadora.com.br";
	}

	private CcpJsonRepresentation key(String email) {
		return CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, email);
	}

	/** Saves the recruiter and inactivates them, as the e-mail of resumes does. */
	private CcpJsonRepresentation inactiveRecruiter(String who) {
		String email = this.email(who);
		CcpJsonRepresentation recruiter = this.key(email)
				.put(VisEntityRecruiter.Fields.source, VisEntityRecruiter.Sources.legacy)
				.put(VisEntityRecruiter.Fields.domain, "recrutadora.com.br")
				.put(VisEntityRecruiter.Fields.professional, true);
		VisEntityRecruiter.ENTITY.save(recruiter);
		this.createdRecruiters.add(email);
		CcpJsonRepresentation key = this.key(email);
		VisEntityRecruiter.ENTITY.delete(key);
		assertTrue("the recruiter starts inactive", this.twin.exists(key));
		return key;
	}

	private CcpJsonRepresentation reactivate(String... emails) {
		// the process reads by search: what the test just wrote must be visible
		ElasticsearchLocal.refresh("vis_inactive_recruiter,vis_recruiter_unsubscribed,jn_email_suppressed");
		CcpJsonRepresentation input = CcpOtherConstants.EMPTY_JSON.put(VisBusinessReactivateRecruitersNotUnsubscribedNorSuppressed.JsonFieldNames.recruiters, List.of(emails));
		return VisBusinessReactivateRecruitersNotUnsubscribedNorSuppressed.INSTANCE.execute(input);
	}

	@Test
	public void onlyWhoNeitherUnsubscribedNorIsSuppressedComesBack() {
		CcpJsonRepresentation plain = this.inactiveRecruiter("comum");
		CcpJsonRepresentation unsubscribed = this.inactiveRecruiter("descadastrado");
		CcpJsonRepresentation suppressed = this.inactiveRecruiter("suprimido");
		String unsubscribedEmail = unsubscribed.getAsString(VisEntityRecruiter.Fields.email);
		String suppressedEmail = suppressed.getAsString(VisEntityRecruiter.Fields.email);
		VisEntityRecruiterUnsubscribed.ENTITY.save(CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiterUnsubscribed.Fields.email, unsubscribedEmail));
		JnEntityEmailSuppressed.ENTITY.save(CcpOtherConstants.EMPTY_JSON
				.put(JnEntityEmailSuppressed.Fields.email, suppressedEmail)
				.put(JnEntityEmailSuppressed.Fields.suppressionList, CcpEmailSuppressionList.bounces)
				.put(JnEntityEmailSuppressed.Fields.created, this.run / 1000));

		CcpJsonRepresentation counters = this.reactivate(plain.getAsString(VisEntityRecruiter.Fields.email), unsubscribedEmail, suppressedEmail);

		assertTrue("the plain recruiter is active again", VisEntityRecruiter.ENTITY.exists(plain));
		assertFalse("and no longer in the twin", this.twin.exists(plain));
		assertEquals("the stored record comes back", "legacy", VisEntityRecruiter.ENTITY.getOneById(plain).getAsString(VisEntityRecruiter.Fields.source));
		assertTrue("who unsubscribed stays inactive", this.twin.exists(unsubscribed));
		assertFalse(VisEntityRecruiter.ENTITY.exists(unsubscribed));
		assertTrue("the suppressed address stays inactive", this.twin.exists(suppressed));
		assertFalse(VisEntityRecruiter.ENTITY.exists(suppressed));
		assertEquals(3, counters.getAsIntegerNumber(VisBusinessReactivateRecruitersNotUnsubscribedNorSuppressed.JsonFieldNames.inactiveRecruitersFound).intValue());
		assertEquals(1, counters.getAsIntegerNumber(VisBusinessReactivateRecruitersNotUnsubscribedNorSuppressed.JsonFieldNames.recruitersReactivated).intValue());
		assertEquals(1, counters.getAsIntegerNumber(VisBusinessReactivateRecruitersNotUnsubscribedNorSuppressed.JsonFieldNames.keptForTheUnsubscription).intValue());
		assertEquals(1, counters.getAsIntegerNumber(VisBusinessReactivateRecruitersNotUnsubscribedNorSuppressed.JsonFieldNames.keptForTheSuppression).intValue());
	}

	@Test
	public void runningAgainChangesNothing() {
		CcpJsonRepresentation plain = this.inactiveRecruiter("repetido");
		String email = plain.getAsString(VisEntityRecruiter.Fields.email);
		this.reactivate(email);
		CcpJsonRepresentation secondRun = this.reactivate(email);
		assertTrue(VisEntityRecruiter.ENTITY.exists(plain));
		assertEquals(0, secondRun.getAsIntegerNumber(VisBusinessReactivateRecruitersNotUnsubscribedNorSuppressed.JsonFieldNames.recruitersReactivated).intValue());
	}
}
