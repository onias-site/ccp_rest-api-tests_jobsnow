package com.vis.entities;

import static org.junit.Assert.assertEquals;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.After;
import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpFieldName;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.dependency.injection.CcpInstanceProvider;
import com.ccp.especifications.db.utils.entity.CcpEntity;
import com.ccp.especifications.db.utils.entity.decorators.engine.CcpEntityMetaData;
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
import com.jn.utils.JnGroupers;
import com.vis.business.recruiter.VisBusinessLoadRecruitersFromHtmlFolder;
import com.vis.business.recruiter.VisBusinessPrepareRecruiter;
import com.vis.business.recruiter.VisRecruiterDomainCounts;

/**
 * 2026-12-04: the active recruiters counted by the domain of their e-mails, one group of {@code jn_grouper} per domain
 * ({@code vis_virtual_recruiter_domain_counter}, child {@code {"recruiters": n}}), the non-professional domains all in
 * the group {@code freelancer}.
 */
public class RecruiterDomainCounterTest {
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
	}

	private final long now = System.currentTimeMillis();

	private final String domain = "dominio" + this.now + ".com.br";

	private final String professionalEmail = "domaincounter" + this.now + "@" + this.domain;

	private final String otherProfessionalEmail = "otherdomaincounter" + this.now + "@" + this.domain;

	private final String freelancerEmail = "domaincounter" + this.now + "@gmail.com";

	private static CcpJsonRepresentation key(String email) {
		return CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, email);
	}

	private static void save(String email) {
		CcpJsonRepresentation input = key(email).put(VisEntityRecruiter.Fields.source, "support");
		VisEntityRecruiter.ENTITY.save(VisBusinessPrepareRecruiter.INSTANCE.execute(input));
	}

	@After
	public void tearDown() {
		VisEntityRecruiter.ENTITY.deleteAnyWhere(key(this.professionalEmail));
		VisEntityRecruiter.ENTITY.deleteAnyWhere(key(this.otherProfessionalEmail));
		VisEntityRecruiter.ENTITY.deleteAnyWhere(key(this.freelancerEmail));
	}

	private static long recruitersOf(String domain) {
		CcpJsonRepresentation combination = VisEntityVirtualRecruiterDomainCounter.getCombination(domain);
		String parentId = VisEntityVirtualRecruiterDomainCounter.ENTITY.calculateId(combination);
		CcpEntityMetaData parentDetails = VisEntityVirtualRecruiterDomainCounter.ENTITY.getEntityMetaData();
		CcpEntityMetaData childDetails = VisEntityRecruiter.ENTITY.getEntityMetaData();
		CcpJsonRepresentation groupKey = JnGroupers.getGroupKey(parentDetails.entityName, childDetails.entityName, parentId);
		List<List<String>> childrenOfEachGroup = JnGroupers.getChildrenOfEachGroup(Arrays.asList(groupKey));
		List<String> children = childrenOfEachGroup.get(0);
		if (children.isEmpty()) {
			return 0L;
		}
		CcpJsonRepresentation counters = new CcpJsonRepresentation(children.get(0));
		CcpFieldName keyField = new CcpFieldName("recruiters");
		return counters.containsAllFields(keyField) ? counters.getAsLongNumber(keyField) : 0L;
	}

	@Test
	public void theActiveRecruitersAreCountedByTheirDomain() {
		assertEquals(0L, recruitersOf(this.domain));
		save(this.professionalEmail);
		assertEquals("the insertion adds 1 to its domain", 1L, recruitersOf(this.domain));
		save(this.otherProfessionalEmail);
		assertEquals("another recruiter of the same domain", 2L, recruitersOf(this.domain));
		save(this.professionalEmail);
		assertEquals("a new save of the same recruiter does not count it again", 2L, recruitersOf(this.domain));

		VisEntityRecruiter.ENTITY.delete(key(this.professionalEmail));
		assertEquals("the deactivation subtracts", 1L, recruitersOf(this.domain));
		VisEntityRecruiter.ENTITY.getTwinEntity().delete(key(this.professionalEmail));
		assertEquals("the reactivation adds it back", 2L, recruitersOf(this.domain));

		VisEntityRecruiter.ENTITY.deleteAnyWhere(key(this.professionalEmail));
		VisEntityRecruiter.ENTITY.deleteAnyWhere(key(this.otherProfessionalEmail));
		assertEquals("the delete everywhere subtracts, and the group with 0 is gone", 0L, recruitersOf(this.domain));
	}

	@Test
	public void theNonProfessionalDomainsAreCountedAsFreelancer() {
		long freelancersBefore = recruitersOf("freelancer");
		save(this.freelancerEmail);
		assertEquals("gmail.com counts as freelancer", freelancersBefore + 1, recruitersOf("freelancer"));
		assertEquals("no group of its own", 0L, recruitersOf("gmail.com"));
		VisEntityRecruiter.ENTITY.delete(key(this.freelancerEmail));
		assertEquals(freelancersBefore, recruitersOf("freelancer"));
	}

	@Test
	public void theFolderLoadCountsItsNewRecruitersByDomain() throws Exception {
		Path folder = Files.createTempDirectory("recruiterDomains");
		String html = "<html><body><p>" + this.professionalEmail + "</p><p>" + this.otherProfessionalEmail + "</p></body></html>";
		Files.write(folder.resolve("messages.html"), html.getBytes(StandardCharsets.UTF_8));
		CcpJsonRepresentation folderInput = CcpOtherConstants.EMPTY_JSON.put(new CcpFieldName("folderPath"), folder.toString());

		VisBusinessLoadRecruitersFromHtmlFolder.INSTANCE.execute(folderInput);
		assertEquals("the bulk goes around the decorator: the load counts its new recruiters", 2L, recruitersOf(this.domain));
		VisBusinessLoadRecruitersFromHtmlFolder.INSTANCE.execute(folderInput);
		assertEquals("a recruiter already there is not counted again", 2L, recruitersOf(this.domain));
	}

	@Test
	public void theSeedCreatesTheGroupsWhole() {
		List<CcpJsonRepresentation> recruiters = List.of(key(this.professionalEmail), key(this.otherProfessionalEmail), key(this.freelancerEmail));
		VisRecruiterDomainCounts counts = new VisRecruiterDomainCounts(recruiters);
		assertEquals("one group per domain, freelancer included", 2, counts.getItemsToCreateGroups().size());
	}
}
