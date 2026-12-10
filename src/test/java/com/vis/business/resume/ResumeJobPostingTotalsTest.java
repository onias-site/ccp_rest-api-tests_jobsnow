package com.vis.business.resume;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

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

import com.ccp.business.CcpBusiness;
import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpFieldName;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.especifications.db.utils.entity.CcpEntity;
import com.ccp.decorators.CcpStringDecorator;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.especifications.db.utils.entity.decorators.annotations.operations.CcpAfterInsertFromMainEntity;
import com.ccp.hash.CcpHashAlgorithm;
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
import com.vis.business.job.posting.VisBusinessCountTheJobPostingInTheResumeTotals;
import com.vis.entities.VisEntityAllowLinkedinViewing;
import com.vis.entities.VisEntityJobPosting;
import com.vis.entities.VisEntityResume;

/**
 * Proves the single group of the job postings of each resume ({@code jn_grouper}, parent
 * {@code vis_virtual_resume_job_posting_totals}): every job posting inserted counts once for each resume it found, under
 * the id of the resume in {@code vis_resume}, or under its LinkedIn address while it is in
 * {@code vis_allow_linkedin_viewing} (the resumes of the same address count once); the insert and the delete of the
 * address replace the keys in this group and in the group of the views; and job postings counted at the same moment, and
 * at the same moment as the address goes in, all count, under a single key.
 * <p>
 * The group is shared by every resume of the local database: each test takes out only the keys it created.
 */
public class ResumeJobPostingTotalsTest {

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

	/** How many job postings are counted at the same moment. */
	private static final int SIMULTANEOUS_JOB_POSTINGS = 10;

	private final long run = System.currentTimeMillis();

	private final List<String> candidates = new ArrayList<>();

