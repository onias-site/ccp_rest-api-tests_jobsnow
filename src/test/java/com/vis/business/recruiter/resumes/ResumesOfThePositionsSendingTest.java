package com.vis.business.recruiter.resumes;

import com.vis.business.position.VisPositionOfTheRecruiter;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.dependency.injection.CcpInstanceProvider;
import com.ccp.especifications.db.utils.CcpDbRequester;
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
import com.vis.business.position.VisBusinessPublishPositionsInTheGroups;
import com.vis.business.position.VisBusinessPutPositionPublishingHourDefault;
import com.vis.business.position.VisBusinessPositionPublishingMessage;
import com.vis.entities.RecordingEmailSender;
import com.vis.entities.VisEntityPosition;
import com.vis.entities.VisEntityPositionResumes;
import com.vis.entities.VisEntityRecruiterUnsubscribed;
import com.vis.entities.VisEntityResume;

/**
 * 2026-11-24, against the local Elasticsearch (with the templates and texts of the script 116): the resume just saved goes
 * once to the position that receives the resumes instantly; the daily process sends the position of the frequency daily
 * the resumes of the last 24 hours that match it, keeping the whole list for "see all"; the recruiter of such a position
 * leaves the daily e-mail of every resume; the process of 10:00 publishes the position of the day in its groups, in two
 * messages when it does not fit in one, the second answering the first. The position asks a combination no stored resume
 * has (ddd 69 with the three flags), so only the resume of the test matches it.
 */
public class ResumesOfThePositionsSendingTest {

	static {
		CcpInstanceProvider<CcpInstantMessenger> telegram = () -> RecordingHtmlMessenger.INSTANCE;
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

	private final String resumesEmail = "vaga" + this.now + "@empresa-teste.com.br";

	private final List<CcpJsonRepresentation> savedPositions = new ArrayList<>();

	private final List<CcpJsonRepresentation> savedResumes = new ArrayList<>();

	@Before
	public void clearTheRecords() {
		RecordingEmailSender.SENT.clear();
		RecordingEmailSender.MESSAGES.clear();
		RecordingHtmlMessenger.SENT.clear();
	}

	@After
	public void deleteWhatWasSaved() {
		this.savedPositions.forEach(position -> VisEntityPosition.ENTITY.deleteAnyWhere(position));
		this.savedResumes.forEach(resume -> VisEntityResume.ENTITY.deleteAnyWhere(resume));
	}

	private static String daysAhead(long now, int days) {
		return String.valueOf(now + days * 86_400_000L);
	}

	private CcpJsonRepresentation position(String title, String frequencyType, boolean mustSendInGroups, List<CcpJsonRepresentation> contacts) {
		return this.position(title, frequencyType, mustSendInGroups, contacts, List.of());
	}

	private CcpJsonRepresentation position(String title, String frequencyType, boolean mustSendInGroups, List<CcpJsonRepresentation> contacts, List<CcpJsonRepresentation> skills, int publishingHour) {
		CcpJsonRepresentation position = this.positionWithoutSaving(title, frequencyType, mustSendInGroups, contacts, skills)
				.put(VisEntityPosition.Fields.publishingHour, publishingHour);
		this.savedPositions.add(position);
		VisEntityPosition.ENTITY.save(position);
		return position;
	}

	private CcpJsonRepresentation position(String title, String frequencyType, boolean mustSendInGroups, List<CcpJsonRepresentation> contacts, List<CcpJsonRepresentation> skills) {
		CcpJsonRepresentation position = this.positionWithoutSaving(title, frequencyType, mustSendInGroups, contacts, skills);
		VisEntityPosition.ENTITY.save(position);
		this.savedPositions.add(position);
		return position;
	}

	private CcpJsonRepresentation positionWithoutSaving(String title, String frequencyType, boolean mustSendInGroups, List<CcpJsonRepresentation> contacts, List<CcpJsonRepresentation> skills) {
		CcpJsonRepresentation expiration = new CcpJsonRepresentation("{\"min\":\"" + this.now + "\",\"max\":\"" + daysAhead(this.now, 2) + "\"}");
		CcpJsonRepresentation sort = new CcpJsonRepresentation("{\"type\":\"asc\",\"field\":[\"clt\"]}");
		String description = "position used to test the sending of its resumes, with a description long enough to pass the minimum of one hundred characters";
		CcpJsonRepresentation position = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityPosition.Fields.recruiter, this.resumesEmail)
				.put(VisEntityPosition.Fields.yearMonth, VisPositionOfTheRecruiter.getCurrentYearMonth())
				.put(VisEntityPosition.Fields.title, title)
				.put(VisEntityPosition.Fields.resumeType, 1)
				.put(VisEntityPosition.Fields.clt, new CcpJsonRepresentation("{\"min\":99000,\"max\":100000}"))
				.put(VisEntityPosition.Fields.ddd, Arrays.asList(69))
				.put(VisEntityPosition.Fields.description, description)
				.put(VisEntityPosition.Fields.disponibility, 30)
				.put(VisEntityPosition.Fields.expiration, expiration)
				.put(VisEntityPosition.Fields.seniority, List.of("pleno"))
				.put(VisEntityPosition.Fields.pcd, true)
				.put(VisEntityPosition.Fields.travel, true)
				.put(VisEntityPosition.Fields.negotiableClaim, true)
				.put(VisEntityPosition.Fields.sort, Arrays.asList(sort))
				.put(VisEntityPosition.Fields.contact, contacts)
				.put(VisEntityPosition.Fields.temporallyJobTime, 0)
				.put(VisEntityPosition.Fields.frequencyType, frequencyType)
				.put(VisEntityPosition.Fields.mustSendInGroups, mustSendInGroups)
				.put(VisEntityPosition.Fields.resumesEmail, this.resumesEmail)
				.put(VisEntityPosition.Fields.skill, skills);
		return position;
	}

