package com.jb.business.bots.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.dependency.injection.CcpInstanceProvider;
import com.ccp.especifications.db.bulk.CcpBulkEntityOperationType;
import com.ccp.especifications.db.bulk.CcpBulkItem;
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
import com.vis.business.recruiter.VisBusinessPrepareRecruiter;
import com.vis.entities.VisEntityRecruiter;
import com.vis.entities.VisEntityRecruiterSignUpReturn;
import com.vis.entities.VisEntityRecruiterUnsubscribed;

/**
 * {@code /saveRecruiter <email>} of the support bot (since 2026-11-14): the operator saves an e-mail as a recruiter in
 * {@code vis_recruiter}, normalized and with the source {@code support}; an invalid address writes nothing. Since
 * 2026-11-19 a recruiter already there changes only after the operator confirms it: an active one is inactivated and
 * recorded as unsubscribed, an inactive one goes back to the recruiters with the source {@code support}.
 */
public class SaveRecruiterThroughSupportBotTest {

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

	private final long run = System.currentTimeMillis();

	private final String recruiter = "recrutador.suporte" + this.run + "@empresateste.com.br";

	@BeforeClass
	public static void resaveBotConfiguration() {
		List<CcpEntityConfigurator> configurators = Arrays.asList(JbEntityBot.INSTANCE, JnEntityBotCommand.INSTANCE, JnEntityBotCommandStep.INSTANCE, JnEntityBotCommandStepEndMessage.INSTANCE, JnEntityBotCommandName.INSTANCE, VisEntityRecruiterSignUpReturn.INSTANCE);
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
	}

