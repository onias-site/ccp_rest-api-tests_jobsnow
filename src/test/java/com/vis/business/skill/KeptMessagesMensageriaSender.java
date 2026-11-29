package com.vis.business.skill;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.ccp.especifications.mensageria.sender.CcpMensageriaSender;

/**
 * Messaging of {@link SkillSuggestionWithoutBulkExecutorTest}: keeps the topics it receives and runs nothing, as the
 * Pub/Sub sender of the vis API, whose messages are processed by the consumers of the queues, which have the bulk.
 */
public class KeptMessagesMensageriaSender implements CcpMensageriaSender {

	/** The single instance. */
	public final static KeptMessagesMensageriaSender INSTANCE = new KeptMessagesMensageriaSender();

	/** The topics received, one per message. */
	private final List<String> topics = Collections.synchronizedList(new ArrayList<>());

	private KeptMessagesMensageriaSender() {}

	/**
	 * Keeps the topic once per message.
	 * @param topic the topic
	 * @param msgs the messages
	 * @return this instance
	 */
	public CcpMensageriaSender sendToMensageria(String topic, String... msgs) {
		List<String> messages = Arrays.asList(msgs);
		for (int i = 0; i < messages.size(); i++) {
			this.topics.add(topic);
		}
		return this;
	}

	/**
	 * @return a copy of the topics received
	 */
	public List<String> getTopics() {
		List<String> copy = new ArrayList<>(this.topics);
		return copy;
	}
}
