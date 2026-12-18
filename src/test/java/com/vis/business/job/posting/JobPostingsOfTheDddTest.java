package com.vis.business.job.posting;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.After;
import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.especifications.db.utils.entity.CcpEntity;
import com.ccp.implementations.db.bulk.elasticsearch.CcpElasticSerchDbBulk;
import com.ccp.implementations.db.crud.elasticsearch.CcpElasticSearchCrud;
import com.ccp.implementations.db.query.elasticsearch.CcpElasticSearchQueryExecutor;
import com.ccp.implementations.db.utils.elasticsearch.CcpElasticSearchDbRequest;
import com.ccp.implementations.http.apache.mime.CcpApacheMimeHttp;
import com.ccp.implementations.json.gson.CcpGsonJsonHandler;
import com.ccp.implementations.password.mindrot.CcpMindrotPasswordHandler;
import com.ccp.json.validations.global.engine.CcpJsonValidationError;
import com.ccp.local.testings.implementations.CcpLocalInstances;
import com.ccp.local.testings.implementations.cache.CcpLocalCacheInstances;
import com.ccp.especifications.db.utils.entity.decorators.ElasticsearchLocal;
import com.jn.entities.JnEntityGrouper;
import com.jn.json.fields.validation.JnJsonCommonsFields;
import com.jn.utils.JnGroupers;
import com.vis.entities.VisEntityJobPosting;
import com.vis.entities.VisEntityVirtualJobPostingDddHour;
import com.vis.json.transformers.VisJobPostingDddHourCombinations;

/**
 * The regions of the job postings (since 2026-12-17): the {@code ddd} of {@code vis_job_posting}, as the one of the resume
 * but with the empty list as its default, and the groups by ddd, whose children (the text ready for WhatsApp, with the
 * header and the footer) last 24 hours. The queue of the entity runs in the thread of the test.
 */
public class JobPostingsOfTheDddTest {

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

	private static final int HOME_OFFICE = 10;

	private static final long ONE_HOUR = 3_600_000L;

	private static final String PARENT_NAME = VisEntityVirtualJobPostingDddHour.ENTITY.getEntityMetaData().entityName;

	private static final String CHILD_NAME = VisEntityJobPosting.ENTITY.getEntityMetaData().entityName;

	private final long run = System.currentTimeMillis();

	private final List<CcpJsonRepresentation> savedJobPostings = new ArrayList<>();

	@After
	public void deleteWhatTheTestCreated() {
		for (CcpJsonRepresentation jobPosting : this.savedJobPostings) {
			VisEntityJobPosting.ENTITY.delete(jobPosting);
		}
	}

	/** A job posting of another area (no skill of the dictionary): no search of resumes and no e-mail of the test goes out. */
	private String text(String mark) {
		return "Lorem ipsum " + this.run + mark + " dolor sit amet <consectetur> & adipiscing elit, sed do eiusmod tempor incididunt ut labore, "
				+ "magna aliqua https://empresa-exemplo.com.br/vagas/" + this.run + mark;
	}

