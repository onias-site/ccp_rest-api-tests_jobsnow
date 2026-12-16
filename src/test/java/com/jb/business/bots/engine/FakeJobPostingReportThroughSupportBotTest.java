package com.jb.business.bots.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import com.ccp.business.CcpBusiness;
import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpFieldName;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.dependency.injection.CcpInstanceProvider;
import com.ccp.especifications.db.bulk.CcpBulkEntityOperationType;
import com.ccp.especifications.db.bulk.CcpBulkItem;
import com.ccp.especifications.db.utils.entity.decorators.ElasticsearchLocal;
import com.ccp.especifications.db.utils.entity.decorators.interfaces.CcpEntityConfigurator;
import com.ccp.especifications.email.CcpEmailProvider;
import com.ccp.especifications.instant.messenger.CcpInstantMessenger;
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
import com.jb.entities.JbEntityBot;
import com.jb.entities.JbEntityBotCommandStepSession;
import com.jn.entities.JnEntityBotCommand;
import com.jn.entities.JnEntityBotCommandName;
import com.jn.entities.JnEntityBotCommandStep;
import com.jn.entities.JnEntityBotCommandStepEndMessage;
import com.jn.entities.JnEntityDisposableRecord;
import com.jn.json.fields.validation.JnJsonCommonsFields;
import com.jn.json.fields.validation.JnJsonInstantMessengerFields;
import com.jn.utils.JnGroupers;
import com.vis.business.job.posting.VisBusinessJobPostingsOfTheResume;
import com.vis.business.job.posting.VisBusinessReportTheJobPosting;
import com.vis.business.job.posting.VisBusinessSaveTheJobPostingThroughTheApi;
import com.vis.business.job.posting.VisJobPostingLockResult;
import com.vis.business.job.posting.VisJobPostingLocks;
import com.vis.business.job.posting.VisJobPostingReportType;
import com.vis.business.resume.VisResumeTotals;
import com.vis.business.resume.VisResumeTotalsGroup;
import com.vis.entities.VisEntityJobPosting;
import com.vis.entities.VisEntityJobPostingLocked;
import com.vis.entities.VisEntityJobPostingReport;
import com.vis.entities.VisEntityRecruiter;
import com.vis.entities.VisEntityResumeFilterDescription;
import com.vis.entities.VisEntityVirtualResumeJobPostingWeek;
import com.vis.entities.VisEntityVirtualSkillJobPostingWeek;
import com.vis.json.transformers.VisJobPostingResumeWeekCombinations;
import com.vis.json.transformers.VisJsonTransformerJobPostingId;

/**
 * The job postings that the users post on the screen of the rankings and the reports of fake job postings (since
 * 2026-12-10): the text of a user needs from 100 to 3,400 characters and a link as its contact, and keeps the hash of
 * who posted it; a report opens the ticket {@code /verifyFakeJobPostingReport} to the support operator, who sees the link
 * on a line of its own and decides: "Confirmar" deletes the job posting (with its children in the groups of
 * {@code jn_grouper} and its counts in the rankings) and locks who posted it, "Negar" locks who reported, "Inconclusiva"
 * locks nobody; a locked user gets 429. The queues run in the thread of the test ({@code syncMensageriaListener}).
 */
public class FakeJobPostingReportThroughSupportBotTest {

	private static final FakeInstantMessenger TELEGRAM = new FakeInstantMessenger();

	private static final FakeEmailSender EMAIL_INBOX = new FakeEmailSender();