	private static List<CcpJsonRepresentation> anEmailContact() {
		return List.of(new CcpJsonRepresentation("{\"type\":\"email\",\"value\":\"selecao@empresa-teste.com.br\"}"));
	}

	private CcpJsonRepresentation resume(String name) {
		CcpJsonRepresentation resume = this.resumeNotSaved(name);
		VisEntityResume.ENTITY.save(resume);
		this.savedResumes.add(resume);
		return resume;
	}

	private CcpJsonRepresentation resumeNotSaved(String name) {
		return CcpOtherConstants.EMPTY_JSON
				.put(VisEntityResume.Fields.email, name + this.now + "@jobsnow.com")
				.put(VisEntityResume.Fields.ddd, Arrays.asList(69))
				.put(VisEntityResume.Fields.desiredJob, "developer")
				.put(VisEntityResume.Fields.disponibility, 10)
				.put(VisEntityResume.Fields.experience, 4)
				.put(VisEntityResume.Fields.linkedinAddress, "https://www.linkedin.com/in/" + name + "-" + this.now)
				.put(VisEntityResume.Fields.clt, 99500)
				.put(VisEntityResume.Fields.resumeType, 1)
				.put(VisEntityResume.Fields.temporallyJobTime, 6)
				.put(VisEntityResume.Fields.negotiableClaim, true)
				.put(VisEntityResume.Fields.pcd, true)
				.put(VisEntityResume.Fields.travel, true)
				.put(VisEntityResume.Fields.spokenLanguage, List.of())
				.put(VisEntityResume.Fields.notAllowedCompany, List.of())
				.put(VisEntityResume.Fields.skill, List.of(new CcpJsonRepresentation("{\"skill\":\"PHP\",\"word\":\"PHP\",\"type\":\"skillsFromResume\",\"category\":\"skillsFromText\"}")));
	}

	private long sentWithSubject(String subject) {
		String expected = "[" + this.resumesEmail + "] | " + subject;
		return RecordingEmailSender.SENT.stream().filter(sent -> sent.equalsIgnoreCase(expected)).count();
	}