	@After
	public void deleteWhatTheTestCreated() {
		VisEntityRecruiter.ENTITY.deleteAnyWhere(this.recruiterKey());
		CcpJsonRepresentation signUpReturn = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiterSignUpReturn.Fields.email, this.recruiter);
		VisEntityRecruiterSignUpReturn.ENTITY.delete(signUpReturn);
		VisEntityRecruiterUnsubscribed.ENTITY.delete(this.unsubscribedKey());
	}

	private CcpJsonRepresentation sessionKey() {
		return CcpOtherConstants.EMPTY_JSON
				.put(JnJsonInstantMessengerFields.botName, JbBotType.support)
				.put(JnJsonInstantMessengerFields.chatId, SUPPORT_CHAT);
	}

	private CcpJsonRepresentation recruiterKey() {
		return CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, this.recruiter);
	}

	/** A new e-mail, typed with capitals, is saved normalized, with the source support and its domain. */
	@Test
	public void aNewRecruiterIsSaved() {
		String typed = this.recruiter.toUpperCase();
		String reply = this.operatorTypes("/saveRecruiter " + typed);

		assertEquals("O recrutador " + this.recruiter + " foi cadastrado.", reply);
		CcpJsonRepresentation saved = VisEntityRecruiter.ENTITY.getOneById(this.recruiterKey());
		assertEquals(this.recruiter, saved.getAsString(VisEntityRecruiter.Fields.email));
		assertEquals(VisEntityRecruiter.Sources.support.name(), saved.getAsString(VisEntityRecruiter.Fields.source));
		assertEquals("empresateste.com.br", saved.getAsString(VisEntityRecruiter.Fields.domain));
	}

	/**
	 * The e-mail written in the styled letters of the LinkedIn posts (since 2026-12-08) is saved with plain letters: the
	 * same normalization serves the confirmations, /excluirRh and the e-mail typed in /salvarVaga.
	 */
	@Test
	public void anEmailInStyledLettersIsSavedWithPlainLetters() {
		String typed = StyledLetters.of(this.recruiter);
		String reply = this.operatorTypes("/salvarRh " + typed);

		assertEquals("O recrutador " + this.recruiter + " foi cadastrado.", reply);
		CcpJsonRepresentation saved = VisEntityRecruiter.ENTITY.getOneById(this.recruiterKey());
		assertEquals(this.recruiter, saved.getAsString(VisEntityRecruiter.Fields.email));
		assertEquals("empresateste.com.br", saved.getAsString(VisEntityRecruiter.Fields.domain));
	}

	/**
	 * An e-mail suppressed by the e-mail provider (jn_email_suppressed) is not saved (since 2026-12-08): the operator is
	 * told why and the session ends.
	 */
	@Test
	public void aSuppressedEmailIsNotSaved() {
		CcpJsonRepresentation suppression = this.suppressTheRecruiter();
		try {
			String reply = this.operatorTypes("/salvarRh " + this.recruiter);

			assertEquals("O e-mail " + this.recruiter + " está na lista de supressão do provedor de e-mail (bounce, spam ou endereço inválido). Nenhum recrutador foi cadastrado.", reply);
			assertFalse(VisEntityRecruiter.ENTITY.exists(this.recruiterKey()));
			assertFalse(VisEntityRecruiter.ENTITY.getTwinEntity().exists(this.recruiterKey()));
			assertFalse("the session ends", JbEntityBotCommandStepSession.ENTITY.exists(this.sessionKey()));
		} finally {
			JnEntityEmailSuppressed.ENTITY.delete(suppression);
		}
	}

	/**
	 * An e-mail unsubscribed from the e-mail of resumes is not saved (since 2026-12-08), and an inactive recruiter who
	 * unsubscribed is not offered the reactivation.
	 */
	@Test
	public void anUnsubscribedEmailIsNeitherSavedNorReactivated() {
		VisEntityRecruiterUnsubscribed.ENTITY.save(this.unsubscribedKey());

		String reply = this.operatorTypes("/salvarRh " + this.recruiter);

		assertEquals("O e-mail " + this.recruiter + " pediu para deixar de receber o e-mail de currículos. Nenhum recrutador foi cadastrado.", reply);
		assertFalse(VisEntityRecruiter.ENTITY.exists(this.recruiterKey()));

		CcpJsonRepresentation recruiterInput = this.recruiterKey().put(VisEntityRecruiter.Fields.source, VisEntityRecruiter.Sources.support.name());
		CcpJsonRepresentation inactive = VisBusinessPrepareRecruiter.INSTANCE.execute(recruiterInput);
		VisEntityRecruiter.ENTITY.getTwinEntity().save(inactive);

		String replyToTheInactive = this.operatorTypes("/salvarRh " + this.recruiter);

		assertEquals("O e-mail " + this.recruiter + " pediu para deixar de receber o e-mail de currículos. Nenhum recrutador foi cadastrado.", replyToTheInactive);
		assertFalse(VisEntityRecruiter.ENTITY.exists(this.recruiterKey()));
		assertTrue("stays inactive", VisEntityRecruiter.ENTITY.getTwinEntity().exists(this.recruiterKey()));
	}

	private CcpJsonRepresentation suppressTheRecruiter() {
		CcpJsonRepresentation suppression = CcpOtherConstants.EMPTY_JSON
				.put(JnEntityEmailSuppressed.Fields.email, this.recruiter)
				.put(JnEntityEmailSuppressed.Fields.suppressionList, CcpEmailSuppressionList.bounces.name())
				.put(JnEntityEmailSuppressed.Fields.created, System.currentTimeMillis() / 1000);
		JnEntityEmailSuppressed.ENTITY.save(suppression);
		return CcpOtherConstants.EMPTY_JSON.put(JnEntityEmailSuppressed.Fields.email, this.recruiter);
	}

	/** The name in Portuguese runs the same command. */
	@Test
	public void theNameInPortugueseSavesTheRecruiter() {
		String reply = this.operatorTypes("/salvarRh " + this.recruiter);

		assertEquals("O recrutador " + this.recruiter + " foi cadastrado.", reply);
		assertTrue(VisEntityRecruiter.ENTITY.exists(this.recruiterKey()));
	}

	/**
	 * An active recruiter is not changed at once: the operator is asked whether to inactivate them; "Sim" moves them to
	 * the inactive recruiters and records the unsubscription.
	 */
	@Test
	public void anActiveRecruiterIsInactivatedAndUnsubscribedAfterTheConfirmation() {
		this.saveAnActiveRecruiterFromLogin();

		String question = this.operatorTypes("/saveRecruiter " + this.recruiter);

		assertEquals("O e-mail " + this.recruiter + " é de um recrutador ativo. Deseja inativar este recrutador? Se sim, ele também fica marcado como descadastrado e para de receber o e-mail de currículos.\n\nDigite \"Sim\" ou \"Não\"", question);
		assertTrue("nothing is written before the answer", VisEntityRecruiter.ENTITY.exists(this.recruiterKey()));
		assertFalse(VisEntityRecruiterUnsubscribed.ENTITY.exists(this.unsubscribedKey()));

		String reply = this.operatorTypes("Sim");

		assertEquals("O recrutador " + this.recruiter + " foi inativado e marcado como descadastrado.", reply);
		assertFalse(VisEntityRecruiter.ENTITY.exists(this.recruiterKey()));
		CcpJsonRepresentation inactive = VisEntityRecruiter.ENTITY.getTwinEntity().getOneById(this.recruiterKey());
		assertEquals(VisEntityRecruiter.Sources.login.name(), inactive.getAsString(VisEntityRecruiter.Fields.source));
		assertTrue(VisEntityRecruiterUnsubscribed.ENTITY.exists(this.unsubscribedKey()));
	}

	/** "Não" keeps the recruiter active and records no unsubscription. */
	@Test
	public void anActiveRecruiterStaysActiveWhenTheOperatorSaysNo() {
		this.saveAnActiveRecruiterFromLogin();
		this.operatorTypes("/saveRecruiter " + this.recruiter);

		String reply = this.operatorTypes("não");

		assertEquals("O recrutador " + this.recruiter + " continua ativo. Nada foi gravado.", reply);
		assertTrue(VisEntityRecruiter.ENTITY.exists(this.recruiterKey()));
		assertFalse(VisEntityRecruiter.ENTITY.getTwinEntity().exists(this.recruiterKey()));
		assertFalse(VisEntityRecruiterUnsubscribed.ENTITY.exists(this.unsubscribedKey()));
	}

	private void saveAnActiveRecruiterFromLogin() {
		CcpJsonRepresentation loginRecruiter = this.recruiterKey().put(VisEntityRecruiter.Fields.source, VisEntityRecruiter.Sources.login.name());
		VisEntityRecruiter.ENTITY.save(VisBusinessPrepareRecruiter.INSTANCE.execute(loginRecruiter));
		assertTrue(VisEntityRecruiter.ENTITY.exists(this.recruiterKey()));
	}

	private CcpJsonRepresentation unsubscribedKey() {
		return CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiterUnsubscribed.Fields.email, this.recruiter);
	}

	/**
	 * An inactive recruiter is not reactivated at once: the operator is asked to confirm; "Sim" brings them back, with the
	 * record they had but the source support, and the return is kept.
	 */
	@Test
	public void anInactiveRecruiterIsReactivatedAfterTheConfirmation() {
		this.saveAnInactiveRecruiterFromLogin();

		String question = this.operatorTypes("/saveRecruiter " + this.recruiter);

		assertEquals(this.confirmationQuestion(), question);
		assertTrue("nothing is written before the answer", VisEntityRecruiter.ENTITY.getTwinEntity().exists(this.recruiterKey()));
		assertFalse(VisEntityRecruiter.ENTITY.exists(this.recruiterKey()));

		String reply = this.operatorTypes("Sim");

		assertEquals("O recrutador " + this.recruiter + " estava inativo e foi reativado, agora com a origem support.", reply);
		assertTrue(VisEntityRecruiter.ENTITY.exists(this.recruiterKey()));
		assertFalse(VisEntityRecruiter.ENTITY.getTwinEntity().exists(this.recruiterKey()));
		CcpJsonRepresentation stored = VisEntityRecruiter.ENTITY.getOneById(this.recruiterKey());
		assertEquals(VisEntityRecruiter.Sources.support.name(), stored.getAsString(VisEntityRecruiter.Fields.source));
		CcpJsonRepresentation signUpReturn = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiterSignUpReturn.Fields.email, this.recruiter);
		assertTrue(VisEntityRecruiterSignUpReturn.ENTITY.exists(signUpReturn));
	}

	/** "Não" keeps the recruiter inactive, with the source they had. */
	@Test
	public void anInactiveRecruiterStaysInactiveWhenTheOperatorSaysNo() {
		this.saveAnInactiveRecruiterFromLogin();
		this.operatorTypes("/saveRecruiter " + this.recruiter);

		String reply = this.operatorTypes("Não");

		assertEquals("O recrutador " + this.recruiter + " continua inativo. Nada foi gravado.", reply);
		assertFalse(VisEntityRecruiter.ENTITY.exists(this.recruiterKey()));
		CcpJsonRepresentation stored = VisEntityRecruiter.ENTITY.getTwinEntity().getOneById(this.recruiterKey());
		assertEquals(VisEntityRecruiter.Sources.login.name(), stored.getAsString(VisEntityRecruiter.Fields.source));
		CcpJsonRepresentation signUpReturn = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiterSignUpReturn.Fields.email, this.recruiter);
		assertFalse(VisEntityRecruiterSignUpReturn.ENTITY.exists(signUpReturn));
	}

	/** An answer not understood repeats the question; the next answer is still handled. */
	@Test
	public void anAnswerNotUnderstoodRepeatsTheQuestion() {
		this.saveAnInactiveRecruiterFromLogin();
		this.operatorTypes("/saveRecruiter " + this.recruiter);

		String reply = this.operatorTypes("talvez");

		assertEquals("Não entendi a resposta.\n\nDigite \"Sim\" ou \"Não\"", reply);
		assertFalse(VisEntityRecruiter.ENTITY.exists(this.recruiterKey()));

		String secondReply = this.operatorTypes("sim");

		assertEquals("O recrutador " + this.recruiter + " estava inativo e foi reativado, agora com a origem support.", secondReply);
		assertTrue(VisEntityRecruiter.ENTITY.exists(this.recruiterKey()));
	}

	private void saveAnInactiveRecruiterFromLogin() {
		CcpJsonRepresentation loginRecruiter = this.recruiterKey().put(VisEntityRecruiter.Fields.source, VisEntityRecruiter.Sources.login.name());
		VisEntityRecruiter.ENTITY.save(VisBusinessPrepareRecruiter.INSTANCE.execute(loginRecruiter));
		VisEntityRecruiter.ENTITY.delete(this.recruiterKey());
		assertTrue(VisEntityRecruiter.ENTITY.getTwinEntity().exists(this.recruiterKey()));
	}

	private String confirmationQuestion() {
		return "O e-mail " + this.recruiter + " é de um recrutador inativo. Quer mesmo reativar este recrutador? Se sim, a origem dele passa a ser support.\n\nDigite \"Sim\" ou \"Não\"";
	}

	/** An address that is not valid writes nothing. */
	@Test
	public void anInvalidEmailIsRefused() {
		for (String invalid : Arrays.asList("recrutador.sem.arroba" + this.run, "recrutador" + this.run + "@empresa", "a@b@empresa.com.br", "recrutador" + this.run + "@empresa.coom.br")) {
			this.clearTheBotSession();
			String reply = this.operatorTypes("/saveRecruiter " + invalid);
			assertEquals(invalid, "O e-mail " + invalid + " não é válido. Nenhum recrutador foi cadastrado.", reply);
			CcpJsonRepresentation key = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, invalid.toLowerCase());
			assertFalse(invalid, VisEntityRecruiter.ENTITY.exists(key));
		}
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
