package com.jb.business.bots.engine;

import static org.junit.Assert.fail;

import com.ccp.flow.CcpErrorFlowDisturb;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.decorators.CcpFieldName;
import com.ccp.decorators.CcpTimeDecorator;
import com.ccp.especifications.db.utils.entity.decorators.engine.CcpEntityMetaData;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.dependency.injection.CcpInstanceProvider;
import com.ccp.especifications.db.bulk.CcpBulkEntityOperationType;
import com.ccp.especifications.db.bulk.CcpBulkItem;
import com.ccp.especifications.db.utils.entity.CcpEntity;
import com.ccp.especifications.db.utils.entity.decorators.ElasticsearchLocal;
import com.ccp.especifications.db.utils.entity.decorators.interfaces.CcpEntityConfigurator;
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
import com.jb.entities.JbEntityBot;
import com.jb.entities.JbEntityBotCommandStepSession;
import com.jn.entities.JnEntityBotCommand;
import com.jn.entities.JnEntityBotCommandName;
import com.jn.entities.JnEntityBotCommandStep;
import com.jn.entities.JnEntityBotCommandStepEndMessage;
import com.jn.json.fields.validation.JnJsonCommonsFields;
import com.jn.json.fields.validation.JnJsonInstantMessengerFields;
import com.jn.entities.JnEntityGrouper;
import com.jn.utils.JnGroupers;
import com.ccp.especifications.db.utils.entity.decorators.enums.CcpEntityExpurgableOptions;
import com.vis.business.job.posting.VisBusinessReportTheJobPostingTotals;
import com.vis.business.job.posting.VisJobPostingReportSystemParameters;
import com.vis.messages.VisMessages;
import com.vis.business.job.posting.VisBusinessFindTheMostCoveredSkills;
import com.vis.business.job.posting.VisBusinessJobPostingsOfTheResume;
import com.vis.business.job.posting.VisBusinessSaveTheResumeFilterOfTheJobPosting;
import com.vis.business.resume.filter.VisBusinessCountTheResumesOfTheFilter;
import com.vis.business.job.posting.VisBusinessJobPostingPublishingMessage;
import com.vis.business.job.posting.VisBusinessPublishJobPostingsOfTheHour;
import com.vis.business.job.posting.VisBusinessRegisterTheRecruitersOfTheJobPosting;
import com.vis.business.job.posting.VisBusinessFindTheSkillsOfTheJobPosting;
import com.vis.business.skill.VisSkillDictionary;
import com.vis.business.telegram.VisSkillWordsInMemory;
import com.vis.business.telegram.VisTelegramContact;
import com.vis.json.fields.validation.VisJsonCommonsFields;
import com.jn.entities.JnEntityDisposableRecord;
import com.vis.entities.VisEntityJobPosting;
import com.vis.entities.VisEntityRecruiter;
import com.vis.entities.VisEntityJobPostingEmailRecipient;
import com.vis.entities.VisEntityRecruiterResumes;
import com.vis.entities.VisEntityRecruiterSignUpReturn;
import com.vis.entities.VisEntityRecruiterUnsubscribed;
import com.vis.entities.VisEntityResume;
import com.vis.entities.VisEntityResumeFilterDescription;
import com.vis.entities.VisEntityVirtualInsertionDayCounter;
import com.vis.entities.VisEntityVirtualInsertionMonthCounter;
import com.vis.entities.VisEntityVirtualJobPostingHour;
import com.vis.entities.VisEntityVirtualResumeJobPostingWeek;
import com.vis.entities.VisEntityVirtualSkillJobPostingWeek;
import com.vis.json.transformers.VisJobPostingHourCombinations;
import com.vis.json.transformers.VisJobPostingResumeWeekCombinations;
import com.vis.json.transformers.VisJobPostingSkillWeekCombinations;
import com.vis.json.transformers.VisJsonTransformerJobPostingId;

/**
 * {@code /saveJobPosting} of the support bot (since 2026-11-26): the bot asks for the text of a job posting, refuses a
 * text out of 100 to 5,000 characters, and saves it in {@code vis_job_posting}; before the save, the skills of the text
 * are found, crossed in the groups of the resumes by skill, searched as the required skills of the screen
 * {@code curriculos/buscar} and the text is shared there under {@code curriculos@onias.site}. The record is the child of
 * the group of its day and of its millisecond modulo 24. The queue of the entity runs in the thread of the test
 * ({@code syncMensageriaListener}).
 */
public class SaveJobPostingThroughSupportBotTest {

	private static final FakeInstantMessenger TELEGRAM = new FakeInstantMessenger();

	private static final FakeEmailSender EMAIL_INBOX = new FakeEmailSender();

	static {
		CcpInstanceProvider<CcpInstantMessenger> telegram = () -> TELEGRAM;
		CcpInstanceProvider<CcpEmailProvider> email = () -> EMAIL_INBOX;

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

	private static final Long SUPPORT_CHAT = 751717896L;

	private static final String SHARING_EMAIL = "curriculos@onias.site";

	private final long run = System.currentTimeMillis();

	private final List<CcpJsonRepresentation> savedResumes = new ArrayList<>();

	private final List<CcpJsonRepresentation> savedJobPostings = new ArrayList<>();

	private final List<String> recruiterEmails = new ArrayList<>();

	@BeforeClass
	public static void resaveBotConfiguration() {
		List<CcpEntityConfigurator> configurators = Arrays.asList(JbEntityBot.INSTANCE, JnEntityBotCommand.INSTANCE, JnEntityBotCommandStep.INSTANCE, JnEntityBotCommandStepEndMessage.INSTANCE, JnEntityBotCommandName.INSTANCE, VisEntityJobPosting.INSTANCE, VisEntityRecruiterSignUpReturn.INSTANCE);
		for (CcpEntityConfigurator configurator : configurators) {
			List<CcpBulkItem> records = configurator.getFirstRecordsToInsert();
			for (CcpBulkItem record : records) {
				boolean scripted = record.operation != CcpBulkEntityOperationType.create;
				if(scripted) {
					continue;
				}
				record.entity.save(record.json);
			}
		}
		// the engine finds the commands of the bot by a query when it starts: the new command must be visible to it
		String commandsIndex = JnEntityBotCommand.ENTITY.getEntityMetaData().entityName;
		ElasticsearchLocal.refresh(commandsIndex);
	}

	@Before
	public void clearTheBotSession() {
		CcpJsonRepresentation session = CcpOtherConstants.EMPTY_JSON
				.put(JnJsonInstantMessengerFields.botName, JbBotType.support)
				.put(JnJsonInstantMessengerFields.chatId, SUPPORT_CHAT);
		JbEntityBotCommandStepSession.ENTITY.delete(session);
		TELEGRAM.sentMessages.clear();
		// a job posting goes on only when its text is a new description of its filters, and a description lasts a day:
		// the ones shared under the e-mail of the job postings by earlier tests and runs would refuse the job postings
		CcpJsonRepresentation sharingKey = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityResumeFilterDescription.Fields.filterId, "0")
				.put(VisEntityResumeFilterDescription.Fields.email, SHARING_EMAIL);
		CcpJsonRepresentation handledSharingKey = VisEntityResumeFilterDescription.ENTITY.getJsonWithHandledPrimaryKey(sharingKey);
		String sharingEmailHash = handledSharingKey.getAsString(VisEntityResumeFilterDescription.Fields.email);
		String descriptionsIndex = VisEntityResumeFilterDescription.ENTITY.getEntityMetaData().entityName;
		// the text of the test before may not be searchable yet: without the refresh the delete by query misses it
		ElasticsearchLocal.refresh(descriptionsIndex);
		ElasticsearchLocal.deleteWhere(descriptionsIndex, VisEntityResumeFilterDescription.Fields.email.name(), sharingEmailHash);
		// disposable by day since 2026-11-28: the copy of a text in jn_disposable_record keeps it for 24 hours
		String copiesIndex = JnEntityDisposableRecord.ENTITY.getEntityMetaData().entityName;
		ElasticsearchLocal.refresh(copiesIndex);
		ElasticsearchLocal.deleteWhere(copiesIndex, JnJsonCommonsFields.entity.name(), descriptionsIndex);
	}