	static {
		CcpInstanceProvider<CcpInstantMessenger> telegram = () -> TELEGRAM;
		CcpInstanceProvider<CcpEmailProvider> email = () -> EMAIL_INBOX;

		CcpDependencyInjection.removeAllDependencies();
		CcpDependencyInjection.loadAllDependencies(
				CcpLocalInstances.syncMensageriaListener,
				CcpLocalInstances.bucket,
				CcpElasticSearchDbRequest.INSTANCE,
				CcpMindrotPasswordHandler.INSTANCE,
				CcpLocalCacheInstances.mock,
				CcpElasticSerchDbBulk.INSTANCE,
				CcpElasticSearchCrud.INSTANCE,
				CcpElasticSearchQueryExecutor.INSTANCE,
				CcpGsonJsonHandler.INSTANCE,
				CcpApacheMimeHttp.INSTANCE,
				telegram,
				email
		);
	}

	private static final Long SUPPORT_CHAT = 751717896L;

	private static final String SHARING_EMAIL = "curriculos@onias.site";

	private final long run = System.currentTimeMillis();

	private final List<CcpJsonRepresentation> savedJobPostings = new ArrayList<>();

	private final List<String> users = new ArrayList<>();

	@BeforeClass
	public static void resaveBotConfiguration() {
		List<CcpEntityConfigurator> configurators = Arrays.asList(JbEntityBot.INSTANCE, JnEntityBotCommand.INSTANCE, JnEntityBotCommandStep.INSTANCE, JnEntityBotCommandStepEndMessage.INSTANCE, JnEntityBotCommandName.INSTANCE, VisEntityJobPostingReport.INSTANCE);
		for (CcpEntityConfigurator configurator : configurators) {
			List<CcpBulkItem> records = configurator.getFirstRecordsToInsert();
			for (CcpBulkItem record : records) {
				boolean scripted = record.operation != CcpBulkEntityOperationType.create;
				if(scripted) {
					continue;
				}
				record.entity.save(record.json);
			}
		}
		// the engine finds the commands of the bot by a query when it starts: the new command must be visible to it
		ElasticsearchLocal.refresh(JnEntityBotCommand.ENTITY.getEntityMetaData().entityName);
	}