	private static void refresh(String... indexes) {
		CcpDbRequester requester = CcpDependencyInjection.getDependency(CcpDbRequester.class);
		for (String index : indexes) {
			requester.refresh(index);
		}
	}

	@Test
	public void theResumeJustSavedGoesOnceToThePositionOfTheInstantFrequency() {
		String title = "Vaga instantanea " + this.now;
		this.position(title, "instantly", false, anEmailContact());
		refresh("vis_position");
		CcpJsonRepresentation resume = this.resume("instantaneo");
		assertEquals(RecordingEmailSender.SENT.toString(), 1, this.sentWithSubject("Cv recebido para a vaga " + title));
		VisEntityResume.ENTITY.save(resume);
		assertEquals("the next save of the same resume sends nothing", 1, this.sentWithSubject("Cv recebido para a vaga " + title));
	}

	/**
	 * The e-mail of the resumes of the position brings the description of the position and, in each row, the optional
	 * requirements (desired skills) of the position the resume has and has not (since 2026-12-02).
	 */
	@Test
	public void theEmailOfThePositionShowsItsDescriptionAndTheOptionalRequirementsFoundAndNotFound() {
		String title = "Vaga instantanea opcionais " + this.now;
		CcpJsonRepresentation php = new CcpJsonRepresentation("{\"skill\":\"PHP\",\"word\":\"PHP\",\"type\":\"shouldSkills\",\"category\":\"shouldSkills\"}");
		CcpJsonRepresentation cobol = new CcpJsonRepresentation("{\"skill\":\"COBOL\",\"word\":\"COBOL\",\"type\":\"shouldSkills\",\"category\":\"shouldSkills\"}");
		this.position(title, "instantly", false, anEmailContact(), List.of(php, cobol));
		refresh("vis_position");
		this.resume("opcionais");
		assertEquals(RecordingEmailSender.SENT.toString(), 1, this.sentWithSubject("Cv recebido para a vaga " + title));
		String message = RecordingEmailSender.MESSAGES.stream().filter(sent -> sent.contains(title)).findFirst().orElse("");
		assertTrue(message, message.contains("Texto da vaga:"));
		assertTrue(message, message.contains("position used to test the sending of its resumes"));
		assertTrue(message, message.contains("Requisitos opcionais encontrados: PHP"));
		assertTrue(message, message.contains("Requisitos opcionais não encontrados: COBOL"));
	}

	/** A position with no optional requirement shows no line of them. */
	@Test
	public void theEmailOfAPositionWithoutOptionalRequirementsShowsNoLineOfThem() {
		String title = "Vaga instantanea sem opcionais " + this.now;
		this.position(title, "instantly", false, anEmailContact());
		refresh("vis_position");
		this.resume("semopcionais");
		String message = RecordingEmailSender.MESSAGES.stream().filter(sent -> sent.contains(title)).findFirst().orElse("");
		assertTrue(message, message.contains("Texto da vaga:"));
		assertTrue(message, false == message.contains("Requisitos opcionais"));
	}

	private static CcpJsonRepresentation positionToPublish(List<Integer> ddds, String description) {
		return CcpOtherConstants.EMPTY_JSON
				.put(VisEntityPosition.Fields.title, "Desenvolvedor Java Senior")
				.put(VisEntityPosition.Fields.resumeType, 1)
				.put(VisEntityPosition.Fields.seniority, List.of("senior"))
				.put(VisEntityPosition.Fields.ddd, ddds)
				.put(VisEntityPosition.Fields.description, description)
				.put(VisEntityPosition.Fields.contact, anEmailContact());
	}

	private static List<String> piecesOf(CcpJsonRepresentation position) {
		CcpJsonRepresentation message = VisBusinessPositionPublishingMessage.INSTANCE.execute(position);
		return message.getAsStringList(VisBusinessPositionPublishingMessage.Fields.pieces);
	}

