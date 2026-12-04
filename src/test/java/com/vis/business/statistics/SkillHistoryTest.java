package com.vis.business.statistics;

import static org.junit.Assert.assertEquals;

import java.util.List;

import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.especifications.db.bulk.CcpBulkItem;
import com.ccp.implementations.json.gson.CcpGsonJsonHandler;
import com.jn.entities.JnEntityGrouper;
import com.vis.business.telegram.VisStatisSkillHistoryGroup;
import com.vis.entities.VisEntityStatisSkillLineChart;

/**
 * The whole history of the skills: the group of {@code vis_statis_skill_history} sums the points of the line charts of
 * each skill, whatever their month, region and seniority, the most frequent skill first; a second group of the same parent
 * keeps the same totals as the counters of the chart of the screen Curiosities.
 */
public class SkillHistoryTest {

	static {
		CcpDependencyInjection.loadAllDependencies(CcpGsonJsonHandler.INSTANCE);
	}

	/** The parent id that the script 161 calculates for {"source": "telegram"}. */
	private static final String TELEGRAM_PARENT_ID = "22368285a4cba5c286615b799a814b3ee7dae0a4";

	/** The id of the group of the counters that the script 161 calculates. */
	private static final String TELEGRAM_COUNTERS_GROUP_ID = "294598b45ea0309e9a30bb41e1bc942e4cab9914";

	/** The id of the group that the script 161 calculates. */
	private static final String TELEGRAM_GROUP_ID = "-6abb5395999fadbf17ee1b29f879b277e9238125";

	private static CcpJsonRepresentation point(String skill, String ddd, String seniority, String yearMonth, int total) {
		return CcpOtherConstants.EMPTY_JSON
				.put(VisEntityStatisSkillLineChart.Fields.ddd, Integer.valueOf(ddd))
				.put(VisEntityStatisSkillLineChart.Fields.seniority, seniority)
				.put(VisEntityStatisSkillLineChart.Fields.skill, skill)
				.put(VisEntityStatisSkillLineChart.Fields.yearMonth, yearMonth)
				.put(VisEntityStatisSkillLineChart.Fields.total, total);
	}

	@Test
	public void theSkillsAreSummedOverMonthsRegionsAndSenioritiesTheMostFrequentFirst() {
		List<CcpJsonRepresentation> points = List.of(
				point("JAVA", "11", "pleno", "202611", 3),
				point("JAVA", "21", "senior", "202509", 2),
				point("PYTHON", "10", "unknown", "202611", 7),
				point("SQL", "11", "pleno", "202610", 5),
				point("AWS", "11", "junior", "202608", 5));
		VisStatisSkillHistoryGroup group = new VisStatisSkillHistoryGroup(points);
		List<CcpBulkItem> items = group.getItems();

		assertEquals(4, group.getSkillsCount());
		assertEquals(2, items.size());
		CcpJsonRepresentation written = items.get(0).json;
		assertEquals("vis_statis_skill_history", written.getAsString(JnEntityGrouper.Fields.parentName));
		assertEquals("vis_statis_skill_line_chart", written.getAsString(JnEntityGrouper.Fields.childName));
		List<String> children = written.getAsStringList(JnEntityGrouper.Fields.child);
		assertEquals(List.of(
				"{\"skill\":\"PYTHON\",\"total\":7.0}",
				"{\"skill\":\"AWS\",\"total\":5.0}",
				"{\"skill\":\"JAVA\",\"total\":5.0}",
				"{\"skill\":\"SQL\",\"total\":5.0}"), children);

		CcpJsonRepresentation counters = items.get(1).json;
		assertEquals("vis_statis_skill_history", counters.getAsString(JnEntityGrouper.Fields.parentName));
		assertEquals("vis_telegram_position", counters.getAsString(JnEntityGrouper.Fields.childName));
		assertEquals(List.of("{\"AWS\":5.0,\"JAVA\":5.0,\"PYTHON\":7.0,\"SQL\":5.0}"), counters.getAsStringList(JnEntityGrouper.Fields.child));
	}

	/** The ids are the ones the script 161 calculates: the group written by it is the one the load rewrites. */
	@Test
	public void theIdsAreTheOnesOfTheScriptOfProduction() {
		List<CcpBulkItem> items = new VisStatisSkillHistoryGroup(List.of(point("JAVA", "11", "pleno", "202611", 1))).getItems();

		assertEquals(TELEGRAM_PARENT_ID, items.get(0).json.getAsString(JnEntityGrouper.Fields.parentId));
		assertEquals(TELEGRAM_GROUP_ID, items.get(0).id);
		assertEquals(TELEGRAM_COUNTERS_GROUP_ID, items.get(1).id);
	}
}
