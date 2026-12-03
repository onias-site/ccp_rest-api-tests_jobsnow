package com.jb.business.bots.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.decorators.CcpTimeDecorator;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.dependency.injection.CcpInstanceProvider;
import com.ccp.especifications.db.bulk.CcpBulkEntityOperationType;
import com.ccp.especifications.db.bulk.CcpBulkItem;
import com.ccp.especifications.db.utils.entity.decorators.annotations.operations.CcpAfterInsertFromMainEntity;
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
import com.jn.business.messages.JnMessageType;
import com.jn.business.messages.JnMessageType.InstantMessengerApiFields;
import com.jn.entities.JnEntityInstantMessengerUser;
import com.jn.json.fields.validation.JnJsonCommonsFields;
import com.jn.json.fields.validation.JnJsonInstantMessengerFields;
import com.jn.utils.JnSystemProperties;
import com.vis.business.recruiter.resumes.VisRecruiterResumesFields;
import com.vis.business.recruiter.resumes.VisResumeOwnerNoticesProbe;
import com.vis.business.resume.VisBusinessTellTheOwnersAboutTheJobPosting;
import com.vis.business.resume.VisBusinessTellTheOwnersAboutTheSending;
import com.vis.entities.VisEntityJobPosting;
import com.vis.entities.VisEntityResume;
import com.vis.entities.VisEntityResumeMessage;
import com.vis.json.fields.validation.VisResumeMessageTypes;

/**
 * The messages to the owner of a resume (since 2026-12-03) about a job posting of {@code vis_job_posting} that found the
 * resume (its whole text and the moment it was posted) and about the sending of the resume to a recruiter (the domain of
 * the recruiter, or the text of the freelancer): each one a record of {@code vis_resume_message}, sent through the user
 * bot, only to an owner with a chat in {@code jn_instant_messenger_user}.
 */
public class ResumeOwnerNoticesTest {

	private static final FakeInstantMessenger TELEGRAM = new FakeInstantMessenger();

