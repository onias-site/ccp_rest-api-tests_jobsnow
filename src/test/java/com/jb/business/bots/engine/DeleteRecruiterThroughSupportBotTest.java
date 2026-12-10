package com.jb.business.bots.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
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
import com.jb.entities.JbEntityBotCommandStepSession;
import com.jn.entities.JnEntityBotCommand;
import com.jn.entities.JnEntityBotCommandName;
import com.jn.entities.JnEntityBotCommandStep;
import com.jn.entities.JnEntityBotCommandStepEndMessage;
import com.jn.json.fields.validation.JnJsonCommonsFields;
import com.jn.json.fields.validation.JnJsonInstantMessengerFields;
import com.vis.business.recruiter.VisBusinessPrepareRecruiter;
import com.vis.entities.VisEntityRecruiter;
import com.vis.entities.VisEntityRecruiterUnsubscribed;

/**
 * {@code /deleteRecruiter <email>} ({@code /excluirRh}) of the support bot (since 2026-11-30): the operator deletes a
 * recruiter, active or inactive, from {@code vis_recruiter} and from its twin {@code vis_inactive_recruiter}, and records
 * them in {@code vis_recruiter_unsubscribed}, with no confirmation; an e-mail that was not a recruiter is recorded as
 * unsubscribed all the same, and an invalid address writes nothing. Since 2026-12-09 it also takes a domain: every
 * recruiter whose domain is exactly the one typed, active or inactive, is deleted and recorded as unsubscribed, and a
 * subdomain is left alone.
 */
public class DeleteRecruiterThroughSupportBotTest {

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

	private final String recruiter = "recrutador.excluido" + this.run + "@empresateste.com.br";

	private final String domain = "dominioexcluido" + this.run + ".com.br";

	private final List<String> recruitersOfTheDomain = List.of("ana@" + this.domain, "bruno@" + this.domain, "carla@" + this.domain);

	private final String recruiterOfTheSubdomain = "diego@rh." + this.domain;

	@BeforeClass
	public static void resaveBotConfiguration() {
		List<CcpEntityConfigurator> configurators = Arrays.asList(JbEntityBot.INSTANCE, JnEntityBotCommand.INSTANCE, JnEntityBotCommandStep.INSTANCE, JnEntityBotCommandStepEndMessage.INSTANCE, JnEntityBotCommandName.INSTANCE, VisEntityRecruiterUnsubscribed.INSTANCE);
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
		List<String> emails = new ArrayList<>(this.recruitersOfTheDomain);
		emails.add(this.recruiter);
		emails.add(this.recruiterOfTheSubdomain);
		for (String email : emails) {
			VisEntityRecruiter.ENTITY.deleteAnyWhere(recruiterKey(email));
			VisEntityRecruiterUnsubscribed.ENTITY.delete(unsubscribedKey(email));
		}
	}

