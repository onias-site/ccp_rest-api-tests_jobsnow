package com.vis.business.statistics;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpFieldName;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.dependency.injection.CcpInstanceProvider;
import com.ccp.especifications.db.utils.entity.decorators.engine.SilentInstantMessenger;
import com.ccp.especifications.email.CcpEmailProvider;
import com.ccp.especifications.instant.messenger.CcpInstantMessenger;
import com.ccp.implementations.db.bulk.elasticsearch.CcpElasticSerchDbBulk;
import com.ccp.implementations.db.crud.elasticsearch.CcpElasticSearchCrud;
import com.ccp.implementations.db.query.elasticsearch.CcpElasticSearchQueryExecutor;
import com.ccp.implementations.db.utils.elasticsearch.CcpElasticSearchDbRequest;
import com.ccp.implementations.http.apache.mime.CcpApacheMimeHttp;
import com.ccp.implementations.json.gson.CcpGsonJsonHandler;
import com.ccp.implementations.password.mindrot.CcpMindrotPasswordHandler;
import com.ccp.local.testings.implementations.CcpLocalInstances;
import com.ccp.local.testings.implementations.cache.CcpLocalCacheInstances;
import com.jn.business.grouper.JnBusinessGetGrouperCharts;
import com.jn.db.bulk.JnExecuteBulkOperation;
import com.jn.utils.JnDeleteKeysFromCache;
import com.jn.json.fields.validation.JnGrouperChartsScreens;
import com.jn.utils.JnGroupers;
import com.vis.entities.RecordingEmailSender;
import com.vis.entities.VisEntityRecruiter;
import com.vis.entities.VisEntityResume;
import com.vis.entities.VisEntityVirtualRecruiterDomainCounter;

/**
 * 2026-12-04: the pie "Empresas com mais recrutadores" of the screen Curiosities, the first one: every hour
 * {@link VisBusinessRankTheRecruiterDomains} keeps in one group the 7 domains with the most active recruiters
 * ({@code freelancer} among them) and the sum of the others, read by id by the screen.
 */
public class RecruiterDomainRankingTest {
	static {
		CcpInstanceProvider<CcpInstantMessenger> telegram = () -> SilentInstantMessenger.INSTANCE;
		CcpInstanceProvider<CcpEmailProvider> email = () -> RecordingEmailSender.INSTANCE;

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
		JnExecuteBulkOperation.INSTANCE.executeBulk(VisEntityResume.INSTANCE.getFirstRecordsToInsert(), JnDeleteKeysFromCache.INSTANCE);
	}

	private static Map<String, Long> domains(Object... domainsAndTotals) {
		Map<String, Long> domains = new LinkedHashMap<>();
		for (int index = 0; index < domainsAndTotals.length; index += 2) {
			domains.put((String) domainsAndTotals[index], ((Number) domainsAndTotals[index + 1]).longValue());
		}
		return domains;
	}

	@Test
	public void theTopSevenDomainsAndTheSumOfTheOthers() {
		CcpJsonRepresentation ranking = VisBusinessRankTheRecruiterDomains.getRanking(domains("a.com", 1, "freelancer", 50, "b.com", 9,
				"c.com", 8, "d.com", 7, "e.com", 6, "f.com", 5, "g.com", 4, "h.com", 3, "i.com", 2));
		assertEquals(8, ranking.fieldSet().size());
		assertEquals(Long.valueOf(50), ranking.getAsLongNumber(new CcpFieldName("freelancer")));
		assertEquals(Long.valueOf(4), ranking.getAsLongNumber(new CcpFieldName("g.com")));
		assertEquals("h.com (3), i.com (2) and a.com (1)", Long.valueOf(6), ranking.getAsLongNumber(new CcpFieldName("others")));
	}

	@Test
	public void withSevenDomainsOrLessThereAreNoOthers() {
		CcpJsonRepresentation ranking = VisBusinessRankTheRecruiterDomains.getRanking(domains("freelancer", 3, "b.com", 2));
		assertEquals(2, ranking.fieldSet().size());
		assertTrue(false == ranking.containsAllFields(new CcpFieldName("others")));
	}

	@Test
	public void theScreenCuriositiesReadsTheRankingByIdAfterTheHourlyRun() {
		VisBusinessRankTheRecruiterDomains.INSTANCE.execute(CcpOtherConstants.EMPTY_JSON);
		String screen = JnGrouperChartsScreens.curiosities.name();
		CcpJsonRepresentation input = CcpOtherConstants.EMPTY_JSON.put(JnBusinessGetGrouperCharts.Fields.screen, screen);
		CcpJsonRepresentation charts = JnBusinessGetGrouperCharts.INSTANCE.execute(input);
		CcpJsonRepresentation slices = charts.getInnerJson(VisBusinessCuriositiesCharts.Fields.recruiterDomains);
		assertTrue("7 domains and the others", slices.fieldSet().size() <= 8);
		String freelancerParentId = VisEntityVirtualRecruiterDomainCounter.ENTITY.calculateId(VisEntityVirtualRecruiterDomainCounter.getCombination("freelancer"));
		String parentName = VisEntityVirtualRecruiterDomainCounter.ENTITY.getEntityMetaData().entityName;
		String childName = VisEntityRecruiter.ENTITY.getEntityMetaData().entityName;
		CcpJsonRepresentation freelancers = JnGroupers.getCounters(parentName, childName, freelancerParentId);
		CcpFieldName recruiters = new CcpFieldName("recruiters");
		CcpFieldName freelancer = new CcpFieldName("freelancer");
		assertEquals("the slice freelancer is the group of the non-professional domains", freelancers.getAsLongNumber(recruiters), slices.getAsLongNumber(freelancer));
	}
}
