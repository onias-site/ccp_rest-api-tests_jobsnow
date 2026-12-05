package com.jb.business.bots.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.dependency.injection.CcpInstanceProvider;
import com.ccp.especifications.db.bulk.CcpBulkEntityOperationType;
import com.ccp.especifications.db.bulk.CcpBulkItem;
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
import com.jn.entities.JnEntityBotCommandStep;
import com.jn.entities.JnEntityBotCommandStepEndMessage;
import com.jn.json.fields.validation.JnJsonCommonsFields;
import com.jn.json.fields.validation.JnJsonInstantMessengerFields;
import com.vis.business.skill.VisSkillWordsByInitials;
import com.vis.entities.VisEntitySkill;
import com.vis.entities.VisEntitySkillFixHierarchyPending;
import com.vis.entities.VisEntitySkillPending;

/**
 * The versions of {@code /reviewSkillSuggestion} and {@code /fixSkillHierarchy} in which the support bot operator
 * provides the data (since 2026-12-04): {@code /salvarHabilidade <skill>} asks the synonyms and runs the engine of the
 * approval of a suggestion, {@code /alterarHierarquiaDeHabilidades <add|remove> <parent>} asks the skills and runs the
 * engine of an approved item of a hierarchy fix on each one. No user is involved, so no e-mail is sent.
 *
 * <p>The database is the real Elasticsearch (the bot configuration is read from it); Telegram and the e-mail provider
 * are test doubles, as in {@link SkillSuggestionThroughSupportBotTest}.
 */
public class SkillChangesByTheSupportOperatorTest {

	private static final FakeInstantMessenger TELEGRAM = new FakeInstantMessenger();

	private static final FakeEmailSender EMAIL_INBOX = new FakeEmailSender();