	/** Every ddd chosen, with the home office, is "Aceita home office ou qualquer lugar do país"; the description follows the contacts (since 2026-12-02). */
	@Test
	public void thePublishingOfAPositionOfEveryRegionSaysSoAndShowsTheDescription() {
		List<Integer> ddds = new ArrayList<>(List.of(10));
		for (VisMetropolitanRegions region : VisMetropolitanRegions.values()) {
			ddds.add(Integer.parseInt(region.name().replace("DDD_", "")));
		}
		List<String> pieces = piecesOf(positionToPublish(ddds, "Vaga para atuar com Java & Spring em <microsservicos>."));
		assertEquals(pieces.toString(), 1, pieces.size());
		String message = pieces.get(0);
		assertTrue(message, message.contains("Regiões: Aceita home office ou qualquer lugar do país\n"));
		assertTrue(message, false == message.contains(", 11,"));
		assertTrue(message, message.contains("<b>Descrição da vaga:</b>\nVaga para atuar com Java &amp; Spring em &lt;microsservicos&gt;."));
		assertTrue(message, message.indexOf("Descrição da vaga") > message.indexOf("E-mail: selecao@empresa-teste.com.br"));
	}

	/** Some ddds are the names of their regions, the home office first (since 2026-12-02). */
	@Test
	public void thePublishingOfAPositionOfSomeRegionsNamesThem() {
		String message = piecesOf(positionToPublish(List.of(11, 10, 69), "descricao")).get(0);
		assertTrue(message, message.contains("Regiões: Home office, São Paulo – SP, Porto Velho – RO\n"));
		String withoutHomeOffice = piecesOf(positionToPublish(List.of(21), "descricao")).get(0);
		assertTrue(withoutHomeOffice, withoutHomeOffice.contains("Regiões: Rio de Janeiro – RJ\n"));
	}

	/** A long description goes in a piece of its own, cut at the limit with no half entity (since 2026-12-02). */
	@Test
	public void aLongDescriptionIsCutAtTheLimitWithoutBreakingTheHtml() {
		String description = "a&b ".repeat(1500);
		List<String> pieces = piecesOf(positionToPublish(List.of(11), description));
		assertEquals(pieces.toString(), 3, pieces.size());
		assertTrue(pieces.get(0).contains("Desenvolvedor Java Senior"));
		assertTrue(pieces.get(1).startsWith("<b>Descrição da vaga:</b>"));
		assertTrue(pieces.get(2).contains("<b>RECRUTADOR, GRATUITAMENTE"));
		for (String piece : pieces) {
			assertTrue(piece.length() <= 4096);
		}
		String cutPiece = pieces.get(1);
		int lastAmpersand = cutPiece.lastIndexOf('&');
		assertTrue(cutPiece.substring(lastAmpersand), cutPiece.substring(lastAmpersand).startsWith("&amp;"));
	}

	private static CcpJsonRepresentation atTheHour(int hour) {
		return CcpOtherConstants.EMPTY_JSON.put(VisBusinessPublishPositionsInTheGroups.Fields.publishingHour, hour);
	}

	private CcpJsonRepresentation storedPosition(CcpJsonRepresentation position) {
		CcpJsonRepresentation key = position.getJsonPiece(VisEntityPosition.Fields.recruiter, VisEntityPosition.Fields.title, VisEntityPosition.Fields.yearMonth);
		return VisEntityPosition.ENTITY.getOneById(key);
	}

	private long publishedWithTitle(String title) {
		return RecordingHtmlMessenger.SENT.stream().filter(sent -> sent.contains(title)).count();
	}

	/** A position saved without the hour of the publishing in the groups keeps 10, as an integer (since 2026-12-02). */
	@Test
	public void aPositionSavedWithoutThePublishingHourIsPublishedAtTen() {
		CcpJsonRepresentation position = this.position("Vaga sem hora " + this.now, "none", true, anEmailContact());
		CcpJsonRepresentation stored = this.storedPosition(position);
		assertEquals(stored.toString(), Integer.valueOf(10), stored.getAsIntegerNumber(VisEntityPosition.Fields.publishingHour));
		assertEquals(10, VisBusinessPutPositionPublishingHourDefault.getPublishingHour(CcpOtherConstants.EMPTY_JSON));
	}

