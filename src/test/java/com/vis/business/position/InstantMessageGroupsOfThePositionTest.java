package com.vis.business.position;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.List;
import java.util.stream.Collectors;

import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.implementations.db.crud.elasticsearch.CcpElasticSearchCrud;
import com.ccp.implementations.db.utils.elasticsearch.CcpElasticSearchDbRequest;
import com.ccp.implementations.http.apache.mime.CcpApacheMimeHttp;
import com.ccp.implementations.json.gson.CcpGsonJsonHandler;
import com.ccp.json.validations.global.engine.CcpJsonValidationError;
import com.ccp.local.testings.implementations.cache.CcpLocalCacheInstances;
import com.vis.entities.VisEntityInstantMessageGroup;

/**
 * 2026-11-23: the groups of the modal of the position form, read by id from the groups of each combination of the
 * position and from the name and the link of each chat. Runs over the groups loaded by the scripts 113, 114 and 193 (the
 * same of production): area 1 in "Chuva de Vagas", area 2 in it and in "Vagas RH"; since 2026-12-15 the group of the
 * university, technical and vocational positions is "Essa é a dança do desempregado" and takes every area but technology
 * (2, 3 and 4).
 */
public class InstantMessageGroupsOfThePositionTest {

	static {
		CcpDependencyInjection.loadAllDependencies(
				CcpGsonJsonHandler.INSTANCE,
				CcpElasticSearchDbRequest.INSTANCE,
				CcpElasticSearchCrud.INSTANCE,
				CcpApacheMimeHttp.INSTANCE,
				CcpLocalCacheInstances.mock
		);
	}

	private List<String> titles(Object resumeType, List<String> seniority, List<Integer> ddd) {
		CcpJsonRepresentation position = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessInstantMessageGroupsOfThePosition.Fields.resumeType, resumeType)
				.put(VisBusinessInstantMessageGroupsOfThePosition.Fields.seniority, seniority)
				.put(VisBusinessInstantMessageGroupsOfThePosition.Fields.ddd, ddd);
		CcpJsonRepresentation response = VisBusinessInstantMessageGroupsOfThePosition.INSTANCE.execute(position);
		List<CcpJsonRepresentation> groups = response.getAsJsonList(VisBusinessInstantMessageGroupsOfThePosition.Fields.groups);
		for (CcpJsonRepresentation group : groups) {
			assertTrue("every group has its link", group.getAsString(VisEntityInstantMessageGroup.Fields.link).startsWith("https://t.me/"));
		}
		return groups.stream().map(group -> group.getAsString(VisEntityInstantMessageGroup.Fields.title)).collect(Collectors.toList());
	}

	@Test
	public void eachAreaHasItsGroupsOnceAndSortedByName() {
		// since 2026-12-16 "Chuva de Vagas" takes only technology, every seniority; the group of interns and juniors only
		// technology below pleno; "Essa é a dança do desempregado" every other area
		assertEquals(List.of("Chuva de Vagas T.I + RH / R&S"), this.titles(1, List.of("pleno", "senior"), List.of(11, 21, 10)));
		assertEquals(List.of("Chuva de Vagas T.I + RH / R&S", "Vagas de estágio, JR e Trainee em T.I"), this.titles(1, List.of("estag", "junior"), List.of(11, 21, 10)));
		assertEquals(List.of("Essa é a dança do desempregado", "Vagas RH / Melhorias JobsNow"), this.titles(2, List.of("pleno"), List.of(11)));
		assertEquals(List.of("Essa é a dança do desempregado"), this.titles(3, List.of("estag"), List.of(99)));
		assertEquals(List.of("Essa é a dança do desempregado", "JN Vagas sem escolaridade ou diploma"), this.titles(4, List.of("unknown", "especialista"), List.of(55, 61)));
	}

	@Test
	public void theThreeFieldsAreRequired() {
		CcpJsonRepresentation noDdd = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessInstantMessageGroupsOfThePosition.Fields.resumeType, 1)
				.put(VisBusinessInstantMessageGroupsOfThePosition.Fields.seniority, List.of("pleno"));
		try {
			VisBusinessInstantMessageGroupsOfThePosition.INSTANCE.execute(noDdd);
			fail("a position with no ddd was accepted");
		} catch (CcpJsonValidationError expected) {
		}
	}
}
