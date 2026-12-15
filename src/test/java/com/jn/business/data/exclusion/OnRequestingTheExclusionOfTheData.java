package com.jn.business.data.exclusion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.List;
import java.util.Arrays;
import java.util.stream.Collectors;
import com.ccp.especifications.instant.messenger.CcpInstantMessenger;
import com.jn.utils.JnGroupers;
import com.jn.utils.JnDeleteKeysFromCache;
import com.jn.db.bulk.JnExecuteBulkOperation;
import com.ccp.especifications.db.utils.entity.decorators.engine.SilentInstantMessenger;
import com.vis.entities.VisEntityResume;
import com.vis.entities.VisEntityVirtualDddGrouper;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.Before;
import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.dependency.injection.CcpInstanceProvider;
import com.ccp.especifications.db.utils.entity.CcpEntity;
import com.ccp.especifications.email.CcpEmailProvider;
import com.ccp.especifications.email.CcpEmailSuppressionList;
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
import com.jn.entities.JnEntityDataExclusionRequestPending;
import com.jn.entities.JnEntityEmailSuppressed;
import com.jn.entities.JnEntityEmailTemporarilyBlocked;
import com.js.entities.JsEntityLoginTokenAttempts;
import com.js.services.JsServiceDataExclusion;
import com.vis.business.recruiter.VisBusinessPrepareRecruiter;
import com.vis.entities.RecordingEmailSender;
import com.vis.entities.VisEntityRecruiter;
import com.vis.entities.VisEntityRecruiterUnsubscribed;

/**
 * The exclusion of the data of an e-mail asked from the privacy policy page (since 2026-12-14): the request e-mails a token
 * ({@code jn_data_exclusion_request_pending}); a wrong token gets 404; the right one moves the request to
 * {@code jn_data_exclusion_request_solved}, suppresses the e-mail and deletes it from the entities of jn, js and vis whose only
 * primary key field is {@code email}, main and twin sides, through the entity, so that its side effects run (the groups
 * of jn_grouper the resume leaves, the e-mail of the resume deleted); confirming again gets 409, and so does the same request saved again.
 * The messaging runs in the same thread ({@code syncMensageriaListener}), so everything is done when the service returns.
 */
public class OnRequestingTheExclusionOfTheData {

	static {
		CcpInstanceProvider<CcpEmailProvider> email = () -> RecordingEmailSender.INSTANCE;
		CcpInstanceProvider<CcpInstantMessenger> telegram = () -> SilentInstantMessenger.INSTANCE;
		CcpDependencyInjection.removeAllDependencies();
		CcpDependencyInjection.loadAllDependencies(
				CcpLocalInstances.syncMensageriaListener,
				CcpLocalInstances.bucket,
				email,
				CcpElasticSearchQueryExecutor.INSTANCE,
				CcpElasticSearchDbRequest.INSTANCE,
				CcpMindrotPasswordHandler.INSTANCE,
				CcpLocalCacheInstances.mock,
				CcpElasticSerchDbBulk.INSTANCE,
				CcpElasticSearchCrud.INSTANCE,
				CcpGsonJsonHandler.INSTANCE,
				CcpApacheMimeHttp.INSTANCE,
				telegram
		);
		// the e-mail templates of the resume (its delete tells the owner), as CcpCreateEntities seeds them
		JnExecuteBulkOperation.INSTANCE.executeBulk(VisEntityResume.INSTANCE.getFirstRecordsToInsert(), JnDeleteKeysFromCache.INSTANCE);
	}

	/** The token in the e-mail: the only bold text of 8 letters and numbers. */
	private static final Pattern TOKEN = Pattern.compile("<b>([A-Za-z0-9]{8})</b>");

	/** An e-mail of its own for each test, so that no test sees the records of another. */
	private String email;

	@Before
	public void newEmail() {
		long now = System.nanoTime();
		this.email = "exclusao.de.dados." + now + "@teste-onias.com.br";
		RecordingEmailSender.SENT.clear();
		RecordingEmailSender.MESSAGES.clear();
	}

	private CcpJsonRepresentation emailJson() {
		return CcpOtherConstants.EMPTY_JSON.put(JnEntityDataExclusionRequestPending.Fields.email, this.email);
	}