	/** The hour of the publishing goes from 0 to 23: the validation of the field refuses any other (since 2026-12-02). */
	@Test
	public void theHourOfThePublishingGoesFromZeroToTwentyThree() {
		for (int hour : new int[] {-1, 24}) {
			try {
				this.position("Vaga hora " + hour + " " + this.now, "none", true, anEmailContact(), List.of(), hour);
				fail("the hour " + hour + " was accepted");
			} catch (RuntimeException expected) {
				this.savedPositions.removeIf(saved -> saved.getAsString(VisEntityPosition.Fields.title).startsWith("Vaga hora " + hour));
			}
		}
		CcpJsonRepresentation midnight = this.position("Vaga hora zero " + this.now, "none", true, anEmailContact(), List.of(), 0);
		CcpJsonRepresentation lastHour = this.position("Vaga hora 23 " + this.now, "none", true, anEmailContact(), List.of(), 23);
		assertEquals(Integer.valueOf(0), this.storedPosition(midnight).getAsIntegerNumber(VisEntityPosition.Fields.publishingHour));
		assertEquals(Integer.valueOf(23), this.storedPosition(lastHour).getAsIntegerNumber(VisEntityPosition.Fields.publishingHour));
	}

	/** The run of each hour publishes only the positions of that hour (since 2026-12-02). */
	@Test
	public void theRunOfEachHourPublishesOnlyThePositionsOfThatHour() {
		String title = "Vaga das 15 " + this.now;
		this.position(title, "none", true, anEmailContact(), List.of(), 15);
		refresh("jn_grouper");
		CcpJsonRepresentation atTen = VisBusinessPublishPositionsInTheGroups.INSTANCE.execute(atTheHour(10));
		assertEquals(atTen.toString(), 0, this.publishedWithTitle(title));
		CcpJsonRepresentation atFifteen = VisBusinessPublishPositionsInTheGroups.INSTANCE.execute(atTheHour(15));
		assertTrue(atFifteen.toString() + RecordingHtmlMessenger.SENT, this.publishedWithTitle(title) > 0);
	}

	/** A resume that forbids the company of the recruiter of the position does not go to it (since 2026-11-27). */
	@Test
	public void aResumeThatForbidsTheCompanyOfThePositionDoesNotGoToIt() {
		String title = "Vaga instantanea proibida " + this.now;
		this.position(title, "instantly", false, anEmailContact());
		refresh("vis_position");
		CcpJsonRepresentation forbidding = this.resumeNotSaved("proibe").put(VisEntityResume.Fields.notAllowedCompany, List.of("empresa-teste.com.br"));
		VisEntityResume.ENTITY.save(forbidding);
		this.savedResumes.add(forbidding);
		assertEquals(RecordingEmailSender.SENT.toString(), 0, this.sentWithSubject("Cv recebido para a vaga " + title));
	}