	static {
		CcpInstanceProvider<CcpInstantMessenger> telegram = () -> TELEGRAM;
		CcpInstanceProvider<CcpEmailProvider> email = () -> new FakeEmailSender();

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
				telegram,
				email
		);
	}

	private static final Long OWNER_CHAT = 987654323L;

	private static final String MATCH = ", pois deu \"match\" com uma vaga compatível";

	private final long run = System.currentTimeMillis();

	private final List<String> owners = new ArrayList<>();

	/** Saves the templates and the texts again, so that the index follows what is declared in java. */
	@BeforeClass
	public static void resaveTheSeeds() {
		List<CcpBulkItem> records = VisEntityResumeMessage.INSTANCE.getFirstRecordsToInsert();
		for (CcpBulkItem record : records) {
			boolean scripted = record.operation != CcpBulkEntityOperationType.create;
			if(scripted) {
				continue;
			}
			record.entity.save(record.json);
		}
	}

	@Before
	public void clearTheMessages() {
		TELEGRAM.sentMessages.clear();
		this.deleteTheMessagesOfTheOwner();
	}

	@After
	public void deleteWhatTheTestCreated() {
		for (String owner : this.owners) {
			JnEntityInstantMessengerUser.ENTITY.delete(CcpOtherConstants.EMPTY_JSON.put(JnEntityInstantMessengerUser.Fields.email, owner));
		}
		this.deleteTheMessagesOfTheOwner();
	}

	@Test
	public void theOwnerIsToldTheCompanyOfTheRecruiterTheResumeWasSentTo() {
		String ownerHash = this.saveTheChat("empresa", OWNER_CHAT);

		this.send("recrutadora" + this.run + "@Consultoria-Exemplo.com.br", ownerHash);

		String message = this.messageToTheOwner(VisResumeMessageTypes.resumeSentToRecruiter);
		assertEquals("Seu currículo acaba de ser enviado a um recrutador da consultoria / empresa consultoria-exemplo.com.br" + MATCH, message);
		this.assertSentThroughTheUserBot(message);
	}

	@Test
	public void aResumeSentToAFreelancerIsToldWithoutDomain() {
		String ownerHash = this.saveTheChat("freela", OWNER_CHAT);

		this.send("recrutador.freela" + this.run + "@gmail.com", ownerHash);

		String message = this.messageToTheOwner(VisResumeMessageTypes.resumeSentToRecruiter);
		assertEquals("Seu currículo acaba de ser enviado a um recrutador freelancer" + MATCH, message);
		this.assertSentThroughTheUserBot(message);
	}

	@Test
	public void anOwnerWithoutChatIsNotToldAboutTheSending() {
		String ownerHash = this.saveTheChat("semchat", 0L);

		this.send("recrutadora.semchat" + this.run + "@empresa-exemplo.com.br", ownerHash);

		assertFalse(VisEntityResumeMessage.ENTITY.exists(this.messageKey(0L, VisResumeMessageTypes.resumeSentToRecruiter)));
		assertTrue(TELEGRAM.sentMessages.toString(), TELEGRAM.sentMessages.isEmpty());
	}

	/** Only the rows the e-mail showed are told, each one by the owner of its resume. */
	@Test
	public void onlyTheRowsOfTheEmailWithAKnownOwnerAreTold() {
		String ownerHash = this.saveTheChat("linhas", OWNER_CHAT);
		Map<String, String> emailHashByResumeId = new HashMap<>();
		emailHashByResumeId.put("resume-of-the-owner", ownerHash);
		List<CcpJsonRepresentation> rows = Arrays.asList(
				CcpOtherConstants.EMPTY_JSON.put(VisRecruiterResumesFields.resumeId, "resume-of-the-owner"),
				CcpOtherConstants.EMPTY_JSON.put(VisRecruiterResumesFields.resumeId, "resume-of-nobody"));

		VisResumeOwnerNoticesProbe.tellTheOwnersAboutTheSending("recrutadora.linhas" + this.run + "@empresa-exemplo.com.br", rows, emailHashByResumeId);

		String message = this.messageToTheOwner(VisResumeMessageTypes.resumeSentToRecruiter);
		assertEquals("Seu currículo acaba de ser enviado a um recrutador da consultoria / empresa empresa-exemplo.com.br" + MATCH, message);
	}

	@Test
	public void theOwnerIsToldTheWholeTextAndTheMomentOfTheJobPosting() {
		String ownerHash = this.saveTheChat("vaga", OWNER_CHAT);
		String description = "Vaga de Java Senior " + this.run + "\nRemoto, PJ.\nContato: rh@empresa-exemplo.com.br " + "x".repeat(4800);
		long timestamp = 1_764_770_400_000L;

		this.jobPosting(description, timestamp, ownerHash);

		String date = new CcpTimeDecorator(timestamp).getFormattedDateTime("dd/MM/yyyy HH:mm:ss");
		String message = this.messageToTheOwner(VisResumeMessageTypes.newJobPostingForYourResume);
		assertEquals("Às " + date + " foi postada uma vaga compatível com o seu currículo:\n\n" + description, message);
		this.assertSentThroughTheUserBot(message);
	}

	@Test
	public void aJobPostingWithoutResumesTellsNobody() {
		this.saveTheChat("semcv", OWNER_CHAT);
		CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityJobPosting.Fields.description, "Vaga sem curriculos " + this.run);

		VisBusinessTellTheOwnersAboutTheJobPosting.INSTANCE.execute(jobPosting);

		assertFalse(VisEntityResumeMessage.ENTITY.exists(this.messageKey(OWNER_CHAT, VisResumeMessageTypes.newJobPostingForYourResume)));
	}

	/** The insertion of a job posting runs the message to the owners (a refused job posting is not inserted). */
	@Test
	public void theInsertionOfAJobPostingTellsTheOwners() {
		CcpAfterInsertFromMainEntity afterInsert = VisEntityJobPosting.class.getAnnotation(CcpAfterInsertFromMainEntity.class);
		List<Class<?>> businesses = Arrays.asList(afterInsert.execute());
		assertTrue(businesses.toString(), businesses.contains(VisBusinessTellTheOwnersAboutTheJobPosting.class));
	}

	private void send(String recruiterEmail, String ownerHash) {
		CcpJsonRepresentation sending = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessTellTheOwnersAboutTheSending.Fields.recruiterEmail, recruiterEmail)
				.put(VisBusinessTellTheOwnersAboutTheSending.Fields.resumeEmails, Arrays.asList(ownerHash));
		VisBusinessTellTheOwnersAboutTheSending.INSTANCE.execute(sending);
	}

	private void jobPosting(String description, long timestamp, String ownerHash) {
		CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityJobPosting.Fields.description, description)
				.put(VisEntityJobPosting.Fields.timestamp, (double) timestamp)
				.put(VisEntityJobPosting.Fields.resumeIds, Arrays.asList(ownerHash));
		VisBusinessTellTheOwnersAboutTheJobPosting.INSTANCE.execute(jobPosting);
	}

	private void assertSentThroughTheUserBot(String message) {
		// the delivery through the user bot needs its token in application_properties, which a local machine may not have
		String userBotToken = JnSystemProperties.INSTANCE.getSystemInnerProperty(InstantMessengerApiFields.bots, JnMessageType.JnBotType.user);
		boolean userBotConfigured = false == userBotToken.isEmpty();
		if(userBotConfigured) {
			CcpJsonRepresentation sent = TELEGRAM.lastMessageFor(OWNER_CHAT);
			assertEquals(TELEGRAM.sentMessages.toString(), message, sent.getAsString(JnJsonCommonsFields.message));
			assertEquals(JnMessageType.JnBotType.user.name(), sent.getAsString(JnJsonInstantMessengerFields.botName));
		}
	}

	/**
	 * Saves the chat of the e-mail of an owner in jn_instant_messenger_user when the chat is greater than zero, and returns
	 * the hash of the e-mail, as the resumes keep it.
	 */
	private String saveTheChat(String who, Long chatId) {
		String owner = "dono.aviso." + who + this.run + "@teste.com";
		this.owners.add(owner);
		CcpJsonRepresentation resumeKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityResume.Fields.email, owner);
		CcpJsonRepresentation handledKey = VisEntityResume.ENTITY.getJsonWithHandledPrimaryKey(resumeKey);
		String ownerHash = handledKey.getAsString(VisEntityResume.Fields.email);
		boolean withoutChat = chatId <= 0;
		if(withoutChat) {
			return ownerHash;
		}
		CcpJsonRepresentation instantMessengerUser = CcpOtherConstants.EMPTY_JSON
				.put(JnEntityInstantMessengerUser.Fields.email, owner)
				.put(JnEntityInstantMessengerUser.Fields.chatId, chatId);
		JnEntityInstantMessengerUser.ENTITY.save(instantMessengerUser);
		return ownerHash;
	}

	private CcpJsonRepresentation messageKey(Long chatId, VisResumeMessageTypes messageType) {
		return CcpOtherConstants.EMPTY_JSON
				.put(VisEntityResumeMessage.Fields.chatId, chatId)
				.put(VisEntityResumeMessage.Fields.messageType, messageType);
	}

	private String messageToTheOwner(VisResumeMessageTypes messageType) {
		CcpJsonRepresentation stored = VisEntityResumeMessage.ENTITY.getOneById(this.messageKey(OWNER_CHAT, messageType));
		String message = stored.getAsString(VisEntityResumeMessage.Fields.message);
		return message;
	}

	private void deleteTheMessagesOfTheOwner() {
		for (VisResumeMessageTypes messageType : Arrays.asList(VisResumeMessageTypes.resumeSentToRecruiter, VisResumeMessageTypes.newJobPostingForYourResume)) {
			VisEntityResumeMessage.ENTITY.delete(this.messageKey(OWNER_CHAT, messageType));
			VisEntityResumeMessage.ENTITY.delete(this.messageKey(0L, messageType));
		}
	}
}
