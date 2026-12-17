package com.vis.rest.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Arrays;

import org.junit.Before;
import org.junit.Test;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;

import com.ccp.constants.CcpOtherConstants;
import com.ccp.decorators.CcpJsonFieldName;
import com.ccp.decorators.CcpJsonRepresentation;
import com.vis.business.job.posting.VisBusinessValidateTheJobPostingApiKey;
import com.vis.business.job.posting.VisJobPostingLocks;
import com.vis.entities.VisEntityJobPosting;
import com.vis.entities.VisEntityJobPostingApiKey;
import com.vis.entities.VisEntityResume;

/**
 * Proves {@code VisRestApiResume} ({@code /resume/{email}}): through HTTP, with the session of the candidate, the resume
 * is saved, read, deactivated, reactivated and deleted, and the screen "Quem me viu" validates the month. The rules of
 * the resume itself are proved in {@code ResumeServiceTest}.
 */
public class VisRestApiResumeTest extends VisRestApiTestTemplate {

	enum JsonFieldNames implements CcpJsonFieldName {
		vis_resume, vis_inactive_resume, month, description, postId
	}

	private static final String LANGUAGE = "/language/portuguese";

	@Before
	public void openTheSession() {
		this.login();
	}

	/** A LinkedIn address belongs to a single resume (409 since 2026-12-10): each run uses its own. */
	private final String linkedin = "https://www.linkedin.com/in/restapi" + System.currentTimeMillis();

