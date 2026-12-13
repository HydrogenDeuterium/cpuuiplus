package com.deu.cpuuiplus.diag;

import appeng.api.stacks.AEKey;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Encodes the server-side diagnosis into a single string for AE2's
 * {@code @GuiSync} field sync.
 *
 * <p>AE2 syncs only primitive/string fields, and its string limit is 32767
 * characters. The payload is therefore written into a {@link FriendlyByteBuf}
 * (using AE2's own key serialization, so no two keys can ever collide),
 * deflated (item ids repeat a lot) and base64-encoded. An empty string means
 * "no diagnosis available".</p>
 *
 * <p>Layout: row count, rows, then (for missing materials) the consuming tasks
 * sorted by required amount.</p>
 */
public final class DiagCodec {

    private DiagCodec() {
    }

    /**
     * Raw byte budget before compression; base64 of the *compressed* bytes must
     * stay below {@link #MAX_SYNC_CHARS}. Rows and usage share this budget.
     */
    private static final int RAW_BUDGET = 48000;

    /** Leave headroom below AE2's 32767 character limit. */
    private static final int MAX_SYNC_CHARS = 30000;

    private static final int MAX_ENTRIES = 4096;
    private static final int MAX_USAGE_KEYS = 512;
    private static final int MAX_CONSUMERS = 8;

    public static String encode(List<DiagEntry> entries, Map<AEKey, List<Consumer>> usage) {
        List<DiagEntry> subset = entries == null ? List.of() : new ArrayList<>(entries);
        Map<AEKey, List<Consumer>> usageCopy = usage == null ? Map.of() : usage;
        if (subset.isEmpty() && usageCopy.isEmpty()) {
            return "";
        }
        String encoded = build(subset, usageCopy);
        // Compression usually shrinks this a lot; if an exotic key set does not,
        // drop the tail of the rows instead of exceeding the sync limit.
        while (encoded.length() > MAX_SYNC_CHARS && subset.size() > 1) {
            subset = new ArrayList<>(subset.subList(0, subset.size() / 2));
            encoded = build(subset, usageCopy);
        }
        return encoded.length() > MAX_SYNC_CHARS ? "" : encoded;
    }

    /** Usage-only payload (plan preview screen): same encoding as the usage segment above. */
    public static String encodeUsageOnly(Map<AEKey, List<Consumer>> usage) {
        if (usage == null || usage.isEmpty()) {
            return "";
        }
        byte[] data = encodeUsage(usage);
        if (data.length == 0) {
            return "";
        }
        String encoded = Base64.getEncoder().encodeToString(deflate(data));
        return encoded.length() > MAX_SYNC_CHARS ? "" : encoded;
    }

    /** Decodes a usage-only payload; empty or broken input yields an empty map. */
    public static Map<AEKey, List<Consumer>> decodeUsageOnly(String encoded) {
        if (encoded == null || encoded.isEmpty()) {
            return Map.of();
        }
        try {
            byte[] data = inflate(Base64.getDecoder().decode(encoded));
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
            try {
                return decodeUsage(buf);
            } finally {
                buf.release();
            }
        } catch (RuntimeException | DataFormatException e) {
            return Map.of();
        }
    }

    private static String build(List<DiagEntry> entries, Map<AEKey, List<Consumer>> usage) {
        byte[] usagePart = encodeUsage(usage);
        int entryBudget = Math.max(0, RAW_BUDGET - usagePart.length);
        List<byte[]> parts = new ArrayList<>(Math.min(entries.size(), 128));
        int bytes = 0;
        for (DiagEntry entry : entries) {
            byte[] part = encodeEntry(entry);
            if (bytes + part.length > entryBudget) {
                break;
            }
            parts.add(part);
            bytes += part.length;
        }
        if (parts.isEmpty() && usagePart.length == 0) {
            return "";
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer(bytes + usagePart.length + 8));
        byte[] raw;
        try {
            buf.writeVarInt(parts.size());
            for (byte[] part : parts) {
                buf.writeBytes(part);
            }
            buf.writeBytes(usagePart);
            raw = new byte[buf.readableBytes()];
            buf.readBytes(raw);
        } finally {
            buf.release();
        }
        return Base64.getEncoder().encodeToString(deflate(raw));
    }

    private static byte[] encodeEntry(DiagEntry entry) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer(64));
        try {
            AEKey.writeKey(buf, entry.key());
            buf.writeByte(entry.code().ordinal());
            buf.writeVarInt(entry.missing().size());
            for (DiagEntry.Missing missing : entry.missing()) {
                AEKey.writeKey(buf, missing.key());
                buf.writeVarLong(missing.have());
                buf.writeVarLong(missing.need());
            }
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            return data;
        } finally {
            buf.release();
        }
    }

    private static byte[] encodeUsage(Map<AEKey, List<Consumer>> usage) {
        if (usage == null || usage.isEmpty()) {
            return new byte[0];
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer(256));
        try {
            int written = 0;
            int total = 0;
            for (Map.Entry<AEKey, List<Consumer>> entry : usage.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null || entry.getValue().isEmpty()) {
                    continue;
                }
                if (total >= MAX_USAGE_KEYS) {
                    break;
                }
                FriendlyByteBuf one = new FriendlyByteBuf(Unpooled.buffer(64));
                try {
                    AEKey.writeKey(one, entry.getKey());
                    one.writeVarInt(entry.getValue().size());
                    for (Consumer consumer : entry.getValue()) {
                        AEKey.writeKey(one, consumer.target());
                        one.writeVarLong(consumer.amount());
                    }
                    byte[] data = new byte[one.readableBytes()];
                    one.readBytes(data);
                    if (written + data.length > RAW_BUDGET / 2) {
                        break;
                    }
                    buf.writeBytes(data);
                    written += data.length;
                    total++;
                } finally {
                    one.release();
                }
            }
            byte[] data = new byte[buf.readableBytes()];
            buf.readBytes(data);
            if (data.length == 0) {
                return data;
            }
            // Prefix the count so the decoder knows where the usage section starts.
            FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer(data.length + 8));
            try {
                out.writeVarInt(total);
                out.writeBytes(data);
                byte[] result = new byte[out.readableBytes()];
                out.readBytes(result);
                return result;
            } finally {
                out.release();
            }
        } finally {
            buf.release();
        }
    }

    private static byte[] deflate(byte[] raw) {
        Deflater deflater = new Deflater(Deflater.BEST_SPEED);
        try {
            deflater.setInput(raw);
            deflater.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, raw.length / 2));
            byte[] chunk = new byte[1024];
            while (!deflater.finished()) {
                out.write(chunk, 0, deflater.deflate(chunk));
            }
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    private static byte[] inflate(byte[] compressed) throws DataFormatException {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(compressed);
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, compressed.length * 2));
            byte[] chunk = new byte[1024];
            // The server payload is a few kilobytes of ids; refuse anything that
            // claims to inflate into megabytes (corrupt or hostile input).
            int total = 0;
            while (!inflater.finished()) {
                int read = inflater.inflate(chunk);
                if (read == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) {
                        break;
                    }
                    continue;
                }
                total += read;
                if (total > 256 * 1024) {
                    throw new DataFormatException("diagnosis payload too large");
                }
                out.write(chunk, 0, read);
            }
            return out.toByteArray();
        } finally {
            inflater.end();
        }
    }

    /**
     * Decodes a payload produced by {@link #encode(List, Map)}. Returns an empty
     * payload for an empty or unreadable string; a broken payload must never
     * crash the crafting screen.
     */
    public static DiagPayload decode(String encoded) {
        if (encoded == null || encoded.isEmpty()) {
            return DiagPayload.EMPTY;
        }
        try {
            byte[] data = inflate(Base64.getDecoder().decode(encoded));
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
            try {
                int count = buf.readVarInt();
                if (count < 0 || count > MAX_ENTRIES) {
                    return DiagPayload.EMPTY;
                }
                Map<AEKey, DiagEntry> result = new HashMap<>(Math.max(4, count));
                for (int i = 0; i < count; i++) {
                    AEKey key = AEKey.readKey(buf);
                    DiagCode code = DiagCode.values()[buf.readByte() & 0xFF];
                    int missingCount = buf.readVarInt();
                    if (missingCount < 0 || missingCount > 64) {
                        return DiagPayload.EMPTY;
                    }
                    List<DiagEntry.Missing> missing = new ArrayList<>(missingCount);
                    for (int j = 0; j < missingCount; j++) {
                        missing.add(new DiagEntry.Missing(AEKey.readKey(buf),
                                buf.readVarLong(), buf.readVarLong()));
                    }
                    if (key != null) {
                        result.put(key, new DiagEntry(key, code, List.copyOf(missing)));
                    }
                }
                Map<AEKey, List<Consumer>> usage = buf.isReadable() ? decodeUsage(buf) : Map.of();
                return new DiagPayload(Map.copyOf(result), Map.copyOf(usage));
            } finally {
                buf.release();
            }
        } catch (RuntimeException | DataFormatException e) {
            return DiagPayload.EMPTY;
        }
    }

    private static Map<AEKey, List<Consumer>> decodeUsage(FriendlyByteBuf buf) {
        int keys = buf.readVarInt();
        if (keys < 0 || keys > MAX_USAGE_KEYS) {
            return Map.of();
        }
        Map<AEKey, List<Consumer>> usage = new HashMap<>(Math.max(4, keys));
        for (int i = 0; i < keys; i++) {
            AEKey key = AEKey.readKey(buf);
            int consumers = buf.readVarInt();
            if (consumers < 0 || consumers > MAX_CONSUMERS) {
                return Map.of();
            }
            List<Consumer> list = new ArrayList<>(consumers);
            for (int j = 0; j < consumers; j++) {
                AEKey target = AEKey.readKey(buf);
                long amount = buf.readVarLong();
                if (target != null) {
                    list.add(new Consumer(target, amount));
                }
            }
            if (key != null) {
                usage.put(key, List.copyOf(list));
            }
        }
        return usage;
    }
}
