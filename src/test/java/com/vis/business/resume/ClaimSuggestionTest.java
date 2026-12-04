package com.vis.business.resume;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.After;
import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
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
import com.vis.entities.VisEntityResume;

/**
 * The suggestion of the CLT and PJ claims of a resume (since 2026-12-03): the average claims of the profiles similar to
 * it, searched with the skills (or the most of them some resume has), the seniority and the ddds, leaving out the ddds and
 * then the seniority until each claim has an average. The resumes of the tests have a skill of their own, that no other
 * resume has.
 */
public class ClaimSuggestionTest {

	static {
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
				CcpLocalInstances.instantMessenger,
				CcpLocalInstances.email
		);
	}

	private final long run = System.currentTimeMillis();

	/** The skill only the resumes of the test have. */
	private final String skill = "PRETENSAOTESTE" + this.run;

	private final List<String> owners = new ArrayList<>();

	@After
	public void deleteTheResumes() {
		for (String owner : this.owners) {
			VisEntityResume.ENTITY.deleteAnyWhere(CcpOtherConstants.EMPTY_JSON.put(VisEntityResume.Fields.email, owner));
		}
	}

	/** Every filter holds: the claims of the senior of the same ddd. */
	@Test
	public void theSameSkillsSeniorityAndDddGiveTheirAverage() {
		this.saveTheResumes();

		CcpJsonRepresentation suggestion = this.suggest(Arrays.asList(this.skill), Arrays.asList(21), 6);

		assertEquals(10_000L, (long) suggestion.getAsLongNumber(VisBusinessSuggestTheClaims.Fields.cltSuggestion));
		assertEquals(15_000L, (long) suggestion.getAsLongNumber(VisBusinessSuggestTheClaims.Fields.pjSuggestion));
		assertEquals(Arrays.asList("skill", "seniority", "ddd"), suggestion.getAsStringList(VisBusinessSuggestTheClaims.Fields.cltFilters));
		assertEquals(1, (int) suggestion.getAsIntegerNumber(VisBusinessSuggestTheClaims.Fields.cltResumes));
	}

	/** No similar profile in the ddd: the ddds are left out first, the seniority stays. */
	@Test
	public void theDddsAreLeftOutFirst() {
		this.saveTheResumes();

		CcpJsonRepresentation suggestion = this.suggest(Arrays.asList(this.skill), Arrays.asList(31), 6);

		assertEquals(10_000L, (long) suggestion.getAsLongNumber(VisBusinessSuggestTheClaims.Fields.cltSuggestion));
		assertEquals(Arrays.asList("skill", "seniority"), suggestion.getAsStringList(VisBusinessSuggestTheClaims.Fields.cltFilters));
	}

	/** No similar profile of the seniority: the seniority is left out and the ddd comes back. */
	@Test
	public void theSeniorityIsLeftOutWhenNoProfileOfItHasTheSkills() {
		this.saveTheResumes();

		CcpJsonRepresentation suggestion = this.suggest(Arrays.asList(this.skill), Arrays.asList(11), 30);

		assertEquals(4_000L, (long) suggestion.getAsLongNumber(VisBusinessSuggestTheClaims.Fields.cltSuggestion));
		assertEquals(Arrays.asList("skill", "ddd"), suggestion.getAsStringList(VisBusinessSuggestTheClaims.Fields.cltFilters));
		// the junior of ddd 11 has no PJ claim: the PJ suggestion goes on to the skills alone
		assertEquals(15_000L, (long) suggestion.getAsLongNumber(VisBusinessSuggestTheClaims.Fields.pjSuggestion));
		assertEquals(Arrays.asList("skill"), suggestion.getAsStringList(VisBusinessSuggestTheClaims.Fields.pjFilters));
	}

	/** Neither the seniority nor the ddd: the skills alone, the average of every resume that has them. */
	@Test
	public void theSkillsAloneAreTheLastSearch() {
		this.saveTheResumes();

		CcpJsonRepresentation suggestion = this.suggest(Arrays.asList(this.skill), Arrays.asList(31), 30);

		assertEquals(7_000L, (long) suggestion.getAsLongNumber(VisBusinessSuggestTheClaims.Fields.cltSuggestion));
		assertEquals(Arrays.asList("skill"), suggestion.getAsStringList(VisBusinessSuggestTheClaims.Fields.cltFilters));
		// the CLT average has the 2 resumes, the PJ one only the senior, the only one that informed it
		assertEquals(2, (int) suggestion.getAsIntegerNumber(VisBusinessSuggestTheClaims.Fields.cltResumes));
		assertEquals(1, (int) suggestion.getAsIntegerNumber(VisBusinessSuggestTheClaims.Fields.pjResumes));
	}

	/**
	 * The resume of the candidate does not count in its own suggestion: the senior, asking with its own profile, gets the
	 * claim of the junior, the only other resume with the skill, and no PJ suggestion, which only the senior informed.
	 */
	@Test
	public void theOwnResumeIsLeftOutOfTheAverages() {
		this.saveTheResumes();

		CcpJsonRepresentation suggestion = this.suggest(this.ownerOf("senior"), Arrays.asList(this.skill), Arrays.asList(21), 6);

		assertEquals(4_000L, (long) suggestion.getAsLongNumber(VisBusinessSuggestTheClaims.Fields.cltSuggestion));
		assertEquals(1, (int) suggestion.getAsIntegerNumber(VisBusinessSuggestTheClaims.Fields.cltResumes));
		assertEquals(Arrays.asList("skill"), suggestion.getAsStringList(VisBusinessSuggestTheClaims.Fields.cltFilters));
		assertFalse(suggestion.toString(), suggestion.containsAllFields(VisBusinessSuggestTheClaims.Fields.pjSuggestion));
	}

	/**
	 * A resume with more skills than any other (here 150, all its own; in production, 135, on 2026-12-04): its own resume
	 * no longer makes the set of the most covered skills the whole resume (which answered 422, more than the 100 skills
	 * the search accepted, or nothing, since no other resume had them all); the set is the skill the others have.
	 */
	@Test
	public void theOwnSkillsDoNotMakeTheSetOfTheMostCoveredSkills() {
		this.saveTheResumes();
		List<String> ownSkills = new ArrayList<>();
		ownSkills.add(this.skill);
		for (int index = 1; index < 150; index++) {
			ownSkills.add("SOMENTEDONO" + index + "X" + this.run);
		}
		this.saveResume("dono", 21, 6, 20_000, 0, ownSkills);
		ElasticsearchLocal.refresh("jn_grouper");

		CcpJsonRepresentation suggestion = this.suggest(this.ownerOf("dono"), ownSkills, Arrays.asList(21), 6);

		assertEquals(10_000L, (long) suggestion.getAsLongNumber(VisBusinessSuggestTheClaims.Fields.cltSuggestion));
		assertEquals(1, (int) suggestion.getAsIntegerNumber(VisBusinessSuggestTheClaims.Fields.cltResumes));
		assertEquals(15_000L, (long) suggestion.getAsLongNumber(VisBusinessSuggestTheClaims.Fields.pjSuggestion));
	}

	private String ownerOf(String who) {
		String owner = "pretensao." + who + this.run + "@teste.com";
		return owner;
	}

	/** A skill no resume has is left out: the suggestion keeps the most of the skills some resume has. */
	@Test
	public void theSkillsNoResumeHasAreLeftOut() {
		this.saveTheResumes();

		CcpJsonRepresentation suggestion = this.suggest(Arrays.asList(this.skill, "NINGUEMTEM" + this.run), Arrays.asList(21), 6);

		assertEquals(10_000L, (long) suggestion.getAsLongNumber(VisBusinessSuggestTheClaims.Fields.cltSuggestion));
	}

	/** Skills that no resume has give no suggestion. */
	@Test
	public void skillsNoResumeHasGiveNoSuggestion() {
		CcpJsonRepresentation suggestion = this.suggest(Arrays.asList("NINGUEMTEM" + this.run), Arrays.asList(21), 6);

		assertFalse(suggestion.toString(), suggestion.containsAllFields(VisBusinessSuggestTheClaims.Fields.cltSuggestion));
		assertFalse(suggestion.toString(), suggestion.containsAllFields(VisBusinessSuggestTheClaims.Fields.pjSuggestion));
	}

	/** The seniority of the years of experience, by the ranges of VisSeniorityType. */
	@Test
	public void theSeniorityComesFromTheYearsOfExperience() {
		CcpJsonRepresentation input = CcpOtherConstants.EMPTY_JSON.put(VisBusinessSuggestTheClaims.Fields.experience, 6);
		CcpJsonRepresentation profile = VisBusinessSuggestTheClaims.getSimilarProfile(input);
		assertEquals("senior", profile.getAsString(VisBusinessSuggestTheClaims.Fields.seniority));
		CcpJsonRepresentation withoutExperience = VisBusinessSuggestTheClaims.getSimilarProfile(CcpOtherConstants.EMPTY_JSON);
		assertTrue(false == withoutExperience.containsAllFields(VisBusinessSuggestTheClaims.Fields.seniority));
	}

	private CcpJsonRepresentation suggest(List<String> skills, List<Integer> ddds, int years) {
		CcpJsonRepresentation suggestion = this.suggest("outro" + this.run + "@teste.com", skills, ddds, years);
		return suggestion;
	}

	private CcpJsonRepresentation suggest(String email, List<String> skills, List<Integer> ddds, int years) {
		CcpJsonRepresentation input = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessSuggestTheClaims.Fields.email, email)
				.put(VisBusinessSuggestTheClaims.Fields.resumeType, 1)
				.put(VisBusinessSuggestTheClaims.Fields.ddd, ddds)
				.put(VisBusinessSuggestTheClaims.Fields.experience, years)
				.put(VisBusinessSuggestTheClaims.Fields.skill, skills);
		CcpJsonRepresentation suggestion = VisBusinessSuggestTheClaims.INSTANCE.execute(input);
		return suggestion;
	}

	/** A senior of ddd 21 (CLT 10,000 and PJ 15,000) and a junior of ddd 11 (CLT 4,000 only), both with the skill of the test. */
	private void saveTheResumes() {
		this.saveResume("senior", 21, 6, 10_000, 15_000);
		this.saveResume("junior", 11, 2, 4_000, 0);
		// the search reads the groups of jn_grouper by a query, which sees a write up to a second later
		ElasticsearchLocal.refresh("jn_grouper");
	}

	private void saveResume(String who, int ddd, int years, int clt, int pj) {
		this.saveResume(who, ddd, years, clt, pj, Arrays.asList(this.skill));
	}

	private void saveResume(String who, int ddd, int years, int clt, int pj, List<String> skillNames) {
		String owner = this.ownerOf(who);
		List<CcpJsonRepresentation> skills = new ArrayList<>();
		for (String skillName : skillNames) {
			String skillJson = "{\"skill\":\"" + skillName + "\",\"word\":\"" + skillName + "\",\"type\":\"skillsFromResume\",\"category\":\"skillsFromText\",\"parent\":[]}";
			skills.add(new CcpJsonRepresentation(skillJson));
		}
		CcpJsonRepresentation resumeWithoutPj = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityResume.Fields.email, owner)
				.put(VisEntityResume.Fields.ddd, Arrays.asList(ddd))
				.put(VisEntityResume.Fields.desiredJob, "Analista pretensao " + this.run)
				.put(VisEntityResume.Fields.disponibility, 5)
				.put(VisEntityResume.Fields.experience, years)
				.put(VisEntityResume.Fields.linkedinAddress, "https://www.linkedin.com/in/pretensao-" + who + "-" + this.run)
				.put(VisEntityResume.Fields.resumeType, 1)
				.put(VisEntityResume.Fields.temporallyJobTime, 0)
				.put(VisEntityResume.Fields.clt, clt)
				.put(VisEntityResume.Fields.skill, skills)
				.put(VisEntityResume.Fields.spokenLanguage, Arrays.asList(new CcpJsonRepresentation("{\"name\":\"Inglês\",\"level\":2,\"id\":0}")));
		CcpJsonRepresentation resume = pj > 0 ? resumeWithoutPj.put(VisEntityResume.Fields.pj, pj) : resumeWithoutPj;
		VisEntityResume.ENTITY.save(resume);
		this.owners.add(owner);
	}
}