	private static CcpJsonRepresentation recruiterKey(String email) {
		return CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, email);
	}

	private static CcpJsonRepresentation unsubscribedKey(String email) {
		return CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiterUnsubscribed.Fields.email, email);
	}

	private CcpJsonRepresentation recruiterKey() {
		return CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiter.Fields.email, this.recruiter);
	}

	private CcpJsonRepresentation unsubscribedKey() {
		return CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiterUnsubscribed.Fields.email, this.recruiter);
	}

	/** An active recruiter, typed with capitals, leaves both sides and is recorded as unsubscribed. */
	@Test
	public void anActiveRecruiterIsDeletedAndUnsubscribed() {
		this.saveAnActiveRecruiter();

		String reply = this.operatorTypes("/deleteRecruiter " + this.recruiter.toUpperCase());

		assertEquals("O recrutador " + this.recruiter + " foi excluído e marcado como descadastrado.", reply);
		this.assertGoneAndUnsubscribed();
	}

	/** An inactive recruiter leaves the twin and is recorded as unsubscribed. */
	@Test
	public void anInactiveRecruiterIsDeletedAndUnsubscribed() {
		this.saveAnActiveRecruiter();
		VisEntityRecruiter.ENTITY.delete(this.recruiterKey());
		assertTrue(VisEntityRecruiter.ENTITY.getTwinEntity().exists(this.recruiterKey()));

		String reply = this.operatorTypes("/deleteRecruiter " + this.recruiter);

		assertEquals("O recrutador " + this.recruiter + " foi excluído e marcado como descadastrado.", reply);
		this.assertGoneAndUnsubscribed();
	}

	/** The name in Portuguese runs the same command. */
	@Test
	public void theNameInPortugueseDeletesTheRecruiter() {
		this.saveAnActiveRecruiter();

		String reply = this.operatorTypes("/excluirRh " + this.recruiter);

		assertEquals("O recrutador " + this.recruiter + " foi excluído e marcado como descadastrado.", reply);
		this.assertGoneAndUnsubscribed();
	}

	/** An e-mail in neither side is recorded as unsubscribed all the same, and the operator is told it was not a recruiter. */
	@Test
	public void anEmailThatWasNotARecruiterIsUnsubscribedAllTheSame() {
		String reply = this.operatorTypes("/deleteRecruiter " + this.recruiter);

		assertEquals("O e-mail " + this.recruiter + " não estava cadastrado como recrutador. Ele foi marcado como descadastrado.", reply);
		this.assertGoneAndUnsubscribed();
	}

	/** An address that is not valid writes nothing. */
	@Test
	public void anInvalidEmailIsRefused() {
		String invalid = "recrutador.sem.arroba" + this.run;

		String reply = this.operatorTypes("/deleteRecruiter " + invalid);

		assertEquals("O texto " + invalid + " não é um e-mail nem um domínio válido. Nenhum recrutador foi excluído.", reply);
		CcpJsonRepresentation unsubscribedKey = CcpOtherConstants.EMPTY_JSON.put(VisEntityRecruiterUnsubscribed.Fields.email, invalid);
		assertFalse(VisEntityRecruiterUnsubscribed.ENTITY.exists(unsubscribedKey));
	}

	/** After the command the session is over: the next text is not taken as an e-mail. */
	@Test
	public void theSessionEndsAfterTheCommand() {
		this.saveAnActiveRecruiter();
		this.operatorTypes("/deleteRecruiter " + this.recruiter);

		CcpJsonRepresentation session = CcpOtherConstants.EMPTY_JSON
				.put(JnJsonInstantMessengerFields.botName, JbBotType.support)
				.put(JnJsonInstantMessengerFields.chatId, SUPPORT_CHAT);
		assertFalse(JbEntityBotCommandStepSession.ENTITY.exists(session));
	}

	/**
	 * A domain, typed with capitals, deletes every recruiter of it, active or inactive, and records each one as
	 * unsubscribed; the recruiter of a subdomain stays.
	 */
	@Test
	public void aDomainDeletesEveryRecruiterOfIt() {
		for (String email : this.recruitersOfTheDomain) {
			saveAnActiveRecruiter(email);
		}
		String inactive = this.recruitersOfTheDomain.get(2);
		VisEntityRecruiter.ENTITY.delete(recruiterKey(inactive));
		assertTrue(VisEntityRecruiter.ENTITY.getTwinEntity().exists(recruiterKey(inactive)));
		saveAnActiveRecruiter(this.recruiterOfTheSubdomain);
		refreshTheRecruiters();

		String reply = this.operatorTypes("/excluirRh " + this.domain.toUpperCase());

		assertEquals("Os 3 recrutadores do domínio " + this.domain + " foram excluídos e marcados como descadastrados.", reply);
		for (String email : this.recruitersOfTheDomain) {
			assertGoneAndUnsubscribed(email);
		}
		assertTrue("the recruiter of the subdomain was deleted", VisEntityRecruiter.ENTITY.exists(recruiterKey(this.recruiterOfTheSubdomain)));
		assertFalse("the recruiter of the subdomain was unsubscribed", VisEntityRecruiterUnsubscribed.ENTITY.exists(unsubscribedKey(this.recruiterOfTheSubdomain)));
	}

	/** A domain without recruiters writes nothing and the operator is told so. */
	@Test
	public void aDomainWithoutRecruitersDeletesNothing() {
		String reply = this.operatorTypes("/deleteRecruiter " + this.domain);

		assertEquals("Nenhum recrutador, ativo ou inativo, tem o domínio " + this.domain + ". Nada foi excluído.", reply);
		for (String email : this.recruitersOfTheDomain) {
			assertFalse(VisEntityRecruiterUnsubscribed.ENTITY.exists(unsubscribedKey(email)));
		}
	}

	/** A text that is not a valid domain is refused like an invalid e-mail. */
	@Test
	public void anInvalidDomainIsRefused() {
		String invalid = "dominiosemponto" + this.run;

		String reply = this.operatorTypes("/deleteRecruiter " + invalid);

		assertEquals("O texto " + invalid + " não é um e-mail nem um domínio válido. Nenhum recrutador foi excluído.", reply);
	}

	/** After a domain the session is over too. */
	@Test
	public void theSessionEndsAfterADomain() {
		this.operatorTypes("/deleteRecruiter " + this.domain);

		CcpJsonRepresentation session = CcpOtherConstants.EMPTY_JSON
				.put(JnJsonInstantMessengerFields.botName, JbBotType.support)
				.put(JnJsonInstantMessengerFields.chatId, SUPPORT_CHAT);
		assertFalse(JbEntityBotCommandStepSession.ENTITY.exists(session));
	}

	private static void saveAnActiveRecruiter(String email) {
		CcpJsonRepresentation loginRecruiter = recruiterKey(email).put(VisEntityRecruiter.Fields.source, VisEntityRecruiter.Sources.login.name());
		VisEntityRecruiter.ENTITY.save(VisBusinessPrepareRecruiter.INSTANCE.execute(loginRecruiter));
		assertTrue(VisEntityRecruiter.ENTITY.exists(recruiterKey(email)));
	}

	/** The query of the domain reads both sides: what the test saved must be visible to it. */
	private static void refreshTheRecruiters() {
		String recruitersIndex = VisEntityRecruiter.ENTITY.getEntityMetaData().entityName;
		String inactiveRecruitersIndex = VisEntityRecruiter.ENTITY.getTwinEntity().getEntityMetaData().entityName;
		ElasticsearchLocal.refresh(recruitersIndex);
		ElasticsearchLocal.refresh(inactiveRecruitersIndex);
	}

	private static void assertGoneAndUnsubscribed(String email) {
		assertFalse(email + " still in vis_recruiter", VisEntityRecruiter.ENTITY.exists(recruiterKey(email)));
		assertFalse(email + " still in vis_inactive_recruiter", VisEntityRecruiter.ENTITY.getTwinEntity().exists(recruiterKey(email)));
		assertTrue(email + " not in vis_recruiter_unsubscribed", VisEntityRecruiterUnsubscribed.ENTITY.exists(unsubscribedKey(email)));
	}

	private void saveAnActiveRecruiter() {
		CcpJsonRepresentation loginRecruiter = this.recruiterKey().put(VisEntityRecruiter.Fields.source, VisEntityRecruiter.Sources.login.name());
		VisEntityRecruiter.ENTITY.save(VisBusinessPrepareRecruiter.INSTANCE.execute(loginRecruiter));
		assertTrue(VisEntityRecruiter.ENTITY.exists(this.recruiterKey()));
	}

	private void assertGoneAndUnsubscribed() {
		assertFalse("still in vis_recruiter", VisEntityRecruiter.ENTITY.exists(this.recruiterKey()));
		assertFalse("still in vis_inactive_recruiter", VisEntityRecruiter.ENTITY.getTwinEntity().exists(this.recruiterKey()));
		assertTrue("not in vis_recruiter_unsubscribed", VisEntityRecruiterUnsubscribed.ENTITY.exists(this.unsubscribedKey()));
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
