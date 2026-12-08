package com.jn.entities;

import com.js.entities.JsEntityContactUs;
import com.jn.entities.JnEntityWriteEventSubscribers;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.Test;

import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.especifications.db.bulk.CcpBulkEntityOperationType;
import com.ccp.especifications.db.bulk.CcpBulkItem;
import com.ccp.especifications.db.utils.entity.CcpEntity;
import com.ccp.especifications.db.utils.entity.decorators.interfaces.CcpEntityConfigurator;
import com.ccp.implementations.json.gson.CcpGsonJsonHandler;
import com.jb.business.bots.engine.JbBusinessReceiveBotUpdate;
import com.jb.entities.JbEntityBot;
import com.jb.entities.JbEntityBotAllowedUser;
import com.jb.entities.JbEntityBotExplanation;
import com.jn.json.fields.validation.JnJsonCommonsFields;
import com.jn.json.fields.validation.JnJsonInstantMessengerFields;
import com.js.business.login.JsBusinessCheckTypedLoginToken;
import com.js.business.login.JsBusinessValidateLogin;
import com.js.entities.JsEntityLoginSessionValidation;
import com.js.entities.JsEntityLoginTokenRequestUnlock;
import com.jn.entities.JnEntityCommandNotAllowedToUser;
import com.vis.entities.VisEntitySkillFixHierarchyPending;
import com.vis.entities.VisEntitySkillPending;

/**
 * Proves the initial loads ({@code getFirstRecordsToInsert}) of the jn and jb entities: every seed is a {@code create}
 * item, and each one carries the configuration its javadoc describes.
 */
public class SeedsOfTheEntitiesTest {

	static {
		CcpDependencyInjection.loadAllDependencies(CcpGsonJsonHandler.INSTANCE,
				com.ccp.implementations.http.apache.mime.CcpApacheMimeHttp.INSTANCE,
				com.ccp.implementations.db.utils.elasticsearch.CcpElasticSearchDbRequest.INSTANCE,
				com.ccp.implementations.db.crud.elasticsearch.CcpElasticSearchCrud.INSTANCE,
				com.ccp.local.testings.implementations.cache.CcpLocalCacheInstances.mock);
	}

	private List<CcpBulkItem> seedsOf(CcpEntityConfigurator configurator) {
		List<CcpBulkItem> seeds = configurator.getFirstRecordsToInsert();
		assertFalse(configurator.getClass().getSimpleName(), seeds.isEmpty());
		for (CcpBulkItem seed : seeds) {
			// the only seeds that are not a create append to a record that several cost centers fill: a subscriber to a
			// write event, since 2026-11-14, the providers of the charts of a screen and, since 2026-11-20, the version of a
			// versionable seed appended to its group of history in jn_grouper
			boolean scripted = seed.operation != CcpBulkEntityOperationType.create;
			if(scripted) {
				List<String> appendedEntities = Arrays.asList(JnEntityWriteEventSubscribers.ENTITY.getEntityMetaData().entityName, JnEntityGrouperChartsProviders.ENTITY.getEntityMetaData().entityName, JnEntityGrouper.ENTITY.getEntityMetaData().entityName);
				String seedEntityName = seed.entity.getEntityMetaData().entityName;
				assertTrue(seedEntityName, appendedEntities.contains(seedEntityName));
				continue;
			}
			assertEquals(CcpBulkEntityOperationType.create, seed.operation);
		}
		return seeds;
	}

