package com.vis.business.resume;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.After;
import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpFieldName;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.flow.CcpErrorFlowDisturb;
import com.ccp.process.CcpProcessStatusDefault;
import com.ccp.especifications.db.utils.entity.CcpEntity;
import com.ccp.especifications.db.utils.entity.decorators.engine.CcpEntityMetaData;
import com.ccp.implementations.db.bulk.elasticsearch.CcpElasticSerchDbBulk;
import com.ccp.implementations.db.crud.elasticsearch.CcpElasticSearchCrud;
import com.ccp.implementations.db.query.elasticsearch.CcpElasticSearchQueryExecutor;
import com.ccp.implementations.db.utils.elasticsearch.CcpElasticSearchDbRequest;
import com.ccp.implementations.http.apache.mime.CcpApacheMimeHttp;
import com.ccp.implementations.json.gson.CcpGsonJsonHandler;
import com.ccp.implementations.password.mindrot.CcpMindrotPasswordHandler;
import com.ccp.local.testings.implementations.CcpLocalInstances;
import com.ccp.local.testings.implementations.cache.CcpLocalCacheInstances;
import com.jn.utils.JnGroupers;
import com.vis.entities.VisEntityAllowLinkedinViewing;
import com.vis.services.VisServiceResume;
import com.vis.entities.VisEntityResume;
import com.vis.entities.VisEntityViewedResume;
import com.vis.entities.VisEntityVirtualResumeViewsTotals;

/**
 * Proves the single group of the totals of views of the resumes ({@code jn_grouper}, parent
 * {@code vis_virtual_resume_views_totals}): every view counts under the id of the resume in {@code vis_resume}, each
 * recruiter once; the insert of the LinkedIn address in {@code vis_allow_linkedin_viewing} puts the address, readable,
 * in place of the ids of the resumes that use it, keeping the count, and the delete (or the delete everywhere) puts the
 * ids back; and, since every resume competes for the same record, views of many resumes at the same moment, and views
 * at the same moment as the address goes in, all count, under a single key.
 * <p>
 * The group is shared by every resume of the local database: each test takes out only the keys it created.
 */
public class ResumeViewsTotalsTest {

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

	/** How many recruiters view at the same moment. */
	private static final int SIMULTANEOUS_VIEWS = 10;

	/** How many resumes are viewed at the same moment. */
	private static final int SIMULTANEOUS_RESUMES = 8;

	private final long run = System.currentTimeMillis();

	private final List<String> candidates = new ArrayList<>();

	private final List<String> linkedins = new ArrayList<>();

	private final List<CcpJsonRepresentation> createdViews = new ArrayList<>();