	private CcpJsonRepresentation input(String text) {
		return CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.email, "ddd" + this.run + "@teste.com")
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.description, text);
	}

	private CcpJsonRepresentation save(CcpJsonRepresentation input) {
		CcpJsonRepresentation key = VisBusinessSaveTheJobPostingThroughTheApi.INSTANCE.execute(input);
		this.savedJobPostings.add(key);
		return VisEntityJobPosting.ENTITY.getOneById(key);
	}

	private static List<CcpJsonRepresentation> listOfTheHomeOffice() {
		CcpJsonRepresentation json = CcpOtherConstants.EMPTY_JSON.put(VisBusinessJobPostingsOfTheDdd.Fields.ddd, HOME_OFFICE);
		CcpJsonRepresentation answer = VisBusinessJobPostingsOfTheDdd.INSTANCE.execute(json);
		List<CcpJsonRepresentation> jobPostings = answer.getAsJsonList(VisBusinessJobPostingsOfTheDdd.ResponseFields.jobPostings);
		assertEquals(Integer.valueOf(jobPostings.size()), answer.getAsIntegerNumber(VisBusinessJobPostingsOfTheDdd.ResponseFields.total));
		return jobPostings;
	}

	private static List<CcpJsonRepresentation> listedWith(String id) {
		List<CcpJsonRepresentation> found = new ArrayList<>();
		for (CcpJsonRepresentation jobPosting : listOfTheHomeOffice()) {
			if(id.equals(jobPosting.getAsString(JnJsonCommonsFields.id))) {
				found.add(jobPosting);
			}
		}
		return found;
	}

	@Test
	public void withoutTheDddTheJobPostingKeepsTheEmptyListAndIsInNoGroup() {
		CcpJsonRepresentation saved = this.save(this.input(this.text("a")));
		assertTrue("the default is the empty list", saved.containsField(VisEntityJobPosting.Fields.ddd));
		assertTrue(saved.getAsObjectList(VisEntityJobPosting.Fields.ddd).isEmpty());
		assertTrue(listedWith(VisEntityJobPosting.ENTITY.calculateId(saved)).isEmpty());
	}

	/** The bot and whoever saves by the entity do not send the field: the first business before the save fills it. */
	@Test
	public void aJobPostingSavedWithoutTheFieldGetsTheEmptyList() {
		CcpJsonRepresentation withDefaults = VisBusinessPutJobPostingDefaultValues.INSTANCE.execute(CcpOtherConstants.EMPTY_JSON);
		assertTrue(withDefaults.containsField(VisEntityJobPosting.Fields.ddd));
		assertTrue(withDefaults.getAsObjectList(VisEntityJobPosting.Fields.ddd).isEmpty());
	}

	@Test
	public void aHomeOfficeJobPostingIsListedWithTheHeaderAndTheFooterInPlainText() {
		String text = this.text("b");
		CcpJsonRepresentation saved = this.save(this.input(text).put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.ddd, List.of(HOME_OFFICE)));
		assertEquals(1, saved.getAsObjectList(VisEntityJobPosting.Fields.ddd).size());
		// the record keeps the text alone; only the child of the group has the header and the footer
		assertEquals(text, saved.getAsString(VisEntityJobPosting.Fields.description));

		String id = VisEntityJobPosting.ENTITY.calculateId(saved);
		List<CcpJsonRepresentation> listed = listedWith(id);
		assertEquals(1, listed.size());
		CcpJsonRepresentation jobPosting = listed.get(0);
		assertEquals(saved.getAsLongNumber(JnJsonCommonsFields.timestamp), jobPosting.getAsLongNumber(JnJsonCommonsFields.timestamp));
		String message = jobPosting.getAsString(VisEntityJobPosting.Fields.description);
		System.out.println(message);
		// since 2026-12-17 the header and the footer go in the bold of WhatsApp: an asterisk before and after each one
		String header = "*Muita vaga para olhar nesse grupo? veja só as que têm a ver com o seu cv (https://onias.site/meus-dados/vagas?tab=posts)\n"
				+ "além disso, enviamos seu cv para 2 mil rhs todos os dias, cadastre (https://onias.site/meus-dados/meu-curriculo).*\n\n";
		assertTrue(message, message.startsWith(header + text + "\n\n*Recrutador, cadastre vagas"));
		int body = message.indexOf(text);
		int recruiters = message.indexOf("Recrutador, cadastre vagas");
		int candidates = message.indexOf("Fale comigo (https://t.me/onias_site_user_prd_bot)");
		int otherGroups = message.indexOf("Outras vagas\nJr, trainee e est");
		assertTrue("the paragraph to the recruiters comes after the text", recruiters > body);
		// since 2026-12-17 a job posting without resumes sends the recruiter to the screen of the job postings
		assertTrue(message, message.contains("aderentes à sua vaga, clicando aqui (https://onias.site/curriculos/vagas-cadastradas)"));
		assertTrue("the paragraph to the candidates comes after the one to the recruiters", candidates > recruiters);
		assertTrue("the links of the other groups close the footer", otherGroups > candidates);
		assertTrue(message, message.endsWith("\nTecnologia: https://t.me/joinchat/q_PRgF_18n00NjEx*"));
		assertFalse("no tag of the html of Telegram", message.contains("<b>") || message.contains("<a ") || message.contains("&amp;"));
	}

	@Test
	public void aDeletedJobPostingLeavesTheList() {
		CcpJsonRepresentation saved = this.save(this.input(this.text("c")).put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.ddd, List.of(HOME_OFFICE)));
		String id = VisEntityJobPosting.ENTITY.calculateId(saved);
		assertEquals(1, listedWith(id).size());
		VisEntityJobPosting.ENTITY.delete(saved);
		assertTrue(listedWith(id).isEmpty());
	}

	/** The regions follow the rules of the resume: the home office alone, only the ddds that exist. */
	@Test
	public void theHomeOfficeGoesAloneAndADddThatDoesNotExistIsRefused() {
		List<List<Integer>> invalidDdds = List.of(List.of(HOME_OFFICE, 11), List.of(99999));
		for (List<Integer> ddds : invalidDdds) {
			try {
				VisBusinessSaveTheJobPostingThroughTheApi.INSTANCE.execute(this.input(this.text("d")).put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.ddd, ddds));
				fail("accepted " + ddds);
			} catch (CcpJsonValidationError expected) {
				System.out.println("refused " + ddds);
			}
		}
	}

	@Test
	public void theNewestComesFirstAndSeveralRegionsGiveSeveralGroups() {
		CcpJsonRepresentation older = this.save(this.input(this.text("e")).put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.ddd, List.of(HOME_OFFICE)));
		CcpJsonRepresentation newer = this.save(this.input(this.text("f")).put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.ddd, List.of(HOME_OFFICE)));
		List<String> ids = new ArrayList<>();
		for (CcpJsonRepresentation jobPosting : listOfTheHomeOffice()) {
			ids.add(jobPosting.getAsString(JnJsonCommonsFields.id));
		}
		assertTrue(ids.indexOf(VisEntityJobPosting.ENTITY.calculateId(newer)) < ids.indexOf(VisEntityJobPosting.ENTITY.calculateId(older)));
		CcpJsonRepresentation ofTwoRegions = CcpOtherConstants.EMPTY_JSON
				.put(JnJsonCommonsFields.timestamp, this.run)
				.put(VisEntityJobPosting.Fields.ddd, List.of(11.0, 21.0));
		assertEquals(2, VisJobPostingDddHourCombinations.INSTANCE.apply(ofTwoRegions).size());
	}

	private void putInTheGroupOfItsHour(String id, long moment) {
		CcpJsonRepresentation parentJson = VisJobPostingDddHourCombinations.getGroupOfTheHour(HOME_OFFICE, moment);
		String parentId = VisEntityVirtualJobPostingDddHour.ENTITY.calculateId(parentJson);
		String child = CcpOtherConstants.EMPTY_JSON
				.put(JnJsonCommonsFields.timestamp, moment)
				.put(VisEntityJobPosting.Fields.description, "teste")
				.put(JnJsonCommonsFields.id, id)
				.asUgglyJson();
		CcpEntity grouper = JnGroupers.getGrouper(false);
		JnGroupers.addChild(grouper, PARENT_NAME, CHILD_NAME, child, Map.of(parentId, parentJson));
	}

	private static void removeFromTheGroupOfItsHour(String id, long moment) {
		CcpJsonRepresentation parentJson = VisJobPostingDddHourCombinations.getGroupOfTheHour(HOME_OFFICE, moment);
		String parentId = VisEntityVirtualJobPostingDddHour.ENTITY.calculateId(parentJson);
		CcpEntity grouper = JnGroupers.getGrouper(false);
		JnGroupers.removeChildByKeys(grouper, PARENT_NAME, CHILD_NAME, List.of("\"id\":\"" + id + "\""), List.of(parentId));
	}

	private static boolean groupOfTheHourExists(long moment) {
		CcpJsonRepresentation parentJson = VisJobPostingDddHourCombinations.getGroupOfTheHour(HOME_OFFICE, moment);
		String parentId = VisEntityVirtualJobPostingDddHour.ENTITY.calculateId(parentJson);
		return false == JnGroupers.getChildren(false, PARENT_NAME, CHILD_NAME, parentId).isEmpty();
	}

	/** 24 hours, to the millisecond, although the groups are by the hour; the purge deletes only the groups no longer read. */
	@Test
	public void aJobPostingLastsTwentyFourHoursAndThenItsGroupIsPurged() {
		long expired = this.run - 24 * ONE_HOUR - 1;
		long valid = this.run - 24 * ONE_HOUR + 60_000L;
		long longExpired = this.run - 26 * ONE_HOUR;
		String expiredId = "expired" + this.run;
		String validId = "valid" + this.run;
		String longExpiredId = "long" + this.run;
		this.putInTheGroupOfItsHour(expiredId, expired);
		this.putInTheGroupOfItsHour(validId, valid);
		this.putInTheGroupOfItsHour(longExpiredId, longExpired);
		try {
			assertTrue("24 hours and 1 ms", listedWith(expiredId).isEmpty());
			assertEquals("23 hours and 59 minutes", 1, listedWith(validId).size());

			ElasticsearchLocal.refresh(JnEntityGrouper.ENTITY.getEntityMetaData().entityName);
			CcpJsonRepresentation counters = VisBusinessPurgeTheJobPostingsOfTheDdds.INSTANCE.execute(CcpOtherConstants.EMPTY_JSON);
			System.out.println("PURGE " + counters);
			assertTrue(counters.getAsIntegerNumber(VisBusinessPurgeTheJobPostingsOfTheDdds.Fields.purgedGroups) >= 1);
			assertFalse("the group of 26 hours ago was deleted", groupOfTheHourExists(longExpired));
			assertEquals("the one still valid stays", 1, listedWith(validId).size());
		} finally {
			removeFromTheGroupOfItsHour(expiredId, expired);
			removeFromTheGroupOfItsHour(validId, valid);
			removeFromTheGroupOfItsHour(longExpiredId, longExpired);
		}
	}

	@Test
	public void theHtmlOfTelegramBecomesPlainText() {
		VisWhatsAppText text = new VisWhatsAppText("<b>Veja <a href=\"https://a.b/c?d=1&e=$2\">aqui</a></b> &lt;b&gt; P&amp;D &amp;lt;");
		assertEquals("Veja aqui (https://a.b/c?d=1&e=$2) <b> P&D &lt;", text.content);
	}
}