	@After
	public void deleteWhatTheTestCreated() {
		for (CcpJsonRepresentation resumeKey : this.savedResumes) {
			VisEntityResume.ENTITY.deleteAnyWhere(resumeKey);
		}
		for (CcpJsonRepresentation jobPosting : this.savedJobPostings) {
			VisEntityJobPosting.ENTITY.delete(jobPosting);
		}
		for (String recruiterEmail : this.recruiterEmails) {
			CcpJsonRepresentation recruiterKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, recruiterEmail);
			VisEntityRecruiter.ENTITY.deleteAnyWhere(recruiterKey);
			VisEntityRecruiterResumes.ENTITY.delete(recruiterKey);
			CcpJsonRepresentation recipientKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPostingEmailRecipient.Fields.email, recruiterEmail);
			VisEntityJobPostingEmailRecipient.ENTITY.delete(recipientKey);
			CcpJsonRepresentation unsubscribedKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiterUnsubscribed.Fields.email, recruiterEmail);
			VisEntityRecruiterUnsubscribed.ENTITY.delete(unsubscribedKey);
			CcpJsonRepresentation signUpReturnKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiterSignUpReturn.Fields.email, recruiterEmail);
			VisEntityRecruiterSignUpReturn.ENTITY.delete(signUpReturnKey);
		}
	}

	/**
	 * The dictionary has as a skill only the skill of an item: a name that appears only as a parent (an old name of a
	 * renamed skill) is not one, in any case.
	 */
	@Test
	public void aNameOnlyInTheParentsIsNotASkillOfTheDictionary() {
		CcpJsonRepresentation item = CcpOtherConstants.EMPTY_JSON
				.put(VisJsonCommonsFields.word, "RESTFUL")
				.put(VisJsonCommonsFields.skill, "REST")
				.put(VisJsonCommonsFields.parent, List.of("OLDINTEGRATION"));
		VisSkillWordsInMemory words = new VisSkillWordsInMemory(List.of(item));
		assertTrue(words.hasTheSkill("rest"));
		assertFalse(words.hasTheSkill("OLDINTEGRATION"));
		assertTrue("still the parent in the hierarchy", words.getSkillAndItsDescendants("OLDINTEGRATION").contains("REST"));
	}

	/**
	 * Every skill the first business passes on is a skill of the dictionary (a text of web services gave the old parent
	 * INTEGRATION, which no search finds, and so no resume at all; 2026-11-27).
	 */
	@Test
	public void theSkillsOfTheTextAreAllSkillsOfTheDictionary() {
		String text = "Vaga " + this.run + " para pessoa desenvolvedora Java com APIs REST, SOAP, microsservicos, Spring Boot, SQL, Docker e Git, contrato CLT, remoto.";
		CcpJsonRepresentation json = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPosting.Fields.description, text);
		CcpJsonRepresentation withTheSkills = VisBusinessFindTheSkillsOfTheJobPosting.INSTANCE.execute(json);
		List<String> requestedSkills = withTheSkills.getAsStringList(VisBusinessFindTheSkillsOfTheJobPosting.Fields.requestedSkills);
		assertTrue(requestedSkills.contains("REST"));
		VisSkillWordsInMemory words = VisSkillDictionary.getWords();
		for (String requestedSkill : requestedSkills) {
			assertTrue(requestedSkill, words.hasTheSkill(requestedSkill));
		}
	}

	/** The command, in Portuguese, asks for the text; a short text is asked again with its size. */
	@Test
	public void theBotAsksForTheTextAndRefusesAShortOne() {
		String question = this.operatorTypes("/salvarVaga");
		assertEquals("Digite o texto da vaga, de 100 a 3400 caracteres, com um meio de contato com o responsável por ela: WhatsApp, link do site para inscrição ou e-mail.", question);

		String refusal = this.operatorTypes("   vaga curta   ");
		assertEquals("O texto tem 10 caracteres. Digite o texto da vaga com 100 a 3400 caracteres.", refusal);

		// the session goes on in the step of the text: a valid text is accepted after the refusal
		String text = this.textWithSkills();
		String reply = this.operatorTypes(text);
		assertTrue(reply, reply.startsWith("A vaga foi recebida."));
		this.savedJobPostings.add(this.keyOf(text));
	}

	/** A text longer than 3,400 characters is refused with its size, and the session stays in the step of the text (since 2026-12-03). */
	@Test
	public void theBotRefusesATextLongerThanTheLimit() {
		this.operatorTypes("/salvarVaga");
		StringBuilder longText = new StringBuilder(this.textWithSkills());
		while (longText.length() <= 3400) {
			longText.append(" Rotina de desenvolvimento com entregas semanais.");
		}
		String tooLong = longText.substring(0, 3401);

		String refusal = this.operatorTypes(tooLong);

		assertEquals("O texto tem 3401 caracteres. Digite o texto da vaga com 100 a 3400 caracteres.", refusal);
		assertFalse("not saved", VisEntityJobPosting.ENTITY.exists(this.keyOf(tooLong)));
		assertTrue("the session stays in the step of the text", JbEntityBotCommandStepSession.ENTITY.exists(this.sessionKey()));
	}

	/**
	 * A text without a way to contact who is responsible for the job posting (a WhatsApp, a link of the site to apply or an
	 * e-mail) is not saved: the operator is told why and the session stays in the step of the text (since 2026-12-03).
	 */
	@Test
	public void theBotRefusesATextWithoutContact() {
		this.operatorTypes("/salvarVaga");
		String withoutContact = "Vaga " + this.run + " para pessoa desenvolvedora backend com Java, Spring Boot, SQL e Git, "
				+ "trabalhando com APIs REST, testes automatizados e metodologias ageis como Scrum.";

		String refusal = this.operatorTypes(withoutContact);

		assertEquals("A vaga não foi salva: o texto não tem meio de contato com o responsável por ela. Digite o texto da vaga com um WhatsApp, link do site para inscrição ou e-mail.", refusal);
		assertFalse("not saved", VisEntityJobPosting.ENTITY.exists(this.keyOf(withoutContact)));
		assertTrue("the session stays in the step of the text", JbEntityBotCommandStepSession.ENTITY.exists(this.sessionKey()));

		String text = this.textWithSkills();
		String reply = this.operatorTypes(text);
		this.savedJobPostings.add(this.keyOf(text));
		assertTrue(reply, reply.startsWith("A vaga foi recebida."));
	}

	/**
	 * The ways to contact who is responsible for the job posting that /salvarVaga takes: a WhatsApp (its link or a number
	 * told as WhatsApp), a link of a site or an e-mail; a bare phone number, or only links of Telegram and of the social
	 * networks, are not one.
	 */
	@Test
	public void theContactOfTheJobPostingIsAWhatsAppALinkOrAnEmail() {
		assertEquals("11987654321", VisTelegramContact.findEmailLinkOrWhatsApp("Envie seu currículo pelo WhatsApp (11) 98765-4321."));
		assertEquals("5511987654321", VisTelegramContact.findEmailLinkOrWhatsApp("Contato: +55 11 98765-4321 (whatsapp)"));
		assertEquals("https://wa.me/5511987654321", VisTelegramContact.findEmailLinkOrWhatsApp("Fale conosco em https://wa.me/5511987654321."));
		assertEquals("https://empresa.com.br/vagas/123", VisTelegramContact.findEmailLinkOrWhatsApp("Inscreva-se em https://empresa.com.br/vagas/123."));
		assertEquals("www.empresa.com.br/carreiras", VisTelegramContact.findEmailLinkOrWhatsApp("Inscrições: www.empresa.com.br/carreiras"));
		assertEquals("rh@empresa.com.br", VisTelegramContact.findEmailLinkOrWhatsApp("Currículos para rh@empresa.com.br"));
		assertEquals("", VisTelegramContact.findEmailLinkOrWhatsApp("Ligue para (11) 98765-4321."));
		assertEquals("", VisTelegramContact.findEmailLinkOrWhatsApp("Siga https://t.me/vagas e https://instagram.com/empresa"));
		assertEquals("11987654321", VisTelegramContact.find("Ligue para (11) 98765-4321."));
	}

	/**
	 * The command is a loop (since 2026-11-27): after each saving the session stays in the step of the text and the next
	 * text is another job posting, until /sair removes the session.
	 */
	@Test
	public void theBotKeepsReceivingJobPostingsUntilTheOperatorExits() {
		this.operatorTypes("/salvarVaga");
		String firstText = this.textWithSkills();
		String firstReply = this.operatorTypes(firstText);
		this.savedJobPostings.add(this.keyOf(firstText));
		assertTrue(firstReply, firstReply.endsWith("Envie a próxima vaga ou digite /sair para encerrar."));
		assertTrue("the session stays in the step of the text", JbEntityBotCommandStepSession.ENTITY.exists(this.sessionKey()));

		String secondText = this.textWithOtherSkills();
		String secondReply = this.operatorTypes(secondText);
		this.savedJobPostings.add(this.keyOf(secondText));
		assertEquals(firstReply, secondReply);
		assertTrue("the second text was saved too", VisEntityJobPosting.ENTITY.exists(this.keyOf(secondText)));

		this.operatorTypes("/sair");
		assertFalse("/sair ends the loop", JbEntityBotCommandStepSession.ENTITY.exists(this.sessionKey()));
	}

	private static final String NEXT_JOB_POSTING = "\n\nEnvie a próxima vaga ou digite /sair para encerrar.";

	/**
	 * A text that is only an e-mail is not a job posting (since 2026-12-02): it runs /salvarRh, whose reply comes with the
	 * question of the next job posting, and the session stays in the step of the text, which takes the next job posting.
	 */
	@Test
	public void aTextThatIsOnlyAnEmailSavesTheRecruiterAndGoesBackToTheJobPostings() {
		String recruiterEmail = "novo.rh." + this.run + "@empresateste.com.br";
		this.recruiterEmails.add(recruiterEmail);
		this.operatorTypes("/salvarVaga");

		String reply = this.operatorTypes("  Novo.RH." + this.run + "@EmpresaTeste.com.br  ");

		assertEquals("O recrutador " + recruiterEmail + " foi cadastrado." + NEXT_JOB_POSTING, reply);
		CcpJsonRepresentation recruiterKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, recruiterEmail);
		CcpJsonRepresentation saved = VisEntityRecruiter.ENTITY.getOneById(recruiterKey);
		assertEquals(VisEntityRecruiter.Sources.support.name(), saved.getAsString(VisEntityRecruiter.Fields.source));
		assertTrue("the session stays in the step of the text", JbEntityBotCommandStepSession.ENTITY.exists(this.sessionKey()));

		String text = this.textWithSkills();
		String nextReply = this.operatorTypes(text);
		this.savedJobPostings.add(this.keyOf(text));
		assertTrue(nextReply, nextReply.startsWith("A vaga foi recebida."));
		assertTrue(VisEntityJobPosting.ENTITY.exists(this.keyOf(text)));
	}

	/**
	 * The e-mail of an active recruiter borrows the confirmation of the inactivation of /salvarRh: "Sim" inactivates and
	 * unsubscribes them, and the command goes back to the job postings.
	 */
	@Test
	public void theEmailOfAnActiveRecruiterAsksTheInactivationAndGoesBackToTheJobPostings() {
		String recruiterEmail = "ativo.rh." + this.run + "@empresateste.com.br";
		this.recruiterEmails.add(recruiterEmail);
		CcpJsonRepresentation recruiterKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, recruiterEmail);
		CcpJsonRepresentation loginRecruiter = recruiterKey.put(VisEntityRecruiter.Fields.source, VisEntityRecruiter.Sources.login.name());
		VisEntityRecruiter.ENTITY.save(com.vis.business.recruiter.VisBusinessPrepareRecruiter.INSTANCE.execute(loginRecruiter));
		this.operatorTypes("/salvarVaga");

		String question = this.operatorTypes(recruiterEmail);

		assertEquals("O e-mail " + recruiterEmail + " é de um recrutador ativo. Deseja inativar este recrutador? Se sim, ele também fica marcado como descadastrado e para de receber o e-mail de currículos.\n\nDigite \"Sim\" ou \"Não\"", question);
		assertTrue("nothing is written before the answer", VisEntityRecruiter.ENTITY.exists(recruiterKey));

		String notUnderstood = this.operatorTypes("talvez");
		assertEquals("Não entendi a resposta.\n\nDigite \"Sim\" ou \"Não\"", notUnderstood);

		String reply = this.operatorTypes("Sim");

		assertEquals("O recrutador " + recruiterEmail + " foi inativado e marcado como descadastrado." + NEXT_JOB_POSTING, reply);
		assertFalse(VisEntityRecruiter.ENTITY.exists(recruiterKey));
		assertTrue(VisEntityRecruiter.ENTITY.getTwinEntity().exists(recruiterKey));
		CcpJsonRepresentation unsubscribedKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiterUnsubscribed.Fields.email, recruiterEmail);
		assertTrue(VisEntityRecruiterUnsubscribed.ENTITY.exists(unsubscribedKey));

		String text = this.textWithSkills();
		String nextReply = this.operatorTypes(text);
		this.savedJobPostings.add(this.keyOf(text));
		assertTrue(nextReply, nextReply.startsWith("A vaga foi recebida."));
	}

	/**
	 * The e-mail of an inactive recruiter borrows the confirmation of the reactivation of /salvarRh: "Não" writes nothing,
	 * and the command goes back to the job postings; another e-mail, "Sim", reactivates.
	 */
	@Test
	public void theEmailOfAnInactiveRecruiterAsksTheReactivationAndGoesBackToTheJobPostings() {
		String recruiterEmail = "inativo.rh." + this.run + "@empresateste.com.br";
		this.recruiterEmails.add(recruiterEmail);
		CcpJsonRepresentation recruiterKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, recruiterEmail);
		CcpJsonRepresentation loginRecruiter = recruiterKey.put(VisEntityRecruiter.Fields.source, VisEntityRecruiter.Sources.login.name());
		VisEntityRecruiter.ENTITY.save(com.vis.business.recruiter.VisBusinessPrepareRecruiter.INSTANCE.execute(loginRecruiter));
		VisEntityRecruiter.ENTITY.delete(recruiterKey);
		CcpEntity twinEntity = VisEntityRecruiter.ENTITY.getTwinEntity();
		assertTrue(twinEntity.exists(recruiterKey));
		this.operatorTypes("/salvarVaga");

		String question = this.operatorTypes(recruiterEmail);
		assertTrue(question, question.startsWith("O e-mail " + recruiterEmail + " é de um recrutador inativo."));

		String refusal = this.operatorTypes("Não");
		assertEquals("O recrutador " + recruiterEmail + " continua inativo. Nada foi gravado." + NEXT_JOB_POSTING, refusal);
		assertTrue(twinEntity.exists(recruiterKey));

		this.operatorTypes(recruiterEmail);
		String reply = this.operatorTypes("Sim");
		assertEquals("O recrutador " + recruiterEmail + " estava inativo e foi reativado, agora com a origem support." + NEXT_JOB_POSTING, reply);
		assertTrue(VisEntityRecruiter.ENTITY.exists(recruiterKey));
		assertTrue("the session stays in the step of the text", JbEntityBotCommandStepSession.ENTITY.exists(this.sessionKey()));
	}

	/** /salvarRh itself is not changed by the borrowing: its conversation still ends the session. */
	@Test
	public void saveRecruiterStillEndsTheSession() {
		String recruiterEmail = "proprio.rh." + this.run + "@empresateste.com.br";
		this.recruiterEmails.add(recruiterEmail);

		String reply = this.operatorTypes("/salvarRh " + recruiterEmail);

		assertEquals("O recrutador " + recruiterEmail + " foi cadastrado.", reply);
		assertFalse(JbEntityBotCommandStepSession.ENTITY.exists(this.sessionKey()));
	}

	private CcpJsonRepresentation sessionKey() {
		return CcpOtherConstants.EMPTY_JSON
				.put(JnJsonInstantMessengerFields.botName, JbBotType.support)
				.put(JnJsonInstantMessengerFields.chatId, SUPPORT_CHAT);
	}

	/**
	 * A valid text is saved with the count and the averages of the search of its resumes, the link of the screen with the
	 * filters and the text shared under curriculos@onias.site, and is the child of the group of its day and hour.
	 */
	@Test
	public void theTextIsSavedWithItsResumesAndInTheGroupOfItsHour() {
		String text = this.textWithSkills();
		this.operatorTypes("/saveJobPosting");
		String reply = this.operatorTypes("  " + text + "  ");
		assertEquals("A vaga foi recebida. Em instantes ela será gravada, junto com os currículos que atendem ao maior número possível das habilidades dela. Envie a próxima vaga ou digite /sair para encerrar.", reply);

		CcpJsonRepresentation key = this.keyOf(text);
		this.savedJobPostings.add(key);
		CcpJsonRepresentation saved = VisEntityJobPosting.ENTITY.getOneById(key);
		System.out.println("JOB POSTING: " + saved.getJsonPiece(VisEntityJobPosting.Fields.postId, VisEntityJobPosting.Fields.linkToShowResumes, VisEntityJobPosting.Fields.resumesCount, VisEntityJobPosting.Fields.avgClt, VisEntityJobPosting.Fields.avgPj, VisEntityJobPosting.Fields.avgExperience));
		// the text without the spaces around it; only the fields of the entity are saved
		assertEquals(text, saved.getAsString(VisEntityJobPosting.Fields.description));
		assertFalse(saved.containsField(VisBusinessFindTheSkillsOfTheJobPosting.Fields.requestedSkills));
		assertFalse(saved.containsField(VisBusinessFindTheMostCoveredSkills.Fields.possibleSkills));
		assertTrue(saved.containsField(VisEntityJobPosting.Fields.resumesCount));

		// the link opens the screen with the filters of the search and the text shared by curriculos@onias.site
		String link = saved.getAsString(VisEntityJobPosting.Fields.linkToShowResumes);
		assertTrue(link, link.contains("/curriculos/buscar?filtro="));
		assertTrue(link, link.endsWith("&email=" + SHARING_EMAIL));
		String filterId = link.substring(link.indexOf("filtro=") + "filtro=".length(), link.indexOf("&email="));
		CcpJsonRepresentation descriptionKey = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityResumeFilterDescription.Fields.filterId, filterId)
				.put(VisEntityResumeFilterDescription.Fields.email, SHARING_EMAIL);
		CcpJsonRepresentation sharedText = VisEntityResumeFilterDescription.ENTITY.getOneById(descriptionKey);
		assertEquals(text, sharedText.getAsString(VisEntityResumeFilterDescription.Fields.description));

		// the child of the group of the day and of an hour still to come of the saving: the text and the id
		Long timestamp = saved.getAsLongNumber(JnJsonCommonsFields.timestamp);
		CcpTimeDecorator savingTime = new CcpTimeDecorator(timestamp);
		int hourOfTheSaving = Integer.parseInt(savingTime.getFormattedDateTime("HH"));
		// saved at 23h, the group is the midnight of the next day (since 2026-11-27)
		boolean lastHour = hourOfTheSaving == 23;
		CcpTimeDecorator dayOfTheGroup = lastHour ? new CcpTimeDecorator(timestamp + 3_600_000L) : savingTime;
		String day = dayOfTheGroup.getFormattedDateTime("yyyyMMdd");
		int expectedHour = lastHour ? 0 : hourOfTheSaving + 1 + (int) (timestamp % (23 - hourOfTheSaving));
		CcpJsonRepresentation groupOfTheHour = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityVirtualJobPostingHour.Fields.day, day)
				.put(VisEntityVirtualJobPostingHour.Fields.hour, expectedHour);
		String parentId = VisEntityVirtualJobPostingHour.ENTITY.calculateId(groupOfTheHour);
		String parentName = VisEntityVirtualJobPostingHour.ENTITY.getEntityMetaData().entityName;
		String childName = VisEntityJobPosting.ENTITY.getEntityMetaData().entityName;
		List<String> children = JnGroupers.getChildren(false, parentName, childName, parentId);
		String recordId = VisEntityJobPosting.ENTITY.calculateId(saved);
		boolean found = false;
		for (String childText : children) {
			CcpJsonRepresentation child = new CcpJsonRepresentation(childText);
			boolean thisRecord = recordId.equals(child.getAsString(JnJsonCommonsFields.id));
			if (thisRecord) {
				assertEquals(text, child.getAsString(VisEntityJobPosting.Fields.description));
				found = true;
			}
		}
		assertTrue("the job posting is not a child of the group of its hour", found);
	}

	/**
	 * A text with no skill known is refused (since 2026-11-27): the exception of the second business is handled, only
	 * logged, and the job posting is not saved; the e-mails of the text, registered by the first business, stay recruiters.
	 */
	@Test
	public void aTextWithoutSkillsIsNotSavedButItsRecruitersAre() {
		// lorem ipsum: no word of the dictionary of skills (a Portuguese text easily has one, "so" is SO)
		String recruiterEmail = "lorem." + this.run + "@empresa-exemplo.com.br";
		this.recruiterEmails.add(recruiterEmail);
		String text = "Lorem ipsum " + this.run + " dolor sit amet, consectetur adipiscing elit, sed do eiusmod tempor incididunt ut labore " + recruiterEmail + " magna aliqua.";
		this.operatorTypes("/saveJobPosting");
		this.operatorTypes(text);

		CcpJsonRepresentation key = this.keyOf(text);
		this.savedJobPostings.add(key);
		assertFalse("a text without skills is not saved", VisEntityJobPosting.ENTITY.exists(key));
		CcpJsonRepresentation recruiterKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, recruiterEmail);
		assertTrue("the recruiters are registered before the refusal", VisEntityRecruiter.ENTITY.exists(recruiterKey));
		CcpJsonRepresentation recipientKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPostingEmailRecipient.Fields.email, recruiterEmail);
		assertFalse("no e-mail went, no recipient is recorded", VisEntityJobPostingEmailRecipient.ENTITY.exists(recipientKey));
	}

	/**
	 * Since 2026-12-04 the job postings saved are counted by the day and by the month of their saving, in the groups of
	 * vis_job_posting of the counters by day and by month of insertion; a refused job posting, not written, counts nothing,
	 * and the delete through the entity subtracts (the weekly purge, by a query, does not).
	 */
	@Test
	public void theJobPostingsSavedAreCountedByTheDayAndTheMonthOfTheSaving() {
		CcpTimeDecorator now = new CcpTimeDecorator();
		String today = now.getFormattedDateTime("yyyyMMdd");
		String thisMonth = today.substring(0, 6);
		long todayBefore = counterOfTheDayGroup(today);
		long thisMonthBefore = counterOfTheMonthGroup(thisMonth);

		String text = this.textWithSkills();
		this.operatorTypes("/salvarVaga");
		this.operatorTypes(text);
		CcpJsonRepresentation key = this.keyOf(text);
		this.savedJobPostings.add(key);
		boolean saved = VisEntityJobPosting.ENTITY.exists(key);
		assertTrue(saved);
		long todayAfterTheSaving = counterOfTheDayGroup(today);
		long thisMonthAfterTheSaving = counterOfTheMonthGroup(thisMonth);
		assertEquals("the job postings saved today", todayBefore + 1, todayAfterTheSaving);
		assertEquals("the job postings saved this month", thisMonthBefore + 1, thisMonthAfterTheSaving);

		// lorem ipsum: no skill, the job posting is refused and not counted
		String refusedText = "Lorem ipsum " + this.run + " dolor sit amet, consectetur adipiscing elit, sed do eiusmod tempor incididunt ut labore et dolore magna aliqua.";
		this.operatorTypes(refusedText);
		CcpJsonRepresentation refusedKey = this.keyOf(refusedText);
		this.savedJobPostings.add(refusedKey);
		boolean refusedSaved = VisEntityJobPosting.ENTITY.exists(refusedKey);
		assertFalse(refusedSaved);
		long todayAfterTheRefusal = counterOfTheDayGroup(today);
		long thisMonthAfterTheRefusal = counterOfTheMonthGroup(thisMonth);
		assertEquals("a refused job posting is not counted", todayBefore + 1, todayAfterTheRefusal);
		assertEquals("a refused job posting is not counted", thisMonthBefore + 1, thisMonthAfterTheRefusal);

		VisEntityJobPosting.ENTITY.delete(key);
		long todayAfterTheDelete = counterOfTheDayGroup(today);
		long thisMonthAfterTheDelete = counterOfTheMonthGroup(thisMonth);
		assertEquals("the delete through the entity subtracts", todayBefore, todayAfterTheDelete);
		assertEquals("the delete through the entity subtracts", thisMonthBefore, thisMonthAfterTheDelete);
	}

	/**
	 * The daily report of 20:00 (since 2026-12-03) sends to each recipient of its parameter the totals of the day and of
	 * the month that the counters keep: the job postings saved, the recruiters registered and the e-mails sent.
	 */
	@Test
	public void theDailyReportSendsTheTotalsOfTheDayAndOfTheMonth() {
		String text = this.textWithSkills();
		this.operatorTypes("/salvarVaga");
		this.operatorTypes(text);
		CcpJsonRepresentation key = this.keyOf(text);
		this.savedJobPostings.add(key);
		assertTrue(VisEntityJobPosting.ENTITY.exists(key));

		CcpTimeDecorator now = new CcpTimeDecorator();
		String today = now.getFormattedDateTime("yyyyMMdd");
		String thisMonth = today.substring(0, 6);
		String recipient = VisJobPostingReportSystemParameters.recipients.getValues().get(0).trim();
		String templateId = VisMessages.VisReportTheJobPostingTotals.class.getName();
		EMAIL_INBOX.sentEmails.clear();

		CcpJsonRepresentation report = VisBusinessReportTheJobPostingTotals.INSTANCE.execute(CcpOtherConstants.EMPTY_JSON);
		assertEquals(counterOfTheDayGroup(today), (long) report.getAsLongNumber(VisBusinessReportTheJobPostingTotals.Fields.dayJobPostings));
		assertEquals(counterOfTheMonthGroup(thisMonth), (long) report.getAsLongNumber(VisBusinessReportTheJobPostingTotals.Fields.monthJobPostings));
		assertEquals(counterOfTheDayGroup(today + "-recruiters"), (long) report.getAsLongNumber(VisBusinessReportTheJobPostingTotals.Fields.dayRecruiters));
		assertEquals(counterOfTheMonthGroup(thisMonth + "-recruiters"), (long) report.getAsLongNumber(VisBusinessReportTheJobPostingTotals.Fields.monthRecruiters));
		assertEquals(counterOfTheDayGroup(today + "-emails"), (long) report.getAsLongNumber(VisBusinessReportTheJobPostingTotals.Fields.dayEmails));
		assertEquals(counterOfTheMonthGroup(thisMonth + "-emails"), (long) report.getAsLongNumber(VisBusinessReportTheJobPostingTotals.Fields.monthEmails));
		assertTrue("one job posting saved now at least", report.getAsLongNumber(VisBusinessReportTheJobPostingTotals.Fields.dayJobPostings) >= 1);

		List<CcpJsonRepresentation> reports = this.emailsTo(recipient);
		assertEquals("the e-mail of the report went to the recipient", 1, reports.size());
		assertEquals(templateId, reports.get(0).getAsString(JnJsonCommonsFields.templateId));
		String email = reports.get(0).getAsString(JnJsonCommonsFields.message);
		String dayShown = now.getFormattedDateTime("dd/MM/yyyy");
		assertEquals("Relatório das vagas do /salvarVaga em " + dayShown, reports.get(0).getAsString(JnJsonCommonsFields.subject));
		assertTrue(email, email.contains("Dia " + dayShown));
		assertTrue(email, email.contains(">" + report.getAsLongNumber(VisBusinessReportTheJobPostingTotals.Fields.monthJobPostings) + "<"));
		assertFalse("every placeholder filled", email.contains("{"));

		// a second run in the same day sends again, with the totals of that moment
		VisBusinessReportTheJobPostingTotals.INSTANCE.execute(CcpOtherConstants.EMPTY_JSON);
		assertEquals("the second run of the day also sends", 2, this.emailsTo(recipient).size());
	}

	private static long counterOfTheDayGroup(String key) {
		CcpJsonRepresentation combination = VisEntityVirtualInsertionDayCounter.getCombination();
		long count = jobPostingsOf(VisEntityVirtualInsertionDayCounter.ENTITY, combination, key);
		return count;
	}

	private static long counterOfTheMonthGroup(String key) {
		CcpJsonRepresentation combination = VisEntityVirtualInsertionMonthCounter.getCombination();
		long count = jobPostingsOf(VisEntityVirtualInsertionMonthCounter.ENTITY, combination, key);
		return count;
	}

	/** How many job postings the counter of the group gives to the key (a day or a month). */
	private static long jobPostingsOf(CcpEntity parentEntity, CcpJsonRepresentation combination, String key) {
		CcpEntityMetaData parentDetails = parentEntity.getEntityMetaData();
		CcpEntityMetaData childDetails = VisEntityJobPosting.ENTITY.getEntityMetaData();
		String parentId = parentEntity.calculateId(combination);
		CcpJsonRepresentation groupKey = JnGroupers.getGroupKey(parentDetails.entityName, childDetails.entityName, parentId);
		List<CcpJsonRepresentation> groupKeys = Arrays.asList(groupKey);
		List<List<String>> childrenOfEachGroup = JnGroupers.getChildrenOfEachGroup(groupKeys);
		List<String> children = childrenOfEachGroup.get(0);
		if (children.isEmpty()) {
			return 0L;
		}
		CcpJsonRepresentation counters = new CcpJsonRepresentation(children.get(0));
		CcpFieldName keyField = new CcpFieldName(key);
		boolean counted = counters.containsAllFields(keyField);
		return counted ? counters.getAsLongNumber(keyField) : 0L;
	}

	/**
	 * A second job posting whose resumes have the same filters as an earlier one is refused (since 2026-11-27): its text
	 * does not become a new record of vis_resume_filter_description, the save there only updates it.
	 */
	@Test
	public void aJobPostingWhoseFiltersAlreadyHaveATextIsNotSaved() {
		String firstText = this.textWithSkills();
		this.operatorTypes("/salvarVaga");
		this.operatorTypes(firstText);
		this.savedJobPostings.add(this.keyOf(firstText));
		assertTrue(VisEntityJobPosting.ENTITY.exists(this.keyOf(firstText)));

		String secondText = "Outra " + firstText;
		this.operatorTypes(secondText);
		this.savedJobPostings.add(this.keyOf(secondText));
		assertFalse("the same filters, the second job posting is refused", VisEntityJobPosting.ENTITY.exists(this.keyOf(secondText)));

		// the link of the first job posting goes on showing its own text, not the one of the refused job posting
		CcpJsonRepresentation first = VisEntityJobPosting.ENTITY.getOneById(this.keyOf(firstText));
		String link = first.getAsString(VisEntityJobPosting.Fields.linkToShowResumes);
		String filterId = link.substring(link.indexOf("filtro=") + "filtro=".length(), link.indexOf("&email="));
		CcpJsonRepresentation descriptionKey = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityResumeFilterDescription.Fields.filterId, filterId)
				.put(VisEntityResumeFilterDescription.Fields.email, SHARING_EMAIL);
		CcpJsonRepresentation description = VisEntityResumeFilterDescription.ENTITY.getOneById(descriptionKey);
		assertEquals(firstText, description.getAsString(VisEntityResumeFilterDescription.Fields.description));
	}

	/**
	 * The crossing of the groups of the skills: the largest set of the skills of the text that some resume has. One
	 * resume has three of them, another two, a third only one that the others do not have: the answer is the three of the
	 * first, in the order of the text; a skill no resume has is left out.
	 */
	@Test
	public void theCrossingGivesTheLargestSetOfSkillsSomeResumeHas() {
		String first = "JOBPOSTA" + this.run;
		String second = "JOBPOSTB" + this.run;
		String third = "JOBPOSTC" + this.run;
		String fourth = "JOBPOSTD" + this.run;
		String nobody = "JOBPOSTE" + this.run;
		this.saveResume("all3", first, second, third);
		this.saveResume("only2", first, second);
		this.saveResume("other1", fourth);

		List<String> possibleSkills = this.possibleSkills(nobody, third, fourth, second, first);
		assertEquals(Arrays.asList(third, second, first), possibleSkills);

		assertEquals("no resume has any of them", Arrays.asList(), this.possibleSkills(nobody));
	}

	/** On a tie of size, the set that more resumes share wins. */
	@Test
	public void onATieTheSetMoreResumesShareWins() {
		String first = "JOBTIEA" + this.run;
		String second = "JOBTIEB" + this.run;
		String third = "JOBTIEC" + this.run;
		this.saveResume("tie1", first, second);
		this.saveResume("tie2", second, third);
		this.saveResume("tie3", second, third);

		List<String> possibleSkills = this.possibleSkills(first, second, third);
		assertEquals(Arrays.asList(second, third), possibleSkills);
	}

	/**
	 * The hour of the group is one of the hours still to come in the day of the saving, from the next hour to 23: the
	 * milliseconds of 19h give 20 to 23, of 16h 17 to 23, all of them reached; at 23h the group is 23. The day is always
	 * the day of the saving.
	 */
	@Test
	public void theHourOfTheGroupIsAnHourStillToComeInTheDay() {
		this.assertTheHoursOfTheGroups(19, Arrays.asList(20, 21, 22, 23));
		this.assertTheHoursOfTheGroups(16, Arrays.asList(17, 18, 19, 20, 21, 22, 23));
		this.assertTheHoursOfTheGroups(22, Arrays.asList(23));
		// saved at 23h the job of the hour has already run: the hour 0 of the next day (2026-11-27)
		this.assertTheHoursOfTheGroups(23, "20261127", Arrays.asList(0));
		this.assertTheHoursOfTheGroups(0, Arrays.asList(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23));
	}

	private void assertTheHoursOfTheGroups(int hourOfTheSaving, List<Integer> expectedHours) {
		this.assertTheHoursOfTheGroups(hourOfTheSaving, "20261126", expectedHours);
	}

	private void assertTheHoursOfTheGroups(int hourOfTheSaving, String expectedDay, List<Integer> expectedHours) {
		ZonedDateTime saving = ZonedDateTime.of(2026, 11, 26, hourOfTheSaving, 0, 0, 0, ZoneId.of("America/Sao_Paulo"));
		long start = saving.toInstant().toEpochMilli();
		Set<Integer> hours = new TreeSet<>();
		for (long millisecond = start; millisecond < start + 100; millisecond++) {
			CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON.put(JnJsonCommonsFields.timestamp, millisecond);
			List<CcpJsonRepresentation> groups = VisJobPostingHourCombinations.INSTANCE.apply(jobPosting);
			CcpJsonRepresentation group = groups.get(0);
			assertEquals(expectedDay, group.getAsString(VisEntityVirtualJobPostingHour.Fields.day));
			hours.add(group.getAsIntegerNumber(VisEntityVirtualJobPostingHour.Fields.hour));
		}
		assertEquals("saved at " + hourOfTheSaving + "h", expectedHours, new ArrayList<>(hours));
	}

	/**
	 * The message of a job posting that found resumes: the header, the text escaped, the paragraph to the candidates and
	 * the one to the recruiters with the count, the averages in Brazilian format (an average no resume informed as "não
	 * informada") and the link of the resumes.
	 */
	@Test
	public void theMessageOfAJobPostingWithResumesHasTheCountTheAveragesAndTheLink() {
		String text = "Vaga <Java> & Spring " + "x".repeat(100);
		CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityJobPosting.Fields.description, text)
				.put(VisEntityJobPosting.Fields.resumesCount, 12)
				.put(VisEntityJobPosting.Fields.avgClt, 9500.0)
				.put(VisEntityJobPosting.Fields.avgExperience, 4.46)
				.put(VisEntityJobPosting.Fields.linkToShowResumes, "https://onias.site/curriculos/buscar?filtro=abc&email=" + SHARING_EMAIL);
		List<String> pieces = this.piecesOf(jobPosting);
		assertEquals(1, pieces.size());
		String message = pieces.get(0);
		System.out.println("MESSAGE WITH RESUMES:\n" + message);
		// since 2026-11-27 the paragraph to the candidates is the header and the request to forward is the footer
		assertTrue(message, message.startsWith("<b>Cansou de vasculhar vagas deste grupo procurando algo compatível com você? <a href=\""));
		assertTrue(message, message.contains("/meus-dados/vagas?tab=posts\">Clique aqui</a>. Além disso, enviamos seu currículo para 2 mil e-mails de RH de segunda a sexta</b>\nVaga &lt;Java&gt; &amp; Spring "));
		assertTrue(message, message.contains("<b>Recrutador, cadastre vagas e receba currículos exatamente aderentes à sua vaga.\n"
				+ "Esta vaga por exemplo encontrou 12 currículos (média CLT R$ 9.500,00, média PJ não informada, média de experiência 4,5 anos) "
				+ "<a href=\"https://onias.site/curriculos/buscar?filtro=abc&email=" + SHARING_EMAIL + "\">Ver quais são estes currículos</a></b>\n\n"));
		assertTrue(message, message.endsWith("\n\n<b>[AJUDE AS PESSOAS ENCAMINHANDO ESTA VAGA AO MÁXIMO DE GRUPOS E PESSOAS QUE VOCÊ PUDER 🙏🙏🙏]</b>"));
	}

	/** A job posting with no resume (no link) gets the paragraph to the recruiters without the example. */
	@Test
	public void theMessageOfAJobPostingWithoutResumesHasNoExample() {
		CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityJobPosting.Fields.description, "y".repeat(120))
				.put(VisEntityJobPosting.Fields.resumesCount, 0);
		String message = this.piecesOf(jobPosting).get(0);
		assertTrue(message, message.contains("<b>Recrutador, cadastre vagas e receba currículos exatamente aderentes à sua vaga.</b>\n\n<b>[AJUDE AS PESSOAS"));
		assertFalse(message, message.contains("Esta vaga por exemplo"));
	}

	/**
	 * A text of 5,000 characters goes in pieces of up to 4,096 characters, cut at a blank, the paragraphs in the last one;
	 * the pieces together keep the whole text, escaped.
	 */
	@Test
	public void aLongMessageGoesInPiecesWithinTheLimitOfTelegram() {
		StringBuilder text = new StringBuilder();
		for (int word = 0; text.length() < 5000; word++) {
			text.append("palavra&").append(word).append(' ');
		}
		String description = text.substring(0, 5000).trim();
		CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityJobPosting.Fields.description, description)
				.put(VisEntityJobPosting.Fields.resumesCount, 0);
		List<String> pieces = this.piecesOf(jobPosting);
		assertTrue(pieces.toString(), pieces.size() >= 3);
		for (String piece : pieces) {
			assertTrue("piece of " + piece.length(), piece.length() <= VisBusinessJobPostingPublishingMessage.TELEGRAM_LIMIT);
		}
		String lastPiece = pieces.get(pieces.size() - 1);
		assertTrue(lastPiece, lastPiece.startsWith("<b>Recrutador, cadastre vagas"));
		assertTrue(lastPiece, lastPiece.endsWith("VOCÊ PUDER 🙏🙏🙏]</b>"));
		assertTrue(pieces.get(0), pieces.get(0).startsWith("<b>Cansou de vasculhar vagas"));
		String textPieces = String.join(" ", pieces.subList(0, pieces.size() - 1));
		String expected = description.replace("&", "&amp;").replaceAll("\\s+", " ");
		assertTrue("the text is kept whole", textPieces.replaceAll("\\s+", " ").contains(expected));
	}

	/**
	 * The hourly process publishes the job postings of the group of the current hour in every group of technology (the
	 * chats of resumeType 1, each once) with the user bot. The job posting is saved in the previous hour with a
	 * millisecond whose group is the current hour; at midnight there is no previous hour of the day and the test is
	 * skipped.
	 */
	@Test
	public void theJobPostingsOfTheHourArePublishedInTheGroupsOfTechnology() {
		int hour = ZonedDateTime.now(ZoneId.of("America/Sao_Paulo")).getHour();
		String text = this.textWithSkills();
		this.saveInTheGroupOfTheCurrentHour(text);

		TELEGRAM.sentMessages.clear();
		CcpJsonRepresentation result = VisBusinessPublishJobPostingsOfTheHour.INSTANCE.execute(CcpOtherConstants.EMPTY_JSON);
		System.out.println("PUBLISHING: " + result);
		assertEquals(hour, result.getAsIntegerNumber(VisBusinessPublishJobPostingsOfTheHour.Fields.hour).intValue());
		int groups = result.getAsIntegerNumber(VisBusinessPublishJobPostingsOfTheHour.Fields.groups);
		assertTrue("no group of technology in the local database", groups > 0);
		assertEquals(0, result.getAsIntegerNumber(VisBusinessPublishJobPostingsOfTheHour.Fields.failures).intValue());

		Set<Long> chatsOfThisJobPosting = new TreeSet<>();
		List<CcpJsonRepresentation> sent = new ArrayList<>(TELEGRAM.sentMessages);
		for (CcpJsonRepresentation message : sent) {
			String messageText = message.getAsString(JnJsonCommonsFields.message);
			boolean ofThisJobPosting = messageText.contains(text);
			if (false == ofThisJobPosting) {
				continue;
			}
			assertEquals("user", message.getAsString(JnJsonInstantMessengerFields.botName));
			assertTrue(messageText, messageText.startsWith("<b>Cansou de vasculhar vagas"));
			boolean firstTime = chatsOfThisJobPosting.add(message.getAsLongNumber(JnJsonInstantMessengerFields.chatId));
			assertTrue("a group got the job posting twice", firstTime);
		}
		assertEquals("every group of technology gets the job posting once", groups, chatsOfThisJobPosting.size());
	}

	/**
	 * Saves the job posting in the previous hour, with a millisecond whose group is the current hour; at midnight there is
	 * no previous hour of the day and the test is skipped.
	 * @param text the text of the job posting
	 * @return the record saved, with its id
	 */
	private CcpJsonRepresentation saveInTheGroupOfTheCurrentHour(String text) {
		ZoneId saoPaulo = ZoneId.of("America/Sao_Paulo");
		ZonedDateTime now = ZonedDateTime.now(saoPaulo);
		int hour = now.getHour();
		Assume.assumeTrue("no previous hour at midnight", hour > 0);
		long startOfThePreviousHour = now.withHour(hour - 1).withMinute(0).withSecond(0).withNano(0).toInstant().toEpochMilli();
		// saved at hour - 1, the group is hour - 1 + 1 + millisecond % (24 - hour): the current hour when the remainder is 0
		long hoursStillToCome = 24 - hour;
		long timestamp = startOfThePreviousHour + (hoursStillToCome - startOfThePreviousHour % hoursStillToCome) % hoursStillToCome;
		CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityJobPosting.Fields.description, text)
				.put(VisEntityJobPosting.Fields.timestamp, timestamp);
		CcpJsonRepresentation withTheId = VisEntityJobPosting.ENTITY.getJsonWithHandledPrimaryKey(jobPosting);
		VisEntityJobPosting.ENTITY.save(withTheId);
		this.savedJobPostings.add(this.keyOf(text));
		ElasticsearchLocal.refresh("jn_grouper");
		return withTheId;
	}

	/**
	 * A job posting of the group of the hour that is not in the index is not published (since 2026-12-03): on 2026-12-02,
	 * after the records became weekly, the process calculated the id of the records saved as daily with the period of the
	 * week, did not find them, and sent each one as a message without the text. The record is read by the id kept in the
	 * child of the group, the id it was saved with.
	 */
	@Test
	public void aJobPostingOfTheHourNotFoundIsNotPublishedWithoutItsText() {
		String foundText = this.textWithSkills();
		this.saveInTheGroupOfTheCurrentHour(foundText);
		String missingText = this.textWithOtherSkills();
		CcpJsonRepresentation missing = this.saveInTheGroupOfTheCurrentHour(missingText);
		String missingId = VisEntityJobPosting.ENTITY.calculateId(missing);
		ElasticsearchLocal.delete("vis_job_posting", missingId);
		ElasticsearchLocal.refresh("vis_job_posting");

		TELEGRAM.sentMessages.clear();
		CcpJsonRepresentation result = VisBusinessPublishJobPostingsOfTheHour.INSTANCE.execute(CcpOtherConstants.EMPTY_JSON);
		System.out.println("PUBLISHING: " + result);
		List<CcpJsonRepresentation> sent = new ArrayList<>(TELEGRAM.sentMessages);
		boolean foundPublished = false;
		for (CcpJsonRepresentation message : sent) {
			String messageText = message.getAsString(JnJsonCommonsFields.message);
			assertFalse("the job posting not found was published", messageText.contains(missingText));
			// the header, the text (empty) and the footer: the message of a record without fields
			assertFalse("a message without the text of the job posting: " + messageText, messageText.contains("\n\n\n"));
			foundPublished |= messageText.contains(foundText);
		}
		assertTrue("the job posting found, saved in the same group, is published", foundPublished);
	}

	/**
	 * The input may name the day and the hour of a group already past (since 2026-12-03): its job postings are published
	 * again, as the ones sent without the text on 2026-12-02 were.
	 */
	@Test
	public void theGroupOfAPastHourIsPublishedWhenTheInputNamesIt() {
		long yesterday = System.currentTimeMillis() - 86_400_000L;
		// skills of its own: a text whose filters another test of the run already saved is refused
		String text = "Terceira vaga " + this.run + " para pessoa desenvolvedora com Python, Django e PostgreSQL, "
				+ "trabalhando com APIs, Docker e boas praticas de engenharia de software, contrato CLT.";
		CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityJobPosting.Fields.description, text)
				.put(VisEntityJobPosting.Fields.timestamp, yesterday);
		CcpJsonRepresentation withTheId = VisEntityJobPosting.ENTITY.getJsonWithHandledPrimaryKey(jobPosting);
		VisEntityJobPosting.ENTITY.save(withTheId);
		this.savedJobPostings.add(this.keyOf(text));
		ElasticsearchLocal.refresh("jn_grouper");
		CcpJsonRepresentation group = VisJobPostingHourCombinations.INSTANCE.apply(withTheId).get(0);
		String day = group.getAsString(VisEntityVirtualJobPostingHour.Fields.day);
		int hour = group.getAsIntegerNumber(VisEntityVirtualJobPostingHour.Fields.hour);

		TELEGRAM.sentMessages.clear();
		CcpJsonRepresentation input = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessPublishJobPostingsOfTheHour.Fields.day, day)
				.put(VisBusinessPublishJobPostingsOfTheHour.Fields.hour, hour);
		CcpJsonRepresentation result = VisBusinessPublishJobPostingsOfTheHour.INSTANCE.execute(input);
		System.out.println("PUBLISHING: " + result);
		assertEquals(day, result.getAsString(VisBusinessPublishJobPostingsOfTheHour.Fields.day));
		assertEquals(hour, result.getAsIntegerNumber(VisBusinessPublishJobPostingsOfTheHour.Fields.hour).intValue());
		boolean published = false;
		for (CcpJsonRepresentation message : TELEGRAM.sentMessages) {
			published |= message.getAsString(JnJsonCommonsFields.message).contains(text);
		}
		assertTrue("the job posting of the past hour is published", published);
	}

	/**
	 * The e-mails of the text become recruiters with the source support (one written twice, in another case, once) and
	 * get the usual e-mail of resumes with the resumes found by the job posting; a second job posting on the same day sends
	 * them nothing (one e-mail of resumes a day). The record keeps only the fields of the entity. Since 2026-12-04 the
	 * recruiters registered and the e-mails sent are counted by day and by month, in the groups of the job postings.
	 */
	@Test
	public void theEmailsOfTheTextBecomeRecruitersAndGetTheResumesOnceADay() {
		CcpTimeDecorator now = new CcpTimeDecorator();
		String today = now.getFormattedDateTime("yyyyMMdd");
		String thisMonth = today.substring(0, 6);
		long recruitersOfTodayBefore = counterOfTheDayGroup(today + "-recruiters");
		long recruitersOfThisMonthBefore = counterOfTheMonthGroup(thisMonth + "-recruiters");
		long emailsOfTodayBefore = counterOfTheDayGroup(today + "-emails");
		long emailsOfThisMonthBefore = counterOfTheMonthGroup(thisMonth + "-emails");
		String recruiterEmail = "rh." + this.run + "@empresa-exemplo.com.br";
		this.recruiterEmails.add(recruiterEmail);
		String text = "Vaga " + this.run + " para pessoa desenvolvedora com Java, SQL e Git, contrato CLT, inicio imediato, envie o curriculo para "
				+ recruiterEmail + " ou RH." + this.run + "@Empresa-Exemplo.com.br hoje.";
		EMAIL_INBOX.sentEmails.clear();
		this.operatorTypes("/salvarVaga");
		this.operatorTypes(text);
		this.savedJobPostings.add(this.keyOf(text));

		CcpJsonRepresentation saved = VisEntityJobPosting.ENTITY.getOneById(this.keyOf(text));
		int resumesCount = saved.getAsIntegerNumber(VisEntityJobPosting.Fields.resumesCount);
		assertTrue("the text finds no resume in the local database", resumesCount > 0);
		// the ids of the resumes found are stored (2026-12-01) and the job posting is in the group of each one in the week
		List<String> resumeIds = saved.getAsStringList(VisEntityJobPosting.Fields.resumeIds);
		assertEquals("one id per resume found", resumesCount, resumeIds.size());
		for (String resumeId : resumeIds) {
			CcpJsonRepresentation child = this.childOfTheWeekOfTheResume(saved, resumeId);
			assertEquals(text, child.getAsString(VisEntityJobPosting.Fields.description));
			assertEquals(saved.getAsLongNumber(JnJsonCommonsFields.timestamp), child.getAsLongNumber(JnJsonCommonsFields.timestamp));
		}
		// the skills of the text, each one found and its parents, are stored (2026-12-02) and the job posting is in the
		// group of each one in the week, with the millisecond of the saving and its id only
		List<String> skills = saved.getAsStringList(VisEntityJobPosting.Fields.skills);
		assertTrue("the skills of the text", skills.contains("JAVA") && skills.contains("SQL"));
		for (String skill : skills) {
			CcpJsonRepresentation child = this.childOfTheWeekOfTheSkill(saved, skill.toUpperCase());
			assertEquals(saved.getAsLongNumber(JnJsonCommonsFields.timestamp), child.getAsLongNumber(JnJsonCommonsFields.timestamp));
			assertFalse("the child has no text", child.containsField(VisEntityJobPosting.Fields.description));
		}
		assertFalse(saved.containsField(VisBusinessRegisterTheRecruitersOfTheJobPosting.Fields.recruiterEmails));

		CcpJsonRepresentation recruiterKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, recruiterEmail);
		CcpJsonRepresentation recruiter = VisEntityRecruiter.ENTITY.getOneById(recruiterKey);
		assertEquals("support", recruiter.getAsString(VisEntityRecruiter.Fields.source));
		List<CcpJsonRepresentation> emailsToTheRecruiter = this.emailsTo(recruiterEmail);
		assertEquals("one e-mail to the recruiter, the two ways the text writes the address being the same", 1, emailsToTheRecruiter.size());
		String message = emailsToTheRecruiter.get(0).getAsString(JnJsonCommonsFields.message);
		assertTrue("the table of resumes of the usual e-mail", message.contains("Idiomas e habilidades"));
		assertTrue("the text of the job posting opens the e-mail", message.contains("Associado ao seu e-mail " + recruiterEmail + " foi postada uma vaga<br/><br/>" + text + "</p>"));
		assertFalse("not the opening of the daily e-mail", message.contains("dos últimos 7 dias"));
		assertFalse("no link \"see all\"", message.contains("ver todos") || message.contains("Ver todos"));
		assertTrue("the banner of the registered positions", message.contains("/curriculos/vagas-cadastradas\""));
		String subject = emailsToTheRecruiter.get(0).getAsString(JnJsonCommonsFields.subject);
		int shown = Math.min(resumesCount, 30);
		String firstLine = text.length() > 150 ? text.substring(0, 150).trim() + "..." : text;
		String expectedSubject = shown > 1 ? shown + " currículos encontrados para o anuncio de vaga " + firstLine : "currículo encontrado para o anuncio de vaga " + firstLine;
		assertEquals("the subject counts the resumes and names the first line of the text", expectedSubject, subject);
		assertTrue(VisEntityRecruiterResumes.ENTITY.exists(recruiterKey));
		CcpJsonRepresentation recipientKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPostingEmailRecipient.Fields.email, recruiterEmail);
		assertTrue("the recipient of the e-mail that went is recorded", VisEntityJobPostingEmailRecipient.ENTITY.exists(recipientKey));
		// one recruiter (the address written twice) and one e-mail, counted in the day and in the month
		long recruitersOfToday = counterOfTheDayGroup(today + "-recruiters");
		long recruitersOfThisMonth = counterOfTheMonthGroup(thisMonth + "-recruiters");
		long emailsOfToday = counterOfTheDayGroup(today + "-emails");
		long emailsOfThisMonth = counterOfTheMonthGroup(thisMonth + "-emails");
		assertEquals("the recruiters registered today", recruitersOfTodayBefore + 1, recruitersOfToday);
		assertEquals("the recruiters registered this month", recruitersOfThisMonthBefore + 1, recruitersOfThisMonth);
		assertEquals("the e-mails sent today", emailsOfTodayBefore + 1, emailsOfToday);
		assertEquals("the e-mails sent this month", emailsOfThisMonthBefore + 1, emailsOfThisMonth);

		String secondText = "Segunda vaga " + this.run + " para pessoa desenvolvedora com Java e SQL, contrato PJ, envie o curriculo para "
				+ recruiterEmail + " ainda hoje, por favor.";
		this.operatorTypes("/salvarVaga");
		this.operatorTypes(secondText);
		this.savedJobPostings.add(this.keyOf(secondText));
		assertTrue(VisEntityJobPosting.ENTITY.exists(this.keyOf(secondText)));
		assertEquals("a second job posting on the same day sends no e-mail", 1, this.emailsTo(recruiterEmail).size());
		// the recruiter already registered and no e-mail sent: nothing more is counted
		long recruitersOfTodayAfterTheSecond = counterOfTheDayGroup(today + "-recruiters");
		long emailsOfTodayAfterTheSecond = counterOfTheDayGroup(today + "-emails");
		assertEquals("an e-mail already among the recruiters is not counted again", recruitersOfToday, recruitersOfTodayAfterTheSecond);
		assertEquals("no e-mail went, none is counted", emailsOfToday, emailsOfTodayAfterTheSecond);
	}

	/**
	 * The child of the job posting in the group of the resume in the week of the saving (2026-12-01).
	 * @param saved the job posting as stored
	 * @param resumeId the id of the resume
	 * @return the child, a JSON with the text, the millisecond of the saving and the id of the job posting
	 */
	private CcpJsonRepresentation childOfTheWeekOfTheResume(CcpJsonRepresentation saved, String resumeId) {
		Long timestamp = saved.getAsLongNumber(JnJsonCommonsFields.timestamp);
		String period = CcpEntityExpurgableOptions.weekly.getFormattedDate(timestamp);
		CcpJsonRepresentation groupOfTheWeek = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityVirtualResumeJobPostingWeek.Fields.year, Integer.parseInt(period.substring(0, 4)))
				.put(VisEntityVirtualResumeJobPostingWeek.Fields.week, Integer.parseInt(period.substring(4)))
				.put(VisEntityVirtualResumeJobPostingWeek.Fields.resumeId, resumeId);
		String parentId = VisEntityVirtualResumeJobPostingWeek.ENTITY.calculateId(groupOfTheWeek);
		String parentName = VisEntityVirtualResumeJobPostingWeek.ENTITY.getEntityMetaData().entityName;
		String childName = VisEntityJobPosting.ENTITY.getEntityMetaData().entityName;
		List<String> children = JnGroupers.getChildren(false, parentName, childName, parentId);
		String recordId = VisEntityJobPosting.ENTITY.calculateId(saved);
		for (String childText : children) {
			CcpJsonRepresentation child = new CcpJsonRepresentation(childText);
			boolean thisRecord = recordId.equals(child.getAsString(JnJsonCommonsFields.id));
			if (thisRecord) {
				return child;
			}
		}
		throw new AssertionError("the job posting is not a child of the group of the resume " + resumeId + " in the week " + period);
	}

	/**
	 * The child of the job posting in the group of the skill in the week of the saving (2026-12-02).
	 * @param saved the job posting as stored
	 * @param skill a skill of the text
	 * @return the child, a JSON with the millisecond of the saving and the id of the job posting
	 */
	private CcpJsonRepresentation childOfTheWeekOfTheSkill(CcpJsonRepresentation saved, String skill) {
		Long timestamp = saved.getAsLongNumber(JnJsonCommonsFields.timestamp);
		String period = CcpEntityExpurgableOptions.weekly.getFormattedDate(timestamp);
		CcpJsonRepresentation groupOfTheWeek = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityVirtualSkillJobPostingWeek.Fields.year, Integer.parseInt(period.substring(0, 4)))
				.put(VisEntityVirtualSkillJobPostingWeek.Fields.week, Integer.parseInt(period.substring(4)))
				.put(VisEntityVirtualSkillJobPostingWeek.Fields.skill, skill);
		String parentId = VisEntityVirtualSkillJobPostingWeek.ENTITY.calculateId(groupOfTheWeek);
		String parentName = VisEntityVirtualSkillJobPostingWeek.ENTITY.getEntityMetaData().entityName;
		String childName = VisEntityJobPosting.ENTITY.getEntityMetaData().entityName;
		List<String> children = JnGroupers.getChildren(false, parentName, childName, parentId);
		String recordId = VisEntityJobPosting.ENTITY.calculateId(saved);
		for (String childText : children) {
			CcpJsonRepresentation child = new CcpJsonRepresentation(childText);
			boolean thisRecord = recordId.equals(child.getAsString(JnJsonCommonsFields.id));
			if (thisRecord) {
				return child;
			}
		}
		throw new AssertionError("the job posting is not a child of the group of the skill " + skill + " in the week " + period);
	}

	/**
	 * The owner of a resume found by a job posting sees it in the tab "posts" of "Minhas vagas" (2026-12-01): the text, the
	 * moment of the saving and the id, in the group of the resume in the current week; the owner of a resume the job
	 * posting did not find does not see it, and a candidate without a resume gets 404.
	 */
	@Test
	public void theOwnerOfAResumeFoundSeesTheJobPostingOfTheWeek() {
		// the owner has every skill the text asks for (the search requires the largest set some resume has), and the
		// skills are not the ones of the other texts of the class, whose filters would already have a text
		String text = "Vaga " + this.run + " para pessoa desenvolvedora com Python, Django, PostgreSQL e Docker, trabalhando com "
				+ "integracoes e filas, contrato PJ, inicio imediato e trabalho remoto. WhatsApp (11) 98765-4321.";
		CcpJsonRepresentation textInput = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPosting.Fields.description, text);
		CcpJsonRepresentation skillsOfTheText = VisBusinessFindTheSkillsOfTheJobPosting.INSTANCE.execute(textInput);
		List<String> requestedSkills = skillsOfTheText.getAsStringList(VisBusinessFindTheSkillsOfTheJobPosting.Fields.requestedSkills);
		this.saveResume("owner", requestedSkills.toArray(new String[0]));
		this.saveResume("other", "COBOL");
		// the search reads the groups of the resumes by a query: the groups just written must be visible to it
		String grouperIndex = JnEntityGrouper.ENTITY.getEntityMetaData().entityName;
		ElasticsearchLocal.refresh(grouperIndex);
		// the count of the search of the filters stays 1 hour in the cache: a run of the last hour, without this owner,
		// would answer for it
		CcpJsonRepresentation withTheSkills = skillsOfTheText.put(VisEntityJobPosting.Fields.description, text);
		CcpJsonRepresentation withThePossibleSkills = VisBusinessFindTheMostCoveredSkills.INSTANCE.execute(withTheSkills);
		CcpJsonRepresentation withTheFilter = VisBusinessSaveTheResumeFilterOfTheJobPosting.INSTANCE.execute(withThePossibleSkills);
		String filterId = withTheFilter.getAsString(VisBusinessSaveTheResumeFilterOfTheJobPosting.Fields.filterId);
		VisBusinessCountTheResumesOfTheFilter.getCache(filterId).delete();
		this.operatorTypes("/saveJobPosting");
		this.operatorTypes(text);
		CcpJsonRepresentation key = this.keyOf(text);
		this.savedJobPostings.add(key);
		CcpJsonRepresentation saved = VisEntityJobPosting.ENTITY.getOneById(key);
		String recordId = VisEntityJobPosting.ENTITY.calculateId(saved);

		CcpJsonRepresentation ofTheOwner = this.jobPostingsOfTheResume("owner");
		Long now = System.currentTimeMillis();
		String period = CcpEntityExpurgableOptions.weekly.getFormattedDate(now);
		assertEquals(Integer.parseInt(period.substring(0, 4)), (int) ofTheOwner.getAsIntegerNumber(VisEntityVirtualResumeJobPostingWeek.Fields.year));
		assertEquals(Integer.parseInt(period.substring(4)), (int) ofTheOwner.getAsIntegerNumber(VisEntityVirtualResumeJobPostingWeek.Fields.week));
		List<CcpJsonRepresentation> jobPostings = ofTheOwner.getAsJsonList(VisBusinessJobPostingsOfTheResume.ResponseFields.jobPostings);
		CcpJsonRepresentation found = null;
		for (CcpJsonRepresentation jobPosting : jobPostings) {
			if (recordId.equals(jobPosting.getAsString(JnJsonCommonsFields.id))) {
				found = jobPosting;
			}
		}
		assertTrue("the owner of a resume found does not see the job posting", found != null);
		assertEquals(text, found.getAsString(VisEntityJobPosting.Fields.description));
		assertEquals(saved.getAsLongNumber(JnJsonCommonsFields.timestamp), found.getAsLongNumber(JnJsonCommonsFields.timestamp));

		List<CcpJsonRepresentation> ofTheOther = this.jobPostingsOfTheResume("other").getAsJsonList(VisBusinessJobPostingsOfTheResume.ResponseFields.jobPostings);
		for (CcpJsonRepresentation jobPosting : ofTheOther) {
			assertFalse("a resume the job posting did not find", recordId.equals(jobPosting.getAsString(JnJsonCommonsFields.id)));
		}

		try {
			this.jobPostingsOfTheResume("without-resume");
			fail("a candidate without a resume gets 404");
		} catch (CcpErrorFlowDisturb expected) {
			assertEquals(404, expected.status.asNumber());
		}
	}

	/**
	 * A resume registered after the job posting sees it in the tab "posts" when it has every skill the job posting required
	 * (2026-12-02): the groups of its skills in the week give the job posting, which keeps its required skills; a resume
	 * with only the broader skills of the required ones (BACKEND for a job posting of PHP) does not see it.
	 */
	@Test
	public void aResumeRegisteredAfterTheJobPostingSeesItWhenItHasTheRequiredSkills() {
		String text = "Vaga " + this.run + " para pessoa desenvolvedora com Python, Django, PostgreSQL e Docker, trabalhando com "
				+ "integracoes e filas, contrato PJ, inicio imediato e trabalho remoto. WhatsApp (11) 98765-4321.";
		CcpJsonRepresentation textInput = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPosting.Fields.description, text);
		CcpJsonRepresentation skillsOfTheText = VisBusinessFindTheSkillsOfTheJobPosting.INSTANCE.execute(textInput);
		List<String> requestedSkills = skillsOfTheText.getAsStringList(VisBusinessFindTheSkillsOfTheJobPosting.Fields.requestedSkills);
		this.saveResume("owner", requestedSkills.toArray(new String[0]));
		String grouperIndex = JnEntityGrouper.ENTITY.getEntityMetaData().entityName;
		ElasticsearchLocal.refresh(grouperIndex);
		CcpJsonRepresentation withTheSkills = skillsOfTheText.put(VisEntityJobPosting.Fields.description, text);
		CcpJsonRepresentation withThePossibleSkills = VisBusinessFindTheMostCoveredSkills.INSTANCE.execute(withTheSkills);
		CcpJsonRepresentation withTheFilter = VisBusinessSaveTheResumeFilterOfTheJobPosting.INSTANCE.execute(withThePossibleSkills);
		String filterId = withTheFilter.getAsString(VisBusinessSaveTheResumeFilterOfTheJobPosting.Fields.filterId);
		VisBusinessCountTheResumesOfTheFilter.getCache(filterId).delete();
		this.operatorTypes("/saveJobPosting");
		this.operatorTypes(text);
		CcpJsonRepresentation key = this.keyOf(text);
		this.savedJobPostings.add(key);
		CcpJsonRepresentation saved = VisEntityJobPosting.ENTITY.getOneById(key);
		String recordId = VisEntityJobPosting.ENTITY.calculateId(saved);
		List<String> requiredSkills = saved.getAsStringList(VisEntityJobPosting.Fields.requiredSkills);
		assertFalse("the required skills are stored", requiredSkills.isEmpty());

		// registered after the job posting, with every required skill: not found by the search, seen by its skills
		this.saveResume("late", requiredSkills.toArray(new String[0]));
		List<CcpJsonRepresentation> ofTheLate = this.jobPostingsOfTheResume("late").getAsJsonList(VisBusinessJobPostingsOfTheResume.ResponseFields.jobPostings);
		CcpJsonRepresentation found = null;
		for (CcpJsonRepresentation jobPosting : ofTheLate) {
			if (recordId.equals(jobPosting.getAsString(JnJsonCommonsFields.id))) {
				found = jobPosting;
			}
		}
		assertTrue("a resume registered after the job posting with its required skills does not see it", found != null);
		assertEquals(text, found.getAsString(VisEntityJobPosting.Fields.description));
		assertEquals(saved.getAsLongNumber(JnJsonCommonsFields.timestamp), found.getAsLongNumber(JnJsonCommonsFields.timestamp));

		// only the broader required skills (the ones with another required skill below them): not seen
		VisSkillWordsInMemory words = VisSkillDictionary.getWords();
		List<String> broaderSkills = new ArrayList<>();
		for (String requiredSkill : requiredSkills) {
			Set<String> below = new LinkedHashSet<>(words.getSkillAndItsDescendants(requiredSkill));
			below.remove(requiredSkill.toUpperCase());
			boolean broader = requiredSkills.stream().anyMatch(other -> below.contains(other.toUpperCase()));
			if (broader) {
				broaderSkills.add(requiredSkill);
			}
		}
		assertFalse("the text has no required skill above another one", broaderSkills.isEmpty());
		this.saveResume("broad", broaderSkills.toArray(new String[0]));
		List<CcpJsonRepresentation> ofTheBroad = this.jobPostingsOfTheResume("broad").getAsJsonList(VisBusinessJobPostingsOfTheResume.ResponseFields.jobPostings);
		for (CcpJsonRepresentation jobPosting : ofTheBroad) {
			assertFalse("a resume with only the broader skills sees the job posting", recordId.equals(jobPosting.getAsString(JnJsonCommonsFields.id)));
		}
	}

	private CcpJsonRepresentation jobPostingsOfTheResume(String name) {
		String email = "jobposting." + name + "." + this.run + "@jobsnow.com";
		CcpJsonRepresentation input = CcpOtherConstants.EMPTY_JSON.put(VisBusinessJobPostingsOfTheResume.Fields.email, email);
		return VisBusinessJobPostingsOfTheResume.INSTANCE.execute(input);
	}

	/**
	 * The week of the groups of the resumes is the one of the saving by the Brazilian rule, its year being the year of the
	 * week: December 31st of 2026 is in the first week of 2027 (2026-12-01).
	 */
	@Test
	public void theWeekOfTheGroupsOfTheResumesIsTheWeekOfTheSaving() {
		this.assertTheWeekOfTheGroups(2026, 12, 1, 2026, 49);
		this.assertTheWeekOfTheGroups(2026, 12, 31, 2027, 1);
		this.assertTheWeekOfTheGroups(2027, 1, 2, 2027, 1);
		this.assertTheWeekOfTheGroups(2027, 1, 3, 2027, 2);
		CcpJsonRepresentation withoutResumes = CcpOtherConstants.EMPTY_JSON.put(JnJsonCommonsFields.timestamp, this.run);
		assertTrue("no resume found, no group", VisJobPostingResumeWeekCombinations.INSTANCE.apply(withoutResumes).isEmpty());
	}

	/**
	 * The groups of the skills are one per skill of the text, in the week of the saving by the Brazilian rule (2026-12-02).
	 */
	@Test
	public void theGroupsOfTheSkillsAreOnePerSkillInTheWeekOfTheSaving() {
		ZonedDateTime saving = ZonedDateTime.of(2026, 12, 31, 12, 0, 0, 0, ZoneId.of("America/Sao_Paulo"));
		CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON
				.put(JnJsonCommonsFields.timestamp, saving.toInstant().toEpochMilli())
				.put(VisEntityJobPosting.Fields.skills, Arrays.asList("JAVA", "BACKEND", "java"));
		List<CcpJsonRepresentation> groups = VisJobPostingSkillWeekCombinations.INSTANCE.apply(jobPosting);
		assertEquals("one group per skill, whatever its case", 2, groups.size());
		for (CcpJsonRepresentation group : groups) {
			assertEquals(2027, (int) group.getAsIntegerNumber(VisEntityVirtualSkillJobPostingWeek.Fields.year));
			assertEquals(1, (int) group.getAsIntegerNumber(VisEntityVirtualSkillJobPostingWeek.Fields.week));
		}
		assertEquals("BACKEND", groups.get(1).getAsString(VisEntityVirtualSkillJobPostingWeek.Fields.skill));
		CcpJsonRepresentation withoutSkills = CcpOtherConstants.EMPTY_JSON.put(JnJsonCommonsFields.timestamp, this.run);
		assertTrue("no skill, no group", VisJobPostingSkillWeekCombinations.INSTANCE.apply(withoutSkills).isEmpty());
	}

	private void assertTheWeekOfTheGroups(int year, int month, int day, int expectedYear, int expectedWeek) {
		ZonedDateTime saving = ZonedDateTime.of(year, month, day, 12, 0, 0, 0, ZoneId.of("America/Sao_Paulo"));
		CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON
				.put(JnJsonCommonsFields.timestamp, saving.toInstant().toEpochMilli())
				.put(VisEntityJobPosting.Fields.resumeIds, Arrays.asList("1a", "-2b"));
		List<CcpJsonRepresentation> groups = VisJobPostingResumeWeekCombinations.INSTANCE.apply(jobPosting);
		assertEquals("one group per resume", 2, groups.size());
		for (CcpJsonRepresentation group : groups) {
			assertEquals(saving.toString(), expectedYear, (int) group.getAsIntegerNumber(VisEntityVirtualResumeJobPostingWeek.Fields.year));
			assertEquals(saving.toString(), expectedWeek, (int) group.getAsIntegerNumber(VisEntityVirtualResumeJobPostingWeek.Fields.week));
		}
		assertEquals("-2b", groups.get(1).getAsString(VisEntityVirtualResumeJobPostingWeek.Fields.resumeId));
	}

	/**
	 * The e-mail of resumes is one a day of the calendar: a list written yesterday, still valid in the disposable entity
	 * for 24 hours, does not keep away the e-mail of a job posting of today (2026-11-27).
	 */
	@Test
	public void aListOfYesterdayDoesNotKeepAwayTheEmailOfToday() {
		String recruiterEmail = "ontem." + this.run + "@empresa-exemplo.com.br";
		this.recruiterEmails.add(recruiterEmail);
		String text = "Vaga " + this.run + " para pessoa desenvolvedora com Java, SQL e Git, contrato CLT, inicio imediato, envie o curriculo para "
				+ recruiterEmail + " ainda hoje.";
		EMAIL_INBOX.sentEmails.clear();
		this.operatorTypes("/salvarVaga");
		this.operatorTypes(text);
		this.savedJobPostings.add(this.keyOf(text));
		assertEquals(1, this.emailsTo(recruiterEmail).size());

		// the list goes back to yesterday: its copy in jn_disposable_record was written 24 hours before midnight
		CcpJsonRepresentation recruiterKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, recruiterEmail);
		CcpJsonRepresentation handledKey = VisEntityRecruiterResumes.ENTITY.getJsonWithHandledPrimaryKey(recruiterKey);
		String emailHash = handledKey.getAsString(VisEntityRecruiterResumes.Fields.email);
		String copyId = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiterResumes.Fields.email, emailHash).asUgglyJson();
		CcpJsonRepresentation copyKey = CcpOtherConstants.EMPTY_JSON
				.put(JnJsonCommonsFields.id, copyId)
				.put(JnJsonCommonsFields.entity, VisEntityRecruiterResumes.ENTITY.getEntityMetaData().entityName);
		String copyDocumentId = JnEntityDisposableRecord.ENTITY.calculateId(copyKey);
		String copiesIndex = JnEntityDisposableRecord.ENTITY.getEntityMetaData().entityName;
		assertFalse("the copy of the list", ElasticsearchLocal.document(copiesIndex, copyDocumentId).isEmpty());
		long yesterday = new CcpTimeDecorator().getMidnight() - 3_600_000L;
		ElasticsearchLocal.update(copiesIndex, copyDocumentId, CcpOtherConstants.EMPTY_JSON.put(JnEntityDisposableRecord.Fields.trueTimestamp, yesterday));
		ElasticsearchLocal.refresh(copiesIndex);

		String secondText = "Segunda vaga " + this.run + " para pessoa desenvolvedora com Java e SQL, contrato PJ, envie o curriculo para "
				+ recruiterEmail + " ainda hoje, por favor.";
		this.operatorTypes("/salvarVaga");
		this.operatorTypes(secondText);
		this.savedJobPostings.add(this.keyOf(secondText));
		assertEquals("the list of yesterday does not count as the e-mail of today", 2, this.emailsTo(recruiterEmail).size());
	}

	/** A recruiter who unsubscribed gets no e-mail of a job posting, even when registered by its text (since 2026-11-27). */
	@Test
	public void anUnsubscribedRecruiterGetsNoEmailOfTheJobPosting() {
		String recruiterEmail = "descadastrado." + this.run + "@empresa-exemplo.com.br";
		this.recruiterEmails.add(recruiterEmail);
		CcpJsonRepresentation unsubscription = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiterUnsubscribed.Fields.email, recruiterEmail);
		VisEntityRecruiterUnsubscribed.ENTITY.save(unsubscription);
		try {
			String text = "Vaga " + this.run + " de pessoa desenvolvedora com Java, SQL e Git, contrato CLT, envie o curriculo para " + recruiterEmail + " ainda hoje.";
			EMAIL_INBOX.sentEmails.clear();
			this.operatorTypes("/salvarVaga");
			this.operatorTypes(text);
			this.savedJobPostings.add(this.keyOf(text));
			assertTrue("the job posting is saved", VisEntityJobPosting.ENTITY.exists(this.keyOf(text)));
			CcpJsonRepresentation recruiterKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, recruiterEmail);
			assertTrue("the text registers the recruiter", VisEntityRecruiter.ENTITY.exists(recruiterKey));
			assertEquals("no e-mail to who unsubscribed", 0, this.emailsTo(recruiterEmail).size());
			assertFalse(VisEntityRecruiterResumes.ENTITY.exists(recruiterKey));
		} finally {
			VisEntityRecruiterUnsubscribed.ENTITY.delete(unsubscription);
		}
	}

	/** An inactive recruiter (in the twin) is not brought back by a job posting and gets no e-mail. */
	@Test
	public void anInactiveRecruiterIsNotRegisteredAgainNorGetsTheResumes() {
		String recruiterEmail = "inativo." + this.run + "@empresa-exemplo.com.br";
		this.recruiterEmails.add(recruiterEmail);
		CcpJsonRepresentation recruiterKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, recruiterEmail);
		CcpJsonRepresentation recruiterInput = recruiterKey.put(VisEntityRecruiter.Fields.source, "support");
		CcpJsonRepresentation recruiter = com.vis.business.recruiter.VisBusinessPrepareRecruiter.INSTANCE.execute(recruiterInput);
		VisEntityRecruiter.ENTITY.save(recruiter);
		// deleting from the recruiters moves the record to the twin, the inactive recruiters
		VisEntityRecruiter.ENTITY.delete(recruiterKey);
		CcpEntity twinEntity = VisEntityRecruiter.ENTITY.getTwinEntity();
		assertTrue(twinEntity.exists(recruiterKey));

		String text = "Vaga " + this.run + " de pessoa desenvolvedora com Java, SQL e Git, envie o curriculo para " + recruiterEmail + " o quanto antes, obrigado.";
		EMAIL_INBOX.sentEmails.clear();
		this.operatorTypes("/salvarVaga");
		this.operatorTypes(text);
		this.savedJobPostings.add(this.keyOf(text));
		assertTrue(VisEntityJobPosting.ENTITY.exists(this.keyOf(text)));
		assertFalse("not brought back to the recruiters", VisEntityRecruiter.ENTITY.exists(recruiterKey));
		assertTrue(twinEntity.exists(recruiterKey));
		assertEquals(0, this.emailsTo(recruiterEmail).size());
	}

	private List<CcpJsonRepresentation> emailsTo(String recipient) {
		List<CcpJsonRepresentation> emails = new ArrayList<>();
		for (CcpJsonRepresentation email : EMAIL_INBOX.sentEmails) {
			List<String> recipients = email.getAsStringList(JnJsonCommonsFields.email);
			boolean toTheRecipient = recipients.contains(recipient);
			if (toTheRecipient) {
				emails.add(email);
			}
		}
		return emails;
	}

	private List<String> piecesOf(CcpJsonRepresentation jobPosting) {
		CcpJsonRepresentation message = VisBusinessJobPostingPublishingMessage.INSTANCE.execute(jobPosting);
		return message.getAsStringList(VisBusinessJobPostingPublishingMessage.Fields.pieces);
	}

	private List<String> possibleSkills(String... requestedSkills) {
		CcpJsonRepresentation json = CcpOtherConstants.EMPTY_JSON.put(VisBusinessFindTheSkillsOfTheJobPosting.Fields.requestedSkills, Arrays.asList(requestedSkills));
		CcpJsonRepresentation answer = VisBusinessFindTheMostCoveredSkills.INSTANCE.execute(json);
		return answer.getAsStringList(VisBusinessFindTheMostCoveredSkills.Fields.possibleSkills);
	}

	private void saveResume(String name, String... skills) {
		String email = "jobposting." + name + "." + this.run + "@jobsnow.com";
		List<CcpJsonRepresentation> resumeSkills = new ArrayList<>();
		for (String skill : skills) {
			resumeSkills.add(new CcpJsonRepresentation("{\"skill\":\"" + skill + "\",\"word\":\"" + skill + "\",\"type\":\"skillsFromResume\",\"category\":\"skillsFromText\"}"));
		}
		CcpJsonRepresentation english = new CcpJsonRepresentation("{\"name\":\"English\",\"level\":2,\"id\":0}");
		CcpJsonRepresentation resume = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityResume.Fields.email, email)
				.put(VisEntityResume.Fields.ddd, Arrays.asList(11))
				.put(VisEntityResume.Fields.desiredJob, "developer")
				.put(VisEntityResume.Fields.disponibility, 5)
				.put(VisEntityResume.Fields.experience, 4)
				.put(VisEntityResume.Fields.linkedinAddress, "https://www.linkedin.com/in/jobposting-" + name + "-" + this.run)
				.put(VisEntityResume.Fields.resumeType, 1)
				.put(VisEntityResume.Fields.temporallyJobTime, 0)
				.put(VisEntityResume.Fields.pj, 9_000)
				.put(VisEntityResume.Fields.skill, resumeSkills)
				.put(VisEntityResume.Fields.spokenLanguage, Arrays.asList(english));
		VisEntityResume.ENTITY.save(resume);
		this.savedResumes.add(CcpOtherConstants.EMPTY_JSON.put(VisEntityResume.Fields.email, email));
	}

	/**
	 * A text of this run with skills of the dictionary, from 100 to 3,400 characters, with the WhatsApp of who is
	 * responsible for it (the contact /salvarVaga requires since 2026-12-03).
	 */
	private String textWithSkills() {
		return "Vaga " + this.run + " para pessoa desenvolvedora backend com Java, Spring Boot, SQL e Git, "
				+ "trabalhando com APIs REST, testes automatizados e metodologias ageis como Scrum. WhatsApp (11) 98765-4321.";
	}

	/**
	 * Another text of this run, with fewer skills than {@link #textWithSkills()} (no Git, no Spring): its resumes have
	 * other filters, so it is not refused as a repetition of the first one.
	 */
	private String textWithOtherSkills() {
		return "Segunda vaga " + this.run + " para pessoa desenvolvedora backend com Java e SQL, "
				+ "trabalhando em equipe com foco em qualidade e entregas continuas, contrato PJ. WhatsApp (11) 98765-4321.";
	}

	private CcpJsonRepresentation keyOf(String text) {
		CcpJsonRepresentation withTheText = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPosting.Fields.description, text);
		CcpJsonRepresentation withTheId = VisJsonTransformerJobPostingId.INSTANCE.execute(withTheText);
		return withTheId.getJsonPiece(VisEntityJobPosting.Fields.postId);
	}

	private String operatorTypes(String text) {
		CcpJsonRepresentation message = CcpOtherConstants.EMPTY_JSON
				.put(JnJsonInstantMessengerFields.botName, JbBotType.support)
				.put(JnJsonInstantMessengerFields.chatId, SUPPORT_CHAT)
				.put(JnJsonCommonsFields.message, text)
				.put(JbBotEngine.Fields.message_id, 1);
		JbBotType.support.getBot().execute(message);
		CcpJsonRepresentation reply = TELEGRAM.lastMessageFor(SUPPORT_CHAT);
		String replyText = reply.getAsString(JnJsonCommonsFields.message);
		return replyText;
	}
}