	/** Asks for the exclusion and returns the token read from the e-mail sent. */
	private String requestAndReadTheToken() {
		CcpJsonRepresentation request = this.emailJson().put(JnEntityDataExclusionRequestPending.Fields.language, "portuguese");
		JsServiceDataExclusion.RequestDataExclusion.execute(request);
		List<String> messages = RecordingEmailSender.MESSAGES;
		String expectedRecipient = "[" + this.email + "]";
		String message = messages.stream().filter(m -> m.startsWith(expectedRecipient)).findFirst().orElseThrow();
		Matcher matcher = TOKEN.matcher(message);
		assertTrue("the e-mail brings the token: " + message, matcher.find());
		assertTrue(message.contains("/privacidade/exclusao-de-dados?email=" + this.email));
		return matcher.group(1);
	}

	private CcpJsonRepresentation withToken(String token) {
		return this.emailJson().put(JnEntityDataExclusionRequestPending.Fields.token, token);
	}

	private int confirmationStatus(String token) {
		try {
			JsServiceDataExclusion.ConfirmDataExclusion.execute(this.withToken(token));
			return 200;
		} catch (CcpErrorFlowDisturb e) {
			return e.status.asNumber();
		}
	}

	@Test
	public void theRequestEmailsATokenAndStaysPending() {
		String token = this.requestAndReadTheToken();
		CcpJsonRepresentation request = this.withToken(token);
		assertTrue(JnEntityDataExclusionRequestPending.ENTITY.exists(request));
		CcpEntity solved = JnEntityDataExclusionRequestPending.ENTITY.getTwinEntity();
		assertFalse(solved.exists(request));
		assertEquals(1, RecordingEmailSender.SENT.size());
		assertTrue(RecordingEmailSender.SENT.get(0).endsWith("| Confirme a exclusão dos seus dados do Onias.Site"));
	}

	@Test
	public void aWrongTokenIsNotFound() {
		this.requestAndReadTheToken();
		assertEquals(404, this.confirmationStatus("ZZZZ9999"));
	}

	@Test
	public void theSameRequestCanNotBeInsertedAgain() {
		String token = this.requestAndReadTheToken();
		CcpJsonRepresentation request = this.withToken(token);
		this.assertRefusedWith409(request);
		assertEquals(200, this.confirmationStatus(token));
		// solved: saving it again would bring it back from the twin
		this.assertRefusedWith409(request);
	}

	private void assertRefusedWith409(CcpJsonRepresentation request) {
		try {
			JnBusinessRefuseTheDataExclusionRequestAlreadyMade.INSTANCE.execute(request);
			fail("the request already made must be refused");
		} catch (CcpErrorFlowDisturb e) {
			assertEquals(409, e.status.asNumber());
		}
	}

	@Test
	public void theConfirmationExcludesTheDataAndSuppressesTheEmail() {
		CcpJsonRepresentation emailJson = this.emailJson();
		long nowInSeconds = System.currentTimeMillis() / 1000;
		JnEntityEmailTemporarilyBlocked.ENTITY.save(emailJson.put(JnEntityEmailTemporarilyBlocked.Fields.created, nowInSeconds));
		JsEntityLoginTokenAttempts.ENTITY.save(emailJson.put(JsEntityLoginTokenAttempts.Fields.attempts, 1));
		VisEntityRecruiterUnsubscribed.ENTITY.save(emailJson);
		CcpJsonRepresentation recruiterInput = emailJson.put(VisEntityRecruiter.Fields.source, VisEntityRecruiter.Sources.login.getValue());
		CcpJsonRepresentation recruiter = VisBusinessPrepareRecruiter.INSTANCE.execute(recruiterInput);
		VisEntityRecruiter.ENTITY.save(recruiter);
		assertTrue(JnEntityEmailTemporarilyBlocked.ENTITY.exists(emailJson));
		assertTrue(JsEntityLoginTokenAttempts.ENTITY.exists(emailJson));
		assertTrue(VisEntityRecruiterUnsubscribed.ENTITY.exists(emailJson));
		assertTrue(VisEntityRecruiter.ENTITY.exists(recruiter));

		String token = this.requestAndReadTheToken();
		assertEquals(200, this.confirmationStatus(token));

		CcpJsonRepresentation request = this.withToken(token);
		CcpEntity solved = JnEntityDataExclusionRequestPending.ENTITY.getTwinEntity();
		assertFalse(JnEntityDataExclusionRequestPending.ENTITY.exists(request));
		assertTrue(solved.exists(request));

		assertFalse("jn", JnEntityEmailTemporarilyBlocked.ENTITY.exists(emailJson));
		assertFalse("js", JsEntityLoginTokenAttempts.ENTITY.exists(emailJson));
		assertFalse("vis", VisEntityRecruiterUnsubscribed.ENTITY.exists(emailJson));
		CcpEntity inactiveRecruiters = VisEntityRecruiter.ENTITY.getTwinEntity();
		assertFalse("active recruiter", VisEntityRecruiter.ENTITY.exists(recruiter));
		assertFalse("inactive recruiter", inactiveRecruiters.exists(recruiter));

		CcpJsonRepresentation suppression = JnEntityEmailSuppressed.ENTITY.getOneById(emailJson);
		String listName = suppression.getAsString(JnEntityEmailSuppressed.Fields.suppressionList);
		assertEquals(CcpEmailSuppressionList.data_exclusion.name(), listName);

		assertEquals(409, this.confirmationStatus(token));
	}