	static {
		CcpInstanceProvider<CcpInstantMessenger> telegram = () -> TELEGRAM;
		CcpInstanceProvider<CcpEmailProvider> email = () -> EMAIL_INBOX;

		CcpDependencyInjection.removeAllDependencies();
		CcpDependencyInjection.loadAllDependencies(
				CcpLocalInstances.syncMensageriaListener,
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

	private static final String NEW_SKILL = "TESTE OPERADOR SKILL NOVA";

	private static final String SYNONYM_A = "TESTE OPERADOR SINONIMO A";

	private static final String SYNONYM_B = "TESTE OPERADOR SINONIMO B";

	private static final String SYNONYM_C = "TESTE OPERADOR SINONIMO C";

	private static final String PARENT = "TESTE OPERADOR PAI";

	private static final String CHILD_STORED = "TESTE OPERADOR FILHO SALVO";

	private static final String CHILD_NEW = "TESTE OPERADOR FILHO NOVO";

	/**
	 * Saves the bot configuration again, so that the index follows what is declared in java (the create operation of the
	 * initial records does not overwrite what is already there).
	 */
	@BeforeClass
	public static void resaveBotConfiguration() {
		List<CcpEntityConfigurator> configurators = Arrays.asList(JbEntityBot.INSTANCE, JnEntityBotCommand.INSTANCE, JnEntityBotCommandStep.INSTANCE, JnEntityBotCommandStepEndMessage.INSTANCE, VisEntitySkillPending.INSTANCE, VisEntitySkillFixHierarchyPending.INSTANCE);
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
	}

	@Before
	public void clearTheBotSession() {
		CcpJsonRepresentation session = CcpOtherConstants.EMPTY_JSON
				.put(JnJsonInstantMessengerFields.botName, JbBotType.support)
				.put(JnJsonInstantMessengerFields.chatId, SUPPORT_CHAT);
		JbEntityBotCommandStepSession.ENTITY.delete(session);
		TELEGRAM.sentMessages.clear();
		EMAIL_INBOX.sentEmails.clear();
		this.deleteSkills(NEW_SKILL, PARENT, CHILD_STORED, CHILD_NEW);
	}

	/**
	 * A new skill, typed in lower case and with extra spaces, is saved in upper case with the synonyms; the synonyms
	 * become known words of the lookup; nobody is emailed.
	 */
	@Test
	public void operatorSavesANewSkillWithSynonyms() {
		try {
			String question = this.operatorTypes("/salvarHabilidade teste  operador skill nova ");
			assertEquals("Digite os sinônimos da habilidade " + NEW_SKILL + ", separados por vírgula, ou: nenhum", question);

			String saved = this.operatorTypes("teste operador sinonimo a,  teste operador sinonimo b ,");
			assertTrue(saved, saved.startsWith("A habilidade " + NEW_SKILL + " foi salva, com os sinônimos: " + SYNONYM_A + ", " + SYNONYM_B + "."));

			CcpJsonRepresentation skillRecord = this.skillRecord(NEW_SKILL);
			assertEquals(Arrays.asList(SYNONYM_A, SYNONYM_B), skillRecord.getAsStringList(VisEntitySkill.Fields.synonym));
			assertEquals(0, VisSkillWordsByInitials.getWordStatus(SYNONYM_B));
			assertTrue(EMAIL_INBOX.sentEmails.isEmpty());
		} finally {
			this.deleteSkills(NEW_SKILL);
		}
	}

	/**
	 * A skill that already exists shows its synonyms and gets only the new ones; a synonym it already has is not refused.
	 */
	@Test
	public void operatorAddsSynonymsToAnExistingSkill() {
		try {
			this.saveSkill(NEW_SKILL, SYNONYM_A);

			String question = this.operatorTypes("/saveSkill " + NEW_SKILL);
			assertTrue(question, question.startsWith("A habilidade " + NEW_SKILL + " já existe, com os sinônimos: " + SYNONYM_A + "."));

			String saved = this.operatorTypes(SYNONYM_A + ", " + SYNONYM_C);
			assertTrue(saved, saved.contains("com os sinônimos: " + SYNONYM_A + ", " + SYNONYM_C + "."));

			CcpJsonRepresentation skillRecord = this.skillRecord(NEW_SKILL);
			assertEquals(Arrays.asList(SYNONYM_A, SYNONYM_C), skillRecord.getAsStringList(VisEntitySkill.Fields.synonym));
		} finally {
			this.deleteSkills(NEW_SKILL);
		}
	}

	/**
	 * A synonym already known as another skill is refused and asked again; "nenhum" then saves the skill without
	 * synonyms.
	 */
	@Test
	public void aKnownSynonymIsAskedAgain() {
		try {
			this.saveSkill(CHILD_STORED);

			this.operatorTypes("/salvarHabilidade " + NEW_SKILL);
			String refused = this.operatorTypes(CHILD_STORED.toLowerCase());
			assertTrue(refused, refused.startsWith("Já são habilidades ou sinônimos cadastrados: " + CHILD_STORED + "."));
			assertFalse(VisEntitySkill.ENTITY.exists(this.skillKey(NEW_SKILL)));

			String tooShort = this.operatorTypes("x");
			assertTrue(tooShort, tooShort.startsWith("Cada sinônimo precisa ter de 2 a 50 caracteres. Inválidos: X."));

			String saved = this.operatorTypes("nenhum");
			assertTrue(saved, saved.contains("com os sinônimos: nenhum."));
			assertTrue(VisEntitySkill.ENTITY.exists(this.skillKey(NEW_SKILL)));
		} finally {
			this.deleteSkills(NEW_SKILL, CHILD_STORED);
		}
	}

	/**
	 * A skill that is a synonym of another one, or one without the size of a skill, ends the session with the reason.
	 */
	@Test
	public void anInvalidSkillEndsTheSession() {
		try {
			this.saveSkill(NEW_SKILL, SYNONYM_A);

			String synonym = this.operatorTypes("/salvarHabilidade " + SYNONYM_A);
			assertTrue(synonym, synonym.startsWith(SYNONYM_A + " já é sinônimo de uma habilidade cadastrada."));

			String withoutSkill = this.operatorTypes("/salvarHabilidade");
			assertTrue(withoutSkill, withoutSkill.startsWith("Digite a habilidade junto com o comando"));
		} finally {
			this.deleteSkills(NEW_SKILL);
		}
	}

	/**
	 * The association puts the implicit knowledge in the parents of an existing skill and creates the skill that did
	 * not exist, telling it; the dissociation takes it out.
	 */
	@Test
	public void operatorAssociatesAndDissociatesSkills() {
		try {
			this.saveSkill(CHILD_STORED);

			String question = this.operatorTypes("/alterarHierarquiaDeHabilidades add teste operador pai");
			assertEquals("Digite as habilidades da associação com o conhecimento implícito " + PARENT + ", separadas por vírgula.", question);

			String changed = this.operatorTypes(CHILD_STORED + ", " + CHILD_NEW);
			assertTrue(changed, changed.startsWith("Feita a associação das habilidades " + CHILD_STORED + ", " + CHILD_NEW + " com o conhecimento implícito " + PARENT + "."));
			assertTrue(changed, changed.endsWith("Habilidades que não existiam e foram cadastradas agora: " + CHILD_NEW + "."));

			assertEquals(Arrays.asList(PARENT), this.skillRecord(CHILD_STORED).getAsStringList(VisEntitySkill.Fields.parent));
			assertEquals(Arrays.asList(PARENT), this.skillRecord(CHILD_NEW).getAsStringList(VisEntitySkill.Fields.parent));

			this.operatorTypes("/alterarHierarquiaDeHabilidades remove " + PARENT);
			String removed = this.operatorTypes(CHILD_STORED);
			assertTrue(removed, removed.startsWith("Feita a desassociação das habilidades " + CHILD_STORED + " com o conhecimento implícito " + PARENT + "."));

			assertTrue(this.skillRecord(CHILD_STORED).getAsStringList(VisEntitySkill.Fields.parent).isEmpty());
			assertEquals(Arrays.asList(PARENT), this.skillRecord(CHILD_NEW).getAsStringList(VisEntitySkill.Fields.parent));
			assertTrue(EMAIL_INBOX.sentEmails.isEmpty());
		} finally {
			this.deleteSkills(CHILD_STORED, CHILD_NEW);
		}
	}

	/**
	 * The skills are asked again when one is the implicit knowledge itself, a synonym of another skill or, in a
	 * dissociation, a skill without a record.
	 */
	@Test
	public void invalidSkillsAreAskedAgain() {
		try {
			this.saveSkill(NEW_SKILL, SYNONYM_A);

			this.operatorTypes("/alterarHierarquiaDeHabilidades remove " + PARENT);
			String parentItself = this.operatorTypes(PARENT);
			assertTrue(parentItself, parentItself.startsWith("Cada habilidade precisa ter de 2 a 50 caracteres e ser diferente do conhecimento implícito " + PARENT + ". Inválidas: " + PARENT + "."));

			String synonym = this.operatorTypes(SYNONYM_A);
			assertTrue(synonym, synonym.startsWith("São sinônimos de outras habilidades: " + SYNONYM_A + "."));

			String notFound = this.operatorTypes(CHILD_NEW);
			assertTrue(notFound, notFound.startsWith("Não são habilidades cadastradas, não há o que desassociar: " + CHILD_NEW + "."));
			assertFalse(VisEntitySkill.ENTITY.exists(this.skillKey(CHILD_NEW)));
		} finally {
			this.deleteSkills(NEW_SKILL);
		}
	}

	/**
	 * A type other than add or remove ends the session with how to type the command.
	 */
	@Test
	public void anInvalidTypeEndsTheSession() {
		String reply = this.operatorTypes("/alterarHierarquiaDeHabilidades associar " + PARENT);
		assertTrue(reply, reply.startsWith("Digite o comando assim: /alterarHierarquiaDeHabilidades <add|remove> <conhecimento implícito>"));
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

	private void saveSkill(String skill, String... synonyms) {
		CcpJsonRepresentation skillRecord = this.skillKey(skill)
				.put(VisEntitySkill.Fields.synonym, Arrays.asList(synonyms))
				.put(VisEntitySkill.Fields.ranking, 999999);
		VisEntitySkill.ENTITY.save(skillRecord);
	}

	private CcpJsonRepresentation skillRecord(String skill) {
		CcpJsonRepresentation skillKey = this.skillKey(skill);
		CcpJsonRepresentation skillRecord = VisEntitySkill.ENTITY.getOneById(skillKey);
		return skillRecord;
	}

	private CcpJsonRepresentation skillKey(String skill) {
		CcpJsonRepresentation skillKey = CcpOtherConstants.EMPTY_JSON.put(VisEntitySkill.Fields.skill, skill);
		return skillKey;
	}

	private void deleteSkills(String... skills) {
		for (String skill : skills) {
			CcpJsonRepresentation skillKey = this.skillKey(skill);
			VisEntitySkill.ENTITY.delete(skillKey);
		}
	}
}
