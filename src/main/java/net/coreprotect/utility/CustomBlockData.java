package net.coreprotect.utility;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class CustomBlockData {

    public static final int MAX_INTEGRATION_ID_LENGTH = 64;
    public static final int MAX_PAYLOAD_BYTES = 8192;
    private static final byte[] MAGIC = { 'A', 'P', 'C', 'D', 1 };

    private CustomBlockData() {
        throw new IllegalStateException("Utility class");
    }

    public static List<Object> metadata(String integrationId, String payload) {
        if (!isValidIntegrationId(integrationId) || payload == null) {
            return null;
        }
        byte[] idBytes = integrationId.getBytes(StandardCharsets.US_ASCII);
        byte[] payloadBytes = payload.getBytes(StandardCharsets.UTF_8);
        if (payloadBytes.length > MAX_PAYLOAD_BYTES) {
            return null;
        }

        ByteBuffer encoded = ByteBuffer.allocate(MAGIC.length + 1 + idBytes.length + Short.BYTES + payloadBytes.length);
        encoded.put(MAGIC);
        encoded.put((byte) idBytes.length);
        encoded.put(idBytes);
        encoded.putShort((short) payloadBytes.length);
        encoded.put(payloadBytes);
        return Collections.singletonList(encoded.array());
    }

    public static List<Entry> extract(List<Object> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return Collections.emptyList();
        }

        List<Entry> entries = new ArrayList<>();
        for (Object value : metadata) {
            if (value instanceof byte[]) {
                Entry entry = decode((byte[]) value);
                if (entry != null) {
                    entries.add(entry);
                }
            }
        }
        return entries;
    }

    private static Entry decode(byte[] data) {
        if (data == null || data.length < MAGIC.length + 1 + Short.BYTES) {
            return null;
        }
        for (int index = 0; index < MAGIC.length; index++) {
            if (data[index] != MAGIC[index]) {
                return null;
            }
        }

        ByteBuffer encoded = ByteBuffer.wrap(data);
        encoded.position(MAGIC.length);
        int idLength = Byte.toUnsignedInt(encoded.get());
        if (idLength == 0 || idLength > MAX_INTEGRATION_ID_LENGTH || encoded.remaining() < idLength + Short.BYTES) {
            return null;
        }
        byte[] idBytes = new byte[idLength];
        encoded.get(idBytes);
        String integrationId = new String(idBytes, StandardCharsets.US_ASCII);
        int payloadLength = Short.toUnsignedInt(encoded.getShort());
        if (!isValidIntegrationId(integrationId) || payloadLength > MAX_PAYLOAD_BYTES || encoded.remaining() != payloadLength) {
            return null;
        }
        byte[] payloadBytes = new byte[payloadLength];
        encoded.get(payloadBytes);
        return new Entry(integrationId, new String(payloadBytes, StandardCharsets.UTF_8));
    }

    private static boolean isValidIntegrationId(String integrationId) {
        if (integrationId == null || integrationId.isEmpty() || integrationId.length() > MAX_INTEGRATION_ID_LENGTH) {
            return false;
        }
        for (int index = 0; index < integrationId.length(); index++) {
            char character = integrationId.charAt(index);
            if (!((character >= 'a' && character <= 'z') || (character >= '0' && character <= '9') || character == '.' || character == '_' || character == '-')) {
                return false;
            }
        }
        return true;
    }

    public static final class Entry {
        private final String integrationId;
        private final String payload;

        private Entry(String integrationId, String payload) {
            this.integrationId = integrationId;
            this.payload = payload;
        }

        public String getIntegrationId() {
            return integrationId;
        }

        public String getPayload() {
            return payload;
        }
    }
}
