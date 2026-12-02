package com.vis.business.statistics;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.especifications.db.bulk.CcpBulkItem;
import com.ccp.implementations.db.bulk.elasticsearch.CcpElasticSerchDbBulk;
import com.ccp.implementations.db.crud.elasticsearch.CcpElasticSearchCrud;
import com.ccp.implementations.db.query.elasticsearch.CcpElasticSearchQueryExecutor;
import com.ccp.implementations.db.utils.elasticsearch.CcpElasticSearchDbRequest;
import com.ccp.implementations.http.apache.mime.CcpApacheMimeHttp;
import com.ccp.implementations.json.gson.CcpGsonJsonHandler;
import com.ccp.local.testings.implementations.CcpLocalInstances;
import com.ccp.local.testings.implementations.cache.CcpLocalCacheInstances;
import com.jn.db.bulk.JnExecuteBulkOperation;
import com.jn.entities.JnEntityGrouper;
import com.jn.utils.JnDeleteKeysFromCache;
import com.vis.business.telegram.VisStatisSkillAllRegionsGroups;
import com.vis.entities.VisEntityStatisSkillLineChart;
import com.vis.services.VisServiceSkillStatistics;

/**
 * The months of a skill in every region and seniority: the group of {@code vis_statis_skill_all_regions} sums the points
 * of the line charts of the skill in each month, whatever their region and seniority, and the service reads it by id.
 */
public class SkillMonthsInAllRegionsTest {

	static {
		CcpDependencyInjection.loadAllDependencies(
				CcpLocalInstances.syncMensageriaListener,
				CcpElasticSearchQueryExecutor.INSTANCE,
				CcpElasticSearchDbRequest.INSTANCE,
				CcpLocalCacheInstances.mock,
				CcpElasticSerchDbBulk.INSTANCE,
				CcpElasticSearchCrud.INSTANCE,
				CcpGsonJsonHandler.INSTANCE,
				CcpApacheMimeHttp.INSTANCE);
	}

	/** The parent id that the script 146 calculates for JAVA. */
	private static final String JAVA_PARENT_ID = "4f1cef8d900db702b7759ef360430fd6151362a1";

	/** The id of the group that the script 146 calculates for JAVA. */
	private static final String JAVA_GROUP_ID = "18237213a7d59b8118e07339bc77841a7967e63c";

	/** A skill no load would find, so the test owns its group. */
	private static final String SKILL = "SKILLOFTHETESTOFALLREGIONS123";

	private static CcpJsonRepresentation point(String ddd, String seniority, String yearMonth, int total) {
		return CcpOtherConstants.EMPTY_JSON
				.put(VisEntityStatisSkillLineChart.Fields.ddd, Integer.valueOf(ddd))
				.put(VisEntityStatisSkillLineChart.Fields.seniority, seniority)
				.put(VisEntityStatisSkillLineChart.Fields.skill, SKILL)
				.put(VisEntityStatisSkillLineChart.Fields.yearMonth, yearMonth)
				.put(VisEntityStatisSkillLineChart.Fields.total, total);
	}

	private static List<CcpJsonRepresentation> points() {
		return List.of(
				point("11", "pleno", "202611", 3),
				point("10", "senior", "202611", 2),
				point("21", "unknown", "202509", 4));
	}

	@Test
	public void theMonthsAreSummedOverRegionsAndSenioritiesInOrder() {
		VisStatisSkillAllRegionsGroups groups = new VisStatisSkillAllRegionsGroups(points());
		List<CcpBulkItem> items = groups.getItems();

		assertEquals(1, groups.getSkillsCount());
		assertEquals(1, items.size());
		CcpJsonRepresentation group = items.get(0).json;
		assertEquals("vis_statis_skill_all_regions", group.getAsString(JnEntityGrouper.Fields.parentName));
		assertEquals("vis_statis_skill_line_chart", group.getAsString(JnEntityGrouper.Fields.childName));
		List<String> children = group.getAsStringList(JnEntityGrouper.Fields.child);
		assertEquals(List.of("{\"month\":9.0,\"total\":4.0,\"year\":2025.0}", "{\"month\":11.0,\"total\":5.0,\"year\":2026.0}"), children);
	}

	/** The ids are the ones the script 146 calculates: a group written by it is read here, and vice versa. */
	@Test
	public void theIdsAreTheOnesOfTheScriptOfProduction() {
		CcpJsonRepresentation javaPoint = point("11", "pleno", "202611", 1).put(VisEntityStatisSkillLineChart.Fields.skill, "JAVA");
		List<CcpBulkItem> items = new VisStatisSkillAllRegionsGroups(List.of(javaPoint)).getItems();

		// ccp_id({"skill": "JAVA"}) and ccp_id of the group key, as python 146 computes them
		assertEquals(JAVA_PARENT_ID, items.get(0).json.getAsString(JnEntityGrouper.Fields.parentId));
		assertEquals(JAVA_GROUP_ID, items.get(0).id);
	}

	@Test
	public void theServiceReadsTheGroupByIdInAnyCase() {
		List<CcpBulkItem> items = new VisStatisSkillAllRegionsGroups(points()).getItems();
		JnExecuteBulkOperation.INSTANCE.executeBulk(items, JnDeleteKeysFromCache.INSTANCE);

		CcpJsonRepresentation input = CcpOtherConstants.EMPTY_JSON.put(VisBusinessMonthsOfTheSkillInAllRegions.Fields.skill, SKILL.toLowerCase());
		var response = new CcpJsonRepresentation(VisServiceSkillStatistics.GetMonthsOfTheSkillInAllRegions.execute(input.content));

		assertEquals(SKILL, response.getAsString(VisBusinessMonthsOfTheSkillInAllRegions.Fields.skill));
		assertEquals(2, response.getAsStringList(VisBusinessMonthsOfTheSkillInAllRegions.Fields.months).size());
	}

	@Test
	public void aSkillWithNoPositionHasNoMonth() {
		CcpJsonRepresentation input = CcpOtherConstants.EMPTY_JSON.put(VisBusinessMonthsOfTheSkillInAllRegions.Fields.skill, "NOSKILLWITHTHISNAME123");
		var response = new CcpJsonRepresentation(VisServiceSkillStatistics.GetMonthsOfTheSkillInAllRegions.execute(input.content));

		assertTrue(response.getAsStringList(VisBusinessMonthsOfTheSkillInAllRegions.Fields.months).isEmpty());
	}

	@Test
	public void theDictionaryGivesEverySkillInOrder() {
		var response = new CcpJsonRepresentation(VisServiceSkillStatistics.GetSkillsOfTheDictionary.execute(CcpOtherConstants.EMPTY_JSON.content));
		List<String> skills = response.getAsStringList(VisBusinessSkillsOfTheDictionary.Fields.skills);

		assertTrue(skills.contains("JAVA"));
		assertEquals(skills.stream().sorted().toList(), skills);
	}
}
