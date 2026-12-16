package com.vis.business.job.posting;

import static org.junit.Assert.assertEquals;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonRepresentation;
import com.vis.entities.VisEntityJobPosting;

/**
 * 2026-12-15: the groups of technology a job posting of /salvarVaga is published in follow its seniorities. A job posting
 * with seniorities goes to the groups of any of them; one without them is for every seniority and goes only to the groups
 * of every seniority, so a group of interns and juniors ("Vagas de estágio, JR e Trainee em T.I") gets only the job postings
 * told to be for them.
 */
public class JobPostingsPublishingBySeniorityTest {

	private static final long CHUVA = -1001150558288L;

	private static final long INTERNS_AND_JUNIORS = -1009999999999L;

	private static Map<String, Set<Long>> groupsOfEachSeniority() {
		Map<String, Set<Long>> chatsBySeniority = new LinkedHashMap<>();
		chatsBySeniority.put("estag", Set.of(CHUVA, INTERNS_AND_JUNIORS));
		chatsBySeniority.put("junior", Set.of(CHUVA, INTERNS_AND_JUNIORS));
		chatsBySeniority.put("pleno", Set.of(CHUVA));
		chatsBySeniority.put("senior", Set.of(CHUVA));
		chatsBySeniority.put("especialista", Set.of(CHUVA));
		chatsBySeniority.put("unknown", Set.of(CHUVA));
		return chatsBySeniority;
	}

	private static Set<Long> groupsOf(List<String> seniorities) {
		CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPosting.Fields.description, "x");
		CcpJsonRepresentation withTheSeniorities = seniorities.isEmpty() ? jobPosting : jobPosting.put(VisEntityJobPosting.Fields.seniority, seniorities);
		Set<Long> chats = VisJobPostingsPublishing.getChatsOfTheJobPosting(withTheSeniorities, groupsOfEachSeniority());
		return chats;
	}

	@Test
	public void aJobPostingForEverySeniorityGoesOnlyToTheGroupsOfEverySeniority() {
		assertEquals(Set.of(CHUVA), groupsOf(List.of()));
	}

	@Test
	public void aJobPostingForInternsOrJuniorsGoesAlsoToTheirGroup() {
		assertEquals(Set.of(CHUVA, INTERNS_AND_JUNIORS), groupsOf(List.of("junior")));
		assertEquals(Set.of(CHUVA, INTERNS_AND_JUNIORS), groupsOf(List.of("estag", "junior")));
	}

	@Test
	public void aJobPostingAboveJuniorStaysOutOfTheGroupOfInternsAndJuniors() {
		assertEquals(Set.of(CHUVA), groupsOf(List.of("pleno", "senior")));
	}
}
