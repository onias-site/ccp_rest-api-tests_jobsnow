package com.vis.business.position;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

import org.junit.After;
import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpFieldName;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.decorators.CcpStringDecorator;
import com.ccp.decorators.CcpTimeDecorator;
import com.ccp.especifications.db.crud.CcpCrud;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.dependency.injection.CcpInstanceProvider;
import com.ccp.especifications.db.utils.entity.decorators.engine.SilentEmailSender;
import com.ccp.especifications.db.utils.entity.decorators.engine.SilentInstantMessenger;
import com.ccp.especifications.email.CcpEmailProvider;
import com.ccp.especifications.email.CcpEmailSuppressionList;
import com.jn.entities.JnEntityEmailSuppressed;
import com.vis.status.VisProcessStatusSavePosition;
import com.ccp.especifications.instant.messenger.CcpInstantMessenger;
import com.ccp.flow.CcpErrorFlowDisturb;
import com.ccp.hash.CcpHashAlgorithm;
import com.ccp.implementations.db.bulk.elasticsearch.CcpElasticSerchDbBulk;
import com.ccp.implementations.db.crud.elasticsearch.CcpElasticSearchCrud;
import com.ccp.implementations.db.query.elasticsearch.CcpElasticSearchQueryExecutor;
import com.ccp.implementations.db.utils.elasticsearch.CcpElasticSearchDbRequest;
import com.ccp.implementations.http.apache.mime.CcpApacheMimeHttp;
import com.ccp.implementations.json.gson.CcpGsonJsonHandler;
import com.ccp.implementations.password.mindrot.CcpMindrotPasswordHandler;
import com.ccp.json.validations.global.engine.CcpJsonValidationError;
import com.ccp.local.testings.implementations.CcpLocalInstances;
import com.ccp.local.testings.implementations.cache.CcpLocalCacheInstances;
import com.ccp.process.CcpProcessStatus;
import com.ccp.process.CcpProcessStatusDefault;
import com.jn.business.grouper.JnBusinessGetGroup;
import com.jn.entities.JnEntityGrouper;
import com.jn.entities.JnEntityLoginEmail;
import com.js.services.JsServiceGrouper;
import com.vis.entities.VisEntityPosition;
import com.vis.entities.VisEntityPositionInterest;
import com.vis.entities.VisEntityPositionResumeSent;

/**
 * 2026-11-21: the actions of the screen "Meu Recrutamento - Vagas" over the positions of the logged-in user (the e-mail
 * of the session is the recruiter), proved through the list the screen reads: the group of the e-mail of the user,
 * through the endpoint of the groups of js.
 */
public class PositionsOfTheRecruiterActionsTest {

	static {
		CcpInstanceProvider<CcpInstantMessenger> telegram = () -> SilentInstantMessenger.INSTANCE;
		CcpInstanceProvider<CcpEmailProvider> email = () -> SilentEmailSender.INSTANCE;

		CcpDependencyInjection.removeAllDependencies();
		CcpDependencyInjection.loadAllDependencies(
				CcpLocalInstances.syncMensageriaListener,
				CcpLocalInstances.bucket,
				CcpElasticSearchQueryExecutor.INSTANCE,
				CcpElasticSearchDbRequest.INSTANCE,
				CcpMindrotPasswordHandler.INSTANCE,
				CcpLocalCacheInstances.mock,
				CcpElasticSerchDbBulk.INSTANCE,
				CcpElasticSearchCrud.INSTANCE,
				CcpGsonJsonHandler.INSTANCE,
				CcpApacheMimeHttp.INSTANCE,
				telegram,
				email
		);
	}

	private final long now = System.currentTimeMillis();

	private final String userEmail = "positionActions" + this.now + "@empresa.com.br";

	private final String title = "position of the actions " + this.now;

	private static final String DESCRIPTION = "the description of the position of Java, Spring Boot, Docker and PostgreSQL of the actions of the screen, long enough to pass the minimum of one hundred characters";

	private static final String OTHER_DESCRIPTION = "another description of the position of Java, Spring Boot, Docker and PostgreSQL of the actions of the screen, also long enough to pass the minimum of one hundred characters";

	private static String daysAhead(int days) {
		long instant = System.currentTimeMillis() + days * 24L * 60L * 60L * 1000L;
		return String.valueOf(instant);
	}

	private static CcpJsonRepresentation range(String min, String max) {
		return CcpOtherConstants.EMPTY_JSON.put(new CcpFieldName("min"), min).put(new CcpFieldName("max"), max);
	}

