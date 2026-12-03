package com.ccp.implementations.instant.messenger.telegram;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.AfterClass;
import org.junit.Test;

import com.ccp.aop.CcpNullParameterException;
import com.ccp.decorators.CcpJsonFieldName;
import com.ccp.dependency.injection.CcpDependencyInjection;
import com.ccp.dependency.injection.CcpInstanceProvider;
import com.ccp.especifications.http.CcpErrorHttpClient;
import com.ccp.especifications.http.CcpHttpRequester;
import com.ccp.especifications.instant.messenger.CcpInstantMessenger;
import com.ccp.implementations.http.apache.mime.CcpApacheMimeHttp;
import com.ccp.implementations.json.gson.CcpGsonJsonHandler;

public class CcpTelegramInstantMessengerTest {

	static {
		CcpDependencyInjection.loadAllDependencies(CcpGsonJsonHandler.INSTANCE, CcpTelegramInstantMessenger.INSTANCE);
	}

	private static CcpInstantMessenger getMessenger() {
		return CcpDependencyInjection.getDependency(CcpInstantMessenger.class);
	}

	enum FakeBot implements CcpJsonFieldName {
		BOT_A
	}

	// ── provider ──────────────────────────────────────────────────────────────

	@Test
	public void constructorProviderTest() {
		assertNotNull(CcpTelegramInstantMessenger.INSTANCE);
	}

	@Test
	public void getInstanceTest() {
		CcpInstantMessenger instance = CcpTelegramInstantMessenger.INSTANCE.getInstance();
		assertNotNull(instance);
	}

	// ── null-parameter tests (AOP) — sendTextMessage ──────────────────────────

	@Test(expected = CcpNullParameterException.class)
	public void sendTextMessageBotTypeNullTest() {
		getMessenger().sendTextMessage(null, "tok", 1L, 1L, "msg");
	}

	@Test(expected = CcpNullParameterException.class)
	public void sendTextMessageTokenNullTest() {
		getMessenger().sendTextMessage(FakeBot.BOT_A, null, 1L, 1L, "msg");
	}

	@Test(expected = CcpNullParameterException.class)
	public void sendTextMessageChatIdNullTest() {
		getMessenger().sendTextMessage(FakeBot.BOT_A, "tok", null, 1L, "msg");
	}

	@Test(expected = CcpNullParameterException.class)
	public void sendTextMessageReplyToNullTest() {
		getMessenger().sendTextMessage(FakeBot.BOT_A, "tok", 1L, null, "msg");
	}

	@Test(expected = CcpNullParameterException.class)
	public void sendTextMessageMessageNullTest() {
		getMessenger().sendTextMessage(FakeBot.BOT_A, "tok", 1L, 1L, null);
	}

	// ── null-parameter tests (AOP) — sendFile ─────────────────────────────────

	@Test(expected = CcpNullParameterException.class)
	public void sendFileBotTypeNullTest() {
		getMessenger().sendFile(null, "tok", 1L, 1L, "file", "cap", new Byte[] { 0 });
	}

	@Test(expected = CcpNullParameterException.class)
	public void sendFileTokenNullTest() {
		getMessenger().sendFile(FakeBot.BOT_A, null, 1L, 1L, "file", "cap", new Byte[] { 0 });
	}

	@Test(expected = CcpNullParameterException.class)
	public void sendFileChatIdNullTest() {
		getMessenger().sendFile(FakeBot.BOT_A, "tok", null, 1L, "file", "cap", new Byte[] { 0 });
	}

	@Test(expected = CcpNullParameterException.class)
	public void sendFileReplyToNullTest() {
		getMessenger().sendFile(FakeBot.BOT_A, "tok", 1L, null, "file", "cap", new Byte[] { 0 });
	}

	@Test(expected = CcpNullParameterException.class)
	public void sendFileFileNameNullTest() {
		getMessenger().sendFile(FakeBot.BOT_A, "tok", 1L, 1L, null, "cap", new Byte[] { 0 });
	}

	@Test(expected = CcpNullParameterException.class)
	public void sendFileCaptionNullTest() {
		getMessenger().sendFile(FakeBot.BOT_A, "tok", 1L, 1L, "file", null, new Byte[] { 0 });
	}

	@Test(expected = CcpNullParameterException.class)
	public void sendFileFileContentNullTest() {
		getMessenger().sendFile(FakeBot.BOT_A, "tok", 1L, 1L, "file", "cap", null);
	}

	// ── sendFile against a replaced Telegram ──────────────────────────────────

	private static CapturingHttpRequester telegramReplaced() {
		CapturingHttpRequester telegram = new CapturingHttpRequester();
		CcpInstanceProvider<CcpHttpRequester> provider = () -> telegram;
		CcpDependencyInjection.loadAllDependencies(provider);
		return telegram;
	}

	@AfterClass
	public static void restoreTheRealHttpRequester() {
		CcpDependencyInjection.loadAllDependencies(CcpApacheMimeHttp.INSTANCE);
	}

