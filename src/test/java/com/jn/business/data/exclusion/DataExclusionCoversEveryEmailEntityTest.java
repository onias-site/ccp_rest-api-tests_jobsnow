package com.jn.business.data.exclusion;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;

import org.junit.Test;

import com.ccp.especifications.db.utils.entity.CcpEntity;
import com.ccp.especifications.db.utils.entity.decorators.engine.CcpEntityMetaData;
import com.ccp.especifications.db.utils.entity.decorators.interfaces.CcpEntityConfigurator;
import com.js.business.data.exclusion.JsBusinessDeleteTheDataOfTheEmailFromJs;
import com.vis.business.data.exclusion.VisBusinessDeleteTheDataOfTheEmailFromVis;

/**
 * The exclusion of the data of an e-mail reaches every entity whose only primary key field is {@code email}, in every cost
 * center: the entities named by the deleters of jn, js and vis ({@link JnBusinessDeleteTheDataOfTheEmail}) are exactly the
 * entities of that kind found in the source folders, except {@code jn_email_suppressed}, which the exclusion writes. A new
 * entity of that kind fails this test until it enters the deleter of its cost center (jb has none).
 */
public class DataExclusionCoversEveryEmailEntityTest {

	private static final List<String> COST_CENTERS = Arrays.asList("jn", "js", "vis", "jb");

	/** The primary key of the entities the exclusion deletes from. */
	private static final List<String> ONLY_THE_EMAIL = Arrays.asList("email");

	/** The entity the exclusion writes instead of deleting. */
	private static final String SUPPRESSED = "jn_email_suppressed";

	private TreeSet<String> entitiesWithOnlyTheEmailAsPrimaryKey() throws Exception {
		TreeSet<String> found = new TreeSet<>();
		for (String costCenter : COST_CENTERS) {
			File folder = new File("../" + costCenter + "_business_jobsnow/src/main/java/com/" + costCenter + "/entities");
			for (File javaFile : folder.listFiles((dir, name) -> name.endsWith(".java"))) {
				String className = "com." + costCenter + ".entities." + javaFile.getName().replace(".java", "");
				Class<?> clazz = Class.forName(className);
				boolean notAnEntity = false == CcpEntityConfigurator.class.isAssignableFrom(clazz) || clazz.isInterface();
				if (notAnEntity) {
					continue;
				}
				Field entityField = clazz.getField("ENTITY");
				CcpEntity entity = (CcpEntity) entityField.get(null);
				CcpEntityMetaData metaData = entity.getEntityMetaData();
				boolean notOnlyTheEmail = false == ONLY_THE_EMAIL.equals(metaData.primaryKeyNames);
				if (notOnlyTheEmail) {
					continue;
				}
				found.add(metaData.entityName);
			}
		}
		found.remove(SUPPRESSED);
		return found;
	}

	private TreeSet<String> entitiesOfTheDeleters() throws Exception {
		TreeSet<String> named = new TreeSet<>();
		List<JnBusinessDeleteTheDataOfTheEmail> deleters = Arrays.asList(new JnBusinessDeleteTheDataOfTheEmailFromJn(),
				new JsBusinessDeleteTheDataOfTheEmailFromJs(), new VisBusinessDeleteTheDataOfTheEmailFromVis());
		Field entitiesField = JnBusinessDeleteTheDataOfTheEmail.class.getDeclaredField("entities");
		entitiesField.setAccessible(true);
		for (JnBusinessDeleteTheDataOfTheEmail deleter : deleters) {
			CcpEntity[] entities = (CcpEntity[]) entitiesField.get(deleter);
			for (CcpEntity entity : entities) {
				CcpEntityMetaData metaData = entity.getEntityMetaData();
				named.add(metaData.entityName);
			}
		}
		return named;
	}

	@Test
	public void theDeletersNameEveryEntityWithOnlyTheEmailAsPrimaryKey() throws Exception {
		TreeSet<String> expected = this.entitiesWithOnlyTheEmailAsPrimaryKey();
		TreeSet<String> named = this.entitiesOfTheDeleters();
		assertEquals(expected, named);
	}

	@Test
	public void theSuppressionIsNotDeleted() throws Exception {
		TreeSet<String> named = this.entitiesOfTheDeleters();
		assertEquals(false, named.contains(SUPPRESSED));
	}
}
