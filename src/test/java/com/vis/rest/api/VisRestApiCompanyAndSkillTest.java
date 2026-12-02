package com.vis.rest.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.net.http.HttpResponse;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonFieldName;
import com.ccp.decorators.CcpJsonRepresentation;

/**
 * Proves the two public controllers of the vis that take no session: {@code VisRestApiCompany} (the autocomplete of
 * companies) and {@code VisRestApiSkill} (the skills of a free text and, since 2026-12-02, the
 * comparison of a job posting with the skills of a resume).
 */
public class VisRestApiCompanyAndSkillTest extends VisRestApiTestTemplate {

	enum JsonFieldNames implements CcpJsonFieldName {
		companies, text, skill, resumeSkills, commonSkills, missingSkills,
		SKILLS_JOB_POSTING_COMPARISON {
			public String getValue() {
				return "skills/jobPostingComparison";
			}
		}
	}

	@Test
	public void aCompanyOutOfTheBaseComesBackWithTheTypedSpelling() {
		HttpResponse<String> response = this.sendWithNoSession(Fields.GET, "companies/search/autocomplete/Zyxwv%20Clinica%20Pet");

		this.assertStatus(200, response);
		CcpJsonRepresentation body = this.bodyOf(response);
		List<String> companies = body.getAsStringList(JsonFieldNames.companies);
		assertEquals(Arrays.asList("Zyxwv Clinica Pet"), companies);
	}

	@Test
	public void theSkillsOfATextAreFound() {
		CcpJsonRepresentation text = CcpOtherConstants.EMPTY_JSON.put(JsonFieldNames.text, "Trabalho com java, spring e sql");

		HttpResponse<String> response = this.send(Fields.POST, "skills/fromText", text, "");

		this.assertStatus(200, response);
		CcpJsonRepresentation body = this.bodyOf(response);
		List<CcpJsonRepresentation> skills = body.getAsJsonList(JsonFieldNames.skill);
		List<String> skillNames = skills.stream().map(skill -> skill.getAsString(JsonFieldNames.skill)).toList();
		assertTrue(skillNames.toString(), skillNames.contains("JAVA"));
		assertTrue(skillNames.toString(), skillNames.contains("SQL"));
	}

	@Test
	public void anEmptyTextHasNoSkills() {
		CcpJsonRepresentation text = CcpOtherConstants.EMPTY_JSON.put(JsonFieldNames.text, "");

		HttpResponse<String> response = this.send(Fields.POST, "skills/fromText", text, "");

		this.assertStatus(200, response);
		CcpJsonRepresentation body = this.bodyOf(response);
		assertTrue(body.toString(), body.isEmpty());
	}

	@Test
	public void theTextIsRequired() {
		HttpResponse<String> response = this.send(Fields.POST, "skills/fromText", CcpOtherConstants.EMPTY_JSON, "");

		this.assertStatus(422, response);
	}

	@Test
	public void theJobPostingIsComparedWithTheSkillsOfTheResume() {
		// the screen sends the skills of the resume as it keeps them: lower case, some with the suffix 123
		List<String> resumeSkills = Arrays.asList("java", "sql123", "excel");
		CcpJsonRepresentation comparison = CcpOtherConstants.EMPTY_JSON
				.put(JsonFieldNames.text, "Vaga de desenvolvedor: java, sql e kafka")
				.put(JsonFieldNames.resumeSkills, resumeSkills);

		HttpResponse<String> response = this.send(Fields.POST, JsonFieldNames.SKILLS_JOB_POSTING_COMPARISON.getValue(), comparison, "");

		this.assertStatus(200, response);
		CcpJsonRepresentation body = this.bodyOf(response);
		List<String> commonSkills = body.getAsStringList(JsonFieldNames.commonSkills);
		List<String> missingSkills = body.getAsStringList(JsonFieldNames.missingSkills);
		assertTrue(body.toString(), commonSkills.contains("JAVA"));
		assertTrue(body.toString(), commonSkills.contains("SQL"));
		assertTrue(body.toString(), missingSkills.contains("KAFKA"));
		assertTrue(body.toString(), false == missingSkills.contains("JAVA"));
		assertTrue(body.toString(), false == commonSkills.contains("EXCEL"));
	}

	@Test
	public void aJobPostingWithoutSkillsHasNothingToCompare() {
		CcpJsonRepresentation comparison = CcpOtherConstants.EMPTY_JSON
				.put(JsonFieldNames.text, "")
				.put(JsonFieldNames.resumeSkills, Arrays.asList("java"));

		HttpResponse<String> response = this.send(Fields.POST, JsonFieldNames.SKILLS_JOB_POSTING_COMPARISON.getValue(), comparison, "");

		this.assertStatus(200, response);
		CcpJsonRepresentation body = this.bodyOf(response);
		assertEquals(body.toString(), 0, body.getAsStringList(JsonFieldNames.commonSkills).size());
		assertEquals(body.toString(), 0, body.getAsStringList(JsonFieldNames.missingSkills).size());
	}

	@Test
	public void theComparisonRequiresTheSkillsOfTheResume() {
		CcpJsonRepresentation comparison = CcpOtherConstants.EMPTY_JSON.put(JsonFieldNames.text, "java");

		HttpResponse<String> response = this.send(Fields.POST, JsonFieldNames.SKILLS_JOB_POSTING_COMPARISON.getValue(), comparison, "");

		this.assertStatus(422, response);
	}
}