	@Before
	public void clearTheBotSessionAndTheDescriptions() {
		JbEntityBotCommandStepSession.ENTITY.delete(this.sessionKey());
		TELEGRAM.sentMessages.clear();
		// a job posting goes on only when its text is a new description of its filters: the ones of earlier runs would refuse it
		CcpJsonRepresentation sharingKey = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityResumeFilterDescription.Fields.filterId, "0")
				.put(VisEntityResumeFilterDescription.Fields.email, SHARING_EMAIL);
		CcpJsonRepresentation handledSharingKey = VisEntityResumeFilterDescription.ENTITY.getJsonWithHandledPrimaryKey(sharingKey);
		String sharingEmailHash = handledSharingKey.getAsString(VisEntityResumeFilterDescription.Fields.email);
		String descriptionsIndex = VisEntityResumeFilterDescription.ENTITY.getEntityMetaData().entityName;
		ElasticsearchLocal.refresh(descriptionsIndex);
		ElasticsearchLocal.deleteWhere(descriptionsIndex, VisEntityResumeFilterDescription.Fields.email.name(), sharingEmailHash);
		String copiesIndex = JnEntityDisposableRecord.ENTITY.getEntityMetaData().entityName;
		ElasticsearchLocal.refresh(copiesIndex);
		ElasticsearchLocal.deleteWhere(copiesIndex, JnJsonCommonsFields.entity.name(), descriptionsIndex);
	}

	@After
	public void deleteWhatTheTestCreated() {
		for (CcpJsonRepresentation jobPosting : this.savedJobPostings) {
			boolean stillThere = VisEntityJobPosting.ENTITY.exists(jobPosting);
			if (stillThere) {
				CcpJsonRepresentation stored = VisEntityJobPosting.ENTITY.getOneById(jobPosting);
				VisEntityJobPosting.ENTITY.delete(stored);
			}
		}
		for (String user : this.users) {
			String hashedEmail = VisJobPostingLocks.hashOf(user);
			for (VisJobPostingLockResult result : VisJobPostingLockResult.values()) {
				VisEntityJobPostingLocked.ENTITY.delete(VisJobPostingLocks.getKey(hashedEmail, result));
			}
			for (CcpJsonRepresentation jobPosting : this.savedJobPostings) {
				String postId = jobPosting.getAsString(VisEntityJobPosting.Fields.postId);
				CcpJsonRepresentation reportKey = CcpOtherConstants.EMPTY_JSON
						.put(VisEntityJobPostingReport.Fields.email, user)
						.put(VisEntityJobPostingReport.Fields.postId, postId);
				VisEntityJobPostingReport.ENTITY.delete(reportKey);
			}
		}
	}

	/** A text of another size is refused with 400, and so is a text that is only an e-mail: no recruiter is registered. */
	@Test
	public void theTextMustHaveFrom100To3400CharactersAndAnEmailAloneIsNotARecruiter() {
		String poster = this.newUser("short");
		String recruiterEmail = "recruiter." + this.run + "@empresa.com.br";

		assertEquals(400, this.statusOfPosting(poster, "Vaga curta https://empresa.com.br/vaga"));
		assertEquals(400, this.statusOfPosting(poster, recruiterEmail));

		CcpJsonRepresentation recruiterKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, recruiterEmail);
		assertFalse("the e-mail alone did not run /salvarRh", VisEntityRecruiter.ENTITY.exists(recruiterKey));
	}

	/**
	 * Since 2026-12-16 the screen posts through the engine of /salvarVaga, but its job posting still needs a link (the support
	 * checks a report through it): a WhatsApp or an e-mail alone gets 422; with a link besides them, the job posting is saved
	 * and keeps where it came from, {@code rankingsScreen}. Through the endpoint called by curl the e-mail alone is enough.
	 */
	@Test
	public void theScreenNeedsALinkBesidesTheOtherContacts() {
		String poster = this.newUser("contact");
		String withWhatsApp = "Vaga " + this.run + " para pessoa desenvolvedora backend com Java, Spring Boot, SQL e Git, "
				+ "trabalhando com APIs REST e testes automatizados. WhatsApp (11) 98765-4321.";
		String withEmail = "Vaga " + this.run + " para pessoa desenvolvedora backend com Java, Spring Boot, SQL e Git, "
				+ "trabalhando com APIs REST e testes automatizados. Curriculos para vagas" + this.run + "@empresa.com.br";

		assertEquals(422, this.statusOfPosting(poster, withWhatsApp));
		assertEquals(422, this.statusOfPosting(poster, withEmail));
		assertFalse(VisEntityJobPosting.ENTITY.exists(keyOf(withWhatsApp)));
		assertFalse(VisEntityJobPosting.ENTITY.exists(keyOf(withEmail)));

		String withEmailAndLink = withEmail + " Candidate-se em https://empresa-exemplo.com.br/vagas/" + this.run;
		CcpJsonRepresentation key = this.post(poster, withEmailAndLink);
		assertEquals("rankingsScreen", VisEntityJobPosting.ENTITY.getOneById(key).getAsString(VisEntityJobPosting.Fields.source));

		CcpJsonRepresentation throughCurl = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.email, poster)
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.description, withWhatsApp);
		VisBusinessSaveTheJobPostingThroughTheApi.INSTANCE.execute(throughCurl);
		assertEquals("endpoint", VisEntityJobPosting.ENTITY.getOneById(keyOf(withWhatsApp)).getAsString(VisEntityJobPosting.Fields.source));
	}

	/**
	 * The report confirmed by the operator: the ticket shows the link on a line of its own; "Confirmar" deletes the job
	 * posting, takes it out of the groups of the resumes and of the skills and out of the counts of the rankings, closes the
	 * report and locks who posted it, who then gets 429.
	 */
	@Test
	public void theReportConfirmedDeletesTheJobPostingWithItsGroupsAndLocksWhoPostedIt() {
		String poster = this.newUser("poster");
		String reporter = this.newUser("reporter");
		String link = "https://empresa" + this.run + ".com.br/vagas/" + this.run;
		String text = this.textWithSkills(link);
		CcpJsonRepresentation jobPostingKey = this.post(poster, text);
		CcpJsonRepresentation saved = VisEntityJobPosting.ENTITY.getOneById(jobPostingKey);
		assertEquals("the hash of who posted it", VisJobPostingLocks.hashOf(poster), saved.getAsString(VisEntityJobPosting.Fields.posterEmail));
		List<String> resumeIds = saved.getAsStringList(VisEntityJobPosting.Fields.resumeIds);
		assertFalse("the job posting found resumes", resumeIds.isEmpty());
		String recordId = VisEntityJobPosting.ENTITY.calculateId(jobPostingKey);
		String firstResume = resumeIds.get(0);
		assertTrue("in the group of the week of the resume", this.childrenOfTheResume(saved, firstResume).contains(recordId));
		String firstSkill = saved.getAsStringList(VisEntityJobPosting.Fields.skills).get(0);
		assertTrue("in the group of the week of the skill", this.childrenOfTheSkill(saved, firstSkill).contains(recordId));
		Map<String, Integer> countsBefore = this.countsOf(resumeIds);

		String ticket = this.report(reporter, jobPostingKey, VisJobPostingReportType.invalidLink);
		String postId = jobPostingKey.getAsString(VisEntityJobPosting.Fields.postId);
		assertEquals("/verifyFakeJobPostingReport " + postId + " " + reporter + " invalidLink", ticket);
		String shown = this.operatorTypes(ticket);
		assertTrue(shown, shown.startsWith("Denúncia de vaga falsa"));
		assertTrue("the link alone on its line: " + shown, shown.contains("\n\n" + link + "\n\n"));
		assertTrue(shown, shown.contains(": link inválido."));

		String reply = this.operatorTypes("Confirmar");

		assertEquals("Denúncia confirmada: a vaga " + postId + " foi excluída e quem a postou ficou um mês sem postar vagas.", reply);
		assertFalse("the job posting was deleted", VisEntityJobPosting.ENTITY.exists(jobPostingKey));
		assertFalse("out of the group of the week of the resume", this.childrenOfTheResume(saved, firstResume).contains(recordId));
		assertFalse("out of the group of the week of the skill", this.childrenOfTheSkill(saved, firstSkill).contains(recordId));
		Map<String, Integer> countsAfter = this.countsOf(resumeIds);
		for (String key : countsBefore.keySet()) {
			int before = countsBefore.get(key);
			int after = countsAfter.getOrDefault(key, 0);
			assertEquals("the count of " + key + " in the ranking", before - 1, after);
		}
		assertFalse("the report was closed", VisEntityJobPostingReport.ENTITY.exists(this.reportKey(reporter, postId)));
		assertTrue("who posted is locked", VisEntityJobPostingLocked.ENTITY.exists(VisJobPostingLocks.getKey(VisJobPostingLocks.hashOf(poster), VisJobPostingLockResult.accepted)));
		assertFalse("who reported is not", VisEntityJobPostingLocked.ENTITY.exists(VisJobPostingLocks.getKey(VisJobPostingLocks.hashOf(reporter), VisJobPostingLockResult.reverted)));
		assertEquals("who posted cannot post again this month", 429, this.statusOfPosting(poster, this.textWithSkills(link + "/outra")));
	}

	/** The report denied: who reported is locked and gets 429 on the next report; the job posting stays. */
	@Test
	public void theReportDeniedLocksWhoReported() {
		String poster = this.newUser("denied.poster");
		String reporter = this.newUser("denied.reporter");
		CcpJsonRepresentation jobPostingKey = this.post(poster, this.textWithSkills("https://empresa" + this.run + ".com.br/negada"));
		String ticket = this.report(reporter, jobPostingKey, VisJobPostingReportType.expiredJob);
		String shown = this.operatorTypes(ticket);
		assertTrue(shown, shown.contains(": vaga expirada (mais de 24 horas de idade)."));

		assertEquals("Não entendi a resposta.", this.operatorTypes("talvez").split("\n")[0]);
		String reply = this.operatorTypes("negar");

		assertEquals("Denúncia negada: " + reporter + " ficou um mês sem fazer denúncias.", reply);
		assertTrue("the job posting stays", VisEntityJobPosting.ENTITY.exists(jobPostingKey));
		assertTrue("who reported is locked", VisEntityJobPostingLocked.ENTITY.exists(VisJobPostingLocks.getKey(VisJobPostingLocks.hashOf(reporter), VisJobPostingLockResult.reverted)));
		assertFalse("who posted is not", VisEntityJobPostingLocked.ENTITY.exists(VisJobPostingLocks.getKey(VisJobPostingLocks.hashOf(poster), VisJobPostingLockResult.accepted)));
		assertEquals("who reported cannot report again this month", 429, this.statusOfReporting(reporter, jobPostingKey, VisJobPostingReportType.invalidLink));
	}

	/** The report inconclusive locks nobody and closes the report; a job posting that no longer exists gets 404. */
	@Test
	public void anInconclusiveReportLocksNobodyAndAMissingJobPostingGets404() {
		String poster = this.newUser("inconclusive.poster");
		String reporter = this.newUser("inconclusive.reporter");
		String postId = "abc" + Long.toHexString(this.run);
		CcpJsonRepresentation missing = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPosting.Fields.postId, postId);
		assertEquals(404, this.statusOfReporting(reporter, missing, VisJobPostingReportType.invalidLink));

		CcpJsonRepresentation jobPostingKey = this.post(poster, this.textWithSkills("https://empresa" + this.run + ".com.br/inconclusiva"));
		String ticket = this.report(reporter, jobPostingKey, VisJobPostingReportType.invalidLink);
		this.operatorTypes(ticket);
		String reply = this.operatorTypes("Inconclusiva");

		assertEquals("Denúncia inconclusiva: ninguém foi restringido.", reply);
		assertTrue(VisEntityJobPosting.ENTITY.exists(jobPostingKey));
		assertFalse(VisEntityJobPostingLocked.ENTITY.exists(VisJobPostingLocks.getKey(VisJobPostingLocks.hashOf(poster), VisJobPostingLockResult.accepted)));
		assertFalse(VisEntityJobPostingLocked.ENTITY.exists(VisJobPostingLocks.getKey(VisJobPostingLocks.hashOf(reporter), VisJobPostingLockResult.reverted)));
		String reportedPostId = jobPostingKey.getAsString(VisEntityJobPosting.Fields.postId);
		assertFalse("the report was closed", VisEntityJobPostingReport.ENTITY.exists(this.reportKey(reporter, reportedPostId)));
	}

	/** The tab of the job postings of the resume answers the postId and the link of each job posting, which the report sends. */
	@Test
	public void theTabOfTheJobPostingsGivesThePostIdAndTheLink() {
		String link = "https://empresa" + this.run + ".com.br/aba";
		String text = this.textWithSkills(link);
		CcpJsonRepresentation expectedKey = keyOf(text);
		CcpJsonRepresentation child = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityJobPosting.Fields.description, text)
				.put(JnJsonCommonsFields.timestamp, this.run)
				.put(JnJsonCommonsFields.id, "x");
		CcpJsonRepresentation withTheFields = withTheReportFields(child);
		assertEquals(expectedKey.getAsString(VisEntityJobPosting.Fields.postId), withTheFields.getAsString(VisEntityJobPosting.Fields.postId));
		assertEquals(link, withTheFields.getAsString(VisEntityJobPostingReport.Fields.contactLink));
	}

	private static CcpJsonRepresentation withTheReportFields(CcpJsonRepresentation jobPosting) {
		try {
			java.lang.reflect.Method method = VisBusinessJobPostingsOfTheResume.class.getDeclaredMethod("withTheReportFields", CcpJsonRepresentation.class);
			method.setAccessible(true);
			return (CcpJsonRepresentation) method.invoke(null, jobPosting);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	private String newUser(String name) {
		String user = "fake.job." + name + "." + this.run + "@jobsnow.com";
		this.users.add(user);
		return user;
	}

	private String textWithSkills(String link) {
		return "Vaga " + this.run + " para pessoa desenvolvedora backend com Java, Spring Boot, SQL e Git, "
				+ "trabalhando com APIs REST, testes automatizados e metodologias ageis como Scrum. Candidate-se em " + link;
	}

	private static CcpJsonRepresentation keyOf(String text) {
		CcpJsonRepresentation withTheText = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPosting.Fields.description, text);
		CcpJsonRepresentation withTheId = VisJsonTransformerJobPostingId.INSTANCE.execute(withTheText);
		return withTheId.getJsonPiece(VisEntityJobPosting.Fields.postId);
	}

	private CcpJsonRepresentation post(String poster, String text) {
		CcpJsonRepresentation json = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.email, poster)
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.description, text)
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.source, "rankingsScreen");
		VisBusinessSaveTheJobPostingThroughTheApi.INSTANCE.execute(json);
		CcpJsonRepresentation key = keyOf(text);
		this.savedJobPostings.add(key);
		assertTrue("saved: " + text, VisEntityJobPosting.ENTITY.exists(key));
		return key;
	}

	private int statusOfPosting(String poster, String text) {
		CcpJsonRepresentation json = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.email, poster)
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.description, text)
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.source, "rankingsScreen");
		this.savedJobPostings.add(keyOf(text));
		return statusOf(VisBusinessSaveTheJobPostingThroughTheApi.INSTANCE, json);
	}

	private int statusOfReporting(String reporter, CcpJsonRepresentation jobPostingKey, VisJobPostingReportType type) {
		CcpJsonRepresentation json = this.reportJson(reporter, jobPostingKey, type);
		return statusOf(VisBusinessReportTheJobPosting.INSTANCE, json);
	}

	private static int statusOf(CcpBusiness business, CcpJsonRepresentation json) {
		try {
			business.execute(json);
		} catch (CcpErrorFlowDisturb e) {
			return e.status.asNumber();
		}
		fail("no status");
		return 0;
	}

	private CcpJsonRepresentation reportJson(String reporter, CcpJsonRepresentation jobPostingKey, VisJobPostingReportType type) {
		String postId = jobPostingKey.getAsString(VisEntityJobPosting.Fields.postId);
		return CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessReportTheJobPosting.Fields.email, reporter)
				.put(VisBusinessReportTheJobPosting.Fields.postId, postId)
				.put(VisBusinessReportTheJobPosting.Fields.type, type);
	}

	/** Reports the job posting and answers the ticket sent to the support operator. */
	private String report(String reporter, CcpJsonRepresentation jobPostingKey, VisJobPostingReportType type) {
		TELEGRAM.sentMessages.clear();
		VisBusinessReportTheJobPosting.INSTANCE.execute(this.reportJson(reporter, jobPostingKey, type));
		String postId = jobPostingKey.getAsString(VisEntityJobPosting.Fields.postId);
		assertTrue("the report was saved", VisEntityJobPostingReport.ENTITY.exists(this.reportKey(reporter, postId)));
		return TELEGRAM.lastMessageFor(SUPPORT_CHAT).getAsString(JnJsonCommonsFields.message);
	}

	private CcpJsonRepresentation reportKey(String reporter, String postId) {
		return CcpOtherConstants.EMPTY_JSON
				.put(VisEntityJobPostingReport.Fields.email, reporter)
				.put(VisEntityJobPostingReport.Fields.postId, postId);
	}

	private List<String> childrenOfTheResume(CcpJsonRepresentation jobPosting, String resumeId) {
		CcpJsonRepresentation ofTheResume = jobPosting.put(VisEntityJobPosting.Fields.resumeIds, Arrays.asList(resumeId));
		CcpJsonRepresentation group = VisJobPostingResumeWeekCombinations.INSTANCE.apply(ofTheResume).get(0);
		String parentId = VisEntityVirtualResumeJobPostingWeek.ENTITY.calculateId(group);
		String parentName = VisEntityVirtualResumeJobPostingWeek.ENTITY.getEntityMetaData().entityName;
		String childName = VisEntityJobPosting.ENTITY.getEntityMetaData().entityName;
		return this.idsOf(JnGroupers.getChildren(false, parentName, childName, parentId));
	}

	private List<String> childrenOfTheSkill(CcpJsonRepresentation jobPosting, String skill) {
		CcpJsonRepresentation ofTheResume = jobPosting.put(VisEntityJobPosting.Fields.resumeIds, Arrays.asList("x"));
		CcpJsonRepresentation week = VisJobPostingResumeWeekCombinations.INSTANCE.apply(ofTheResume).get(0);
		CcpJsonRepresentation group = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityVirtualSkillJobPostingWeek.Fields.year, week.getAsIntegerNumber(VisEntityVirtualResumeJobPostingWeek.Fields.year))
				.put(VisEntityVirtualSkillJobPostingWeek.Fields.week, week.getAsIntegerNumber(VisEntityVirtualResumeJobPostingWeek.Fields.week))
				.put(VisEntityVirtualSkillJobPostingWeek.Fields.skill, skill);
		String parentId = VisEntityVirtualSkillJobPostingWeek.ENTITY.calculateId(group);
		String parentName = VisEntityVirtualSkillJobPostingWeek.ENTITY.getEntityMetaData().entityName;
		String childName = VisEntityJobPosting.ENTITY.getEntityMetaData().entityName;
		return this.idsOf(JnGroupers.getChildren(false, parentName, childName, parentId));
	}

	private List<String> idsOf(List<String> children) {
		List<String> ids = new ArrayList<>();
		for (String child : children) {
			ids.add(new CcpJsonRepresentation(child).getAsString(JnJsonCommonsFields.id));
		}
		return ids;
	}

	/** The counts of the ranking of the job postings of the month of the keys the resumes count under. */
	private Map<String, Integer> countsOf(List<String> resumeIds) {
		VisResumeTotalsGroup group = VisResumeTotalsGroup.jobPostings;
		CcpJsonRepresentation counters = JnGroupers.getCounters(group.getParentName(), group.getChildName(), group.getParentId(VisResumeTotalsGroup.getCurrentMonth()));
		Map<String, Integer> counts = new LinkedHashMap<>();
		for (String resumeId : resumeIds) {
			String key = VisResumeTotals.getResumeId(resumeId);
			CcpFieldName field = new CcpFieldName(key);
			if (counters.containsAllFields(field)) {
				counts.put(key, counters.getAsIntegerNumber(field));
			}
		}
		return counts;
	}

	private CcpJsonRepresentation sessionKey() {
		return CcpOtherConstants.EMPTY_JSON
				.put(JnJsonInstantMessengerFields.botName, JbBotType.support)
				.put(JnJsonInstantMessengerFields.chatId, SUPPORT_CHAT);
	}

	private String operatorTypes(String text) {
		CcpJsonRepresentation message = CcpOtherConstants.EMPTY_JSON
				.put(JnJsonInstantMessengerFields.botName, JbBotType.support)
				.put(JnJsonInstantMessengerFields.chatId, SUPPORT_CHAT)
				.put(JnJsonCommonsFields.message, text)
				.put(JbBotEngine.Fields.message_id, 1);
		JbBotType.support.getBot().execute(message);
		CcpJsonRepresentation reply = TELEGRAM.lastMessageFor(SUPPORT_CHAT);
		return reply.getAsString(JnJsonCommonsFields.message);
	}
}
