package com.urntt.dglab.protocol;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.util.Objects;
import java.util.Optional;

/**
 * The JSON envelope of the DG-LAB app's socket control protocol. Every message carries all four fields: {@code type},
 * one of the {@code TYPE_} constants; {@code clientId}, the ID of the controlling terminal, which is this mod;
 * {@code targetId}, the ID of the app; and {@code message}, a command, a status code, or a report, depending on the
 * type.
 */
public final class SocketMessage {
	public static final String TYPE_BIND = "bind";
	public static final String TYPE_MSG = "msg";
	public static final String TYPE_HEARTBEAT = "heartbeat";
	public static final String TYPE_BREAK = "break";
	public static final String TYPE_ERROR = "error";

	/** Sent with {@link #TYPE_BIND} when a connection is told its own ID. */
	public static final String MESSAGE_ASSIGN_ID = "targetId";
	/** Sent by the app with {@link #TYPE_BIND} to ask for pairing with the terminal whose QR code it scanned. */
	public static final String MESSAGE_BIND_REQUEST = "DGLAB";

	public static final String CODE_OK = "200";
	public static final String CODE_PEER_DISCONNECTED = "209";
	public static final String CODE_NO_SUCH_TARGET = "401";
	public static final String CODE_NOT_BOUND = "402";
	public static final String CODE_NOT_JSON = "403";
	public static final String CODE_MESSAGE_TOO_LONG = "405";

	/** The app drops messages whose JSON text is longer than this. */
	public static final int MAX_LENGTH = 1950;

	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

	private final String type;
	private final String clientId;
	private final String targetId;
	private final String message;

	public SocketMessage(final String type, final String clientId, final String targetId, final String message) {
		this.type = Objects.requireNonNull(type);
		this.clientId = Objects.requireNonNull(clientId);
		this.targetId = Objects.requireNonNull(targetId);
		this.message = Objects.requireNonNull(message);
	}

	public String type() {
		return this.type;
	}

	public String clientId() {
		return this.clientId;
	}

	public String targetId() {
		return this.targetId;
	}

	public String message() {
		return this.message;
	}

	public String toJson() {
		JsonObject json = new JsonObject();
		json.addProperty("type", this.type);
		json.addProperty("clientId", this.clientId);
		json.addProperty("targetId", this.targetId);
		json.addProperty("message", this.message);
		return GSON.toJson(json);
	}

	/**
	 * Parses a message, or returns an empty result if {@code text} is not a JSON object with the four string fields.
	 */
	public static Optional<SocketMessage> parse(final String text) {
		try {
			JsonElement element = new JsonParser().parse(text);
			if (element == null || !element.isJsonObject()) {
				return Optional.empty();
			}
			JsonObject json = element.getAsJsonObject();
			String type = string(json, "type");
			String clientId = string(json, "clientId");
			String targetId = string(json, "targetId");
			String message = string(json, "message");
			if (type == null || clientId == null || targetId == null || message == null) {
				return Optional.empty();
			}
			return Optional.of(new SocketMessage(type, clientId, targetId, message));
		} catch (JsonParseException e) {
			return Optional.empty();
		}
	}

	private static String string(final JsonObject json, final String name) {
		JsonElement value = json.get(name);
		if (value == null || !value.isJsonPrimitive()) {
			return null;
		}
		return value.getAsString();
	}

	@Override
	public boolean equals(final Object other) {
		if (this == other) {
			return true;
		}
		if (!(other instanceof SocketMessage)) {
			return false;
		}
		SocketMessage that = (SocketMessage) other;
		return this.type.equals(that.type) && this.clientId.equals(that.clientId)
				&& this.targetId.equals(that.targetId) && this.message.equals(that.message);
	}

	@Override
	public int hashCode() {
		return Objects.hash(this.type, this.clientId, this.targetId, this.message);
	}

	@Override
	public String toString() {
		return "SocketMessage" + this.toJson();
	}
}