	private CcpJsonRepresentation resume() {
		CcpJsonRepresentation resume = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityResume.Fields.ddd, Arrays.asList(11))
				.put(VisEntityResume.Fields.desiredJob, "developer")
				.put(VisEntityResume.Fields.disponibility, 5)
				.put(VisEntityResume.Fields.experience, 4)
				.put(VisEntityResume.Fields.linkedinAddress, this.linkedin)
				.put(VisEntityResume.Fields.resumeType, 2)
				.put(VisEntityResume.Fields.temporallyJobTime, 0)
				.put(VisEntityResume.Fields.pj, 9_000);
		return resume;
	}

	private CcpJsonRepresentation read() {
		String path = this.resumePath("");
		HttpResponse<String> response = this.sendWithTheSession(Fields.GET, path, CcpOtherConstants.EMPTY_JSON);
		this.assertStatus(200, response);
		CcpJsonRepresentation data = this.bodyOf(response);
		return data;
	}

	private boolean foundIn(CcpJsonRepresentation data, JsonFieldNames entity) {
		CcpJsonRepresentation inTheEntity = data.getInnerJson(entity);
		boolean found = false == inTheEntity.isEmpty();
		return found;
	}

	private void changeStatus() {
		String path = this.resumePath(LANGUAGE + "/status");
		HttpResponse<String> response = this.sendWithTheSession(Fields.DELETE, path, CcpOtherConstants.EMPTY_JSON);
		this.assertStatus(200, response);
	}

	/**
	 * The engine of {@code /salvarVaga} through HTTP, with the session (since 2026-12-15): the text with a contact is
	 * accepted with its seniorities in the query, the text without a contact is refused with 422.
	 */
	@Test
	public void theJobPostingIsSavedThroughTheEndpointWithTheSession() {
		String path = this.resumePath("/job-postings?seniority=estag&seniority=junior&source=endpoint");
		String text = "Vaga de estagio em desenvolvimento Java com Spring Boot e SQL, remoto, rodada " + System.currentTimeMillis()
				+ ". Envie o curriculo para vagas.restapi@empresa-de-teste.com.br ate sexta-feira.";
		CcpJsonRepresentation jobPosting = CcpOtherConstants.EMPTY_JSON.put(JsonFieldNames.description, text);
		HttpResponse<String> saved = this.sendWithTheSession(Fields.POST, path, jobPosting);
		this.assertStatus(200, saved);
		CcpJsonRepresentation savedBody = this.bodyOf(saved);
		assertFalse(savedBody.getAsString(JsonFieldNames.postId).isEmpty());

		String textWithoutContact = "Vaga de estagio em desenvolvimento Java com Spring Boot e SQL, remoto, rodada " + System.currentTimeMillis()
				+ ". Interessados, falem com o recrutador responsavel pela selecao.";
		CcpJsonRepresentation withoutContact = CcpOtherConstants.EMPTY_JSON.put(JsonFieldNames.description, textWithoutContact);
		HttpResponse<String> refused = this.sendWithTheSession(Fields.POST, path, withoutContact);
		this.assertStatus(422, refused);
	}

	/**
	 * The job postings of a region (since 2026-12-17): the API key of the job postings, sent in the header without any
	 * session, saves a home office job posting and lists the ones of the ddd 10; the key is refused when it is unknown or of
	 * another e-mail and does not open the other routes, and the list opens to a session too.
	 */
	@Test
	public void theHomeOfficeJobPostingsAreSavedAndListedWithTheApiKey() throws Exception {
		long run = System.currentTimeMillis();
		String apiKey = "chave-de-teste-ddd-" + run;
		CcpJsonRepresentation keyRecord = CcpOtherConstants.EMPTY_JSON
				.put(VisEntityJobPostingApiKey.Fields.apiKeyHash, VisBusinessValidateTheJobPostingApiKey.hashOf(apiKey))
				.put(VisEntityJobPostingApiKey.Fields.posterEmail, VisJobPostingLocks.hashOf(this.testVariables.VALID_EMAIL))
				.put(VisEntityJobPostingApiKey.Fields.expiresAt, run + 3_600_000L);
		VisEntityJobPostingApiKey.ENTITY.save(keyRecord);
		String text = "Lorem ipsum " + run + " dolor sit amet, consectetur adipiscing elit, sed do eiusmod tempor incididunt ut labore: "
				+ "https://empresa-exemplo.com.br/vagas/" + run;
		String body = CcpOtherConstants.EMPTY_JSON.put(JsonFieldNames.description, text).asUgglyJson();
		CcpJsonRepresentation jobPostingKey = CcpOtherConstants.EMPTY_JSON;
		try {
			String listPath = this.resumePath("/job-postings/ddd/10");
			HttpResponse<String> saved = this.sendWithTheApiKey("POST", this.resumePath("/job-postings?ddd=10&source=endpoint"), body, apiKey);
			this.assertStatus(200, saved);
			jobPostingKey = this.bodyOf(saved);

			String listed = "";
			// the save is asynchronous: the consumer of the queue writes it in a moment
			for (int attempt = 0; attempt < 60; attempt++) {
				HttpResponse<String> list = this.sendWithTheApiKey("GET", listPath, "", apiKey);
				this.assertStatus(200, list);
				listed = list.body();
				if(listed.contains(String.valueOf(run))) {
					break;
				}
				Thread.sleep(500);
			}
			assertTrue(listed, listed.contains(text));
			assertTrue(listed, listed.contains("Outras vagas"));

			this.assertStatus(401, this.sendWithTheApiKey("GET", listPath, "", "chave-que-nao-existe-" + run));
			this.assertStatus(401, this.sendWithTheApiKey("GET", "resume/outro" + run + "@teste.com/job-postings/ddd/10", "", apiKey));
			this.assertStatus(401, this.sendWithTheApiKey("GET", this.resumePath("/rankings"), "", apiKey));
			this.assertStatus(422, this.sendWithTheApiKey("GET", this.resumePath("/job-postings/ddd/20"), "", apiKey));
			this.assertStatus(422, this.sendWithTheApiKey("POST", this.resumePath("/job-postings?ddd=10&ddd=11"), body, apiKey));
			this.assertStatus(200, this.sendWithTheSession(Fields.GET, listPath, CcpOtherConstants.EMPTY_JSON));
		} finally {
			VisEntityJobPostingApiKey.ENTITY.delete(keyRecord);
			if(false == jobPostingKey.isEmpty()) {
				VisEntityJobPosting.ENTITY.delete(jobPostingKey);
			}
		}
	}

	/** As the robot does: only the key, without the headers of the session and, in the GET, without body. */
	private HttpResponse<String> sendWithTheApiKey(String method, String path, String body, String apiKey) throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:8081/" + path))
				.header("apiKey", apiKey)
				.header("Content-Type", "application/json")
				.method(method, body.isEmpty() ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
				.build();
		return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
	}

	@Test
	public void theResumeGoesThroughItsWholeLife() {
		String savePath = this.resumePath(LANGUAGE);
		CcpJsonRepresentation resume = this.resume();
		this.assertStatus(200, this.sendWithTheSession(Fields.POST, savePath, resume));

		CcpJsonRepresentation active = this.read();
		assertTrue(active.toString(), this.foundIn(active, JsonFieldNames.vis_resume));
		CcpJsonRepresentation storedResume = active.getInnerJson(JsonFieldNames.vis_resume);
		assertEquals("developer", storedResume.getAsString(VisEntityResume.Fields.desiredJob));

		this.changeStatus();
		CcpJsonRepresentation inactive = this.read();
		assertTrue(inactive.toString(), this.foundIn(inactive, JsonFieldNames.vis_inactive_resume));
		assertFalse(inactive.toString(), this.foundIn(inactive, JsonFieldNames.vis_resume));

		this.changeStatus();
		CcpJsonRepresentation reactivated = this.read();
		assertTrue(reactivated.toString(), this.foundIn(reactivated, JsonFieldNames.vis_resume));

		this.assertStatus(200, this.sendWithTheSession(Fields.DELETE, savePath, CcpOtherConstants.EMPTY_JSON));
		CcpJsonRepresentation afterDelete = this.read();
		assertFalse(afterDelete.toString(), this.foundIn(afterDelete, JsonFieldNames.vis_resume));
		assertFalse(afterDelete.toString(), this.foundIn(afterDelete, JsonFieldNames.vis_inactive_resume));
	}

	@Test
	public void theStatusOfAResumeThatDoesNotExistIsNotFound() {
		String path = this.resumePath(LANGUAGE + "/status");

		HttpResponse<String> response = this.sendWithTheSession(Fields.DELETE, path, CcpOtherConstants.EMPTY_JSON);

		this.assertStatus(404, response);
	}

	@Test
	public void anInvalidResumeIsAValidationError() {
		String path = this.resumePath(LANGUAGE);
		CcpJsonRepresentation cutLinkedin = this.resume().put(VisEntityResume.Fields.linkedinAddress, "https://www.linkedin.com/in/andre-");

		HttpResponse<String> response = this.sendWithTheSession(Fields.POST, path, cutLinkedin);

		this.assertStatus(422, response);
	}

	@Test
	public void theCandidateWithNoResumeHasNoPositions() {
		String path = this.resumePath("/positions");

		HttpResponse<String> response = this.sendWithTheSession(Fields.GET, path, CcpOtherConstants.EMPTY_JSON);

		this.assertStatus(404, response);
		// the browser never keeps a business status (a cached 301 outlived the reactivation of a resume)
		String cacheControl = response.headers().firstValue(HttpHeaders.CACHE_CONTROL).orElse("");
		String noStore = CacheControl.noStore().getHeaderValue();
		assertEquals(noStore, cacheControl);
	}

	@Test
	public void theViewersOfAMonthComeEvenWhenNobodyViewed() {
		String path = this.resumePath("/viewers/202501");

		HttpResponse<String> response = this.sendWithTheSession(Fields.GET, path, CcpOtherConstants.EMPTY_JSON);

		this.assertStatus(200, response);
		CcpJsonRepresentation body = this.bodyOf(response);
		assertEquals(body.toString(), "202501", body.getAsString(JsonFieldNames.month));
	}

	@Test
	public void theViewersOfAMonthOutOfTheFormatAreAValidationError() {
		String path = this.resumePath("/viewers/2025");

		HttpResponse<String> response = this.sendWithTheSession(Fields.GET, path, CcpOtherConstants.EMPTY_JSON);

		this.assertStatus(422, response);
	}

	@Test
	public void theResumeWithNoSessionIsStoppedByTheSessionValidation() {
		String path = this.resumePath("");

		HttpResponse<String> response = this.sendWithNoSession(Fields.GET, path);

		// 401 since 2026-12-16: a request without a session is unauthorized, no longer an invalid input (422)
		this.assertStatus(401, response);
		assertTrue(response.body(), response.body().contains("missingSessionToken"));
	}

	@Test
	public void theResumeWithAFakeSessionIsUnauthorized() {
		String path = this.resumePath("");

		HttpResponse<String> response = this.send(Fields.GET, path, CcpOtherConstants.EMPTY_JSON, FAKE_SESSION_TOKEN);

		this.assertStatus(401, response);
	}
}