	/** What the screen sends: the e-mail of the session and the fields of the position, no recruiter. */
	private CcpJsonRepresentation input(String description) {
		CcpJsonRepresentation java = new CcpJsonRepresentation("{\"skill\":\"JAVA\",\"word\":\"JAVA\",\"type\":\"skillsFromResume\",\"category\":\"skillsFromText\"}");
		CcpJsonRepresentation input = CcpOtherConstants.EMPTY_JSON
				.put(VisPositionKeyFields.email, this.userEmail)
				.put(VisEntityPosition.Fields.yearMonth, VisPositionOfTheRecruiter.getCurrentYearMonth())
				.put(VisEntityPosition.Fields.title, this.title)
				.put(VisEntityPosition.Fields.resumeType, 1)
				.put(VisEntityPosition.Fields.seniority, List.of("junior"))
				.put(VisEntityPosition.Fields.clt, new CcpJsonRepresentation("{\"min\":3000,\"max\":5000}"))
				.put(VisEntityPosition.Fields.ddd, Arrays.asList(11))
				.put(VisEntityPosition.Fields.disponibility, 0)
				.put(VisEntityPosition.Fields.temporallyJobTime, 0)
				.put(VisEntityPosition.Fields.skill, Arrays.asList(java))
				.put(VisEntityPosition.Fields.expiration, range(daysAhead(0), daysAhead(30)))
				.put(VisEntityPosition.Fields.description, description)
				.put(VisEntityPosition.Fields.sort, Arrays.asList(new CcpJsonRepresentation("{\"type\":\"asc\",\"field\":[\"clt\"]}")))
				.put(VisEntityPosition.Fields.contact, Arrays.asList(new CcpJsonRepresentation("{\"type\":\"whatsapp\",\"value\":\"+5511999998888\"}")))
				.put(VisEntityPosition.Fields.resumesEmail, this.userEmail);
		// as the request body arrives: parsed from the text
		return new CcpJsonRepresentation(input.asUgglyJson());
	}

	private CcpJsonRepresentation key() {
		return CcpOtherConstants.EMPTY_JSON
				.put(VisPositionKeyFields.email, this.userEmail)
				.put(VisPositionKeyFields.yearMonth, VisPositionOfTheRecruiter.getCurrentYearMonth())
				.put(VisPositionKeyFields.title, this.title);
	}

	@After
	public void deleteThePosition() {
		CcpJsonRepresentation position = this.input(DESCRIPTION).removeFields(VisPositionKeyFields.email).put(VisEntityPosition.Fields.recruiter, this.userEmail);
		VisEntityPosition.ENTITY.deleteAnyWhere(position);
		// the numbered copy of the restoration of a taken title
		CcpJsonRepresentation numbered = position.put(VisEntityPosition.Fields.title, this.title + " 2");
		VisEntityPosition.ENTITY.deleteAnyWhere(numbered);
		// the new title of the renaming
		CcpJsonRepresentation renamed = position.put(VisEntityPosition.Fields.title, this.renamedTitle);
		VisEntityPosition.ENTITY.deleteAnyWhere(renamed);
	}

	private final String renamedTitle = "renamed position of the actions " + this.now;