	@Test
	public void aFileSentAsAnAnswerCarriesTheMessageItAnswers() {
		CapturingHttpRequester telegram = telegramReplaced();

		getMessenger().sendFile(FakeBot.BOT_A, "tok", 1L, 7L, "file", "cap", new Byte[] { 0 });

		assertEquals("7", telegram.getText("reply_to_message_id"));
	}

	@Test
	public void aFileSentWithoutAnswerCarriesNoMessageToAnswer() {
		CapturingHttpRequester telegram = telegramReplaced();

		getMessenger().sendFile(FakeBot.BOT_A, "tok", 1L, 0L, "file", "cap", new Byte[] { 0 });

		assertNull(telegram.getText("reply_to_message_id"));
		assertEquals("1", telegram.getText("chat_id"));
	}

	@Test
	public void aFileSentToATopicCarriesTheTopic() {
		CapturingHttpRequester telegram = telegramReplaced();

		getMessenger().sendFile(FakeBot.BOT_A, "tok", -1004489667665L, 4L, 0L, "file", "cap", new Byte[] { 0 });

		assertEquals("4", telegram.getText("message_thread_id"));
		assertEquals("-1004489667665", telegram.getText("chat_id"));
	}

	@Test
	public void aFileSentWithoutTopicCarriesNoTopic() {
		CapturingHttpRequester telegram = telegramReplaced();

		getMessenger().sendFile(FakeBot.BOT_A, "tok", 1L, 0L, "file", "cap", new Byte[] { 0 });

		assertNull(telegram.getText("message_thread_id"));
	}

	@Test
	public void aTextSentToATopicCarriesTheTopic() {
		CapturingHttpRequester telegram = telegramReplaced();

		getMessenger().sendTextMessage(FakeBot.BOT_A, "tok", -1004428777693L, 8L, 0L, "msg");

		assertTrue(telegram.lastBody, telegram.lastBody.contains("message_thread_id"));
		assertTrue(telegram.lastBody, telegram.lastBody.contains("-1004428777693"));
	}

	@Test
	public void aTextSentWithoutTopicCarriesNoTopic() {
		CapturingHttpRequester telegram = telegramReplaced();

		getMessenger().sendTextMessage(FakeBot.BOT_A, "tok", 1L, 0L, "msg");

		assertFalse(telegram.lastBody, telegram.lastBody.contains("message_thread_id"));
	}

	// 429: 3 seconds of sleep and at most 3 new attempts, then the client error of the status

	private static TooManyRequestsHttpRequester telegramRefusing(int refusals) {
		TooManyRequestsHttpRequester telegram = new TooManyRequestsHttpRequester(refusals);
		CcpInstanceProvider<CcpHttpRequester> provider = () -> telegram;
		CcpDependencyInjection.loadAllDependencies(provider);
		return telegram;
	}

	@Test
	public void aTextRefusedForTooManyRequestsIsSentAfter3SecondsOfSleep() {
		TooManyRequestsHttpRequester telegram = telegramRefusing(1);
		long start = System.currentTimeMillis();

		getMessenger().sendTextMessage(FakeBot.BOT_A, "tok", 1L, 0L, "msg");

		long elapsed = System.currentTimeMillis() - start;
		assertEquals(2, telegram.calls);
		assertTrue("slept " + elapsed, elapsed >= 3000);
	}

	@Test
	public void aTextRefused3TimesIsSentAtTheLastRetry() {
		TooManyRequestsHttpRequester telegram = telegramRefusing(3);

		getMessenger().sendTextMessage(FakeBot.BOT_A, "tok", 1L, 0L, "msg");

		assertEquals(4, telegram.calls);
	}

	@Test
	public void aTextRefused4TimesGoesOnAsTheClientErrorOfTheStatus() {
		TooManyRequestsHttpRequester telegram = telegramRefusing(4);
		try {
			getMessenger().sendTextMessage(FakeBot.BOT_A, "tok", 1L, 0L, "msg");
			fail("Telegram never accepted the message");
		} catch (CcpErrorHttpClient e) {
			assertEquals(4, telegram.calls);
			assertEquals(Integer.valueOf(429), e.entity.getAsIntegerNumber(CcpHttpRequester.JsonFieldNames.status));
		}
	}

	@Test
	public void anHtmlTextRefusedForTooManyRequestsIsTriedAgain() {
		TooManyRequestsHttpRequester telegram = telegramRefusing(1);

		getMessenger().sendHtmlMessage(FakeBot.BOT_A, "tok", 1L, 0L, "<b>msg</b>");

		assertEquals(2, telegram.calls);
	}

	@Test
	public void aFileRefusedForTooManyRequestsIsTriedAgain() {
		TooManyRequestsHttpRequester telegram = telegramRefusing(1);

		getMessenger().sendFile(FakeBot.BOT_A, "tok", 1L, 0L, "file", "cap", new Byte[] { 0 });

		assertEquals(2, telegram.calls);
	}
}