	/** The children of the resume in the group of a ddd, on one side of the grouper. */
	private List<String> resumeInTheDddGroup(boolean twinSide, int ddd, String resumeId) {
		String parentName = VisEntityVirtualDddGrouper.ENTITY.getEntityMetaData().entityName;
		String childName = VisEntityResume.ENTITY.getEntityMetaData().entityName;
		CcpJsonRepresentation combination = CcpOtherConstants.EMPTY_JSON.put(VisEntityVirtualDddGrouper.Fields.ddd, ddd);
		String parentId = VisEntityVirtualDddGrouper.ENTITY.calculateId(combination);
		List<String> children = JnGroupers.getChildren(twinSide, parentName, childName, parentId);
		return children.stream().filter(child -> child.contains(resumeId)).collect(Collectors.toList());
	}

	/**
	 * The exclusion deletes through the entity, so its decorators and side effects run: the resume leaves its groups of
	 * jn_grouper and its owner receives the e-mail of the resume deleted, before the suppression of the e-mail.
	 */
	@Test
	public void theExclusionRunsTheSideEffectsOfTheEntities() {
		CcpJsonRepresentation english = new CcpJsonRepresentation("{\"name\":\"English\",\"level\":2,\"id\":0}");
		CcpJsonRepresentation skill = new CcpJsonRepresentation("{\"skill\":\"JAVA\",\"word\":\"JAVA\",\"type\":\"skillsFromResume\",\"category\":\"skillsFromText\",\"parent\":[\"JVM\"]}");
		CcpJsonRepresentation resume = this.emailJson()
				.put(VisEntityResume.Fields.ddd, Arrays.asList(11))
				.put(VisEntityResume.Fields.desiredJob, "developer")
				.put(VisEntityResume.Fields.disponibility, 5)
				.put(VisEntityResume.Fields.experience, 4)
				.put(VisEntityResume.Fields.linkedinAddress, "https://www.linkedin.com/in/onias")
				.put(VisEntityResume.Fields.resumeType, 1)
				.put(VisEntityResume.Fields.temporallyJobTime, 0)
				.put(VisEntityResume.Fields.pj, 9_000)
				.put(VisEntityResume.Fields.skill, Arrays.asList(skill))
				.put(VisEntityResume.Fields.spokenLanguage, Arrays.asList(english));
		VisEntityResume.ENTITY.save(resume);
		CcpJsonRepresentation stored = VisEntityResume.ENTITY.getOneById(this.emailJson());
		String resumeId = VisEntityResume.ENTITY.calculateId(stored);
		assertEquals(1, this.resumeInTheDddGroup(false, 11, resumeId).size());
		// the e-mail of the save of the resume is not the one of the token
		RecordingEmailSender.MESSAGES.clear();

		String token = this.requestAndReadTheToken();
		RecordingEmailSender.SENT.clear();
		assertEquals(200, this.confirmationStatus(token));

		assertFalse(VisEntityResume.ENTITY.exists(this.emailJson()));
		assertFalse(VisEntityResume.ENTITY.getTwinEntity().exists(this.emailJson()));
		assertTrue("main side of the grouper", this.resumeInTheDddGroup(false, 11, resumeId).isEmpty());
		assertTrue("twin side of the grouper", this.resumeInTheDddGroup(true, 11, resumeId).isEmpty());

		String expectedRecipient = "[" + this.email + "]";
		List<String> sentToTheOwner = RecordingEmailSender.SENT.stream().filter(sent -> sent.startsWith(expectedRecipient)).collect(Collectors.toList());
		assertEquals(sentToTheOwner.toString(), 1, sentToTheOwner.size());
		assertTrue(sentToTheOwner.get(0), sentToTheOwner.get(0).endsWith("| Os dados do seu currículo foram excluídos"));
		assertTrue(JnEntityEmailSuppressed.ENTITY.exists(this.emailJson()));
	}
}
