package com.jb.business.bots.engine;

import static org.junit.Assert.fail;

import com.ccp.flow.CcpErrorFlowDisturb;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNotEquals;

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
import com.ccp.especifications.email.CcpEmailSuppressionList;
import com.jb.entities.JbEntityBotCommandStepSession;
import com.jn.entities.JnEntityEmailSuppressed;
import com.jn.entities.JnEntityBotCommand;
import com.jn.entities.JnEntityBotCommandName;
import com.jn.entities.JnEntityBotCommandStep;
import com.jn.entities.JnEntityBotCommandStepEndMessage;
import com.jn.json.fields.validation.JnJsonCommonsFields;
import com.jn.json.fields.validation.JnJsonInstantMessengerFields;
import com.jn.entities.JnEntityGrouper;
import com.jn.entities.JnEntityVirtualRecordsTotal;
import com.ccp.json.validations.global.engine.CcpJsonValidationError;
import com.vis.business.job.posting.VisBusinessSaveTheJobPostingThroughTheApi;
import com.vis.business.job.posting.VisBusinessClassifyTheAreaOfTheJobPosting;
import com.vis.business.job.posting.VisJobPostingContactLink;
import com.vis.business.job.posting.VisJobPostingLocks;
import com.jn.utils.JnGroupers;
import com.ccp.especifications.db.utils.entity.decorators.enums.CcpEntityExpurgableOptions;
import com.vis.business.job.posting.VisBusinessFindTheMostCoveredSkills;
import com.vis.business.job.posting.VisBusinessJobPostingsOfTheResume;
import com.ccp.hash.CcpHashAlgorithm;
import com.ccp.decorators.CcpStringDecorator;
import com.vis.json.fields.validation.VisJsonFieldsSkills;
import com.vis.business.recruiter.resumes.VisRecruiterResumesFields;
import com.vis.business.job.posting.VisBusinessBuildTheCandidateJobPostingsEmail;
import com.vis.business.job.posting.VisBusinessJobPostingsOfTheLastDays;
import com.vis.business.job.posting.VisBusinessSaveTheResumeFilterOfTheJobPosting;
import com.vis.business.resume.filter.VisBusinessCountTheResumesOfTheFilter;
import com.vis.business.resume.filter.VisBusinessGetTheResumeFilter;
import com.vis.business.job.posting.VisBusinessJobPostingPublishingMessage;
import com.vis.business.job.posting.VisBusinessPublishJobPostingsOfTheMinute;
import com.vis.business.job.posting.VisBusinessChooseThePublishingMinuteOfTheJobPosting;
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
import com.vis.entities.VisEntityVirtualResumeJobPostingWeek;
import com.vis.entities.VisEntityVirtualSkillJobPostingWeek;
import com.vis.json.transformers.VisJobPostingMinuteCombinations;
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
	 * The ways to contact who is responsible for the job posting that /salvarVaga takes: a WhatsApp (its link, a number
	 * told as WhatsApp or, since 2026-12-07, a Brazilian cell phone even when the text does not say WhatsApp), a link of a
	 * site or an e-mail; a landline, or only links of Telegram and of the social networks, are not one.
	 */
	@Test
	public void theContactOfTheJobPostingIsAWhatsAppALinkOrAnEmail() {
		assertEquals("11987654321", VisTelegramContact.findEmailLinkOrWhatsApp("Envie seu currículo pelo WhatsApp (11) 98765-4321."));
		assertEquals("5511987654321", VisTelegramContact.findEmailLinkOrWhatsApp("Contato: +55 11 98765-4321 (whatsapp)"));
		assertEquals("https://wa.me/5511987654321", VisTelegramContact.findEmailLinkOrWhatsApp("Fale conosco em https://wa.me/5511987654321."));
		assertEquals("https://empresa.com.br/vagas/123", VisTelegramContact.findEmailLinkOrWhatsApp("Inscreva-se em https://empresa.com.br/vagas/123."));
		assertEquals("www.empresa.com.br/carreiras", VisTelegramContact.findEmailLinkOrWhatsApp("Inscrições: www.empresa.com.br/carreiras"));
		assertEquals("rh@empresa.com.br", VisTelegramContact.findEmailLinkOrWhatsApp("Currículos para rh@empresa.com.br"));
		assertEquals("11987654321", VisTelegramContact.findEmailLinkOrWhatsApp("Ligue para (11) 98765-4321."));
		assertEquals("11982756522", VisTelegramContact.findEmailLinkOrWhatsApp("Interessados enviar currículo para o 11982756522 / Todo início do processo será por lá."));
		assertEquals("11982756522", VisTelegramContact.findEmailLinkOrWhatsApp("Interessados enviar currículo para o telefone 11 982756522"));
		assertEquals("11945552708", VisTelegramContact.findEmailLinkOrWhatsApp("Mande seu currículo para o número: 11 94555-2708"));
		assertEquals("5511987654321", VisTelegramContact.findEmailLinkOrWhatsApp("Currículos: +55 (11) 98765-4321"));
		assertEquals("", VisTelegramContact.findEmailLinkOrWhatsApp("Ligue para (11) 3333-4444."));
		assertEquals("", VisTelegramContact.findEmailLinkOrWhatsApp("Siga https://t.me/vagas e https://instagram.com/empresa"));
		assertEquals("11987654321", VisTelegramContact.find("Ligue para (11) 98765-4321."));
		assertEquals("1133334444", VisTelegramContact.find("Ligue para (11) 3333-4444."));

		// the link of a site, required on the screen of the rankings, is found whatever else the text has (2026-12-16)
		assertEquals("https://empresa.com.br/vagas/9", VisJobPostingContactLink.find("Curriculos para rh@empresa.com.br ou em https://empresa.com.br/vagas/9."));
		assertEquals("https://empresa.com.br/vagas/9", VisJobPostingContactLink.find("WhatsApp https://wa.me/5511987654321 ou https://empresa.com.br/vagas/9"));
		assertEquals("", VisJobPostingContactLink.find("Curriculos para rh@empresa.com.br ou WhatsApp https://wa.me/5511987654321"));
		assertEquals("", VisJobPostingContactLink.find("Siga https://t.me/vagas e envie para rh@empresa.com.br"));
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

		// since 2026-12-15 /sair also tells the totals of the job postings and of the recipients of their e-mails, read from
		// their groups of totals in jn_grouper
		String exitReply = this.operatorTypes("/sair");
		assertFalse("/sair ends the loop", JbEntityBotCommandStepSession.ENTITY.exists(this.sessionKey()));
		long jobPostings = JnEntityVirtualRecordsTotal.getTotal(false, "vis_job_posting");
		long emailRecipients = JnEntityVirtualRecordsTotal.getTotal(false, "vis_job_posting_email_recipient");
		String totals = "Totais agora: " + jobPostings + " vaga(s) em vis_job_posting e " + emailRecipients + " destinatário(s) de e-mail em vis_job_posting_email_recipient.";
		assertTrue(exitReply, exitReply.endsWith("\n\n" + totals));
		assertTrue("the two job postings of the test are counted", jobPostings >= 2);
	}

	/** Since 2026-12-16 the job posting of /salvarVaga is saved for pleno, senior and especialista. */
	@Test
	public void saveJobPostingSavesForMidLevelSeniorAndSpecialist() {
		this.operatorTypes("/salvarVaga");
		String text = this.textWithSkills();
		this.operatorTypes(text);
		this.savedJobPostings.add(this.keyOf(text));
		CcpJsonRepresentation saved = VisEntityJobPosting.ENTITY.getOneById(this.keyOf(text));
		assertEquals(List.of("pleno", "senior", "especialista"), saved.getAsStringList(VisEntityJobPosting.Fields.seniority));
		assertEquals("bot", saved.getAsString(VisEntityJobPosting.Fields.source));
	}

	/**
	 * /salvarVagaJr (since 2026-12-16) is the loop of /salvarVaga whose job postings are saved for estag and junior, until
	 * /sair, which tells the same totals.
	 */
	@Test
	public void saveJuniorJobPostingSavesForInternshipAndJuniorUntilTheOperatorExits() {
		String question = this.operatorTypes("/salvarVagaJr");
		assertTrue(question, question.startsWith("Digite o texto da vaga, de 100 a 3400 caracteres"));
		String firstText = this.textWithSkills();
		String firstReply = this.operatorTypes(firstText);
		this.savedJobPostings.add(this.keyOf(firstText));
		assertTrue(firstReply, firstReply.endsWith("Envie a próxima vaga ou digite /sair para encerrar."));
		CcpJsonRepresentation firstSaved = VisEntityJobPosting.ENTITY.getOneById(this.keyOf(firstText));
		assertEquals(List.of("estag", "junior"), firstSaved.getAsStringList(VisEntityJobPosting.Fields.seniority));
		assertEquals("bot", firstSaved.getAsString(VisEntityJobPosting.Fields.source));

		String secondText = this.textWithOtherSkills();
		this.operatorTypes(secondText);
		this.savedJobPostings.add(this.keyOf(secondText));
		CcpJsonRepresentation secondSaved = VisEntityJobPosting.ENTITY.getOneById(this.keyOf(secondText));
		assertEquals(List.of("estag", "junior"), secondSaved.getAsStringList(VisEntityJobPosting.Fields.seniority));

		String exitReply = this.operatorTypes("/sair");
		assertFalse("/sair ends the loop", JbEntityBotCommandStepSession.ENTITY.exists(this.sessionKey()));
		assertTrue(exitReply, exitReply.contains("Totais agora: "));
	}

	/**
	 * The e-mail of an active recruiter typed in /salvarVagaJr goes to the copy of the confirmation of /salvarRh of
	 * /salvarVagaJr, whose end leads back to the step of the text of /salvarVagaJr: the next job posting is junior.
	 */
	@Test
	public void theEmailOfAnActiveRecruiterInSaveJuniorJobPostingGoesBackToTheJuniorJobPostings() {
		String recruiterEmail = "ativo.rh.jr." + this.run + "@empresateste.com.br";
		this.recruiterEmails.add(recruiterEmail);
		CcpJsonRepresentation recruiterKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, recruiterEmail);
		CcpJsonRepresentation loginRecruiter = recruiterKey.put(VisEntityRecruiter.Fields.source, VisEntityRecruiter.Sources.login.name());
		VisEntityRecruiter.ENTITY.save(com.vis.business.recruiter.VisBusinessPrepareRecruiter.INSTANCE.execute(loginRecruiter));
		this.operatorTypes("/salvarVagaJr");
		String question = this.operatorTypes(recruiterEmail);
		assertTrue(question, question.startsWith("O e-mail " + recruiterEmail + " é de um recrutador ativo."));
		String reply = this.operatorTypes("Não");
		assertTrue(reply, reply.endsWith(NEXT_JOB_POSTING));
		assertTrue(VisEntityRecruiter.ENTITY.exists(recruiterKey));
		String text = this.textWithSkills();
		this.operatorTypes(text);
		this.savedJobPostings.add(this.keyOf(text));
		CcpJsonRepresentation saved = VisEntityJobPosting.ENTITY.getOneById(this.keyOf(text));
		assertEquals(List.of("estag", "junior"), saved.getAsStringList(VisEntityJobPosting.Fields.seniority));
	}

	/**
	 * The total of the job postings in jn_grouper (since 2026-12-15, @CcpEntityGrouperChildTotal) follows the saves and the
	 * deletes: a saving that inserts adds 1, the same text saved again changes nothing, the delete takes 1 out.
	 */
	@Test
	public void theTotalOfTheJobPostingsFollowsTheSavesAndTheDeletes() {
		long before = JnEntityVirtualRecordsTotal.getTotal(false, "vis_job_posting");
		String text = this.textWithSkills();
		CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityJobPosting.Fields.description, text)
				.put(VisEntityJobPosting.Fields.timestamp, System.currentTimeMillis())
				.put(VisEntityJobPosting.Fields.source, "automation");
		CcpJsonRepresentation withTheId = VisEntityJobPosting.ENTITY.getJsonWithHandledPrimaryKey(jobPosting);
		VisEntityJobPosting.ENTITY.save(withTheId);
		this.savedJobPostings.add(this.keyOf(text));
		assertEquals("the insertion adds 1", before + 1, JnEntityVirtualRecordsTotal.getTotal(false, "vis_job_posting"));

		VisEntityJobPosting.ENTITY.save(withTheId);
		assertEquals("the same text saved again changes nothing", before + 1, JnEntityVirtualRecordsTotal.getTotal(false, "vis_job_posting"));

		VisEntityJobPosting.ENTITY.delete(this.keyOf(text));
		assertEquals("the delete takes 1 out", before, JnEntityVirtualRecordsTotal.getTotal(false, "vis_job_posting"));
	}

	/**
	 * The engine of /salvarVaga as an endpoint with session (since 2026-12-15): the text is saved with the seniorities given
	 * and the SHA-1 of the e-mail of the session; without seniorities the record has none (it is for every seniority).
	 */
	@Test
	public void theEndpointSavesTheJobPostingWithItsSeniorities() {
		String poster = "endpoint" + this.run + "@teste.com";
		String text = this.textWithSkills();
		CcpJsonRepresentation json = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.email, poster)
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.description, "  " + text + "  ")
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.seniority, List.of("estag", "junior"));
		CcpJsonRepresentation answer = VisBusinessSaveTheJobPostingThroughTheApi.INSTANCE.execute(json);
		this.savedJobPostings.add(this.keyOf(text));
		assertEquals(this.keyOf(text), answer);
		CcpJsonRepresentation saved = VisEntityJobPosting.ENTITY.getOneById(this.keyOf(text));
		assertEquals(List.of("estag", "junior"), saved.getAsStringList(VisEntityJobPosting.Fields.seniority));
		assertEquals(VisJobPostingLocks.hashOf(poster), saved.getAsString(VisEntityJobPosting.Fields.posterEmail));

		String otherText = this.textWithOtherSkills();
		CcpJsonRepresentation forEverySeniority = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.email, poster)
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.description, otherText);
		VisBusinessSaveTheJobPostingThroughTheApi.INSTANCE.execute(forEverySeniority);
		this.savedJobPostings.add(this.keyOf(otherText));
		CcpJsonRepresentation savedForEverySeniority = VisEntityJobPosting.ENTITY.getOneById(this.keyOf(otherText));
		// since 2026-12-16 a job posting without seniorities is for pleno, senior and especialista (the default of the entity)
		assertEquals(List.of("pleno", "senior", "especialista"), savedForEverySeniority.getAsStringList(VisEntityJobPosting.Fields.seniority));
	}

	/**
	 * The endpoint refuses, as the bot, a text of another size (400) and a text without contact (422), and refuses a
	 * seniority that does not exist; nothing is saved.
	 */
	@Test
	public void theEndpointRefusesATextOfAnotherSizeOrWithoutContact() {
		String poster = "endpoint" + this.run + "@teste.com";
		String shortText = "Vaga Java " + this.run + " WhatsApp (11) 98765-4321.";
		assertEquals(400, this.statusOfTheEndpoint(poster, shortText));
		String withoutContact = this.textWithSkills().replace(" WhatsApp (11) 98765-4321.", " Interessados, comentem aqui no post.");
		assertEquals(422, this.statusOfTheEndpoint(poster, withoutContact));
		this.savedJobPostings.add(this.keyOf(withoutContact));
		assertFalse(VisEntityJobPosting.ENTITY.exists(this.keyOf(withoutContact)));
		CcpJsonRepresentation invalidSeniority = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.email, poster)
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.description, this.textWithSkills())
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.seniority, List.of("trainee"));
		try {
			VisBusinessSaveTheJobPostingThroughTheApi.INSTANCE.execute(invalidSeniority);
			fail("a seniority that does not exist was accepted");
		} catch (CcpJsonValidationError expected) {
		}
		assertFalse(VisEntityJobPosting.ENTITY.exists(this.keyOf(this.textWithSkills())));
	}

	private int statusOfTheEndpoint(String poster, String text) {
		CcpJsonRepresentation json = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.email, poster)
				.put(VisBusinessSaveTheJobPostingThroughTheApi.Fields.description, text);
		try {
			VisBusinessSaveTheJobPostingThroughTheApi.INSTANCE.execute(json);
		} catch (CcpErrorFlowDisturb e) {
			return e.status.asNumber();
		}
		fail("no status");
		return 0;
	}

	/**
	 * A text written in the styled letters of the LinkedIn posts (since 2026-12-08) is saved with plain letters: the
	 * contact (a WhatsApp in styled digits) is found and the id is the one of the plain text.
	 */
	@Test
	public void aTextInStyledLettersIsSavedWithPlainLetters() {
		String text = this.textWithSkills();
		this.operatorTypes("/salvarVaga");

		String reply = this.operatorTypes(StyledLetters.of(text));

		this.savedJobPostings.add(this.keyOf(text));
		assertTrue(reply, reply.startsWith("A vaga foi recebida."));
		CcpJsonRepresentation saved = VisEntityJobPosting.ENTITY.getOneById(this.keyOf(text));
		assertEquals(text, saved.getAsString(VisEntityJobPosting.Fields.description));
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
	 * A text that is only an e-mail suppressed or unsubscribed (since 2026-12-08) is refused by /salvarRh: its reply goes
	 * with the question of the next job posting and the session stays in the step of the text.
	 */
	@Test
	public void aTextThatIsOnlyABlockedEmailIsRefusedAndGoesBackToTheJobPostings() {
		String suppressedEmail = "suprimido.rh." + this.run + "@empresateste.com.br";
		String unsubscribedEmail = "descadastrado.rh." + this.run + "@empresateste.com.br";
		this.recruiterEmails.add(suppressedEmail);
		this.recruiterEmails.add(unsubscribedEmail);
		CcpJsonRepresentation suppression = suppress(suppressedEmail);
		CcpJsonRepresentation unsubscription = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiterUnsubscribed.Fields.email, unsubscribedEmail);
		VisEntityRecruiterUnsubscribed.ENTITY.save(unsubscription);
		try {
			this.operatorTypes("/salvarVaga");

			String suppressedReply = this.operatorTypes(suppressedEmail);
			String unsubscribedReply = this.operatorTypes(unsubscribedEmail);

			assertEquals("O e-mail " + suppressedEmail + " está na lista de supressão do provedor de e-mail (bounce, spam ou endereço inválido). Nenhum recrutador foi cadastrado." + NEXT_JOB_POSTING, suppressedReply);
			assertEquals("O e-mail " + unsubscribedEmail + " pediu para deixar de receber o e-mail de currículos. Nenhum recrutador foi cadastrado." + NEXT_JOB_POSTING, unsubscribedReply);
			CcpJsonRepresentation suppressedKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, suppressedEmail);
			CcpJsonRepresentation unsubscribedKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, unsubscribedEmail);
			assertFalse(VisEntityRecruiter.ENTITY.exists(suppressedKey));
			assertFalse(VisEntityRecruiter.ENTITY.exists(unsubscribedKey));
			assertTrue("the session stays in the step of the text", JbEntityBotCommandStepSession.ENTITY.exists(this.sessionKey()));
		} finally {
			JnEntityEmailSuppressed.ENTITY.delete(suppression);
			VisEntityRecruiterUnsubscribed.ENTITY.delete(unsubscription);
		}
	}

	/** A text whose e-mail is suppressed by the e-mail provider (since 2026-12-08) does not make it a recruiter. */
	@Test
	public void aSuppressedEmailOfTheTextIsNotRegistered() {
		String recruiterEmail = "suprimido." + this.run + "@empresa-exemplo.com.br";
		this.recruiterEmails.add(recruiterEmail);
		CcpJsonRepresentation suppression = suppress(recruiterEmail);
		try {
			String text = "Vaga " + this.run + " de pessoa desenvolvedora com Java, SQL e Git, contrato CLT, envie o curriculo para " + recruiterEmail + " ainda hoje.";
			this.operatorTypes("/salvarVaga");
			this.operatorTypes(text);
			this.savedJobPostings.add(this.keyOf(text));
			assertTrue("the job posting is saved", VisEntityJobPosting.ENTITY.exists(this.keyOf(text)));
			CcpJsonRepresentation recruiterKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, recruiterEmail);
			assertFalse("the suppressed e-mail is not registered", VisEntityRecruiter.ENTITY.exists(recruiterKey));
		} finally {
			JnEntityEmailSuppressed.ENTITY.delete(suppression);
		}
	}

	private static CcpJsonRepresentation suppress(String email) {
		CcpJsonRepresentation suppression = CcpOtherConstants.EMPTY_JSON
				.put(JnEntityEmailSuppressed.Fields.email, email)
				.put(JnEntityEmailSuppressed.Fields.suppressionList, CcpEmailSuppressionList.bounces.name())
				.put(JnEntityEmailSuppressed.Fields.created, System.currentTimeMillis() / 1000);
		JnEntityEmailSuppressed.ENTITY.save(suppression);
		return CcpOtherConstants.EMPTY_JSON.put(JnEntityEmailSuppressed.Fields.email, email);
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
	 * filters and the text shared under curriculos@onias.site, and is the child of the group of the minute of its
	 * publishing, at least 10 minutes after the saving (since 2026-12-03; of an hour until then).
	 */
	@Test
	public void theTextIsSavedWithItsResumesAndInTheGroupOfItsMinute() {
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

		// the child of the group of the minute of the publishing, at least 10 minutes after the saving: the text and the id
		Long timestamp = saved.getAsLongNumber(JnJsonCommonsFields.timestamp);
		long publishing = this.publishingMomentOf(saved);
		long startOfTheMinuteOfTheSaving = timestamp - timestamp % 60_000L;
		assertTrue("10 minutes ahead at least", publishing >= startOfTheMinuteOfTheSaving + 10 * 60_000L);
		assertTrue("less than a day ahead", publishing < startOfTheMinuteOfTheSaving + 1440 * 60_000L);
		List<String> children = this.childrenOfTheMinute(publishing);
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
		assertTrue("the job posting is not a child of the group of its minute", found);
	}

	/**
	 * Since 2026-12-16 a text with at most one skill of vis_skill is a job posting of another area than technology: it is
	 * saved (until then a text without skills was refused) with {@code technology} false, without the search of resumes,
	 * the skills and the e-mail of resumes; the e-mails of the text stay recruiters.
	 */
	@Test
	public void aTextWithoutSkillsIsAJobPostingOfAnotherArea() {
		// lorem ipsum: no word of the dictionary of skills (a Portuguese text easily has one, "so" is SO)
		String recruiterEmail = "lorem." + this.run + "@empresa-exemplo.com.br";
		this.recruiterEmails.add(recruiterEmail);
		String text = "Lorem ipsum " + this.run + " dolor sit amet, consectetur adipiscing elit, sed do eiusmod tempor incididunt ut labore " + recruiterEmail + " magna aliqua.";
		this.operatorTypes("/saveJobPosting");
		this.operatorTypes(text);

		CcpJsonRepresentation key = this.keyOf(text);
		this.savedJobPostings.add(key);
		CcpJsonRepresentation saved = VisEntityJobPosting.ENTITY.getOneById(key);
		assertFalse("a text without skills is of another area", saved.getAsBoolean(VisEntityJobPosting.Fields.technology));
		assertFalse("no skill", saved.containsAllFields(VisEntityJobPosting.Fields.skills));
		assertFalse("no search of resumes", saved.containsAllFields(VisEntityJobPosting.Fields.resumeIds));
		assertTrue("published as any other", saved.containsAllFields(VisEntityJobPosting.Fields.publishingMinute));
		CcpJsonRepresentation recruiterKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, recruiterEmail);
		assertTrue("the recruiters are registered", VisEntityRecruiter.ENTITY.exists(recruiterKey));
		CcpJsonRepresentation recipientKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPostingEmailRecipient.Fields.email, recruiterEmail);
		assertFalse("no e-mail went, no recipient is recorded", VisEntityJobPostingEmailRecipient.ENTITY.exists(recipientKey));
	}

	/**
	 * Three skills do not make a job posting of technology; four do (since 2026-12-17, the user's choice; two did from
	 * 2026-12-16 on, and SAP, ERP and TOTVS made a job posting of accounting one of technology).
	 */
	@Test
	public void onlyFourOrMoreSkillsMakeAJobPostingOfTechnology() {
		String loremWithJava = "Lorem ipsum " + this.run + " dolor sit amet Java, consectetur adipiscing elit lorem." + this.run + "@empresa-exemplo.com.br";
		String loremWithThreeSkills = loremWithJava + " Python, Docker";
		String loremWithFourSkills = loremWithThreeSkills + " e Kubernetes";
		assertEquals(1, VisBusinessClassifyTheAreaOfTheJobPosting.countSkills(loremWithJava));
		assertEquals(3, VisBusinessClassifyTheAreaOfTheJobPosting.countSkills(loremWithThreeSkills));
		assertEquals(4, VisBusinessClassifyTheAreaOfTheJobPosting.countSkills(loremWithFourSkills));
		CcpJsonRepresentation oneSkill = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPosting.Fields.description, loremWithJava);
		CcpJsonRepresentation threeSkills = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPosting.Fields.description, loremWithThreeSkills);
		CcpJsonRepresentation fourSkills = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPosting.Fields.description, loremWithFourSkills);
		assertFalse(VisBusinessClassifyTheAreaOfTheJobPosting.INSTANCE.execute(oneSkill).getAsBoolean(VisEntityJobPosting.Fields.technology));
		assertFalse(VisBusinessClassifyTheAreaOfTheJobPosting.INSTANCE.execute(threeSkills).getAsBoolean(VisEntityJobPosting.Fields.technology));
		assertTrue(VisBusinessClassifyTheAreaOfTheJobPosting.INSTANCE.execute(fourSkills).getAsBoolean(VisEntityJobPosting.Fields.technology));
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
	 * A second job posting whose resumes have the same filters (the same skills and the same contact) as an earlier one is
	 * the same job posting sent again, usually with more text (since 2026-12-15; refused from 2026-11-27 until then): the
	 * second one is saved, the earlier one is deleted (and leaves the total), and the link shows the new text.
	 */
	@Test
	public void aJobPostingWhoseFiltersAlreadyHaveATextReplacesTheEarlierOne() {
		String firstText = this.textWithSkills();
		this.operatorTypes("/salvarVaga");
		this.operatorTypes(firstText);
		this.savedJobPostings.add(this.keyOf(firstText));
		assertTrue(VisEntityJobPosting.ENTITY.exists(this.keyOf(firstText)));
		long totalWithTheFirst = JnEntityVirtualRecordsTotal.getTotal(false, "vis_job_posting");

		String secondText = firstText + " Mais detalhes: contratação CLT, vale-refeição e plano de saúde.";
		this.operatorTypes(secondText);
		this.savedJobPostings.add(this.keyOf(secondText));
		assertTrue("the same filters, the second job posting is saved", VisEntityJobPosting.ENTITY.exists(this.keyOf(secondText)));
		assertFalse("the earlier job posting is replaced", VisEntityJobPosting.ENTITY.exists(this.keyOf(firstText)));
		assertEquals("one job posting replaces the other", totalWithTheFirst, JnEntityVirtualRecordsTotal.getTotal(false, "vis_job_posting"));

		// the link of the job posting shows the new text
		CcpJsonRepresentation second = VisEntityJobPosting.ENTITY.getOneById(this.keyOf(secondText));
		String link = second.getAsString(VisEntityJobPosting.Fields.linkToShowResumes);
		String filterId = link.substring(link.indexOf("filtro=") + "filtro=".length(), link.indexOf("&email="));
		CcpJsonRepresentation descriptionKey = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityResumeFilterDescription.Fields.filterId, filterId)
				.put(VisEntityResumeFilterDescription.Fields.email, SHARING_EMAIL);
		CcpJsonRepresentation description = VisEntityResumeFilterDescription.ENTITY.getOneById(descriptionKey);
		assertEquals(secondText, description.getAsString(VisEntityResumeFilterDescription.Fields.description));

		// the same text sent once more has nothing to update: it is refused and the job posting stays as it is
		CcpJsonRepresentation beforeTheRepetition = VisEntityJobPosting.ENTITY.getOneById(this.keyOf(secondText));
		this.operatorTypes(secondText);
		CcpJsonRepresentation afterTheRepetition = VisEntityJobPosting.ENTITY.getOneById(this.keyOf(secondText));
		assertEquals("not saved again", beforeTheRepetition.getAsString(VisEntityJobPosting.Fields.timestamp), afterTheRepetition.getAsString(VisEntityJobPosting.Fields.timestamp));
		assertTrue(VisEntityJobPosting.ENTITY.exists(this.keyOf(secondText)));
		assertEquals(totalWithTheFirst, JnEntityVirtualRecordsTotal.getTotal(false, "vis_job_posting"));
	}

	/**
	 * Job postings with the same skills and different contacts are both saved (since 2026-12-08): the text is shared under
	 * the id of the filters followed by _ and the hash of the contact, so each one has its own link; the screen opened with
	 * either link reads the same filters and the text of its own job posting.
	 */
	@Test
	public void jobPostingsWithTheSameSkillsAndDifferentContactsAreBothSaved() {
		String firstText = this.textWithSkills();
		String secondText = firstText.replace("WhatsApp (11) 98765-4321.", "Curriculos para vagas" + this.run + "@empresa.com.br.");
		this.operatorTypes("/salvarVaga");
		this.operatorTypes(firstText);
		this.savedJobPostings.add(this.keyOf(firstText));
		this.operatorTypes(secondText);
		this.savedJobPostings.add(this.keyOf(secondText));
		assertTrue("the first job posting is saved", VisEntityJobPosting.ENTITY.exists(this.keyOf(firstText)));
		assertTrue("another contact, the second job posting is saved too", VisEntityJobPosting.ENTITY.exists(this.keyOf(secondText)));

		String firstId = this.filterIdOfTheLink(firstText);
		String secondId = this.filterIdOfTheLink(secondText);
		assertTrue(firstId, firstId.contains("_"));
		assertTrue(secondId, secondId.contains("_"));
		String filtersOfTheFirst = firstId.split("_")[0];
		String filtersOfTheSecond = secondId.split("_")[0];
		assertEquals("the same filters", filtersOfTheFirst, filtersOfTheSecond);
		assertNotEquals("each contact has its own link", firstId, secondId);

		// the screen, opened with each link, reads the filters by the part before the _ and the text of its job posting
		CcpJsonRepresentation ofTheFirst = this.filtersOfTheLink(firstId);
		CcpJsonRepresentation ofTheSecond = this.filtersOfTheLink(secondId);
		assertEquals(firstText, ofTheFirst.getAsString(VisEntityResumeFilterDescription.Fields.description));
		assertEquals(secondText, ofTheSecond.getAsString(VisEntityResumeFilterDescription.Fields.description));
		CcpJsonRepresentation filtersWithoutTheText = ofTheFirst.removeFields(VisEntityResumeFilterDescription.Fields.description);
		CcpJsonRepresentation filtersAlone = VisBusinessGetTheResumeFilter.INSTANCE.execute(CcpOtherConstants.EMPTY_JSON.put(VisBusinessGetTheResumeFilter.Fields.id, filtersOfTheFirst));
		assertEquals("the filters of the link are the ones of the search", filtersAlone, filtersWithoutTheText);
	}

	private String filterIdOfTheLink(String text) {
		CcpJsonRepresentation saved = VisEntityJobPosting.ENTITY.getOneById(this.keyOf(text));
		String link = saved.getAsString(VisEntityJobPosting.Fields.linkToShowResumes);
		String filterId = link.substring(link.indexOf("filtro=") + "filtro=".length(), link.indexOf("&email="));
		return filterId;
	}

	private CcpJsonRepresentation filtersOfTheLink(String filterId) {
		CcpJsonRepresentation json = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessGetTheResumeFilter.Fields.id, filterId)
				.put(VisBusinessGetTheResumeFilter.Fields.email, SHARING_EMAIL);
		CcpJsonRepresentation filters = VisBusinessGetTheResumeFilter.INSTANCE.execute(json);
		return filters;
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
	 * The minute of the publishing (since 2026-12-03): {@code M} the minute of the day of the saving, the minute is
	 * {@code M + max(|timestamp % 1440 - M|, 10)}, always at least 10 minutes ahead; past 23:59, one of the first 10
	 * minutes of the next day, {@code (M + distance - 1440) % 10}, still at least 10 minutes after the saving (saved at
	 * 23:58, 00:08 or 00:09). The example of the request: saved at 13:13, {@code M = 793}. The groups of 2026-11-26 and 27
	 * are empty, none of them full.
	 */
	@Test
	public void theMinuteOfThePublishingIsDrawnAtLeastTenMinutesAhead() {
		ZoneId saoPaulo = ZoneId.of("America/Sao_Paulo");
		Set<Long> distances = new TreeSet<>();
		Set<Integer> minutesOfTheNextDay = new TreeSet<>();
		int[][] savings = {{13, 13}, {0, 0}, {9, 40}, {20, 0}, {23, 30}, {23, 55}, {23, 58}, {23, 59}};
		for (int[] saving : savings) {
			ZonedDateTime savingTime = ZonedDateTime.of(2026, 11, 26, saving[0], saving[1], 0, 0, saoPaulo);
			long start = savingTime.toInstant().toEpochMilli();
			int minuteOfTheSaving = saving[0] * 60 + saving[1];
			long startOfTheNextDay = start + (1440 - minuteOfTheSaving) * 60_000L;
			for (long timestamp = start; timestamp < start + 60_000L; timestamp += 997) {
				long distance = Math.max(Math.abs(timestamp % 1440 - minuteOfTheSaving), 10);
				long target = minuteOfTheSaving + distance;
				long earliest = Math.max(0, minuteOfTheSaving + 10 - 1440);
				long expected = target < 1440 ? start + distance * 60_000L : startOfTheNextDay + (earliest + (target - 1440) % (10 - earliest)) * 60_000L;
				CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPosting.Fields.timestamp, timestamp);
				CcpJsonRepresentation withTheMinute = VisBusinessChooseThePublishingMinuteOfTheJobPosting.INSTANCE.execute(jobPosting);
				long publishing = this.publishingMomentOf(withTheMinute);
				String when = "saved at " + saving[0] + ":" + saving[1] + ", millisecond " + timestamp;
				assertEquals(when, expected, publishing);
				assertTrue(when + ": 10 minutes ahead at least", publishing >= start + 10 * 60_000L);
				boolean nextDay = publishing >= startOfTheNextDay;
				int minute = withTheMinute.getAsIntegerNumber(VisEntityJobPosting.Fields.publishingMinute);
				if (nextDay) {
					assertEquals(when, "20261127", withTheMinute.getAsString(VisEntityJobPosting.Fields.publishingDay));
					assertTrue(when + ": one of the first 10 minutes of the next day, not " + minute, minute < 10);
					minutesOfTheNextDay.add(minute);
					continue;
				}
				assertEquals(when, "20261126", withTheMinute.getAsString(VisEntityJobPosting.Fields.publishingDay));
				assertEquals(when, target, minute);
				distances.add(distance);
			}
		}
		assertTrue("the minutes are drawn, not fixed: " + distances, distances.size() > 10);
		assertTrue("the first minutes of the next day are drawn too: " + minutesOfTheNextDay, minutesOfTheNextDay.size() > 2);
	}

	/**
	 * A minute holds at most 10 job postings (since 2026-12-03): with its group full, the job posting goes to the next
	 * minute, and with the next one full too, to the one after it.
	 */
	@Test
	public void aFullMinutePassesTheJobPostingToTheNextOne() {
		long timestamp = ZonedDateTime.of(2026, 11, 26, 13, 13, 0, 0, ZoneId.of("America/Sao_Paulo")).toInstant().toEpochMilli() + this.run % 60_000L;
		CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPosting.Fields.timestamp, timestamp);
		long drawn = this.publishingMomentOf(VisBusinessChooseThePublishingMinuteOfTheJobPosting.INSTANCE.execute(jobPosting));
		this.fillTheMinute(drawn, 10);
		this.fillTheMinute(drawn + 60_000L, 10);
		this.fillTheMinute(drawn + 120_000L, 9);
		try {
			ElasticsearchLocal.refresh("jn_grouper");
			long chosen = this.publishingMomentOf(VisBusinessChooseThePublishingMinuteOfTheJobPosting.INSTANCE.execute(jobPosting));
			assertEquals("two full minutes, the third has room", drawn + 120_000L, chosen);
		} finally {
			this.emptyTheMinute(drawn);
			this.emptyTheMinute(drawn + 60_000L);
			this.emptyTheMinute(drawn + 120_000L);
		}
	}

	/** Puts children of this run in the group of a minute, as if job postings had taken it. */
	private void fillTheMinute(long minute, int howMany) {
		List<String> children = new ArrayList<>();
		for (int child = 0; child < howMany; child++) {
			children.add("{\"id\":\"full-" + this.run + "-" + child + "\"}");
		}
		String parentId = VisJobPostingMinuteCombinations.getParentIdOfTheMinute(minute);
		CcpJsonRepresentation parentJson = VisJobPostingMinuteCombinations.getGroupOfTheMinute(minute);
		JnGroupers.addChildren(JnGroupers.getGrouper(false), "vis_virtual_job_posting_minute", "vis_job_posting", java.util.Map.of(parentId, children), java.util.Map.of(parentId, parentJson));
	}

	/** Takes out of the group of a minute every child it has. */
	private void emptyTheMinute(long minute) {
		String parentId = VisJobPostingMinuteCombinations.getParentIdOfTheMinute(minute);
		List<String> children = JnGroupers.getChildren(false, "vis_virtual_job_posting_minute", "vis_job_posting", parentId);
		JnGroupers.removeChildren(JnGroupers.getGrouper(false), "vis_virtual_job_posting_minute", "vis_job_posting", java.util.Map.of(parentId, children));
	}

	/** The first millisecond of the minute of the publishing of a job posting. */
	private long publishingMomentOf(CcpJsonRepresentation jobPosting) {
		String day = jobPosting.getAsString(VisEntityJobPosting.Fields.publishingDay);
		int minute = jobPosting.getAsIntegerNumber(VisEntityJobPosting.Fields.publishingMinute);
		ZonedDateTime startOfTheDay = ZonedDateTime.of(Integer.parseInt(day.substring(0, 4)), Integer.parseInt(day.substring(4, 6)), Integer.parseInt(day.substring(6, 8)), 0, 0, 0, 0, ZoneId.of("America/Sao_Paulo"));
		return startOfTheDay.toInstant().toEpochMilli() + minute * 60_000L;
	}

	/** The children of the group of the minute of a moment. */
	private List<String> childrenOfTheMinute(long minute) {
		String parentId = VisJobPostingMinuteCombinations.getParentIdOfTheMinute(minute);
		return JnGroupers.getChildren(false, "vis_virtual_job_posting_minute", "vis_job_posting", parentId);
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
		// since 2026-12-17 the header is the one to the candidates and the links of the other groups close the footer
		assertTrue(message, message.startsWith("<b>Muita vaga para olhar nesse grupo? <a href=\"https://onias.site/meus-dados/vagas?tab=posts\">veja só as que têm a ver com o seu cv</a>\n"
				+ "além disso, enviamos seu cv para 2 mil rhs todos os dias, <a href=\"https://onias.site/meus-dados/meu-curriculo\">cadastre</a></b>.\n\nVaga &lt;Java&gt; &amp; Spring "));
		assertTrue(message, message.contains("<b>Recrutador, cadastre vagas e receba currículos exatamente aderentes à sua vaga.\n"
				+ "Esta vaga por exemplo encontrou 12 currículos (média CLT R$ 9.500,00, média PJ não informada, média de experiência 4,5 anos) "
				+ "<a href=\"https://onias.site/curriculos/buscar?filtro=abc&email=" + SHARING_EMAIL + "\">Ver quais são estes currículos</a></b>\n\n"));
		assertTrue(message, message.endsWith("currículos</a></b>\n\n<b>É cansativo buscar vagas pro teu perfil neste grupo? <a href=\"https://t.me/onias_site_user_prd_bot\">Fale comigo</a>. "
				+ "Gratuitamente enviamos seu currículo todos os dias a 2 mil emails de rh. Acompanhe as vagas condizentes com as palavras do teu currículo <a href=\"https://onias.site/meus-dados/vagas?tab=posts\">aqui</a></b>\n\n"
				+ "Outras vagas\nJr, trainee e estágio: https://t.me/+s9crhLq_tLdhZmU5\nTodas as áreas: https://t.me/+fHU2a0vppVFlZTVh\nTecnologia: https://t.me/joinchat/q_PRgF_18n00NjEx"));
	}

	/** A job posting with no resume (no link) gets the paragraph to the recruiters without the example. */
	@Test
	public void theMessageOfAJobPostingWithoutResumesHasNoExample() {
		CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityJobPosting.Fields.description, "y".repeat(120))
				.put(VisEntityJobPosting.Fields.resumesCount, 0);
		String message = this.piecesOf(jobPosting).get(0);
		assertTrue(message, message.contains("<b>Recrutador, cadastre vagas e receba currículos exatamente aderentes à sua vaga, <a href=\"https://onias.site/curriculos/vagas-cadastradas\">clicando aqui</a></b>\n\n<b>É cansativo buscar vagas"));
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
		assertTrue(lastPiece, lastPiece.endsWith("\nTecnologia: https://t.me/joinchat/q_PRgF_18n00NjEx"));
		assertTrue(pieces.get(0), pieces.get(0).startsWith("<b>Muita vaga para olhar nesse grupo? "));
		String textPieces = String.join(" ", pieces.subList(0, pieces.size() - 1));
		String expected = description.replace("&", "&amp;").replaceAll("\\s+", " ");
		assertTrue("the text is kept whole", textPieces.replaceAll("\\s+", " ").contains(expected));
	}

	/**
	 * The process of every minute publishes the job postings of the group of the current minute in every group of
	 * technology (the chats of resumeType 1, each once) with the user bot, and takes them out of the group: the next run
	 * does not publish them again (since 2026-12-03; hour by hour until then).
	 */
	@Test
	public void theJobPostingsOfTheMinuteArePublishedInTheGroupsOfTechnologyOnlyOnce() {
		String text = this.textWithSkills();
		this.saveInTheGroupOfAMinute(text, 0);

		TELEGRAM.sentMessages.clear();
		CcpJsonRepresentation result = VisBusinessPublishJobPostingsOfTheMinute.INSTANCE.execute(CcpOtherConstants.EMPTY_JSON);
		System.out.println("PUBLISHING: " + result);
		int groups = result.getAsIntegerNumber(VisBusinessPublishJobPostingsOfTheMinute.Fields.groups);
		assertTrue("no group of technology in the local database", groups > 0);
		assertEquals(0, result.getAsIntegerNumber(VisBusinessPublishJobPostingsOfTheMinute.Fields.failures).intValue());

		Set<Long> chatsOfThisJobPosting = new TreeSet<>();
		List<CcpJsonRepresentation> sent = new ArrayList<>(TELEGRAM.sentMessages);
		for (CcpJsonRepresentation message : sent) {
			String messageText = message.getAsString(JnJsonCommonsFields.message);
			boolean ofThisJobPosting = messageText.contains(text);
			if (false == ofThisJobPosting) {
				continue;
			}
			assertEquals("user", message.getAsString(JnJsonInstantMessengerFields.botName));
			assertTrue(messageText, messageText.startsWith("<b>Muita vaga para olhar nesse grupo? "));
			boolean firstTime = chatsOfThisJobPosting.add(message.getAsLongNumber(JnJsonInstantMessengerFields.chatId));
			assertTrue("a group got the job posting twice", firstTime);
		}
		assertEquals("every group of technology gets the job posting once", groups, chatsOfThisJobPosting.size());

		// the messages kept in the queue while the consumers were down come one after another: nothing is published again
		ElasticsearchLocal.refresh("jn_grouper");
		TELEGRAM.sentMessages.clear();
		CcpJsonRepresentation again = VisBusinessPublishJobPostingsOfTheMinute.INSTANCE.execute(CcpOtherConstants.EMPTY_JSON);
		assertEquals(0, again.getAsIntegerNumber(VisBusinessPublishJobPostingsOfTheMinute.Fields.children).intValue());
		for (CcpJsonRepresentation message : TELEGRAM.sentMessages) {
			assertFalse("published twice", message.getAsString(JnJsonCommonsFields.message).contains(text));
		}
	}

	/**
	 * A job posting is saved, and its child moves from the group of the minute drawn to the group of a minute some minutes
	 * before the current one (0, the current one).
	 * @param text the text of the job posting
	 * @param minutesBefore how many minutes before the current one
	 * @return the record saved, with its id
	 */
	private CcpJsonRepresentation saveInTheGroupOfAMinute(String text, int minutesBefore) {
		long now = System.currentTimeMillis();
		CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityJobPosting.Fields.description, text)
				.put(VisEntityJobPosting.Fields.timestamp, now)
				.put(VisEntityJobPosting.Fields.source, "automation");
		CcpJsonRepresentation withTheId = VisEntityJobPosting.ENTITY.getJsonWithHandledPrimaryKey(jobPosting);
		VisEntityJobPosting.ENTITY.save(withTheId);
		this.savedJobPostings.add(this.keyOf(text));
		ElasticsearchLocal.refresh("jn_grouper");
		CcpJsonRepresentation saved = VisEntityJobPosting.ENTITY.getOneById(this.keyOf(text));
		long drawn = this.publishingMomentOf(saved);
		String recordId = VisEntityJobPosting.ENTITY.calculateId(saved);
		String child = null;
		for (String childText : this.childrenOfTheMinute(drawn)) {
			if (recordId.equals(new CcpJsonRepresentation(childText).getAsString(JnJsonCommonsFields.id))) {
				child = childText;
			}
		}
		assertTrue("the job posting is in the group of the minute drawn", child != null);
		String drawnParentId = VisJobPostingMinuteCombinations.getParentIdOfTheMinute(drawn);
		JnGroupers.removeChildren(JnGroupers.getGrouper(false), "vis_virtual_job_posting_minute", "vis_job_posting", java.util.Map.of(drawnParentId, List.of(child)));
		long minute = now - minutesBefore * 60_000L;
		String parentId = VisJobPostingMinuteCombinations.getParentIdOfTheMinute(minute);
		CcpJsonRepresentation parentJson = VisJobPostingMinuteCombinations.getGroupOfTheMinute(minute);
		JnGroupers.addChildren(JnGroupers.getGrouper(false), "vis_virtual_job_posting_minute", "vis_job_posting", java.util.Map.of(parentId, List.of(child)), java.util.Map.of(parentId, parentJson));
		ElasticsearchLocal.refresh("jn_grouper");
		return withTheId;
	}

	/**
	 * A job posting of the group of the minute that is not in the index is not published (since 2026-12-03): on 2026-12-02,
	 * after the records became weekly, the process calculated the id of the records saved as daily with the period of the
	 * week, did not find them, and sent each one as a message without the text. The record is read by the id kept in the
	 * child of the group, the id it was saved with.
	 */
	@Test
	public void aJobPostingOfTheMinuteNotFoundIsNotPublishedWithoutItsText() {
		String foundText = this.textWithSkills();
		this.saveInTheGroupOfAMinute(foundText, 0);
		String missingText = this.textWithOtherSkills();
		CcpJsonRepresentation missing = this.saveInTheGroupOfAMinute(missingText, 0);
		String missingId = VisEntityJobPosting.ENTITY.calculateId(missing);
		ElasticsearchLocal.delete("vis_job_posting", missingId);
		ElasticsearchLocal.refresh("vis_job_posting");

		TELEGRAM.sentMessages.clear();
		CcpJsonRepresentation result = VisBusinessPublishJobPostingsOfTheMinute.INSTANCE.execute(CcpOtherConstants.EMPTY_JSON);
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
	 * A minute whose run did not happen (the consumers restarting) is published by the next run: each run reads the
	 * groups of the 60 minutes before the current one too (since 2026-12-03).
	 */
	@Test
	public void aMinuteMissedIsPublishedByTheNextRun() {
		// skills of its own: a text whose filters another test of the run already saved is refused
		String text = "Terceira vaga " + this.run + " para pessoa desenvolvedora com Python, Django e PostgreSQL, "
				+ "trabalhando com APIs, Docker e boas praticas de engenharia de software, contrato CLT. WhatsApp (11) 98765-4321.";
		this.saveInTheGroupOfAMinute(text, 5);

		TELEGRAM.sentMessages.clear();
		CcpJsonRepresentation result = VisBusinessPublishJobPostingsOfTheMinute.INSTANCE.execute(CcpOtherConstants.EMPTY_JSON);
		System.out.println("PUBLISHING: " + result);
		boolean published = false;
		for (CcpJsonRepresentation message : TELEGRAM.sentMessages) {
			published |= message.getAsString(JnJsonCommonsFields.message).contains(text);
		}
		assertTrue("the job posting of the minute missed is published", published);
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
		String text = "Vaga " + this.run + " para pessoa desenvolvedora backend com Java, SQL e Git, contrato CLT, inicio imediato, envie o curriculo para "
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

		String secondText = "Segunda vaga " + this.run + " para pessoa desenvolvedora backend com Java, SQL, Git e APIs REST, contrato PJ, envie o curriculo para "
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
		// the id of the shared text has, after the id of the filters, _ and the hash of the contact (since 2026-12-08)
		String filterId = withTheFilter.getAsString(VisBusinessSaveTheResumeFilterOfTheJobPosting.Fields.filterId).split("_")[0];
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
		// the id of the shared text has, after the id of the filters, _ and the hash of the contact (since 2026-12-08)
		String filterId = withTheFilter.getAsString(VisBusinessSaveTheResumeFilterOfTheJobPosting.Fields.filterId).split("_")[0];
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

	/**
	 * The monthly e-mail of the job postings to the candidates (2026-12-11) takes the job postings of the last 7 days the
	 * tab "posts" shows: the owner of a resume found by the search sees the job posting; a candidate of the legacy index
	 * without a resume, whose skills (found in the old text, without type) are the required ones, sees it too; 8 days later
	 * it is gone.
	 */
	@Test
	public void theJobPostingsOfTheLastDaysGoToTheOwnerAndToTheLegacyCandidateWithTheSkills() {
		String text = "Vaga " + this.run + " para pessoa desenvolvedora com Python, Django, PostgreSQL e Docker, trabalhando com "
				+ "integracoes e filas, contrato PJ, inicio imediato e trabalho remoto. WhatsApp (11) 98765-4321.";
		CcpJsonRepresentation textInput = CcpOtherConstants.EMPTY_JSON.put(VisEntityJobPosting.Fields.description, text);
		CcpJsonRepresentation skillsOfTheText = VisBusinessFindTheSkillsOfTheJobPosting.INSTANCE.execute(textInput);
		List<String> requestedSkills = skillsOfTheText.getAsStringList(VisBusinessFindTheSkillsOfTheJobPosting.Fields.requestedSkills);
		this.saveResume("monthly", requestedSkills.toArray(new String[0]));
		String grouperIndex = JnEntityGrouper.ENTITY.getEntityMetaData().entityName;
		ElasticsearchLocal.refresh(grouperIndex);
		CcpJsonRepresentation withTheSkills = skillsOfTheText.put(VisEntityJobPosting.Fields.description, text);
		CcpJsonRepresentation withThePossibleSkills = VisBusinessFindTheMostCoveredSkills.INSTANCE.execute(withTheSkills);
		CcpJsonRepresentation withTheFilter = VisBusinessSaveTheResumeFilterOfTheJobPosting.INSTANCE.execute(withThePossibleSkills);
		String filterId = withTheFilter.getAsString(VisBusinessSaveTheResumeFilterOfTheJobPosting.Fields.filterId).split("_")[0];
		VisBusinessCountTheResumesOfTheFilter.getCache(filterId).delete();
		this.operatorTypes("/saveJobPosting");
		this.operatorTypes(text);
		CcpJsonRepresentation key = this.keyOf(text);
		this.savedJobPostings.add(key);
		CcpJsonRepresentation saved = VisEntityJobPosting.ENTITY.getOneById(key);
		String recordId = VisEntityJobPosting.ENTITY.calculateId(saved);
		List<String> requiredSkills = saved.getAsStringList(VisEntityJobPosting.Fields.requiredSkills);
		ElasticsearchLocal.refresh(grouperIndex);
		long now = System.currentTimeMillis();

		// the owner, with the resume as stored
		String ownerEmail = "jobposting.monthly." + this.run + "@jobsnow.com";
		CcpJsonRepresentation ownerKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityResume.Fields.email, ownerEmail);
		CcpJsonRepresentation ownerResume = VisEntityResume.ENTITY.getOneById(ownerKey);
		String ownerId = VisEntityResume.ENTITY.getJsonWithHandledPrimaryKey(ownerKey).getAsString(VisEntityResume.Fields.email);
		assertTrue("the owner sees the job posting of the last days", this.lastDaysHave(ownerId, ownerResume, now, recordId));

		// a candidate of the legacy index: no resume, the skills of the old text without type
		List<CcpJsonRepresentation> legacySkills = new ArrayList<>();
		for (String requiredSkill : requiredSkills) {
			legacySkills.add(CcpOtherConstants.EMPTY_JSON.put(VisJsonFieldsSkills.skill, requiredSkill));
		}
		CcpJsonRepresentation legacyResume = CcpOtherConstants.EMPTY_JSON.put(VisEntityResume.Fields.skill, legacySkills);
		String legacyId = new CcpStringDecorator("legacy." + this.run + "@jobsnow.com").email().hash().asString(CcpHashAlgorithm.SHA1);
		assertTrue("the legacy candidate with the required skills sees the job posting", this.lastDaysHave(legacyId, legacyResume, now, recordId));

		// 8 days later the job posting is out of the 7 days
		long eightDaysLater = now + 8L * 24 * 60 * 60 * 1000;
		assertFalse("a job posting older than 7 days is left out", this.lastDaysHave(ownerId, ownerResume, eightDaysLater, recordId));
	}

	private boolean lastDaysHave(String resumeId, CcpJsonRepresentation resume, long end, String recordId) {
		CcpJsonRepresentation input = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessJobPostingsOfTheLastDays.Fields.resumeId, resumeId)
				.put(VisBusinessJobPostingsOfTheLastDays.Fields.resume, resume)
				.put(VisBusinessJobPostingsOfTheLastDays.Fields.timestamp, end);
		List<CcpJsonRepresentation> jobPostings = VisBusinessJobPostingsOfTheLastDays.INSTANCE.execute(input)
				.getAsJsonList(VisBusinessJobPostingsOfTheLastDays.Fields.jobPostings);
		return jobPostings.stream().anyMatch(jobPosting -> recordId.equals(jobPosting.getAsString(JnJsonCommonsFields.id)));
	}

	/**
	 * The e-mail shows the first 10 job postings, each one with the moment of its publishing and its text escaped and
	 * without links, and the button "see all" only when more were found (2026-12-11).
	 */
	@Test
	public void theEmailShowsTheFirstTenJobPostingsAndSeeAllOnlyWhenThereAreMore() {
		List<CcpJsonRepresentation> twelve = new ArrayList<>();
		for (int index = 0; index < 12; index++) {
			twelve.add(CcpOtherConstants.EMPTY_JSON
					.put(VisEntityJobPosting.Fields.description, "Vaga " + index + " <b>Java</b> {email} https://site.com/" + index)
					.put(JnJsonCommonsFields.timestamp, 1_765_000_000_000L + index)
					.put(JnJsonCommonsFields.id, "id" + index));
		}
		CcpJsonRepresentation withTwelve = this.buildTheEmail(twelve);
		String list = withTwelve.getAsString(VisBusinessBuildTheCandidateJobPostingsEmail.Fields.jobPostingsList);
		assertEquals(12, withTwelve.getAsIntegerNumber(VisBusinessBuildTheCandidateJobPostingsEmail.Fields.totalJobPostings).intValue());
		assertEquals("10 cards", 10, list.split("Vaga \\d+ · publicada em", -1).length - 1);
		assertFalse("the 11th is not shown", list.contains("Vaga 10 &lt;b&gt;"));
		assertFalse("no link in the cards", list.contains("<a "));
		assertTrue("the text is escaped", list.contains("&lt;b&gt;Java&lt;/b&gt; &#123;email&#125;"));
		String seeAll = withTwelve.getAsString(VisBusinessBuildTheCandidateJobPostingsEmail.Fields.seeAllJobPostings);
		assertTrue(seeAll.contains("https://onias.site/meus-dados/vagas?tab=posts"));
		assertTrue(seeAll.contains("Ver todas as 12 vagas"));

		CcpJsonRepresentation withTwo = this.buildTheEmail(twelve.subList(0, 2));
		assertEquals("", withTwo.getAsString(VisBusinessBuildTheCandidateJobPostingsEmail.Fields.seeAllJobPostings));
	}

	private CcpJsonRepresentation buildTheEmail(List<CcpJsonRepresentation> jobPostings) {
		CcpJsonRepresentation input = CcpOtherConstants.EMPTY_JSON
				.put(VisBusinessJobPostingsOfTheLastDays.Fields.jobPostings, jobPostings)
				.put(JnJsonCommonsFields.language, "portuguese")
				.put(VisRecruiterResumesFields.frontendUrl, "https://onias.site");
		return VisBusinessBuildTheCandidateJobPostingsEmail.INSTANCE.execute(input);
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
		String text = "Vaga " + this.run + " para pessoa desenvolvedora backend com Java, SQL e Git, contrato CLT, inicio imediato, envie o curriculo para "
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

		String secondText = "Segunda vaga " + this.run + " para pessoa desenvolvedora backend com Java, SQL, Git e APIs REST, contrato PJ, envie o curriculo para "
				+ recruiterEmail + " ainda hoje, por favor.";
		this.operatorTypes("/salvarVaga");
		this.operatorTypes(secondText);
		this.savedJobPostings.add(this.keyOf(secondText));
		assertEquals("the list of yesterday does not count as the e-mail of today", 2, this.emailsTo(recruiterEmail).size());
	}

	/**
	 * A recruiter who unsubscribed gets no e-mail of a job posting (since 2026-11-27), and since 2026-12-08 is not
	 * registered by its text either.
	 */
	@Test
	public void anUnsubscribedRecruiterIsNotRegisteredNorGetsTheEmailOfTheJobPosting() {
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
			assertFalse("the text does not register who unsubscribed", VisEntityRecruiter.ENTITY.exists(recruiterKey));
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