	private final List<String> linkedins = new ArrayList<>();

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
		// the groups are shared by every resume: only the keys of this test leave them
		CcpJsonRepresentation deltas = CcpOtherConstants.EMPTY_JSON;
		for (String key : keys) {
			deltas = deltas.put(new CcpFieldName(key), -1_000_000);
		}
		for (VisResumeTotalsGroup group : VisResumeTotalsGroup.values()) {
			Map<String, CcpJsonRepresentation> deltasByParentId = new LinkedHashMap<>();
			deltasByParentId.put(group.getParentId(VisResumeTotalsGroup.getCurrentMonth()), deltas);
			JnGroupers.addToCounters(JnGroupers.getGrouper(false), group.getParentName(), group.getChildName(), deltasByParentId, group.getParents(VisResumeTotalsGroup.getCurrentMonth()));
		}
	}

	/** The counter of a key in a group, or -1 when the key is not there. */
	private static int countOf(VisResumeTotalsGroup group, String key) {
		CcpJsonRepresentation totals = JnGroupers.getCounters(group.getParentName(), group.getChildName(), group.getParentId(VisResumeTotalsGroup.getCurrentMonth()));
		CcpFieldName field = new CcpFieldName(key);
		boolean absent = false == totals.containsAllFields(field);
		if (absent) {
			return -1;
		}
		return totals.getAsIntegerNumber(field);
	}

	private static int jobPostingsOf(String key) {
		return countOf(VisResumeTotalsGroup.jobPostings, key);
	}

	private static String sha1(String text) {
		return new CcpStringDecorator(text).hash().asString(CcpHashAlgorithm.SHA1);
	}

	private static String resumeId(String candidate) {
		return VisResumeTotals.getResumeId(sha1(candidate));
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
		CcpJsonRepresentation skill = new CcpJsonRepresentation("{\"skill\":\"JAVA\",\"word\":\"JAVA\",\"type\":\"skillsFromResume\",\"category\":\"skillsFromText\",\"parent\":[]}");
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
				.put(VisEntityResume.Fields.skill, Arrays.asList(skill))
				.put(VisEntityResume.Fields.spokenLanguage, Arrays.asList(english));
		VisEntityResume.ENTITY.save(resume);
	}

	/** The inserted job posting as its after-insert receives it: only the hashes of the e-mails of the resumes found matter. */
	private static CcpJsonRepresentation jobPostingThatFound(String... candidates) {
		List<String> hashedEmails = new ArrayList<>();
		for (String candidate : candidates) {
			hashedEmails.add(sha1(candidate));
		}
		return CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPosting.Fields.resumeIds, hashedEmails);
	}

	private static void countTheJobPosting(String... candidates) {
		VisBusinessCountTheJobPostingInTheResumeTotals.INSTANCE.execute(jobPostingThatFound(candidates));
	}

	private static CcpJsonRepresentation allowKey(String linkedin) {
		return CcpOtherConstants.EMPTY_JSON.put(VisEntityAllowLinkedinViewing.Fields.linkedinAddress, linkedin);
	}

	private static void allow(String linkedin) {
		VisEntityAllowLinkedinViewing.ENTITY.save(allowKey(linkedin));
	}

	@Test
	public void theJobPostingIsCountedOnlyWhenInserted() {
		CcpAfterInsertFromMainEntity afterInsert = VisEntityJobPosting.class.getAnnotation(CcpAfterInsertFromMainEntity.class);
		List<Class<?>> businesses = Arrays.asList(afterInsert.execute());

		assertTrue(businesses.contains(VisBusinessCountTheJobPostingInTheResumeTotals.class));
	}

	@Test
	public void eachJobPostingCountsOnceForEachResumeItFoundUnderItsId() {
		String first = this.newCandidate("vagastotaisum");
		String second = this.newCandidate("vagastotaisdois");
		saveResume(first, this.newLinkedin("vagastotaisum"));
		saveResume(second, this.newLinkedin("vagastotaisdois"));

		countTheJobPosting(first, second);
		countTheJobPosting(first);

		assertEquals(2, jobPostingsOf(resumeId(first)));
		assertEquals(1, jobPostingsOf(resumeId(second)));
	}

	@Test
	public void aJobPostingWithoutResumesCountsNothing() {
		String candidate = this.newCandidate("vagastotaisnada");
		saveResume(candidate, this.newLinkedin("vagastotaisnada"));
		countTheJobPosting(candidate);

		VisBusinessCountTheJobPostingInTheResumeTotals.INSTANCE.execute(CcpOtherConstants.EMPTY_JSON);

		assertEquals(1, jobPostingsOf(resumeId(candidate)));
	}

	@Test
	public void aResumeThatDoesNotExistIsNotCounted() {
		String candidate = this.newCandidate("vagastotaisinexistente");

		countTheJobPosting(candidate);

		assertEquals(-1, jobPostingsOf(resumeId(candidate)));
	}

	@Test
	public void anInactiveResumeIsNotCountedAndTheReactivationBringsItsCountBack() {
		String candidate = this.newCandidate("vagastotaisinativo");
		saveResume(candidate, this.newLinkedin("vagastotaisinativo"));
		countTheJobPosting(candidate);
		CcpJsonRepresentation resumeKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityResume.Fields.email, candidate);

		VisEntityResume.ENTITY.delete(resumeKey);

		assertEquals(-1, jobPostingsOf(resumeId(candidate)));

		countTheJobPosting(candidate);

		assertEquals(-1, jobPostingsOf(resumeId(candidate)));

		CcpEntity twinEntity = VisEntityResume.ENTITY.getTwinEntity();
		twinEntity.delete(resumeKey);

		assertEquals(1, jobPostingsOf(resumeId(candidate)));
	}

	@Test
	public void allowingTheLinkedinPutsTheAddressInPlaceOfTheResumeInBothGroups() {
		String candidate = this.newCandidate("vagastotaisliberado");
		String linkedin = this.newLinkedin("vagastotaisliberado");
		saveResume(candidate, linkedin);
		countTheJobPosting(candidate);
		countTheJobPosting(candidate);

		allow(linkedin);

		assertEquals(2, jobPostingsOf(linkedin));
		assertEquals(-1, jobPostingsOf(resumeId(candidate)));
		assertEquals(0, countOf(VisResumeTotalsGroup.views, linkedin));

		countTheJobPosting(candidate);

		assertEquals(3, jobPostingsOf(linkedin));
		assertEquals(-1, jobPostingsOf(resumeId(candidate)));
	}

	@Test
	public void deletingTheAllowedAddressPutsTheResumeBackWithTheCount() {
		String candidate = this.newCandidate("vagastotaisvolta");
		String linkedin = this.newLinkedin("vagastotaisvolta");
		saveResume(candidate, linkedin);
		allow(linkedin);
		countTheJobPosting(candidate);
		countTheJobPosting(candidate);

		VisEntityAllowLinkedinViewing.ENTITY.delete(allowKey(linkedin));

		assertEquals(2, jobPostingsOf(resumeId(candidate)));
		assertEquals(-1, jobPostingsOf(linkedin));
		assertEquals(-1, countOf(VisResumeTotalsGroup.views, linkedin));

		countTheJobPosting(candidate);

		assertEquals(3, jobPostingsOf(resumeId(candidate)));
	}

	@Test
	public void theResumesOfTheSameAllowedAddressCountOnceUnderIt() {
		String first = this.newCandidate("vagastotaismesmo1x");
		String second = this.newCandidate("vagastotaismesmo2x");
		String linkedin = this.newLinkedin("vagastotaismesmo");
		saveResume(first, linkedin);
		saveResume(second, linkedin);

		countTheJobPosting(first, second);

		assertEquals(1, jobPostingsOf(resumeId(first)));
		assertEquals(1, jobPostingsOf(resumeId(second)));

		allow(linkedin);
		countTheJobPosting(first, second);

		assertEquals(2, jobPostingsOf(linkedin));
		assertEquals(-1, jobPostingsOf(resumeId(first)));
		assertEquals(-1, jobPostingsOf(resumeId(second)));
	}

	@Test
	public void jobPostingsAtTheSameMomentAsTheAddressIsAllowedAreNeitherLostNorSplit() throws Exception {
		String candidate = this.newCandidate("vagastotaiscorrida");
		String linkedin = this.newLinkedin("vagastotaiscorrida");
		saveResume(candidate, linkedin);
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(SIMULTANEOUS_JOB_POSTINGS + 1);
		List<Future<?>> runs = new ArrayList<>();
		for (int jobPosting = 0; jobPosting < SIMULTANEOUS_JOB_POSTINGS; jobPosting++) {
			Callable<CcpJsonRepresentation> counting = new ExecuteAfterTheStart(start, VisBusinessCountTheJobPostingInTheResumeTotals.INSTANCE, jobPostingThatFound(candidate));
			runs.add(executor.submit(counting));
		}
		// the address enters vis_allow_linkedin_viewing (its after save puts it in the group) at the same moment
		Callable<Boolean> allowing = new SaveAfterTheStart(start, VisEntityAllowLinkedinViewing.ENTITY, allowKey(linkedin));
		runs.add(executor.submit(allowing));
		start.countDown();
		for (Future<?> running : runs) {
			running.get();
		}
		executor.shutdown();

		// every counting and every replacement leaves a single key of the resume, so nothing is lost nor split
		int underTheAddress = jobPostingsOf(linkedin);
		int underTheId = jobPostingsOf(resumeId(candidate));
		assertTrue(underTheAddress + " / " + underTheId, underTheAddress == -1 || underTheId == -1);
		assertEquals(SIMULTANEOUS_JOB_POSTINGS, Math.max(underTheAddress, underTheId));

		// the next counting reads the address allowed and counts under it, taking the counter of the id over
		VisBusinessCountTheJobPostingInTheResumeTotals.INSTANCE.execute(jobPostingThatFound(candidate));

		assertEquals(SIMULTANEOUS_JOB_POSTINGS + 1, jobPostingsOf(linkedin));
		assertEquals(-1, jobPostingsOf(resumeId(candidate)));
	}
}
