package com.vis.business.skill;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.util.Arrays;
import java.util.List;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonFieldName;
import com.ccp.decorators.CcpJsonRepresentation;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.especifications.db.bulk.CcpBulkExecutor;
import com.ccp.implementations.db.bulk.elasticsearch.CcpElasticSerchDbBulk;
import com.ccp.implementations.db.crud.elasticsearch.CcpElasticSearchCrud;
import com.ccp.implementations.db.query.elasticsearch.CcpElasticSearchQueryExecutor;
import com.ccp.implementations.db.utils.elasticsearch.CcpElasticSearchDbRequest;
import com.ccp.implementations.http.apache.mime.CcpApacheMimeHttp;
import com.ccp.implementations.json.gson.CcpGsonJsonHandler;
import com.ccp.implementations.password.mindrot.CcpMindrotPasswordHandler;
import com.ccp.local.testings.implementations.CcpLocalInstances;
import com.ccp.local.testings.implementations.cache.CcpLocalCacheInstances;
import com.vis.entities.VisEntitySkillPending;
import com.vis.entities.VisEntitySkillSynonym;

/**
 * The skill suggestion runs inside the vis API, whose dependency injection has no {@link CcpBulkExecutor} (since
 * 2026-11-15 the bulk library runs only in the consumers of the queues). Up to 2026-11-29 the synonyms of the
 * suggestion were written in a bulk, and every suggestion with synonyms failed in the API with
 * {@code CcpErrorDependencyInjectionMissing}; here the dependencies are those of the API, and the synonyms are
 * written one save each.
 */
public class SkillSuggestionWithoutBulkExecutorTest {

	/** The literals of the test. */
	enum Fields implements CcpJsonFieldName {
		/** The e-mail of the candidate. */
		EMAIL { public String getValue() { return "teste.sinonimo.sem.bulk@teste.com"; } },
		/** The suggested skill. */
		SKILL { public String getValue() { return "TESTE SKILL SEM BULK"; } },
		/** The first synonym. */
		FIRST_SYNONYM { public String getValue() { return "TESTE SINONIMO SEM BULK UM"; } },
		/** The second synonym. */
		SECOND_SYNONYM { public String getValue() { return "TESTE SINONIMO SEM BULK DOIS"; } },
		/** Why the candidate suggests it. */
		DESCRIPTION { public String getValue() { return "Habilidade sugerida pelo teste sem bulk"; } },
	}

	/**
	 * Loads the dependencies of the vis API: no bulk, no query, and messaging that only keeps what it receives.
	 */
	@BeforeClass
	public static void loadTheDependenciesOfTheVisApi() {
		CcpDependencyInjection.removeAllDependencies();
		CcpDependencyInjection.loadAllDependencies(
				() -> KeptMessagesMensageriaSender.INSTANCE,
				CcpLocalInstances.bucket,
				CcpElasticSearchDbRequest.INSTANCE,
				CcpMindrotPasswordHandler.INSTANCE,
				CcpLocalCacheInstances.mock,
				CcpElasticSearchCrud.INSTANCE,
				CcpGsonJsonHandler.INSTANCE,
				CcpApacheMimeHttp.INSTANCE
		);
	}

	/**
	 * Puts back the dependencies the other test classes expect.
	 */
	@AfterClass
	public static void loadTheDependenciesOfTheTests() {
		CcpDependencyInjection.loadAllDependencies(
				CcpLocalInstances.syncMensageriaListener,
				CcpLocalInstances.instantMessenger,
				CcpLocalInstances.email,
				CcpElasticSearchQueryExecutor.INSTANCE,
				CcpElasticSerchDbBulk.INSTANCE
		);
	}

	@Test
	public void theSynonymsAreSavedWithoutTheBulkExecutor() {
		boolean hasBulkExecutor = CcpDependencyInjection.hasDependency(CcpBulkExecutor.class);
		assertFalse("the vis API has no bulk executor", hasBulkExecutor);

		String skill = Fields.SKILL.getValue();
		List<String> synonyms = Arrays.asList(Fields.FIRST_SYNONYM.getValue(), Fields.SECOND_SYNONYM.getValue());
		CcpJsonRepresentation suggestionWithEmail = CcpOtherConstants.EMPTY_JSON.put(VisEntitySkillPending.Fields.email, Fields.EMAIL.getValue());
		CcpJsonRepresentation suggestionWithSkill = suggestionWithEmail.put(VisEntitySkillPending.Fields.skill, skill);
		CcpJsonRepresentation suggestionWithSynonyms = suggestionWithSkill.put(VisEntitySkillPending.Fields.synonym, synonyms);
		CcpJsonRepresentation suggestion = suggestionWithSynonyms.put(VisEntitySkillPending.Fields.description, Fields.DESCRIPTION.getValue());

		try {
			VisBusinessSaveSkillSuggestionWithSynonyms saveWithSynonyms = new VisBusinessSaveSkillSuggestionWithSynonyms(suggestion);
			saveWithSynonyms.execute(suggestion);

			for (String synonym : synonyms) {
				CcpJsonRepresentation synonymKey = CcpOtherConstants.EMPTY_JSON.put(VisEntitySkillSynonym.Fields.skill, synonym);
				CcpJsonRepresentation synonymRecord = VisEntitySkillSynonym.ENTITY.getOneById(synonymKey);
				String skillOfTheSynonym = synonymRecord.getAsString(VisEntitySkillSynonym.Fields.synonym);
				assertEquals("the synonym points to the suggested skill", skill, skillOfTheSynonym);
			}
			List<String> topics = KeptMessagesMensageriaSender.INSTANCE.getTopics();
			int topicsCount = topics.size();
			assertEquals("the suggestion and the daily limit go to the queues: " + topics, 2, topicsCount);
		} finally {
			for (String synonym : synonyms) {
				CcpJsonRepresentation synonymKey = CcpOtherConstants.EMPTY_JSON.put(VisEntitySkillSynonym.Fields.skill, synonym);
				VisEntitySkillSynonym.ENTITY.delete(synonymKey);
			}
		}
	}
}