	@After
	public void deleteWhatTheTestCreated() {
		List<String> keys = new ArrayList<>();
		for (String linkedin : this.linkedins) {
			VisEntityAllowLinkedinViewing.ENTITY.deleteAnyWhere(allowKey(linkedin));
			keys.add(linkedin);
		}
		for (String candidate : this.candidates) {
			keys.add(resumeId(candidate));
			CcpJsonRepresentation resumeKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityResume.Fields.email, candidate);
			VisEntityResume.ENTITY.deleteAnyWhere(resumeKey);
		}
		for (CcpJsonRepresentation view : this.createdViews) {
			VisEntityViewedResume.ENTITY.deleteAnyWhere(view);
		}
		// the group is shared by every resume: only the keys of this test leave it
		CcpJsonRepresentation deltas = CcpOtherConstants.EMPTY_JSON;
		for (String key : keys) {
			deltas = deltas.put(new CcpFieldName(key), -1_000_000);
		}
		Map<String, CcpJsonRepresentation> deltasByParentId = new LinkedHashMap<>();
		deltasByParentId.put(parentId(), deltas);
		JnGroupers.addToCounters(JnGroupers.getGrouper(false), parentName(), childName(), deltasByParentId, parents());
	}

	private static String parentId() {
		CcpJsonRepresentation combination = VisEntityVirtualResumeViewsTotals.getCombination(VisResumeTotalsGroup.getCurrentMonth());
		return VisEntityVirtualResumeViewsTotals.ENTITY.calculateId(combination);
	}

	private static Map<String, CcpJsonRepresentation> parents() {
		Map<String, CcpJsonRepresentation> parents = new LinkedHashMap<>();
		parents.put(parentId(), VisEntityVirtualResumeViewsTotals.getCombination(VisResumeTotalsGroup.getCurrentMonth()));
		return parents;
	}

	private static String parentName() {
		return VisEntityVirtualResumeViewsTotals.ENTITY.getEntityMetaData().entityName;
	}

	private static String childName() {
		return VisEntityViewedResume.ENTITY.getEntityMetaData().entityName;
	}

	/** The counters of the single group, read by id. */
	private static CcpJsonRepresentation totals() {
		return JnGroupers.getCounters(parentName(), childName(), parentId());
	}

	/** The counter of a key in the group, or -1 when the key is not there. */
	private static int countOf(String key) {
		CcpJsonRepresentation totals = totals();
		boolean absent = false == totals.containsAllFields(new CcpFieldName(key));
		if (absent) {
			return -1;
		}
		return totals.getAsIntegerNumber(new CcpFieldName(key));
	}

	/** The id of the resume in vis_resume, calculated as its delete calculates it (readable e-mail made hash). */
	private static String resumeId(String candidate) {
		CcpJsonRepresentation resumeKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityResume.Fields.email, candidate);
		CcpJsonRepresentation withHashedEmail = VisEntityResume.ENTITY.getJsonWithHandledPrimaryKey(resumeKey);
		CcpEntityMetaData resumeDetails = VisEntityResume.ENTITY.getEntityMetaData();
		CcpJsonRepresentation onlyTheKey = resumeDetails.getOnlyExistingFields(withHashedEmail);
		return VisEntityResume.ENTITY.calculateId(onlyTheKey);
	}

	private String newCandidate(String name) {
		String candidate = name + this.run + "@jobsnow.com";
		this.candidates.add(candidate);
		return candidate;
	}

	private String newLinkedin(String name) {
		String linkedin = "https://www.linkedin.com/in/" + name + this.run;
		this.linkedins.add(linkedin);
		return linkedin;
	}

	private static void saveResume(String candidate, String linkedin) {
		saveResumeWithSkills(candidate, linkedin, "JAVA");
	}

	private static void saveResumeWithSkills(String candidate, String linkedin, String... skillNames) {
		List<CcpJsonRepresentation> skills = new ArrayList<>();
		for (String skillName : skillNames) {
			skills.add(new CcpJsonRepresentation("{\"skill\":\"" + skillName + "\",\"word\":\"" + skillName + "\",\"type\":\"skillsFromResume\",\"category\":\"skillsFromText\",\"parent\":[]}"));
		}
		CcpJsonRepresentation english = new CcpJsonRepresentation("{\"name\":\"Inglês\",\"level\":2,\"id\":0}");
		CcpJsonRepresentation resume = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityResume.Fields.email, candidate)
				.put(VisEntityResume.Fields.ddd, Arrays.asList(11))
				.put(VisEntityResume.Fields.desiredJob, "Desenvolvedor Java")
				.put(VisEntityResume.Fields.disponibility, 5)
				.put(VisEntityResume.Fields.experience, 6)
				.put(VisEntityResume.Fields.linkedinAddress, linkedin)
				.put(VisEntityResume.Fields.resumeType, 1)
				.put(VisEntityResume.Fields.temporallyJobTime, 0)
				.put(VisEntityResume.Fields.clt, 8_000)
				.put(VisEntityResume.Fields.pj, 12_000)
				.put(VisEntityResume.Fields.skill, skills)
				.put(VisEntityResume.Fields.spokenLanguage, Arrays.asList(english));
		VisEntityResume.ENTITY.save(resume);
	}

	private CcpJsonRepresentation newView(String linkedin, int recruiterNumber) {
		String recruiter = "rhtotais" + recruiterNumber + "x" + this.run + "@empresa" + recruiterNumber + ".com.br";
		CcpJsonRepresentation view = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityViewedResume.Fields.linkedin, linkedin)
				.put(VisEntityViewedResume.Fields.email, recruiter)
				.put(VisEntityViewedResume.Fields.alias, "Dev Java visto");
		this.createdViews.add(view);
		return view;
	}

	private void view(String linkedin, int recruiterNumber) {
		CcpJsonRepresentation view = this.newView(linkedin, recruiterNumber);
		VisEntityViewedResume.ENTITY.save(view);
	}

	private static void allow(String linkedin) {
		CcpJsonRepresentation allowed = allowKey(linkedin);
		VisEntityAllowLinkedinViewing.ENTITY.save(allowed);
	}

	private static CcpJsonRepresentation allowKey(String linkedin) {
		return CcpOtherConstants.EMPTY_JSON.put(VisEntityAllowLinkedinViewing.Fields.linkedinAddress, linkedin);
	}

	/** Saves each record in its entity at the same moment and waits for all of them. */
	private static void atTheSameMoment(List<CcpEntity> entities, List<CcpJsonRepresentation> records) throws Exception {
		int savesCount = records.size();
		ExecutorService executor = Executors.newFixedThreadPool(savesCount);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Boolean>> saves = new ArrayList<>();
		for (int index = 0; index < savesCount; index++) {
			Callable<Boolean> save = new SaveAfterTheStart(start, entities.get(index), records.get(index));
			saves.add(executor.submit(save));
		}
		start.countDown();
		for (Future<Boolean> saving : saves) {
			saving.get();
		}
		executor.shutdown();
	}

	/** The counter of a key in the group of a month, or -1 when the key is not there. */
	private static int countInTheMonth(String monthYear, String key) {
		VisResumeTotalsGroup group = VisResumeTotalsGroup.views;
		CcpJsonRepresentation totals = JnGroupers.getCounters(group.getParentName(), group.getChildName(), group.getParentId(monthYear));
		CcpFieldName field = new CcpFieldName(key);
		boolean absent = false == totals.containsAllFields(field);
		if (absent) {
			return -1;
		}
		return totals.getAsIntegerNumber(field);
	}

	/** Takes the keys out of the group of a month (the group of a past month is not cleaned by the @After). */
	private static void cleanTheMonth(String monthYear, String... keys) {
		VisResumeTotalsGroup group = VisResumeTotalsGroup.views;
		CcpJsonRepresentation deltas = CcpOtherConstants.EMPTY_JSON;
		for (String key : keys) {
			deltas = deltas.put(new CcpFieldName(key), -1_000_000);
		}
		Map<String, CcpJsonRepresentation> deltasByParentId = new LinkedHashMap<>();
		deltasByParentId.put(group.getParentId(monthYear), deltas);
		JnGroupers.addToCounters(JnGroupers.getGrouper(false), group.getParentName(), group.getChildName(), deltasByParentId, group.getParents(monthYear));
	}

	@Test
	public void aViewCountsInTheGroupOfItsMonthAndTheNewGroupCountsUnderTheAllowedAddressAtOnce() {
		String candidate = this.newCandidate("totalsmonth");
		String linkedin = this.newLinkedin("totalsmonth");
		saveResume(candidate, linkedin);
		allow(linkedin);
		String pastMonth = "202001";
		try {
			CcpJsonRepresentation view = this.newView(linkedin, 1).put(VisEntityViewedResume.Fields.date, "15/01/2020 10:00:00");
			VisEntityViewedResume.ENTITY.save(view);

			// the group of January 2020 did not exist: it is created with the allowed address as the key, never the id
			assertEquals(1, countInTheMonth(pastMonth, linkedin));
			assertEquals(-1, countInTheMonth(pastMonth, resumeId(candidate)));
			// the group of the current month is not touched by the view of another month
			assertEquals(0, countOf(linkedin));
		} finally {
			cleanTheMonth(pastMonth, linkedin, resumeId(candidate));
		}
	}

	@Test
	public void theKeyCountedTakesOverTheCounterOfTheOtherKeyOfTheResume() {
		String candidate = this.newCandidate("totalstakeover");
		String linkedin = this.newLinkedin("totalstakeover");
		saveResume(candidate, linkedin);
		this.view(linkedin, 1);
		this.view(linkedin, 2);
		assertEquals(2, countOf(resumeId(candidate)));
		// the address enters the group by an older counting, as a view counted while the viewing was being allowed
		VisResumeTotalsGroup group = VisResumeTotalsGroup.views;
		String currentMonth = VisResumeTotalsGroup.getCurrentMonth();
		JnGroupers.incrementPreferredCounter(JnGroupers.getGrouper(false), group.getParentName(), group.getChildName(), linkedin, Arrays.asList(resumeId(candidate)), group.getParents(currentMonth));
		assertEquals(3, countOf(linkedin));
		assertEquals(-1, countOf(resumeId(candidate)));

		// the viewing is not allowed: the next view counts under the id, which takes the counter of the address over
		this.view(linkedin, 3);

		assertEquals(4, countOf(resumeId(candidate)));
		assertEquals(-1, countOf(linkedin));
	}

	private static CcpJsonRepresentation skillsDifference(String candidate, String key) {
		CcpJsonRepresentation session = CcpOtherConstants.EMPTY_JSON.put(VisEntityResume.Fields.email, candidate).put(new CcpFieldName("key"), key);
		return VisBusinessCompareTheSkillsWithTheRankedResume.INSTANCE.execute(session);
	}

	@Test
	public void theSkillsOfARankedResumeAreComparedWithTheSkillsOfTheUser() {
		String me = this.newCandidate("difme");
		String other = this.newCandidate("difother");
		saveResumeWithSkills(me, this.newLinkedin("difme"), "JAVA", "PYTHON", "SQL");
		String otherLinkedin = this.newLinkedin("difother");
		saveResumeWithSkills(other, otherLinkedin, "JAVA", "KOTLIN", "SQL");

		CcpJsonRepresentation byId = skillsDifference(me, resumeId(other));

		assertEquals(Arrays.asList("KOTLIN"), byId.getAsStringList(VisBusinessCompareTheSkillsWithTheRankedResume.Fields.onlyInTheRankedResume));
		assertEquals(Arrays.asList("PYTHON"), byId.getAsStringList(VisBusinessCompareTheSkillsWithTheRankedResume.Fields.onlyInMyResume));
		assertEquals(Arrays.asList("JAVA", "SQL"), byId.getAsStringList(VisBusinessCompareTheSkillsWithTheRankedResume.Fields.inBothResumes));

		// a LinkedIn address of a ranking is read only while its viewing is allowed
		try {
			skillsDifference(me, otherLinkedin);
			fail("the skills of an address not allowed were read");
		} catch (CcpErrorFlowDisturb e) {
			assertEquals(e.toString(), CcpProcessStatusDefault.NOT_FOUND, e.status);
		}
		allow(otherLinkedin);
		CcpJsonRepresentation byAddress = skillsDifference(me, otherLinkedin);
		assertEquals(Arrays.asList("KOTLIN"), byAddress.getAsStringList(VisBusinessCompareTheSkillsWithTheRankedResume.Fields.onlyInTheRankedResume));
	}

	@Test
	public void theComparisonOfAUserWithoutResumeOrOfAnUnknownKeyIsRefusedWith404() {
		String me = this.newCandidate("difnoresume");
		String other = this.newCandidate("difknown");
		saveResume(other, this.newLinkedin("difknown"));
		try {
			skillsDifference(me, resumeId(other));
			fail("a user without resume compared the skills");
		} catch (CcpErrorFlowDisturb e) {
			assertEquals(e.toString(), CcpProcessStatusDefault.NOT_FOUND, e.status);
		}
		saveResume(me, this.newLinkedin("difnoresume"));
		try {
			skillsDifference(me, "chaveinexistente");
			fail("an unknown key was compared");
		} catch (CcpErrorFlowDisturb e) {
			assertEquals(e.toString(), CcpProcessStatusDefault.NOT_FOUND, e.status);
		}
	}

	@Test
	public void theKeyOfTheResumeIsItsIdInVisResume() {
		String candidate = this.newCandidate("totalsid");
		String linkedin = this.newLinkedin("totalsid");
		saveResume(candidate, linkedin);

		List<String> resumeIds = VisResumeTotals.getResumeIds(linkedin);

		assertEquals(Arrays.asList(resumeId(candidate)), resumeIds);
		assertTrue(VisEntityResume.ENTITY.exists(CcpOtherConstants.EMPTY_JSON.put(VisEntityResume.Fields.email, candidate)));
	}

	@Test
	public void eachRecruiterCountsOnceUnderTheIdOfTheResume() {
		String candidate = this.newCandidate("totalsonce");
		String linkedin = this.newLinkedin("totalsonce");
		saveResume(candidate, linkedin);

		this.view(linkedin, 1);
		this.view(linkedin, 2);
		this.view(linkedin, 1);

		assertEquals(2, countOf(resumeId(candidate)));
		assertEquals(-1, countOf(linkedin));
	}

	@Test
	public void allowingTheLinkedinPutsTheAddressInPlaceOfTheResumeKeepingTheCount() {
		String candidate = this.newCandidate("totalsallow");
		String linkedin = this.newLinkedin("totalsallow");
		saveResume(candidate, linkedin);
		this.view(linkedin, 1);
		this.view(linkedin, 2);

		allow(linkedin);

		assertEquals(2, countOf(linkedin));
		assertEquals(-1, countOf(resumeId(candidate)));

		this.view(linkedin, 3);

		assertEquals(3, countOf(linkedin));
		assertEquals(-1, countOf(resumeId(candidate)));
	}

	@Test
	public void anAddressAllowedBeforeAnyViewEntersAtZeroAndReceivesTheViews() {
		String candidate = this.newCandidate("totalszero");
		String linkedin = this.newLinkedin("totalszero");
		saveResume(candidate, linkedin);

		allow(linkedin);

		assertEquals(0, countOf(linkedin));

		this.view(linkedin, 1);

		assertEquals(1, countOf(linkedin));
		assertEquals(-1, countOf(resumeId(candidate)));
	}

	@Test
	public void deletingTheAllowedAddressPutsTheResumeBackWithTheCount() {
		String candidate = this.newCandidate("totalsdelete");
		String linkedin = this.newLinkedin("totalsdelete");
		saveResume(candidate, linkedin);
		allow(linkedin);
		this.view(linkedin, 1);
		this.view(linkedin, 2);

		VisEntityAllowLinkedinViewing.ENTITY.delete(allowKey(linkedin));

		assertEquals(2, countOf(resumeId(candidate)));
		assertEquals(-1, countOf(linkedin));

		this.view(linkedin, 3);

		assertEquals(3, countOf(resumeId(candidate)));
		assertEquals(-1, countOf(linkedin));
	}

	@Test
	public void deletingTheAllowedAddressEverywherePutsTheResumeBackWithTheCount() {
		String candidate = this.newCandidate("totalsanywhere");
		String linkedin = this.newLinkedin("totalsanywhere");
		saveResume(candidate, linkedin);
		this.view(linkedin, 1);
		allow(linkedin);
		this.view(linkedin, 2);

		VisEntityAllowLinkedinViewing.ENTITY.deleteAnyWhere(allowKey(linkedin));

		assertEquals(2, countOf(resumeId(candidate)));
		assertEquals(-1, countOf(linkedin));
	}

	@Test
	public void deletingAnAddressThatWasNeverAllowedChangesNothing() {
		String candidate = this.newCandidate("totalsnever");
		String linkedin = this.newLinkedin("totalsnever");
		saveResume(candidate, linkedin);
		this.view(linkedin, 1);

		VisEntityAllowLinkedinViewing.ENTITY.deleteAnyWhere(allowKey(linkedin));

		assertEquals(1, countOf(resumeId(candidate)));
		assertEquals(-1, countOf(linkedin));
	}

	private static CcpJsonRepresentation resumeKey(String candidate) {
		return CcpOtherConstants.EMPTY_JSON.put(VisEntityResume.Fields.email, candidate);
	}

	/** Deactivates the resume: it goes to the twin, vis_inactive_resume. */
	private static void deactivate(String candidate) {
		VisEntityResume.ENTITY.delete(resumeKey(candidate));
	}

	/** Reactivates the resume: it leaves the twin, back to vis_resume. */
	private static void reactivate(String candidate) {
		CcpEntity twinEntity = VisEntityResume.ENTITY.getTwinEntity();
		twinEntity.delete(resumeKey(candidate));
	}

	/** The two rankings, as a logged-in user reads them (the service receives the e-mail of the session). */
	private static CcpJsonRepresentation rankings() {
		CcpJsonRepresentation session = CcpOtherConstants.EMPTY_JSON.put(VisEntityResume.Fields.email, "rankinguser@jobsnow.com");
		return VisBusinessResumeRankings.INSTANCE.execute(session);
	}

	/** The rankings as the logged-in candidate reads them, with their own place under "mine". */
	private static CcpJsonRepresentation rankingsOf(String candidate) {
		CcpJsonRepresentation session = CcpOtherConstants.EMPTY_JSON.put(VisEntityResume.Fields.email, candidate);
		return VisBusinessResumeRankings.INSTANCE.execute(session);
	}

	/** The place of the candidate in the ranking of views. */
	private static CcpJsonRepresentation viewsPlaceOf(String candidate) {
		CcpJsonRepresentation rankings = rankingsOf(candidate);
		CcpJsonRepresentation mine = rankings.getInnerJson(VisBusinessResumeRankings.Fields.mine);
		return mine.getInnerJson(new CcpFieldName(VisResumeTotalsGroup.views.name()));
	}

	private static boolean linkedinShownOf(String candidate) {
		CcpJsonRepresentation rankings = rankingsOf(candidate);
		CcpJsonRepresentation mine = rankings.getInnerJson(VisBusinessResumeRankings.Fields.mine);
		return mine.getAsBoolean(VisBusinessResumeRankings.Fields.linkedinAllowed);
	}

	@Test
	public void theCandidateSeesTheirPlaceInTheRanking() {
		String candidate = this.newCandidate("rankingplace");
		String linkedin = this.newLinkedin("rankingplace");
		saveResume(candidate, linkedin);
		this.view(linkedin, 1);
		this.view(linkedin, 2);

		CcpJsonRepresentation place = viewsPlaceOf(candidate);
		long position = place.getAsLongNumber(VisBusinessResumeRankings.Fields.position);
		CcpJsonRepresentation row = rankingRowOf(resumeId(candidate));

		assertTrue(place.toString(), position > 0);
		assertEquals(place.toString(), 2L, (long) place.getAsLongNumber(VisBusinessResumeRankings.Fields.total));
		assertEquals(row.toString(), 2L, (long) row.getAsLongNumber(VisBusinessResumeRankings.Fields.total));
	}

	@Test
	public void theCheckboxShowsAndHidesTheLinkedinOfTheCandidateKeepingTheirPlace() {
		String candidate = this.newCandidate("rankingcheckbox");
		String linkedin = this.newLinkedin("rankingcheckbox");
		saveResume(candidate, linkedin);
		this.view(linkedin, 1);
		CcpJsonRepresentation session = CcpOtherConstants.EMPTY_JSON.put(VisEntityResume.Fields.email, candidate);

		assertFalse(linkedinShownOf(candidate));

		VisServiceResume.AllowLinkedinViewing.execute(session);

		assertTrue(VisEntityAllowLinkedinViewing.ENTITY.exists(allowKey(linkedin)));
		assertTrue(linkedinShownOf(candidate));
		assertEquals(1, countOf(linkedin));
		assertEquals(1L, (long) viewsPlaceOf(candidate).getAsLongNumber(VisBusinessResumeRankings.Fields.total));

		VisServiceResume.DisallowLinkedinViewing.execute(session);

		assertFalse(VisEntityAllowLinkedinViewing.ENTITY.exists(allowKey(linkedin)));
		assertFalse(linkedinShownOf(candidate));
		assertEquals(1, countOf(resumeId(candidate)));
		assertEquals(1L, (long) viewsPlaceOf(candidate).getAsLongNumber(VisBusinessResumeRankings.Fields.total));
	}

	@Test
	public void theCheckboxOfACandidateWithoutResumeIsRefusedWith404AndOfAnInactiveOneWith301() {
		String candidate = this.newCandidate("rankingnoresume");
		CcpJsonRepresentation session = CcpOtherConstants.EMPTY_JSON.put(VisEntityResume.Fields.email, candidate);
		try {
			VisServiceResume.AllowLinkedinViewing.execute(session);
			fail("the linkedin of a candidate without resume was shown");
		} catch (CcpErrorFlowDisturb e) {
			assertEquals(e.toString(), CcpProcessStatusDefault.NOT_FOUND, e.status);
		}
		saveResume(candidate, this.newLinkedin("rankingnoresume"));
		deactivate(candidate);
		try {
			VisServiceResume.AllowLinkedinViewing.execute(session);
			fail("the linkedin of an inactive resume was shown");
		} catch (CcpErrorFlowDisturb e) {
			assertEquals(e.toString(), CcpProcessStatusDefault.REDIRECT, e.status);
		}
	}

	/** The row of a key in the ranking of views, or an empty json when the key is not there. */
	private static CcpJsonRepresentation rankingRowOf(String key) {
		CcpJsonRepresentation rankings = rankings();
		List<CcpJsonRepresentation> views = rankings.getAsJsonList(new CcpFieldName(VisResumeTotalsGroup.views.name()));
		for (CcpJsonRepresentation row : views) {
			String rowKey = row.getAsString(VisBusinessResumeRankings.Fields.key);
			if (rowKey.equals(key)) {
				return row;
			}
		}
		return CcpOtherConstants.EMPTY_JSON;
	}

	@Test
	public void theRankingShowsTheActiveResumesFromTheGreatestTotalToTheSmallest() {
		String candidate = this.newCandidate("rankingactive");
		String linkedin = this.newLinkedin("rankingactive");
		saveResume(candidate, linkedin);
		this.view(linkedin, 1);
		this.view(linkedin, 2);

		CcpJsonRepresentation row = rankingRowOf(resumeId(candidate));

		assertEquals(row.toString(), 2L, (long) row.getAsLongNumber(VisBusinessResumeRankings.Fields.total));
		assertFalse(row.toString(), row.getAsBoolean(VisBusinessResumeRankings.Fields.linkedin));

		CcpJsonRepresentation rankings = rankings();
		List<CcpJsonRepresentation> views = rankings.getAsJsonList(new CcpFieldName(VisResumeTotalsGroup.views.name()));
		long previousTotal = Long.MAX_VALUE;
		for (CcpJsonRepresentation viewsRow : views) {
			long total = viewsRow.getAsLongNumber(VisBusinessResumeRankings.Fields.total);
			assertTrue(views.toString(), total <= previousTotal);
			previousTotal = total;
		}
	}

	@Test
	public void theRankingShowsTheAllowedAddressAndLeavesTheInactiveResumeOut() {
		String candidate = this.newCandidate("rankingallowed");
		String linkedin = this.newLinkedin("rankingallowed");
		saveResume(candidate, linkedin);
		allow(linkedin);
		this.view(linkedin, 1);

		CcpJsonRepresentation row = rankingRowOf(linkedin);

		assertEquals(row.toString(), 1L, (long) row.getAsLongNumber(VisBusinessResumeRankings.Fields.total));
		assertTrue(row.toString(), row.getAsBoolean(VisBusinessResumeRankings.Fields.linkedin));

		deactivate(candidate);

		assertTrue(rankingRowOf(linkedin).isEmpty());
	}

	@Test
	public void anInactiveResumeDoesNotCountAndTheReactivationBringsItsCountBack() {
		String candidate = this.newCandidate("totalsinactive");
		String linkedin = this.newLinkedin("totalsinactive");
		saveResume(candidate, linkedin);
		this.view(linkedin, 1);
		this.view(linkedin, 2);

		deactivate(candidate);

		assertEquals(-1, countOf(resumeId(candidate)));

		// the views while the resume is inactive are not counted
		this.view(linkedin, 3);

		assertEquals(-1, countOf(resumeId(candidate)));

		reactivate(candidate);

		assertEquals(2, countOf(resumeId(candidate)));

		this.view(linkedin, 4);

		assertEquals(3, countOf(resumeId(candidate)));
	}

	@Test
	public void savingTheInactiveResumeThroughTheMainEntityBringsItsCountBack() {
		String candidate = this.newCandidate("totalsresaved");
		String linkedin = this.newLinkedin("totalsresaved");
		saveResume(candidate, linkedin);
		this.view(linkedin, 1);
		deactivate(candidate);

		saveResume(candidate, linkedin);

		assertEquals(1, countOf(resumeId(candidate)));
	}

	@Test
	public void anInactiveResumeWithAnAllowedAddressStopsCountingUnderTheAddress() {
		String candidate = this.newCandidate("totalsinactiveallowed");
		String linkedin = this.newLinkedin("totalsinactiveallowed");
		saveResume(candidate, linkedin);
		allow(linkedin);
		this.view(linkedin, 1);
		this.view(linkedin, 2);

		deactivate(candidate);

		assertEquals(-1, countOf(linkedin));
		assertEquals(-1, countOf(resumeId(candidate)));

		this.view(linkedin, 3);
		reactivate(candidate);

		assertEquals(2, countOf(linkedin));
		assertEquals(-1, countOf(resumeId(candidate)));
	}

	@Test
	public void theAddressAllowedWhileTheResumeIsInactiveIsUsedOnTheReactivation() {
		String candidate = this.newCandidate("totalsallowedwhileinactive");
		String linkedin = this.newLinkedin("totalsallowedwhileinactive");
		saveResume(candidate, linkedin);
		this.view(linkedin, 1);
		deactivate(candidate);

		allow(linkedin);

		assertEquals(-1, countOf(linkedin));
		assertEquals(-1, countOf(resumeId(candidate)));

		reactivate(candidate);

		assertEquals(1, countOf(linkedin));
		assertEquals(-1, countOf(resumeId(candidate)));
	}

	@Test
	public void theResumeDeletedEverywhereLeavesTheGroupForGood() {
		String candidate = this.newCandidate("totalsdeleted");
		String linkedin = this.newLinkedin("totalsdeleted");
		saveResume(candidate, linkedin);
		this.view(linkedin, 1);
		this.view(linkedin, 2);

		VisEntityResume.ENTITY.deleteAnyWhere(resumeKey(candidate));

		assertEquals(-1, countOf(resumeId(candidate)));

		// a new resume of the same e-mail starts from zero: nothing of the deleted one was kept aside
		saveResume(candidate, linkedin);

		assertEquals(-1, countOf(resumeId(candidate)));

		this.view(linkedin, 3);

		assertEquals(1, countOf(resumeId(candidate)));
	}

	@Test
	public void theInactiveResumeDeletedEverywhereLeavesTheGroupForGood() {
		String candidate = this.newCandidate("totalsinactivedeleted");
		String linkedin = this.newLinkedin("totalsinactivedeleted");
		saveResume(candidate, linkedin);
		this.view(linkedin, 1);
		deactivate(candidate);

		VisEntityResume.ENTITY.deleteAnyWhere(resumeKey(candidate));
		saveResume(candidate, linkedin);

		assertEquals(-1, countOf(resumeId(candidate)));
	}

	@Test
	public void theAddressStandsForEveryResumeThatUsesIt() {
		String firstCandidate = this.newCandidate("totalsfirst");
		String secondCandidate = this.newCandidate("totalssecond");
		String linkedin = this.newLinkedin("totalsshared");
		saveResume(firstCandidate, linkedin);
		saveResume(secondCandidate, linkedin);
		this.view(linkedin, 1);
		this.view(linkedin, 2);

		// LinkedIn is unique per resume since 2026-12-10: an older address of two active resumes counts under the first
		assertEquals(2, countOf(resumeId(firstCandidate)));
		assertEquals(-1, countOf(resumeId(secondCandidate)));

		allow(linkedin);

		// the two resumes count the same views: the address keeps the count, it does not add them up
		assertEquals(2, countOf(linkedin));
		assertEquals(-1, countOf(resumeId(firstCandidate)));
		assertEquals(-1, countOf(resumeId(secondCandidate)));

		this.view(linkedin, 3);
		VisEntityAllowLinkedinViewing.ENTITY.delete(allowKey(linkedin));

		assertEquals(3, countOf(resumeId(firstCandidate)));
		assertEquals(3, countOf(resumeId(secondCandidate)));
		assertEquals(-1, countOf(linkedin));
	}

	@Test
	public void manyResumesViewedAtTheSameMomentAllCount() throws Exception {
		List<String> linkedinsOfTheResumes = new ArrayList<>();
		List<String> candidatesOfTheResumes = new ArrayList<>();
		for (int resume = 0; resume < SIMULTANEOUS_RESUMES; resume++) {
			String candidate = this.newCandidate("totalsmany" + resume + "x");
			String linkedin = this.newLinkedin("totalsmany" + resume + "x");
			saveResume(candidate, linkedin);
			candidatesOfTheResumes.add(candidate);
			linkedinsOfTheResumes.add(linkedin);
		}
		List<CcpEntity> entities = new ArrayList<>();
		List<CcpJsonRepresentation> views = new ArrayList<>();
		for (String linkedin : linkedinsOfTheResumes) {
			for (int recruiter = 1; recruiter <= 2; recruiter++) {
				entities.add(VisEntityViewedResume.ENTITY);
				views.add(this.newView(linkedin, recruiter));
			}
		}

		atTheSameMoment(entities, views);

		for (String candidate : candidatesOfTheResumes) {
			assertEquals(candidate, 2, countOf(resumeId(candidate)));
		}
	}

	@Test
	public void viewsAtTheSameMomentAsTheAddressIsAllowedAreNeitherLostNorSplit() throws Exception {
		String candidate = this.newCandidate("totalsrace");
		String linkedin = this.newLinkedin("totalsrace");
		saveResume(candidate, linkedin);
		List<CcpEntity> entities = new ArrayList<>();
		List<CcpJsonRepresentation> records = new ArrayList<>();
		for (int recruiter = 1; recruiter <= SIMULTANEOUS_VIEWS; recruiter++) {
			entities.add(VisEntityViewedResume.ENTITY);
			records.add(this.newView(linkedin, recruiter));
		}
		entities.add(VisEntityAllowLinkedinViewing.ENTITY);
		records.add(allowKey(linkedin));

		atTheSameMoment(entities, records);

		assertEquals(SIMULTANEOUS_VIEWS, countOf(linkedin));
		assertEquals(-1, countOf(resumeId(candidate)));
		assertFalse(totals().isEmpty());
	}
}