	/** The id of a position of the user in the current month, as the other entities keep it. */
	private String positionId(String positionTitle) {
		String recruiterHash = new CcpStringDecorator(this.userEmail).hash().asString(CcpHashAlgorithm.SHA1);
		CcpJsonRepresentation storedKey = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityPosition.Fields.recruiter, recruiterHash)
				.put(VisEntityPosition.Fields.title, positionTitle)
				.put(VisEntityPosition.Fields.yearMonth, VisPositionOfTheRecruiter.getCurrentYearMonth());
		return VisEntityPosition.ENTITY.calculateId(storedKey);
	}

	private CcpJsonRepresentation titleInUse(String positionTitle) {
		CcpJsonRepresentation asked = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessPositionTitleInUse.Fields.email, this.userEmail)
				.put(VisBusinessPositionTitleInUse.Fields.title, positionTitle);
		return VisBusinessPositionTitleInUse.INSTANCE.execute(asked);
	}

	/**
	 * 2026-11-24: the key of the position is the recruiter, the title and the month of the creation. The form asks by id
	 * whether the title typed is in use (200) or free (404); the edition that changes the title makes the position of the
	 * old title disappear without a trace and creates the one of the new title, in the same month, with the resumes already
	 * sent; a new title of another position of the month answers 409 and an unknown old title 404.
	 */
	@Test
	public void theRenamingReplacesThePositionAndCarriesTheResumesAlreadySent() {
		VisBusinessCreatePosition.INSTANCE.execute(this.input(DESCRIPTION));
		CcpJsonRepresentation created = this.theOnlyActivePosition();
		assertEquals("the month of the creation", VisPositionOfTheRecruiter.getCurrentYearMonth(), created.getAsString(VisEntityPosition.Fields.yearMonth));
		this.titleInUse(this.title);
		assertStatus(CcpProcessStatusDefault.NOT_FOUND, () -> this.titleInUse(this.renamedTitle));

		String oldId = this.positionId(this.title);
		String newId = this.positionId(this.renamedTitle);
		String resumeHash = "resume-sent-" + this.now;
		CcpJsonRepresentation oldPair = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityPositionResumeSent.Fields.position, oldId)
				.put(VisEntityPositionResumeSent.Fields.resume, resumeHash);
		CcpJsonRepresentation newPair = oldPair.put(VisEntityPositionResumeSent.Fields.position, newId);
		VisEntityPositionResumeSent.ENTITY.save(oldPair);
		try {
			CcpJsonRepresentation renaming = this.input(OTHER_DESCRIPTION)
					.put(VisEntityPosition.Fields.title, this.renamedTitle)
					.put(VisPositionOfTheRecruiterFields.oldTitle, this.title);
			VisBusinessEditPosition.INSTANCE.execute(renaming);

			CcpJsonRepresentation renamed = this.theOnlyActivePosition();
			assertEquals(this.renamedTitle, renamed.getAsString(VisEntityPosition.Fields.title));
			assertEquals("the edition was saved", OTHER_DESCRIPTION, renamed.getAsString(VisEntityPosition.Fields.description));
			assertEquals("the month is kept", VisPositionOfTheRecruiter.getCurrentYearMonth(), renamed.getAsString(VisEntityPosition.Fields.yearMonth));
			assertEquals("the old one disappears without a trace", 0, this.positionsOnThe("twinEntity").size());
			assertStatus(CcpProcessStatusDefault.NOT_FOUND, () -> this.titleInUse(this.title));
			this.titleInUse(this.renamedTitle);
			assertTrue("the resume sent goes to the new title", VisEntityPositionResumeSent.ENTITY.exists(newPair));
			assertTrue("and leaves the old one", false == VisEntityPositionResumeSent.ENTITY.exists(oldPair));

			// the old title is free again: a position with it, then the renaming back collides with it
			VisBusinessCreatePosition.INSTANCE.execute(this.input(DESCRIPTION));
			CcpJsonRepresentation backToATakenTitle = this.input(DESCRIPTION)
					.put(VisPositionOfTheRecruiterFields.oldTitle, this.renamedTitle);
			assertStatus(CcpProcessStatusDefault.CONFLICT, () -> VisBusinessEditPosition.INSTANCE.execute(backToATakenTitle));
			assertEquals("nothing changed", 2, this.positionsOnThe("mainEntity").size());

			CcpJsonRepresentation unknownOldTitle = this.input(DESCRIPTION)
					.put(VisEntityPosition.Fields.title, "a title nobody has " + this.now)
					.put(VisPositionOfTheRecruiterFields.oldTitle, "an unknown old title " + this.now);
			assertStatus(CcpProcessStatusDefault.NOT_FOUND, () -> VisBusinessEditPosition.INSTANCE.execute(unknownOldTitle));
		} finally {
			VisEntityPositionResumeSent.ENTITY.delete(oldPair);
			VisEntityPositionResumeSent.ENTITY.delete(newPair);
		}
	}

	/**
	 * 2026-11-24: candidates who sent their resume through the position ({@code byTheCandidates}) keep only the hash of
	 * their e-mails and cannot follow it to another title, so a position with candidates keeps its title (423).
	 */
	@Test
	public void aPositionWithCandidatesKeepsItsTitle() {
		VisBusinessCreatePosition.INSTANCE.execute(this.input(DESCRIPTION));
		CcpJsonRepresentation interest = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityPositionInterest.Fields.position, this.positionId(this.title))
				.put(VisEntityPositionInterest.Fields.email, "candidate" + this.now + "@gmail.com")
				.put(VisEntityPositionInterest.Fields.resumeId, "resume-of-the-candidate-" + this.now)
				.put(VisEntityPositionInterest.Fields.sendingHour, "2026112410");
		VisEntityPositionInterest.ENTITY.save(interest);
		try {
			CcpJsonRepresentation renaming = this.input(DESCRIPTION)
					.put(VisEntityPosition.Fields.title, this.renamedTitle)
					.put(VisPositionOfTheRecruiterFields.oldTitle, this.title);
			assertStatus(VisProcessStatusSavePosition.positionWithCandidates, () -> VisBusinessEditPosition.INSTANCE.execute(renaming));
			assertEquals("the title stays", this.title, this.theOnlyActivePosition().getAsString(VisEntityPosition.Fields.title));
			VisBusinessEditPosition.INSTANCE.execute(this.input(OTHER_DESCRIPTION));
			assertEquals("the other fields still change", OTHER_DESCRIPTION, this.theOnlyActivePosition().getAsString(VisEntityPosition.Fields.description));
		} finally {
			VisEntityPositionInterest.ENTITY.deleteAnyWhere(interest);
		}
	}

	private static long minOf(CcpJsonRepresentation position) {
		CcpJsonRepresentation expiration = position.getInnerJson(VisEntityPosition.Fields.expiration);
		return expiration.getAsDoubleNumber(new CcpFieldName("min")).longValue();
	}

	/** The midnight of the current day and the last millisecond of the day one week later, America/Sao_Paulo. */
	private static long[] oneWeekFromToday() {
		Long midnight = new CcpTimeDecorator().getMidnight();
		Calendar calendar = new CcpTimeDecorator(midnight).getBrazilianCalendar();
		calendar.add(Calendar.DAY_OF_MONTH, 8);
		return new long[] {midnight, calendar.getTimeInMillis() - 1};
	}

	private void assertValidForOneWeekFromToday(CcpJsonRepresentation position) {
		long[] expected = oneWeekFromToday();
		assertEquals("from the beginning of the current day", expected[0], minOf(position));
		assertEquals("until the end of the day one week later", expected[1], maxOf(position));
	}

	private List<CcpJsonRepresentation> positionsOnThe(String side) {
		String emailHash = new CcpStringDecorator(this.userEmail).hash().asString(CcpHashAlgorithm.SHA1);
		String parentId = JnEntityLoginEmail.ENTITY.calculateId(CcpOtherConstants.EMPTY_JSON.put(JnEntityLoginEmail.Fields.email, emailHash));
		CcpJsonRepresentation asked = CcpOtherConstants.EMPTY_JSON
				.put(JnEntityLoginEmail.Fields.email, this.userEmail)
				.put(JnBusinessGetGroup.Fields.parentName, "jn_login_email")
				.put(JnBusinessGetGroup.Fields.childName, "vis_position")
				.put(JnBusinessGetGroup.Fields.parentId, parentId)
				.put(new CcpFieldName("side"), side);
		try {
			CcpJsonRepresentation group = JsServiceGrouper.GetGroup.execute(asked);
			return group.getAsStringList(JnEntityGrouper.Fields.child).stream().map(CcpJsonRepresentation::new).toList();
		} catch (CcpErrorFlowDisturb notFound) {
			return List.of();
		}
	}

	private CcpJsonRepresentation theOnlyActivePosition() {
		List<CcpJsonRepresentation> positions = this.positionsOnThe("mainEntity");
		assertEquals(1, positions.size());
		return positions.get(0);
	}

	private static long maxOf(CcpJsonRepresentation position) {
		CcpJsonRepresentation expiration = position.getInnerJson(VisEntityPosition.Fields.expiration);
		return expiration.getAsDoubleNumber(new CcpFieldName("max")).longValue();
	}

	private static void assertStatus(CcpProcessStatus expected, Runnable action) {
		try {
			action.run();
			fail("expected " + expected);
		} catch (CcpErrorFlowDisturb e) {
			assertEquals(expected.asNumber(), e.status.asNumber());
		}
	}

	@Test
	public void theUserCreatesEditsInactivatesReactivatesAndDeletesTheirPosition() {
		VisBusinessCreatePosition.INSTANCE.execute(this.input(DESCRIPTION));
		CcpJsonRepresentation created = this.theOnlyActivePosition();
		assertEquals(this.title, created.getAsString(VisEntityPosition.Fields.title));
		assertEquals("the default value", "daily", created.getAsString(VisEntityPosition.Fields.frequencyType));
		assertEquals("the e-mail that receives the resumes", this.userEmail, created.getAsString(VisEntityPosition.Fields.resumesEmail));
		assertStatus(CcpProcessStatusDefault.CONFLICT, () -> VisBusinessCreatePosition.INSTANCE.execute(this.input(DESCRIPTION)));

		VisBusinessEditPosition.INSTANCE.execute(this.input(OTHER_DESCRIPTION));
		assertEquals(OTHER_DESCRIPTION, this.theOnlyActivePosition().getAsString(VisEntityPosition.Fields.description));

		CcpJsonRepresentation inactivated = VisBusinessInactivatePosition.INSTANCE.execute(this.key());
		long now = System.currentTimeMillis();
		assertTrue("the answer brings the new expiration", maxOf(inactivated) < now);
		CcpJsonRepresentation expired = this.theOnlyActivePosition();
		assertTrue("expired one minute before now", maxOf(expired) < now);
		assertEquals("the edition was kept", OTHER_DESCRIPTION, expired.getAsString(VisEntityPosition.Fields.description));

		String newMax = daysAhead(10);
		VisBusinessReactivatePosition.INSTANCE.execute(this.key().put(VisBusinessReactivatePosition.Fields.max, newMax));
		assertEquals(Long.parseLong(newMax), maxOf(this.theOnlyActivePosition()));

		VisBusinessDeletePosition.INSTANCE.execute(this.key());
		assertEquals("deleted: out of both tabs", 0, this.positionsOnThe("mainEntity").size());
		assertEquals("in the twin groups", 1, this.positionsOnThe("twinEntity").size());
		assertStatus(CcpProcessStatusDefault.NOT_FOUND, () -> VisBusinessEditPosition.INSTANCE.execute(this.input(DESCRIPTION)));
		assertStatus(CcpProcessStatusDefault.NOT_FOUND, () -> VisBusinessInactivatePosition.INSTANCE.execute(this.key()));
	}

	/**
	 * 2026-11-24: "Restaurar" in the tab of the deleted positions brings an expired deleted position back to the tab of
	 * the positions not expired, valid from today until the end of the day one week later; a title not deleted answers 404.
	 */
	@Test
	public void theUserRestoresADeletedPositionValidForOneWeek() {
		VisBusinessCreatePosition.INSTANCE.execute(this.input(DESCRIPTION));
		VisBusinessInactivatePosition.INSTANCE.execute(this.key());
		assertStatus(CcpProcessStatusDefault.NOT_FOUND, () -> VisBusinessRestorePosition.INSTANCE.execute(this.key()));
		VisBusinessDeletePosition.INSTANCE.execute(this.key());

		CcpJsonRepresentation restored = VisBusinessRestorePosition.INSTANCE.execute(this.key());
		assertEquals("the same title", this.title, restored.getAsString(VisEntityPosition.Fields.title));
		this.assertValidForOneWeekFromToday(restored);
		CcpJsonRepresentation active = this.theOnlyActivePosition();
		this.assertValidForOneWeekFromToday(active);
		assertEquals("the fields were kept", DESCRIPTION, active.getAsString(VisEntityPosition.Fields.description));
		assertEquals("out of the twin groups", 0, this.positionsOnThe("twinEntity").size());
		assertStatus(CcpProcessStatusDefault.NOT_FOUND, () -> VisBusinessRestorePosition.INSTANCE.execute(this.key()));
	}

	/**
	 * 2026-11-24: when the title of the deleted position is taken by a position not deleted (a state the screen cannot
	 * produce, because saving a title deletes it from the twin, so it is built straight in the index), the restored one gets
	 * "title 2" and the deleted one leaves the twin.
	 */
	@Test
	public void theRestorationOfATakenTitleGetsTheNextNumber() {
		VisBusinessCreatePosition.INSTANCE.execute(this.input(DESCRIPTION));
		VisBusinessDeletePosition.INSTANCE.execute(this.key());
		// the id of the index: the recruiter as stored, the SHA-1 of the e-mail
		String recruiterHash = new CcpStringDecorator(this.userEmail).hash().asString(CcpHashAlgorithm.SHA1);
		CcpJsonRepresentation storedKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityPosition.Fields.recruiter, recruiterHash).put(VisEntityPosition.Fields.title, this.title).put(VisEntityPosition.Fields.yearMonth, VisPositionOfTheRecruiter.getCurrentYearMonth());
		String id = VisEntityPosition.ENTITY.calculateId(storedKey);
		CcpCrud crud = CcpDependencyInjection.getDependency(CcpCrud.class);
		CcpJsonRepresentation deleted = crud.getOneById("vis_inactive_position", id);
		crud.save("vis_position", deleted.put(VisEntityPosition.Fields.description, OTHER_DESCRIPTION), id);

		CcpJsonRepresentation restored = VisBusinessRestorePosition.INSTANCE.execute(this.key());
		assertEquals(this.title + " 2", restored.getAsString(VisEntityPosition.Fields.title));
		this.assertValidForOneWeekFromToday(restored);
		assertTrue("the deleted one left the twin", false == crud.exists("vis_inactive_position", id));
		assertTrue("the position not deleted stays", crud.exists("vis_position", id));
		List<CcpJsonRepresentation> active = this.positionsOnThe("mainEntity");
		assertTrue("the restored one is in the list", active.stream().anyMatch(position -> (this.title + " 2").equals(position.getAsString(VisEntityPosition.Fields.title))));
		assertEquals("out of the twin groups", 0, this.positionsOnThe("twinEntity").size());
	}

	@Test
	public void aNewPositionDoesNotStartInThePastAndTheReactivationDoesNotEndInThePast() {
		CcpJsonRepresentation startedInThePast = this.input(DESCRIPTION).put(VisEntityPosition.Fields.expiration, range(daysAhead(-2), daysAhead(30)));
		try {
			VisBusinessCreatePosition.INSTANCE.execute(startedInThePast);
			fail("a new position that started in the past was accepted");
		} catch (CcpJsonValidationError expected) {
		}
		VisBusinessCreatePosition.INSTANCE.execute(this.input(DESCRIPTION));
		try {
			VisBusinessReactivatePosition.INSTANCE.execute(this.key().put(VisBusinessReactivatePosition.Fields.max, daysAhead(-2)));
			fail("a reactivation that ends in the past was accepted");
		} catch (CcpJsonValidationError expected) {
		}
	}

	/**
	 * 2026-11-23: an e-mail suppressed by the e-mail provider never receives the resumes, so the creation and the edition
	 * refuse it as the e-mail of the resumes (410); without the e-mail (frequency none) there is nothing to check.
	 */
	@Test
	public void aSuppressedEmailDoesNotReceiveTheResumes() {
		String suppressedEmail = "suppressed" + this.now + "@empresa.com.br";
		CcpJsonRepresentation suppression = CcpOtherConstants.EMPTY_JSON
				.put(JnEntityEmailSuppressed.Fields.email, suppressedEmail)
				.put(JnEntityEmailSuppressed.Fields.suppressionList, CcpEmailSuppressionList.bounces.name())
				.put(JnEntityEmailSuppressed.Fields.created, 1700000000L);
		JnEntityEmailSuppressed.ENTITY.save(suppression);
		try {
			CcpJsonRepresentation toTheSuppressed = this.input(DESCRIPTION).put(VisEntityPosition.Fields.resumesEmail, suppressedEmail);
			assertStatus(VisProcessStatusSavePosition.suppressedEmail, () -> VisBusinessCreatePosition.INSTANCE.execute(toTheSuppressed));
			assertEquals("refused: not saved", 0, this.positionsOnThe("mainEntity").size());

			CcpJsonRepresentation noResumes = this.input(DESCRIPTION)
					.removeFields(VisEntityPosition.Fields.resumesEmail)
					.put(VisEntityPosition.Fields.frequencyType, "none");
			VisBusinessCreatePosition.INSTANCE.execute(noResumes);
			assertEquals("none", this.theOnlyActivePosition().getAsString(VisEntityPosition.Fields.frequencyType));

			assertStatus(VisProcessStatusSavePosition.suppressedEmail, () -> VisBusinessEditPosition.INSTANCE.execute(toTheSuppressed));
			VisBusinessEditPosition.INSTANCE.execute(this.input(OTHER_DESCRIPTION));
			assertEquals(this.userEmail, this.theOnlyActivePosition().getAsString(VisEntityPosition.Fields.resumesEmail));
		} finally {
			JnEntityEmailSuppressed.ENTITY.delete(suppression);
		}
	}

	@Test
	public void aPositionWithoutSalaryRangeIsRefusedBeforeTheQueue() {
		CcpJsonRepresentation noSalary = this.input(DESCRIPTION).removeFields(VisEntityPosition.Fields.clt);
		try {
			VisBusinessCreatePosition.INSTANCE.execute(noSalary);
			fail("a position with no salary range was accepted");
		} catch (CcpJsonValidationError expected) {
		}
	}
}