	/** Who unsubscribed receives no e-mail of the resumes of their positions (since 2026-11-27). */
	@Test
	public void anUnsubscribedRecruiterGetsNoEmailOfThePosition() {
		// the unsubscription comes after the position: saving a position takes the recruiter out of the unsubscribed ones
		String title = "Vaga instantanea descadastrada " + this.now;
		this.position(title, "instantly", false, anEmailContact());
		refresh("vis_position");
		CcpJsonRepresentation unsubscription = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiterUnsubscribed.Fields.email, this.resumesEmail);
		VisEntityRecruiterUnsubscribed.ENTITY.save(unsubscription);
		try {
			this.resume("descadastrado");
			assertEquals(RecordingEmailSender.SENT.toString(), 0, this.sentWithSubject("Cv recebido para a vaga " + title));
		} finally {
			VisEntityRecruiterUnsubscribed.ENTITY.delete(unsubscription);
		}
	}

	@Test
	public void theDailyProcessSendsTheResumesOfTheLastDayAndKeepsTheWholeList() {
		String title = "Vaga diaria " + this.now;
		this.position(title, "daily", false, anEmailContact());
		this.resume("diario");
		refresh("vis_position", "vis_resume", "jn_grouper");
		assertTrue("the recruiter of the position leaves the daily e-mail of every resume",
				VisBusinessSendResumesToRecruiters.getRecruitersWithPositions().contains(this.resumesEmail.toLowerCase()));
		CcpJsonRepresentation counters = VisBusinessSendDailyResumesOfThePositions.INSTANCE.execute(CcpOtherConstants.EMPTY_JSON);
		// a resume of an earlier run of this test, saved in the last 24 hours, may match the position too
		String expected = "[" + this.resumesEmail + "] | ";
		List<String> ofThePosition = RecordingEmailSender.SENT.stream().filter(sent -> sent.startsWith(expected) && sent.endsWith(" Cvs recebidos para a vaga " + title)).toList();
		assertEquals(counters.toString() + RecordingEmailSender.SENT, 1, ofThePosition.size());
		CcpJsonRepresentation listKey = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityPositionResumes.Fields.email, this.resumesEmail)
				.put(VisEntityPositionResumes.Fields.yearMonth, VisPositionOfTheRecruiter.getCurrentYearMonth())
				.put(VisEntityPositionResumes.Fields.title, title);
		CcpJsonRepresentation list = VisEntityPositionResumes.ENTITY.getOneById(listKey);
		int total = list.getAsJsonList(VisEntityPositionResumes.Fields.resumes).size();
		assertEquals("the subject counts the whole list", expected + total + " Cvs recebidos para a vaga " + title, ofThePosition.get(0));
		String message = RecordingEmailSender.MESSAGES.stream().filter(sent -> sent.contains(title)).findFirst().orElse("");
		assertTrue("the opening links the list of the position", message.contains("/meu-recrutamento/curriculos-da-vaga?email="));
	}

	@Test
	public void thePositionOfTheDayIsPublishedInItsGroupsInTwoMessagesWhenItIsLong() {
		String title = "Vaga dos grupos " + this.now;
		List<CcpJsonRepresentation> contacts = new ArrayList<>();
		for (int index = 0; index < 9; index++) {
			contacts.add(new CcpJsonRepresentation("{\"type\":\"link\",\"value\":\"https://empresa-teste.com.br/vagas/" + "x".repeat(450) + index + "\"}"));
		}
		this.position(title, "none", true, contacts);
		refresh("jn_grouper");
		VisBusinessPublishPositionsInTheGroups.INSTANCE.execute(atTheHour(10));
		List<String> ofThePosition = new ArrayList<>();
		for (int index = 0; index < RecordingHtmlMessenger.SENT.size(); index++) {
			String sent = RecordingHtmlMessenger.SENT.get(index);
			boolean first = sent.contains(title);
			if (false == first) {
				continue;
			}
			ofThePosition.add(sent);
			ofThePosition.add(RecordingHtmlMessenger.SENT.get(index + 1));
			break;
		}
		assertEquals(RecordingHtmlMessenger.SENT.toString(), 2, ofThePosition.size());
		String firstPiece = ofThePosition.get(0);
		String secondPiece = ofThePosition.get(1);
		assertTrue(firstPiece, firstPiece.contains("<b>ENVIO SEU CURRICULO PARA 2.000 RHS") && firstPiece.contains("/meus-dados/sobre-mim\">BASTA CLICAR AQUI</a></b>"));
		assertTrue("no salary in the message", false == firstPiece.contains("99000") && false == firstPiece.contains("99.000"));
		assertTrue(firstPiece.split(" \\| ", 3)[2].length() <= 4096);
		String firstChat = firstPiece.split(" \\| ")[0];
		assertTrue("the first piece answers no message", firstPiece.startsWith(firstChat + " | 0 | "));
		assertTrue(secondPiece, secondPiece.startsWith(firstChat + " | ") && false == secondPiece.startsWith(firstChat + " | 0 | "));
		assertTrue(secondPiece.contains("<b>RECRUTADOR, GRATUITAMENTE") && secondPiece.contains("/meu-recrutamento/vagas\">BASTA CLICAR AQUI</a></b>"));
	}
}