	/**
	 * The seeds of the entity itself; the others are rows of its associated entities, such as the history of a
	 * versionable entity.
	 */
	private List<CcpJsonRepresentation> jsonsOf(CcpEntityConfigurator configurator) {
		try {
			Object entity = configurator.getClass().getField("ENTITY").get(null);
			String entityName = ((com.ccp.especifications.db.utils.entity.CcpEntity) entity).getEntityMetaData().entityName;
			List<CcpJsonRepresentation> jsons = this.seedsOf(configurator).stream()
					.filter(seed -> seed.entity.getEntityMetaData().entityName.equals(entityName))
					.map(seed -> seed.json).collect(Collectors.toList());
			assertFalse(entityName, jsons.isEmpty());
			return jsons;
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	@Test
	public void theNonProfessionalDomainsAreSeededWithoutLanguage() {
		List<CcpJsonRepresentation> seeds = this.jsonsOf(JnEntitySystemParameter.INSTANCE);

		CcpJsonRepresentation domains = seeds.get(0);
		assertEquals(JnEntitySystemParameter.NON_PROFESSIONAL_DOMAINS, domains.getAsString(JnEntitySystemParameter.Fields.systemMessageName));
		assertFalse(domains.containsAllFields(JnJsonCommonsFields.language));
		String text = domains.getAsStringList(JnJsonCommonsFields.message).toString();
		assertTrue(text, text.contains("gmail.com"));
		assertTrue(text, text.contains("hotmail.com"));
	}

	/** Since 2026-11-24 the limit of the daily e-mail of resumes to the recruiters is a parameter, seeded with 2000. */
	@Test
	public void theRecruitersPerDayAreSeededAsASystemParameterWith2000() {
		List<CcpBulkItem> seeds = this.seedsOf(com.vis.entities.VisEntityRecruiterResumes.INSTANCE);
		String systemMessageName = com.vis.business.recruiter.resumes.VisRecruiterResumesSystemParameters.recruitersPerDay.getSystemMessageName();
		String parameterEntityName = JnEntitySystemParameter.ENTITY.getEntityMetaData().entityName;
		List<CcpJsonRepresentation> parameters = seeds.stream()
				.filter(seed -> seed.entity.getEntityMetaData().entityName.equals(parameterEntityName))
				.map(seed -> seed.json).collect(Collectors.toList());

		assertEquals(1, parameters.size());
		CcpJsonRepresentation parameter = parameters.get(0);
		assertEquals(systemMessageName, parameter.getAsString(JnEntitySystemParameter.Fields.systemMessageName));
		assertEquals(List.of("2000"), parameter.getAsStringList(JnJsonCommonsFields.message));
	}

	@Test
	public void theSupportBotSettingsSendWithTenTriesAndOnlyErrorsAndWarningsGoToTheStackTracesGroup() {
		List<CcpJsonRepresentation> seeds = this.jsonsOf(JnEntityInstantMessengerParametersToSend.INSTANCE);

		for (CcpJsonRepresentation seed : seeds) {
			String templateId = seed.getAsString(JnJsonCommonsFields.templateId);
			boolean stackTrace = templateId.endsWith("JnNotifySupportAboutAnError") || templateId.endsWith("JnNotifySupportAboutWaring");
			long expectedChat = stackTrace ? -1004489667665L : 751717896L;
			assertEquals(expectedChat, (long) seed.getAsLongNumber(JnJsonInstantMessengerFields.chatId));
			assertEquals("support", seed.getAsString(JnJsonInstantMessengerFields.botName));
			CcpJsonRepresentation moreParameters = seed.getInnerJson(JnJsonCommonsFields.moreParameters);
			assertEquals(10, (int) moreParameters.getAsIntegerNumber(JnJsonCommonsFields.maxTriesToSendMessage));
			assertEquals(3000, (int) moreParameters.getAsIntegerNumber(JnJsonCommonsFields.sleepToSendMessage));
		}
	}

	@Test
	public void theEmailTemplatesComeInPortugueseAndEnglish() {
		List<String> languages = this.jsonsOf(JnEntityEmailTemplateMessage.INSTANCE).stream()
				.map(seed -> seed.getAsString(JnJsonCommonsFields.language)).distinct().sorted().collect(Collectors.toList());

		assertEquals(Arrays.asList("english", "portuguese"), languages);
	}

	@Test
	public void theEmailParametersAreSeeded() {
		for (CcpJsonRepresentation seed : this.jsonsOf(JnEntityEmailParametersToSend.INSTANCE)) {
			assertFalse(seed.toString(), seed.getAsString(JnJsonCommonsFields.templateId).isEmpty());
		}
	}

	@Test
	public void theSupportBotSeedsAreLoaded() {
		CcpJsonRepresentation allowed = this.jsonsOf(JbEntityBotAllowedUser.INSTANCE).get(0);
		assertEquals(Arrays.asList("751717896"), allowed.getAsStringList(JbEntityBotAllowedUser.Fields.allowedUser).stream()
				.map(id -> "" + Double.valueOf(id).longValue()).collect(Collectors.toList()));

		List<String> bots = this.jsonsOf(JbEntityBotExplanation.INSTANCE).stream()
				.map(seed -> seed.getAsString(JnJsonInstantMessengerFields.botName)).distinct().sorted().collect(Collectors.toList());
		assertEquals(Arrays.asList("support", "user"), bots);

		// since 2026-10-15 the bot entities are in jn and have no seeds of their own: jb seeds its commands through
		// JbEntityBot and, since 2026-10-22, js seeds the command of the login tokens through JsEntityLoginTokenRequestUnlock
		JsEntityLoginTokenRequestUnlock jsUnlock = JsEntityLoginTokenRequestUnlock.INSTANCE;
		List<String> names = this.seedsInto(jsUnlock, JnEntityBotCommandName.ENTITY).stream()
				.map(seed -> seed.getAsString(JnJsonInstantMessengerFields.message)).collect(Collectors.toList());
		assertEquals(Arrays.asList("solucionarTicketsDeTokenDeLogin"), names);

		List<String> explained = this.seedsInto(jsUnlock, JnEntityBotCommandExplanation.ENTITY).stream()
				.map(seed -> seed.getAsString(JnJsonInstantMessengerFields.commandName)).distinct().collect(Collectors.toList());
		assertEquals(Arrays.asList("solveLoginTokenTicket"), explained);
	}

	/**
	 * jb, js and vis seed only their own commands, all in the support bot: jb imports neither vis (2026-10-15) nor js
	 * (2026-10-22), and the bot finds the commands of all of them by botName.
	 */
	@Test
	public void eachCostCenterSeedsItsOwnCommandsOfTheSupportBot() {
		List<String> jbCommands = this.commandsSeededBy(JbEntityBot.INSTANCE);
		assertEquals(Arrays.asList("pendingTickets"), jbCommands);

		List<String> jsCommands = new java.util.ArrayList<>();
		jsCommands.addAll(this.commandsSeededBy(JsEntityLoginTokenRequestUnlock.INSTANCE));
		jsCommands.addAll(this.commandsSeededBy(JsEntityContactUs.INSTANCE));
		jsCommands.sort(null);
		assertEquals(Arrays.asList("answerContactUs", "ignoredContactUs", "solveLoginTokenTicket"), jsCommands);

		List<String> visCommands = new java.util.ArrayList<>();
		visCommands.addAll(this.commandsSeededBy(VisEntitySkillPending.INSTANCE));
		visCommands.addAll(this.commandsSeededBy(VisEntitySkillFixHierarchyPending.INSTANCE));
		visCommands.addAll(this.commandsSeededBy(JnEntityCommandNotAllowedToUser.INSTANCE));
		visCommands.sort(null);
		assertEquals(Arrays.asList("allowCommandToUser", "changeSkillHierarchy", "fixSkillHierarchy", "ignoredUsers", "reviewSkillSuggestion", "saveSkill"), visCommands);
	}

	/**
	 * js seeds the validator of the session that the vis API runs by class name, without importing js (2026-10-22), and
	 * the checker of the login token typed in the user bot, run the same way by vis (2026-11-12).
	 */
	@Test
	public void jsSeedsTheValidatorOfTheSession() {
		List<CcpJsonRepresentation> validators = this.seedsInto(JsEntityLoginSessionValidation.INSTANCE, JnEntitySessionValidator.ENTITY);
		assertEquals(2, validators.size());
		CcpJsonRepresentation validator = validators.get(0);
		assertEquals("userSession", validator.getAsString(JnEntitySessionValidator.Fields.validatorName));
		assertEquals(JsBusinessValidateLogin.class.getName(), validator.getAsString(JnEntitySessionValidator.Fields.business));
		CcpJsonRepresentation tokenChecker = validators.get(1);
		assertEquals("loginToken", tokenChecker.getAsString(JnEntitySessionValidator.Fields.validatorName));
		assertEquals(JsBusinessCheckTypedLoginToken.class.getName(), tokenChecker.getAsString(JnEntitySessionValidator.Fields.business));
	}

	/**
	 * jb seeds the business that the webhook of the js API runs by class name, without importing jb, for every bot: the
	 * user bot also receives its updates through the webhook in production (2026-11-13).
	 */
	@Test
	public void jbSeedsTheHandlerOfTheUpdatesOfEveryBot() {
		List<CcpJsonRepresentation> handlers = this.seedsInto(JbEntityBot.INSTANCE, JnEntityBotUpdateHandler.ENTITY);
		List<String> bots = handlers.stream()
				.map(handler -> handler.getAsString(JnEntityBotUpdateHandler.Fields.botName)).sorted().collect(Collectors.toList());
		assertEquals(Arrays.asList("support", "user"), bots);
		for (CcpJsonRepresentation handler : handlers) {
			assertEquals(JbBusinessReceiveBotUpdate.class.getName(), handler.getAsString(JnEntityBotUpdateHandler.Fields.business));
		}
	}

	/**
	 * vis seeds the business that the support bot runs for the messages of its groups, the job postings of the groups
	 * (since 2026-11-27); no other bot has one.
	 */
	@Test
	public void visSeedsTheBusinessOfTheGroupsOfTheSupportBot() {
		List<CcpJsonRepresentation> handlers = this.seedsInto(com.vis.entities.VisEntityInstantMessagePositionReply.INSTANCE, JnEntityBotGroupMessageHandler.ENTITY);
		assertEquals(1, handlers.size());
		CcpJsonRepresentation handler = handlers.get(0);
		assertEquals("support", handler.getAsString(JnEntityBotGroupMessageHandler.Fields.botName));
		assertEquals(com.vis.business.job.posting.VisBusinessSaveTheJobPostingOfTheGroup.class.getName(), handler.getAsString(JnEntityBotGroupMessageHandler.Fields.business));
	}

	/** The records that the seeds of the configurator write into another entity. */
	private List<CcpJsonRepresentation> seedsInto(CcpEntityConfigurator configurator, CcpEntity entity) {
		String entityName = entity.getEntityMetaData().entityName;
		List<CcpJsonRepresentation> jsons = this.seedsOf(configurator).stream()
				.filter(seed -> seed.entity.getEntityMetaData().entityName.equals(entityName))
				.map(seed -> seed.json).collect(Collectors.toList());
		assertFalse(entityName, jsons.isEmpty());
		return jsons;
	}

	/** The commands of the support bot that the configurator seeds, sorted. */
	private List<String> commandsSeededBy(CcpEntityConfigurator configurator) {
		List<CcpJsonRepresentation> commands = this.seedsInto(configurator, JnEntityBotCommand.ENTITY);
		for (CcpJsonRepresentation command : commands) {
			assertEquals(command.toString(), "support", command.getAsString(JnJsonInstantMessengerFields.botName));
		}
		return commands.stream().map(command -> command.getAsString(JnJsonInstantMessengerFields.commandName)).sorted().collect(Collectors.toList());
	}
}
